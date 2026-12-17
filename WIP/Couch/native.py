"""
The Couch app for Android: video and controls over Couch's own UDP connection.

A browser can only take video through WebRTC, which holds frames back to smooth out late packets.
The app gets the frames fastvideo.py encodes straight from here, and shows each one the moment
it's decoded. Every frame travels with spare repair pieces, so a lost packet usually costs nothing,
and the bitrate follows what the phone reports ten times a second.

Only a phone with the link can join: all it sends is signed with a key made from the link's code,
and the PC signs its answers the same way. The video itself isn't encrypted yet.

Protocol version 1. Every packet starts with its type; numbers are little-endian.
  phone -> PC
    HELLO    1   version, nonce[8], client id, name, device (each a length byte and UTF-8), mac[16]
    INPUT   16   session u32, counter u32, an input packet as the phone page makes it, mac[8]
    CTRL    17   session, counter, JSON, mac[8]
    PING    18   session, counter, phone time f64 (ms), mac[8]
    REPORT  19   session, counter, REPORT_FMT, mac[8]
    BYE     20   session, counter, mac[8]
  PC -> phone
    WELCOME  2   version, session u32, slot, phone nonce[8], PC nonce[8], PC name, mac[16]
    REFUSED  3   reason, phone nonce[8], mac[16]
    PUNCH    4   version, phone nonce[8], mac[16]: opens this PC's router toward the phone
    VIDEO   32   HEAD, then a piece of the frame, or a repair piece
    PONG    33   session, counter, phone time f64, PC time f64 (ms on the clock of VIDEO's "captured"), mac[8]
    CTRL    34   session, counter, JSON, mac[8]
    SOUND   35   channels, number u32, u16 size + 10 ms of Opus, then u16 size + the one before again

Game sound comes from the host page, which has it from the shared screen: Chrome encodes it to
Opus, 10 ms a piece. Each piece travels twice, the second time with the next one, so one lost
packet costs nothing. A phone turns it off and on with CTRL {"type": "sound", "on": ...}.

A frame is cut into pieces of PIECE bytes, in blocks of up to 64. Each block of k pieces gets
m = max(1, ceil(k * rate / 64)) Reed-Solomon repair pieces, numbered after all the frame's pieces,
block by block. Any m pieces of a block may go missing: the phone rebuilds them (Repair.java).
Repair piece j = XOR over the block's pieces i of coef(j, i) * piece i in GF(256), with
coef(j, i) = 1 / ((64 + j) XOR i), a Cauchy matrix; shorter pieces count as padded with zeros.

A key frame starts with the decoder setup: u16 length, then fastvideo's AVC configuration record.
The rest is H.264 with 4-byte lengths before each NAL unit.

Over the internet both sides are behind routers that drop packets nobody asked for. The phone
sends its public addresses (from STUN, its IPv6 ones, and a TURN relay's) to the host page over
the encrypted MQTT relays; the host page passes them here (where()), and we answer with ours. Then
both send at once: our PUNCH packets open this PC's router toward the phone while the phone's
HELLO opens its own (UDP hole punching). If the networks won't allow that, the phone goes through
the TURN relay, which this side doesn't even notice: it's just another address.
"""

import asyncio
import hashlib
import hmac
import ipaddress
import json
import logging
import os
import queue
import socket
import struct
import sys
import threading
import time

import pcsound
import wlan

log = logging.getLogger("couch")

VERSION = 1
HELLO, WELCOME, REFUSED, PUNCH = 1, 2, 3, 4
INPUT, CTRL, PING, REPORT, BYE = 16, 17, 18, 19, 20
VIDEO, PONG, CTRL_OUT, SOUND = 32, 33, 34, 35
FULL = 1                               # REFUSED reason
SOUND_HEAD = struct.Struct("<BBIH")    # type, channels, number, size

PACKET = 1200                          # fits every path, IPv6 and VPNs included
HEAD = struct.Struct("<BBIHHBBIIH")    # type, flags, frame, index, pieces, repair rate, 0, size, captured, PC ms
PIECE = PACKET - HEAD.size
KEY_FLAG, SETUP_FLAG = 1, 2
SIGNED = struct.Struct("<BII")         # type, session, counter
# frames shown, frames lost, pieces received, pieces missing, pieces repaired, bytes received,
# extra delay on the way (ms), time on the phone (ms), wants a full picture, 0, ping (ms), video delay (ms)
REPORT_FMT = struct.Struct("<IIIIIIhHBBHH")
MAC, LONG_MAC = 8, 16

GONE_AFTER = 4.0                       # seconds of silence before a phone counts as gone
PENDING_FOR = 15.0
KEY_GAP = 2.0                          # fresh pictures at most this often; the encoder restarts for one
MIN_KBPS = 1000
# Phone Wi-Fi is often slower than its label, and a router holds what doesn't fit, which shows as
# delay. On Auto, Wi-Fi stays under this (High still allows the full rate).
WIFI_AUTO_MBPS = 12
JAM_MEMORY = 90.0                      # seconds to stay under the rate where delay last built up
STUN_SERVERS = (("stun.l.google.com", 19302), ("stun.cloudflare.com", 3478))
STUN_COOKIE = 0x2112A442
STUN_EVERY = 20                        # seconds; also keeps this PC's router mapping open
PUNCHES = 12                           # packets toward each phone address, 150 ms apart
QUALITY = {                            # what the phone's Quality setting may ask for (as on the host page)
    "auto": {}, "high": {"h": 1080, "fps": 60, "mbps": 20},
    "medium": {"h": 720, "fps": 60, "mbps": 8}, "low": {"h": 540, "fps": 30, "mbps": 3},
}


def sign(key, data, size):
    return hmac.new(key, data, hashlib.sha256).digest()[:size]


def is_lan(host):
    try:
        ip = ipaddress.ip_address(host.split("%")[0])
    except ValueError:
        return False
    ip = getattr(ip, "ipv4_mapped", None) or ip
    return ip.is_private or ip.is_link_local or ip.is_loopback


def stun_mapped(data):
    """(ip, port) from a STUN Binding success response, or None."""
    if len(data) < 20:
        return None
    kind, length, cookie = struct.unpack_from("!HHI", data)
    if kind != 0x0101 or cookie != STUN_COOKIE:
        return None
    at, end = 20, min(len(data), 20 + length)
    while at + 4 <= end:
        attr, size = struct.unpack_from("!HH", data, at)
        value = data[at + 4:at + 4 + size]
        if attr == 0x0020 and len(value) >= 8 and value[1] == 1:       # XOR-MAPPED-ADDRESS, IPv4
            port = struct.unpack_from("!H", value, 2)[0] ^ (STUN_COOKIE >> 16)
            ip = struct.unpack_from("!I", value, 4)[0] ^ STUN_COOKIE
            return str(ipaddress.IPv4Address(ip)), port
        at += 4 + ((size + 3) & ~3)
    return None


def parse_addr(text):
    """("ip", port, family) from "1.2.3.4:5" or "[2001:db8::1]:5"; addresses only, never names."""
    host, _, port = text.rpartition(":")
    try:
        ip = ipaddress.ip_address(host.strip("[]"))
        port = int(port)
    except ValueError:
        return None
    if not 0 < port < 65536 or ip.is_multicast or ip.is_unspecified or str(ip) == "255.255.255.255":
        return None
    return str(ip), port, socket.AF_INET6 if ip.version == 6 else socket.AF_INET


def read_texts(data, at, count, end):
    out = []
    for _ in range(count):
        if at >= end:
            raise ValueError("short")
        n = data[at]
        if at + 1 + n > end:
            raise ValueError("short")
        out.append(bytes(data[at + 1:at + 1 + n]).decode("utf-8", "replace"))
        at += 1 + n
    return out


def text_field(s, limit=64):
    b = s.encode("utf-8")[:limit]
    return bytes([len(b)]) + b


def _gf256():
    exp, log = [0] * 512, [0] * 256
    x = 1
    for i in range(255):
        exp[i], log[x] = x, i
        x <<= 1
        if x & 0x100:
            x ^= 0x11D
    for i in range(255, 512):
        exp[i] = exp[i - 255]
    inv = [0] + [exp[255 - log[a]] for a in range(1, 256)]
    # Multiplying every byte of a piece by c is one bytes.translate with table c.
    tables = [bytes(256)] + [bytes([0] + [exp[log[c] + log[a]] for a in range(1, 256)]) for c in range(1, 256)]
    return [[tables[inv[(64 + j) ^ i]] for i in range(64)] for j in range(64)]


COEF = _gf256()                        # COEF[j][i]: multiply-by-coef(j, i) table
BLOCK = 64


def repairs(pieces, rate):
    """Reed-Solomon repair pieces for the whole frame, block by block."""
    out = []
    for start in range(0, len(pieces), BLOCK):
        block = pieces[start:start + BLOCK]
        size = max(len(p) for p in block)
        for j in range(max(1, (len(block) * rate + 63) // 64)):
            acc = 0
            for i, piece in enumerate(block):
                acc ^= int.from_bytes(piece.translate(COEF[j][i]), "little")
            out.append(acc.to_bytes(size, "little"))
    return out


# When a phone's decoder can't keep up, its picture steps down: a height cap, then the frame rate.
DECODE_STEPS = [(0, 60), (1080, 60), (720, 60), (540, 60), (540, 30)]
STEP_BACK_UP = 120                  # seconds without trouble before trying one step better


def kbps_for(height, fps):
    """More bits than this don't show on a picture this size; they only cost time to send and decode."""
    return int(height * height * 16 / 9 * fps * 0.2 / 1000)


def height_for(kbps, now=None):
    """Few bits spread over many pixels look worse than a smaller, clean picture. A new size
    restarts the phone's decoder, a visible hitch, so going back up waits until the bitrate is
    well past the line instead of switching back and forth around it."""
    rank = {540: 0, 720: 1, 0: 2}
    down = 540 if kbps < 1800 else 720 if kbps < 4000 else 0
    if now not in rank or rank[down] <= rank[now]:
        return down
    up = 540 if kbps < 2250 else 720 if kbps < 5000 else 0
    return up if rank[up] > rank[now] else now


class Player:
    """One phone running the app."""

    def __init__(self, sid, key, nonce, pc_nonce, addr, sock, client_id, name, device, slot):
        self.sid, self.key, self.nonce, self.pc_nonce = sid, key, nonce, pc_nonce
        self.addr, self.sock = addr, sock
        self.client_id, self.name, self.device = client_id, (name or f"Player {slot.index}")[:24], device[:24]
        self.slot = slot
        self.active = False
        self.created = self.heard = time.monotonic()
        self.counter_in = 0
        self.counter_out = 0
        self.frame = 0
        self.waiting_key = True
        self.lan = is_lan(addr[0])
        self.quality = "auto"
        self.kbps = 8000 if self.lan else 4000       # a first guess; reports steer it from here
        # Spare pieces per piece; follows the loss. Wi-Fi loses packets in bursts, so not too few.
        self.repair = 0.1 if self.lan else 0.12
        self.jam_kbps = None            # the rate where delay last built up, and until when to stay under it
        self.jam_until = 0.0
        self.last_queue = 0             # the delay on the way, as last judged
        self.sound = True
        self.loss = 0.0
        self.got_kbps = None
        self.jams = 0
        self.hold_up = self.hold_down = self.skip_until = self.skip_hold = 0.0
        self.step = 0                   # DECODE_STEPS
        self.slow_seen = None
        self.slow_at = 0.0
        self.prev = None
        self.stats = {}

    def ceiling(self, app_mbps):
        q = QUALITY.get(self.quality, {})
        auto = WIFI_AUTO_MBPS if self.lan else app_mbps
        return min(app_mbps, q.get("mbps", auto)) * 1000

    def rate(self, key):
        """Repair pieces per 64 pieces. A lost key picture costs a long wait, so it gets more."""
        r = self.repair * (1.6 if key else 1) + (0.04 if key else 0)
        return max(1, min(64, round(r * 64)))


class Pacer(threading.Thread):
    """Sends each frame's packets spread out a little instead of all at once. A burst of a hundred
    packets overflows small buffers on the way, a phone's own included, and they drop the rest.
    Its own thread, because asyncio's timers are far too coarse on Windows."""

    BURST = 8 * PACKET                 # bytes that may go back to back

    def __init__(self):
        super().__init__(name="couch-pacer", daemon=True)
        self.jobs = queue.SimpleQueue()
        self.busy = {}                 # player -> [sock, addr, packets, next index, bytes/s, next send time]
        sys.setswitchinterval(0.002)   # so this thread gets its turn in time
        self.start()

    def send(self, key, sock, addr, packets, rate):
        """Queue a frame's packets for one player, at rate bytes per second."""
        self.jobs.put((key, sock, addr, packets, rate))

    def stop(self):
        self.jobs.put(None)

    def run(self):
        clock = time.perf_counter
        busy = self.busy
        while True:
            try:
                job = self.jobs.get(timeout=None if not busy else 0)
                while job is not None:
                    self._add(job, clock())
                    job = self.jobs.get_nowait()
                if job is None:
                    return
            except queue.Empty:
                pass
            now = clock()
            soonest = None
            for key, b in list(busy.items()):
                sock, addr, packets, i, rate, at = b
                # Back to back while within the burst allowance, then wait for the next turn.
                while i < len(packets) and at <= now:
                    try:
                        sock.sendto(packets[i], addr)
                    except BlockingIOError:
                        break                          # the socket's buffer is full: a moment later
                    except OSError:
                        i = len(packets)
                        break
                    at += len(packets[i]) / rate
                    i += 1
                if i >= len(packets):
                    del busy[key]
                    continue
                b[3], b[5] = i, max(at, now - self.BURST / rate)
                soonest = b[5] if soonest is None else min(soonest, b[5])
            if soonest is not None and self.jobs.empty():
                wait = soonest - clock()
                if wait > 0.0002:
                    time.sleep(wait)

    def _add(self, job, now):
        key, sock, addr, packets, rate = job
        b = self.busy.get(key)
        if b is None:
            self.busy[key] = [sock, addr, list(packets), 0, rate, now - self.BURST / rate]
        else:
            b[2] = b[2][b[3]:] + list(packets)       # still sending the last frame: this one follows
            b[0], b[1], b[3], b[4] = sock, addr, 0, rate


class _Socket(asyncio.DatagramProtocol):
    def __init__(self, owner):
        self.owner = owner
        self.transport = None

    def connection_made(self, transport):
        self.transport = transport

    def datagram_received(self, data, addr):
        try:
            self.owner.received(data, addr, self.transport)
        except Exception:
            log.exception("app packet")

    def error_received(self, exc):
        log.debug("app socket: %s", exc)


class NativePlayers:
    def __init__(self, couch):
        self.couch = couch
        self.players: dict[int, Player] = {}
        self.transports = []
        self.t0 = time.time() * 1000          # VIDEO and PONG times count from here
        self.setup = b""
        self.last_key_seen = 0.0
        self.last_key_asked = 0.0
        self.stream_h = None
        self.public_v4 = None                  # (ip, port) this PC's router shows the internet
        self.stun_asked = {}                   # transaction id -> STUN server
        self.punched = {}                      # phone nonce -> when
        self.pacer = None
        self.steps = {}                        # client id -> (DECODE_STEPS index, when): phones come back
        self.raw = {}                          # transport -> its socket, for the pacer
        self.task = None
        self._key = (None, None)
        self.port = None
        self.app_mbps = float(couch.config.get("appMaxMbps") or 20)
        self.quiet_wifi = wlan.QuietWifi()     # no Wi-Fi scans on this PC while anyone plays
        self.size_h = None                     # the picture size the bitrate last called for
        self.sound_on = False                  # does the host page's shared screen have sound?
        self.pc_sound = None                   # this PC's own sound (pcsound.py), made when first wanted
        self.sound_number = 0
        self.sound_before = b""

    # -- setup ----------------------------------------------------------------
    async def start(self, port):
        loop = asyncio.get_running_loop()
        for family, host in ((socket.AF_INET, "0.0.0.0"), (socket.AF_INET6, "::")):
            if family == socket.AF_INET6 and not socket.has_ipv6:
                continue
            s = socket.socket(family, socket.SOCK_DGRAM)
            try:
                if family == socket.AF_INET6:
                    s.setsockopt(socket.IPPROTO_IPV6, socket.IPV6_V6ONLY, 1)
                for opt, size in ((socket.SO_SNDBUF, 4 << 20), (socket.SO_RCVBUF, 1 << 20)):
                    try:
                        s.setsockopt(socket.SOL_SOCKET, opt, size)
                    except OSError:
                        pass
                s.bind((host, port))
                transport, _ = await loop.create_datagram_endpoint(lambda: _Socket(self), sock=s)
                self.transports.append(transport)
                self.raw[transport] = s
            except OSError as exc:
                s.close()
                log.info("App connection: couldn't use UDP port %s (%s): %s", port, host, exc)
        if self.transports:
            self.port = port
            self.pacer = Pacer()
            self.task = asyncio.ensure_future(self._tick())
            asyncio.ensure_future(self._stun())

    def stop(self):
        for p in list(self.players.values()):
            self._tell(p, {"type": "offline"})
            self._drop(p, grace=True)
        if self.task:
            self.task.cancel()
        if self.pacer:
            self.pacer.stop()
            self.pacer = None
        for t in self.transports:
            t.close()
        self.transports = []
        self.raw = {}

    def link_key(self):
        token = self.couch.token
        if self._key[0] != token:
            self._key = (token, hmac.new(token.encode(), b"couch app 1", hashlib.sha256).digest())
        return self._key[1]

    # -- packets in -----------------------------------------------------------
    def received(self, data, addr, sock):
        if not data:
            return
        if len(data) >= 20 and bytes(data[8:20]) in self.stun_asked:
            self._stun_answer(data, addr)
            return
        kind = data[0]
        if kind == HELLO:
            self._hello(data, addr, sock)
            return
        if kind not in (INPUT, CTRL, PING, REPORT, BYE) or len(data) < SIGNED.size + MAC:
            return
        _, sid, counter = SIGNED.unpack_from(data)
        p = self.players.get(sid)
        if p is None or not hmac.compare_digest(sign(p.key, data[:-MAC], MAC), data[-MAC:]):
            return
        if counter <= p.counter_in:
            return                       # late, or sent again by someone else
        p.counter_in = counter
        p.heard = time.monotonic()
        if addr != p.addr:               # follows the phone onto another network
            p.addr, p.sock, p.lan = addr, sock, is_lan(addr[0])
        if not p.active:
            self._activate(p)
        body = data[SIGNED.size:-MAC]
        if kind == INPUT:
            if p.slot.client_id == p.client_id:
                self.couch.handle_input(bytes([p.slot.index]) + body)
        elif kind == PING and len(body) >= 8:
            self._send(p, PONG, body[:8] + struct.pack("<d", time.time() * 1000 - self.t0))
        elif kind == REPORT and len(body) >= REPORT_FMT.size:
            self._report(p, REPORT_FMT.unpack_from(body))
        elif kind == CTRL:
            try:
                m = json.loads(bytes(body))
            except ValueError:
                return
            self._ctrl(p, m if isinstance(m, dict) else {})
        elif kind == BYE:
            log.info("Player %s left the app", p.slot.index)
            self._drop(p, grace=True)

    def _hello(self, data, addr, sock):
        if len(data) < 10 + 3 + LONG_MAC or data[1] != VERSION:
            return
        key = self.link_key()
        if not hmac.compare_digest(sign(key, data[:-LONG_MAC], LONG_MAC), data[-LONG_MAC:]):
            return                       # another PC's link, or not Couch at all
        nonce = bytes(data[2:10])
        try:
            client_id, name, device = read_texts(data, 10, 3, len(data) - LONG_MAC)
        except ValueError:
            return
        for p in self.players.values():
            if p.nonce == nonce and p.client_id == client_id:
                if not p.active:
                    p.addr, p.sock = addr, sock
                self._welcome(p)         # it didn't hear our answer yet
                return
        slot = self.couch.claim(client_id[:64])
        if slot is None:
            reply = bytes([REFUSED, FULL]) + nonce
            sock.sendto(reply + sign(key, reply, LONG_MAC), addr)
            return
        slot.app = True
        sid = 0
        while sid == 0 or sid in self.players:
            sid = int.from_bytes(os.urandom(4), "little")
        pc_nonce = os.urandom(8)
        session_key = hmac.new(key, b"session" + nonce + pc_nonce, hashlib.sha256).digest()
        p = Player(sid, session_key, nonce, pc_nonce, addr, sock, client_id[:64], name, device, slot)
        step, at = self.steps.get(p.client_id, (0, 0.0))
        if step and time.monotonic() - at < STEP_BACK_UP * 5:
            p.step, p.slow_at = step, time.monotonic()     # what this phone managed last time
        self.players[sid] = p
        self._welcome(p)

    # -- over the internet --------------------------------------------------------
    def _v4(self):
        return next((t for t in self.transports if self.raw[t].family == socket.AF_INET), None)

    async def _stun(self):
        """Ask public STUN servers which address our UDP port has on the internet."""
        transport = self._v4()
        if not transport:
            return
        loop = asyncio.get_running_loop()
        for host, port in STUN_SERVERS:
            try:
                infos = await loop.getaddrinfo(host, port, family=socket.AF_INET, type=socket.SOCK_DGRAM)
            except OSError:
                continue
            if not infos:
                continue
            tid = os.urandom(12)
            self.stun_asked[tid] = time.monotonic()
            try:
                transport.sendto(struct.pack("!HHI", 1, 0, STUN_COOKIE) + tid, infos[0][4][:2])
            except OSError:
                pass
        for tid, at in list(self.stun_asked.items()):
            if time.monotonic() - at > 60:
                del self.stun_asked[tid]

    def _stun_answer(self, data, addr):
        self.stun_asked.pop(bytes(data[8:20]), None)
        mapped = stun_mapped(data)
        if mapped and mapped != self.public_v4:
            if self.public_v4 is None:
                log.info("App connection: this PC is %s:%s on the internet", *mapped)
            self.public_v4 = mapped

    def where(self, cands, nonce, lan_v4, v6):
        """A phone looks for this PC over the internet: its addresses came through the relays.
        Opens the way toward them. Returns where the phone can find us, and which of its
        addresses we knocked toward: the phone waits for that before it sends to our IPv4 internet
        address, because some routers (a Xiaomi one, measured) hit from outside first then refuse
        to let our own knock out that way."""
        knocked = []
        if isinstance(cands, list) and isinstance(nonce, str):
            knocked = self._punch([c for c in cands if isinstance(c, str)][:16], nonce)
        port = self.port
        out = [f"{ip}:{port}" for ip in lan_v4]
        if self.public_v4:
            out.append("%s:%s" % self.public_v4)
        out += [f"[{ip}]:{port}" for ip in v6]
        return out, knocked

    def _punch(self, cands, nonce_hex):
        """Knocks toward each address, at most once a second each. Returns the ones knocked."""
        try:
            nonce = bytes.fromhex(nonce_hex)
        except ValueError:
            return []
        if len(nonce) != 8:
            return []
        now = time.monotonic()
        self.punched = {n: d for n, d in self.punched.items() if now - max(d.values(), default=0) < 60}
        done = self.punched.setdefault(nonce, {})
        msg = bytes([PUNCH, VERSION]) + nonce
        packet = msg + sign(self.link_key(), msg, LONG_MAC)
        by_family = {self.raw[t].family: t for t in self.transports}
        targets, knocked = [], []
        for c in cands:
            a = parse_addr(c)
            if not a or a[2] not in by_family:
                continue
            knocked.append(c)
            if now - done.get(c, -9) >= 1:
                done[c] = now
                targets.append((by_family[a[2]], a[:2]))
        loop = asyncio.get_running_loop()

        def fire(left):
            for transport, a in targets:
                try:
                    transport.sendto(packet, a)
                except OSError:
                    pass
            if left > 1:
                loop.call_later(0.15, fire, left - 1)

        if targets:
            fire(PUNCHES)
        return knocked

    def _welcome(self, p):
        reply = (bytes([WELCOME, VERSION]) + struct.pack("<IB", p.sid, p.slot.index) + p.nonce + p.pc_nonce
                 + text_field(self.couch.host_name))
        p.sock.sendto(reply + sign(self.link_key(), reply, LONG_MAC), p.addr)

    def _activate(self, p):
        p.active = True
        for other in list(self.players.values()):
            if other is not p and other.client_id == p.client_id:
                self.players.pop(other.sid, None)      # the same phone, reconnected
                if other.step > p.step:
                    p.step, p.slow_at = other.step, time.monotonic()
        log.info("Player %s joined in the app: %s (%s), %s", p.slot.index, p.name, p.device,
                 "same network" if p.lan else "internet")
        self._tell(p, {"type": "player", "slot": p.slot.index, "hostName": self.couch.host_name})
        self._tell(p, self._pc_state())
        if not self.couch.fast.available:
            self._tell(p, {"type": "error", "code": "no-video", "detail": "ffmpeg"})
        self._changed()

    def _ctrl(self, p, m):
        t = m.get("type")
        if t == "quality" and m.get("value") in QUALITY:
            p.quality = m["value"]
            p.kbps = min(p.kbps, p.ceiling(self.app_mbps))
            self._changed()
        elif t == "text":
            self.couch.pc.on_text(str(m.get("text", ""))[:500])
        elif t == "sound":
            p.sound = m.get("on") is not False

    # -- video ------------------------------------------------------------------
    def on_video(self, data):
        """A packet from fastvideo.py: kind, captured at, encoded at, then the frame."""
        kind = data[0]
        if kind == 0:
            self.setup = bytes(data[17:])
            for p in self.players.values():
                p.waiting_key = True
            return
        key = kind == 1
        if key:
            self.last_key_seen = time.monotonic()
        live = [p for p in self.players.values() if p.active]
        if not live:
            return
        captured = struct.unpack_from("<d", data, 1)[0]
        stamp = int(captured - self.t0) & 0xFFFFFFFF
        pc_ms = max(0, min(65535, int(time.time() * 1000 - captured)))
        now = time.monotonic()
        pieces = None
        fixes = {}
        for p in live:
            if now < p.skip_until or (p.waiting_key and not (key and self.setup)):
                continue
            if pieces is None:
                body = memoryview(data)[17:]
                payload = struct.pack("<H", len(self.setup)) + self.setup + body if key else bytes(body)
                pieces = [payload[i:i + PIECE] for i in range(0, len(payload), PIECE)]
                size = len(payload)
            p.waiting_key = False
            rate = p.rate(key)
            if rate not in fixes:
                fixes[rate] = repairs(pieces, rate)
            p.frame = (p.frame + 1) & 0xFFFFFFFF
            flags = KEY_FLAG | SETUP_FLAG if key else 0
            packets = [HEAD.pack(VIDEO, flags, p.frame, i, len(pieces), rate, 0, size, stamp, pc_ms) + piece
                       for i, piece in enumerate(pieces + fixes[rate])]
            # Three times the video's own rate: a frame is out in a third of its time slot.
            pace = max(20000, 3 * p.kbps * (1 + p.repair)) * 125
            raw = self.raw.get(p.sock)
            if self.pacer and raw:
                self.pacer.send(p.sid, raw, p.addr, packets, pace)
            else:
                for packet in packets:
                    p.sock.sendto(packet, p.addr)

    def _want_key(self, p):
        p.waiting_key = True
        now = time.monotonic()
        # A new key picture comes every two seconds anyway, and asking restarts the encoder.
        if now - self.last_key_asked >= KEY_GAP and now - self.last_key_seen < 1.3:
            self.last_key_asked = now
            self.couch.fast.fresh_picture()

    def _report(self, p, r):
        shown, lost, got, missing, fixed, nbytes, queue, phone_ms, need_key, slow, rtt, video = r
        now = time.monotonic()
        p.stats = {"rtt": rtt, "video": video, "phone": phone_ms, "queue": queue}
        if p.slow_seen is not None and (slow - p.slow_seen) & 0xFF:
            self._decoder_slow(p, now)
        p.slow_seen = slow
        if need_key:
            self._want_key(p)
        if p.prev is None:
            p.prev = (now, r)
            return
        then, q = p.prev
        if now - then < 0.4:
            return                        # judge over half a second at least
        p.prev = (now, r)
        d = lambda i: (r[i] - q[i]) & 0xFFFFFFFF      # running totals; the byte count wraps every half hour
        dgot, dmiss = d(2), d(3)
        loss = dmiss / max(1, dgot + dmiss)
        p.loss = p.loss * 0.6 + loss * 0.4
        p.got_kbps = d(5) * 8 / (now - then) / 1000
        p.stats.update(mbps=round(p.got_kbps / 1000, 1), loss=round(p.loss * 100, 1),
                       fps=round(d(0) / (now - then)), lostFrames=d(1), fixed=d(4))
        self._steer(p, loss, queue, now)

    def _decoder_slow(self, p, now):
        """The phone decodes slower than frames come. More bits won't help: fewer pixels will."""
        if now - p.slow_at < 4:
            return                        # a step, then time to see whether it was enough
        p.slow_at = now
        h = self.stream_h or 1080
        for i in range(p.step + 1, len(DECODE_STEPS)):
            cap, fps = DECODE_STEPS[i]
            if (cap and cap <= h * 0.8) or fps < DECODE_STEPS[p.step][1]:
                p.step = i
                log.info("Player %s's phone can't keep up: down to %sp at %s fps", p.slot.index, cap, fps)
                self._changed()
                return

    def _steer(self, p, loss, queue, now):
        """Down soon when frames keep piling up on the way, up calmly when all is quiet.

        Judged about every half second. Wi-Fi stops for a moment now and then (a phone or a router
        looking around for networks): the delay jumps, and half a second later it's gone by itself,
        because packets go out three times faster than the video needs. Reacting to that with a
        lower bitrate or skipped frames only made a short blip into a second of stutter. So only
        delay that's still there, or still growing, the next time counts."""
        before = p.kbps
        top = p.ceiling(self.app_mbps)
        room = p.got_kbps / (1 + p.repair) if p.got_kbps else p.kbps
        last, p.last_queue = p.last_queue, queue
        if queue > 250 and last > 250 and queue > last * 0.6 and now > p.skip_hold:
            # Far behind, and not catching up. Let what's on its way arrive, then carry on from a
            # fresh picture.
            p.skip_until = now + min(0.4, queue / 1000)
            p.skip_hold = now + 5
            p.jam_kbps, p.jam_until = p.kbps, now + JAM_MEMORY
            p.kbps = max(MIN_KBPS, min(p.kbps * 0.6, room * 0.8))
            p.hold_up = now + 5
            self._want_key(p)
        elif queue > 60 or loss > 0.25:
            # Rising delay means a full link. Lost pieces alone don't: the repair pieces cover them.
            p.jams += 1
            if p.jams >= 2 and now > p.hold_down:
                if queue > 60:
                    p.jam_kbps, p.jam_until = p.kbps, now + JAM_MEMORY
                p.kbps = max(MIN_KBPS, min(p.kbps * 0.75, room * 0.9))
                p.hold_down, p.hold_up, p.jams = now + 1.0, now + 4.0, 0
        else:
            p.jams = 0
            # Climbing back to where delay built up last time only builds it up again: stay under
            # that for a while. Without this the picture got laggy every few seconds, then fine.
            if p.jam_kbps and now < p.jam_until:
                top = min(top, max(MIN_KBPS, p.jam_kbps * 0.85))
            if queue < 25 and loss < 0.1 and now > p.hold_up and p.kbps < top:
                # Each change restarts the encoder: no small last steps.
                p.kbps = top if p.kbps * 1.4 >= top else p.kbps * 1.25
                p.hold_up = now + 3.0
        p.kbps = min(p.kbps, top)
        p.repair = min(0.6, max(0.1, p.loss * 2.5 + 0.04))
        if p.kbps != before:
            self._changed()

    def wants(self):
        """What the app players need from fastvideo.py, or None."""
        live = [p for p in self.players.values() if p.active]
        if not live:
            self.size_h = None
            return None
        kbps = max(500, int(min(p.kbps for p in live) // 250 * 250))
        caps = [QUALITY.get(p.quality, {}) for p in live]
        steps = [DECODE_STEPS[p.step] for p in live]
        self.size_h = height_for(kbps, self.size_h)
        heights = [h for h in [self.size_h] + [q.get("h", 0) for q in caps] + [s[0] for s in steps] if h]
        fps = min([q.get("fps", 60) for q in caps] + [s[1] for s in steps])
        height = min(heights) if heights else 0
        if height:
            kbps = max(500, min(kbps, kbps_for(height, fps) // 250 * 250))
        return {"on": True, "screen": self.couch.pc.screen_id, "height": height, "fps": fps, "kbps": kbps}

    # -- packets out --------------------------------------------------------------
    def _send(self, p, kind, body):
        p.counter_out += 1
        out = SIGNED.pack(kind, p.sid, p.counter_out) + body
        p.sock.sendto(out + sign(p.key, out, MAC), p.addr)

    def _tell(self, p, msg):
        self._send(p, CTRL_OUT, json.dumps(msg).encode())

    def _pc_state(self):
        return {"type": "pc", "on": self.couch.pc.enabled, "touch": self.couch.pc.touch_enabled, "sound": self._has_sound()}

    # -- sound --------------------------------------------------------------------
    # Two places it can come from: this PC's speakers, captured here (pcsound.py), or the host
    # page's shared screen. The first needs no screen sharing; the second is there if it can't work.
    def _has_sound(self):
        s = self.pc_sound
        return self.sound_on or (s is not None and s.ffmpeg is not None and time.monotonic() - s.failed_at > 30)

    def _sound_wanted(self):
        """Run the PC's sound capture while an app player wants sound."""
        if self.pc_sound is None:
            self.pc_sound = pcsound.PcSound(self.couch.fast.ffmpeg, self._pc_piece) if sys.platform == "win32" else None
            if self.pc_sound is None:
                return
        before = self._has_sound(), self.pc_sound.working
        if any(p.active and p.sound for p in self.players.values()):
            self.pc_sound.start()
        else:
            self.pc_sound.stop()
        if (self._has_sound(), self.pc_sound.working) != before:
            self.sound_before = b""
            self.pc_changed()

    def _pc_piece(self, channels, piece):
        """From pcsound.py's thread."""
        loop = self.couch.loop
        if loop is not None and len(piece) <= 1400:
            loop.call_soon_threadsafe(self._send_sound, channels, piece)

    def sound_state(self, on):
        """The host page started or stopped sending the shared screen's sound."""
        if on != self.sound_on:
            self.sound_on = on
            self.sound_before = b""
            self.pc_changed()

    def on_sound(self, data):
        """10 ms of game sound from the host page: 0xFF, version, channels, 0, then Opus."""
        if len(data) < 5 or data[1] != 1 or not 1 <= data[2] <= 2 or len(data) > 1404:
            return
        if self.pc_sound is not None and self.pc_sound.working:
            return                        # the PC's own sound is already on its way
        self._send_sound(data[2], bytes(data[4:]))

    def _send_sound(self, channels, piece):
        self.sound_number = (self.sound_number + 1) & 0xFFFFFFFF
        before, self.sound_before = self.sound_before, piece
        packet = SOUND_HEAD.pack(SOUND, channels, self.sound_number, len(piece)) + piece
        if before:
            packet += struct.pack("<H", len(before)) + before
        for p in self.players.values():
            if p.active and p.sound:
                try:
                    p.sock.sendto(packet, p.addr)
                except OSError:
                    pass

    def video_state(self, msg):
        """fastvideo.py started, or gave up on every encoder."""
        if msg.get("ok") and msg.get("height"):
            self.stream_h = msg["height"]
        for p in self.players.values():
            if p.active and msg.get("ok") is False:
                self._tell(p, {"type": "error", "code": "no-video", "detail": str(msg.get("error", ""))[:200]})

    def pc_changed(self):
        for p in self.players.values():
            if p.active:
                self._tell(p, self._pc_state())

    def rumble(self, slot, large, small):
        for p in self.players.values():
            if p.active and p.slot.index == slot:
                self._tell(p, {"type": "rumble", "large": large, "small": small})

    def kick(self, slot):
        for p in list(self.players.values()):
            if p.slot.index == slot:
                for _ in range(3):
                    self._tell(p, {"type": "error", "code": "kicked"})
                log.info("Player %s removed", slot)
                self._drop(p, grace=False)

    # -- upkeep -------------------------------------------------------------------
    def _drop(self, p, grace):
        self.players.pop(p.sid, None)
        self.steps[p.client_id] = (p.step, time.monotonic())
        if p.slot.client_id == p.client_id and not any(o.client_id == p.client_id for o in self.players.values()):
            self.couch.release(p.slot, grace=grace)
        self._changed()

    def _changed(self):
        self.couch.update_video()

    def summary(self):
        out = []
        for p in self.players.values():
            if p.active:
                out.append({"slot": p.slot.index, "name": p.name, "device": p.device,
                            "lan": p.lan, "kbps": round(p.kbps), **p.stats,
                            # Whether the host page should send its shared screen's sound for them.
                            "sound": p.sound and not (self.pc_sound is not None and self.pc_sound.working)})
        return out

    async def _tick(self):
        beat = 0
        while True:
            await asyncio.sleep(0.5)
            beat += 1
            now = time.monotonic()
            for p in list(self.players.values()):
                if p.active and now - p.heard > GONE_AFTER:
                    log.info("Player %s's app went quiet", p.slot.index)
                    self._drop(p, grace=True)
                elif not p.active and now - p.created > PENDING_FOR:
                    self._drop(p, grace=True)
                elif p.active and beat % 4 == 0:
                    self._tell(p, self._pc_state())        # in case an earlier one got lost
                    if p.step and now - p.slow_at > STEP_BACK_UP:
                        p.step -= 1                          # the phone may have cooled down
                        p.slow_at = now
                        self._changed()
            if beat % (STUN_EVERY * 2) == 0:
                asyncio.ensure_future(self._stun())
            self._sound_wanted()
            if beat % 4 == 0:
                self.quiet_wifi.hold(any(s.client_id for s in self.couch.slots))
            if beat % 2 == 0 and (self.players or beat % 10 == 0):
                await self.couch.to_host({"type": "app-players", "players": self.summary()})
