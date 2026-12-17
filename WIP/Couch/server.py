"""
Couch — stream your PC to any phone browser and play with on-screen Xbox controls.

Run:  python server.py              (opens the host page in your browser)
      python server.py --port 8788 --no-browser

The PC browser captures the screen and streams it peer-to-peer over WebRTC.
This process does four small jobs:
  1. serves the host page (and the phone page, for same-Wi-Fi play),
  2. passes messages between same-Wi-Fi phones and the host page,
  3. turns player input into virtual Xbox 360 controllers (ViGEmBus on Windows),
  4. with FFmpeg installed, captures and encodes the screen on the GPU (fastvideo.py).

Phones on other networks never talk to this process: they reach the host page through
encrypted messages on public relays (see web/phone/js/signal.js), then connect directly.
"""

import argparse
import asyncio
import ipaddress
import json
import logging
import re
import secrets
import socket
import struct
import sys
import time
import webbrowser
from pathlib import Path
from urllib.parse import quote

from aiohttp import ClientError, ClientSession, ClientTimeout, WSMsgType, web

import fastvideo
import native
import pcinput

try:
    import segno
except ImportError:
    segno = None

ROOT = Path(__file__).resolve().parent
WEB = ROOT / "web"
PHONE = WEB / "phone"
PRIVATE = ROOT / "private"      # secrets live here; .gitignore keeps it out of Git
STATE_FILE = PRIVATE / "state.json"
OLD_STATE_FILE = ROOT / ".couch_state.json"
TURN_FILE = PRIVATE / "turn.json"
CONFIG_FILE = ROOT / "config.json"
APK = ROOT / "app" / "Couch.apk"   # the Android app; android/build.py makes it
MAX_PLAYERS = 4
SLOT_GRACE_SECONDS = 30        # a dropped player keeps their controller this long
INPUT_STALE_SECONDS = 0.6      # release everything if a player goes quiet
DEFAULT_ICE = [{"urls": ["stun:stun.l.google.com:19302", "stun:stun.cloudflare.com:3478"]}]

# A TURN relay forwards the (still encrypted) stream when networks block a direct path. Either any
# server with a username and password, or Cloudflare, which needs short-lived logins made from a key.
TURN_SERVER_OK = re.compile(r"(?:(turns?):)?([A-Za-z0-9.-]{3,200})(?::(\d{1,5}))?(?:\?transport=(udp|tcp))?")
TURN_API = "https://rtc.live.cloudflare.com/v1/turn/keys/{}/credentials/generate-ice-servers"
TURN_TTL = 48 * 3600
TURN_REFRESH = 12 * 3600
TURN_ID_OK = re.compile(r"[A-Za-z0-9_-]{8,128}")
# One UDP, one TCP, one TLS on 443. Browsers connect slower when given a long list.
TURN_URLS = (":3478?transport=udp", ":3478?transport=tcp", ":443?transport=tcp")

log = logging.getLogger("couch")

# ---------------------------------------------------------------------------
# Virtual controllers
# ---------------------------------------------------------------------------

DRIVER = {"ok": False, "message": ""}
try:
    import vgamepad as vg  # type: ignore

    DRIVER.update(ok=True, message="Virtual Xbox controllers ready")
except Exception as exc:
    vg = None
    DRIVER["message"] = (
        "Virtual controller driver not found. Run start.bat (it installs vgamepad and "
        "ViGEmBus). Video still works; inputs are only logged."
        if isinstance(exc, ImportError)
        else f"Virtual controller driver failed to load: {exc}"
    )

# Packet from phone: type u8, seq u16, buttons u16, lt u8, rt u8, lx ly rx ry i16
INPUT_FMT = "<BHHBBhhhh"
INPUT_LEN = struct.calcsize(INPUT_FMT)


class Pad:
    """One virtual Xbox 360 controller (or a dry-run stand-in)."""

    def __init__(self, slot: int, on_rumble):
        self.slot = slot
        self.dev = None
        self.state = (0,) * 7
        if vg is not None:
            try:
                self.dev = vg.VX360Gamepad()
                try:
                    def _cb(client, target, large_motor, small_motor, led_number, user_data):
                        on_rumble(slot, large_motor, small_motor)

                    self.dev.register_notification(callback_function=_cb)
                except Exception:
                    pass
            except Exception as exc:
                log.warning("Could not create virtual controller %s: %s", slot, exc)

    def apply(self, buttons, lt, rt, lx, ly, rx, ry):
        state = (buttons, lt, rt, lx, ly, rx, ry)
        if state == self.state:
            return
        self.state = state
        if self.dev is None:
            log.debug("slot %s  btn=%04x lt=%3d rt=%3d L(%6d,%6d) R(%6d,%6d)", self.slot, *state)
            return
        r = self.dev.report
        r.wButtons = buttons
        r.bLeftTrigger = lt
        r.bRightTrigger = rt
        r.sThumbLX, r.sThumbLY, r.sThumbRX, r.sThumbRY = lx, ly, rx, ry
        self.dev.update()

    def neutral(self):
        self.apply(0, 0, 0, 0, 0, 0, 0)

    @property
    def is_neutral(self):
        return self.state == (0,) * 7

    def close(self):
        self.neutral()
        if self.dev is not None:
            try:
                self.dev.unregister_notification()
            except Exception:
                pass
            self.dev = None  # last reference: vgamepad unplugs the controller


class Slot:
    def __init__(self, index: int):
        self.index = index
        self.client_id = None
        self.pad: Pad | None = None
        self.last_seq = None
        self.last_input = 0.0
        self.last_pc = 0.0      # keyboard, mouse and touch
        self.release_task: asyncio.Task | None = None
        self.app = False        # held by the Android app, which doesn't go through the host page


# ---------------------------------------------------------------------------
# Helpers
# ---------------------------------------------------------------------------


def _probe(family, target):
    try:
        s = socket.socket(family, socket.SOCK_DGRAM)
        s.connect((target, 80))
        ip = s.getsockname()[0]
        s.close()
        return ip
    except OSError:
        return None


def local_addresses():
    """(lan IPv4 list, global IPv6 list), primary interface first."""
    v4, v6 = [], []
    candidates = [_probe(socket.AF_INET, "8.8.8.8"), _probe(socket.AF_INET6, "2001:4860:4860::8888")]
    try:
        candidates += [i[4][0] for i in socket.getaddrinfo(socket.gethostname(), None)]
    except OSError:
        pass
    for raw in candidates:
        if not raw:
            continue
        try:
            ip = ipaddress.ip_address(raw.split("%")[0])
        except ValueError:
            continue
        if ip.is_loopback or ip.is_link_local or ip.is_unspecified:
            continue
        if ip.version == 4 and ip.is_private and str(ip) not in v4:
            v4.append(str(ip))
        elif ip.version == 6 and ip.is_global and str(ip) not in v6:
            v6.append(str(ip))
    return v4, v6


def turn_login(server, username, password):
    """One iceServers entry from what a TURN provider's dashboard shows."""
    m = TURN_SERVER_OK.fullmatch(server)
    if not m or not 0 < int(m[3] or 3478) < 65536:
        raise ValueError("That server address doesn't look right. It should be like free.example.com:3478.")
    if not username or not password:
        raise ValueError("Fill in the username and password too.")
    base = f"{m[1] or 'turn'}:{m[2]}:{m[3] or (5349 if m[1] == 'turns' else 3478)}"
    ways = [m[4]] if m[4] else ["tcp"] if m[1] == "turns" else ["udp", "tcp"]
    return {"urls": [f"{base}?transport={w}" for w in ways], "username": username, "credential": password}


def is_local_request(request: web.Request) -> bool:
    return (request.remote or "").replace("::ffff:", "") in ("127.0.0.1", "::1")


def load_json(path: Path, default):
    try:
        return json.loads(path.read_text("utf-8"))
    except Exception:
        return default


async def send_json(ws, msg):
    if ws is not None and not ws.closed:
        try:
            await ws.send_str(json.dumps(msg))
        except ConnectionError:
            pass


# ---------------------------------------------------------------------------
# Session
# ---------------------------------------------------------------------------


def new_token():
    """The code in the link. Easy to type on a phone: no capitals, symbols or lookalikes (0/o, 1/l/i).
    Keep it long. Its checksum is visible on public brokers, so a short one could be guessed."""
    return "".join(secrets.choice("abcdefghjkmnpqrstuvwxyz23456789") for _ in range(16))


PAIR_TRIES = 10     # wrong codes before the code stops working


def new_pair_code():
    """The 6-digit code a phone can type instead of the link. It is never sent anywhere: the host page
    and the phone prove to each other that they know it (web/phone/js/pair.js)."""
    return f"{secrets.randbelow(10 ** 6):06d}"


class Couch:
    def __init__(self, args):
        self.args = args
        self.config = load_json(CONFIG_FILE, {})
        state = load_json(STATE_FILE, None) or load_json(OLD_STATE_FILE, {})
        self.token = state.get("token") or new_token()
        pair = state.get("pair") or {}
        code, fails = pair.get("code"), pair.get("fails")
        if not (isinstance(code, str) and len(code) == 6 and code.isdigit()):
            code, fails = new_pair_code(), 0
        self.pair = {"code": code, "fails": fails if isinstance(fails, int) and fails >= 0 else 0}
        if self._save_state():
            OLD_STATE_FILE.unlink(missing_ok=True)
        self.turn = load_json(TURN_FILE, {})
        self.turn_ice: list[dict] = []
        if self.turn.get("server"):
            self.turn_ice = [turn_login(self.turn["server"], self.turn["username"], self.turn["password"])]
        self.turn_error = ""
        self.turn_changed = asyncio.Event()
        self.host_ws: web.WebSocketResponse | None = None
        self.lan: dict[int, web.WebSocketResponse] = {}
        self.next_conn = 1
        self.slots = [Slot(i) for i in range(1, MAX_PLAYERS + 1)]
        self.pc = pcinput.PcInput()
        self.fast = fastvideo.FastVideo(self.video_out, self.fast_state)
        self.host_fast = None   # what the host page asked fastvideo for
        self.app = native.NativePlayers(self)
        self.loop: asyncio.AbstractEventLoop | None = None

    def _save_state(self):
        try:
            PRIVATE.mkdir(exist_ok=True)
            STATE_FILE.write_text(json.dumps({"token": self.token, "pair": self.pair}), "utf-8")
            return True
        except OSError as exc:
            log.warning("Could not save the link, it will change next time: %s", exc)
            return False

    def rotate_token(self):
        self.token = new_token()
        self.pair = {"code": new_pair_code(), "fails": 0}      # the old code would lead to the new link
        self._save_state()

    def new_pair_code(self):
        self.pair = {"code": new_pair_code(), "fails": 0}
        self._save_state()

    def pair_try(self, ok):
        if ok:
            self.pair["fails"] = 0
            log.info("A phone got the link with the 6-digit code")
        else:
            self.pair["fails"] += 1
            log.info("Someone typed a wrong code (%d of %d)", self.pair["fails"], PAIR_TRIES)
            if self.pair["fails"] == PAIR_TRIES:
                log.warning("Too many wrong codes. The code is off until you press New code on the Couch page.")
        self._save_state()

    def frag(self):
        """The part of the link after #: which PC, and its secret."""
        frag = f"r={self.token}&n={quote(self.host_name)}"
        brokers = self.config.get("brokers")
        if brokers:
            frag += "&b=" + quote(",".join(brokers), safe="")
        return frag

    def pair_state(self):
        return {"code": self.pair["code"], "locked": self.pair["fails"] >= PAIR_TRIES, "frag": self.frag()}

    @property
    def host_name(self):
        return self.config.get("name") or socket.gethostname()

    @property
    def host_online(self):
        return self.host_ws is not None and not self.host_ws.closed

    # -- mobile data relay (TURN) -------------------------------------------
    def ice(self):
        own = self.config.get("iceServers") or DEFAULT_ICE
        has_own = any("turn" in json.dumps(s.get("urls", "")) for s in own)
        status = "ready" if has_own or self.turn_ice else "error" if self.turn_error else \
            "checking" if self.turn.get("keyId") else "off"
        return {"iceServers": own + self.turn_ice,
                "relay": {"status": status, "error": self.turn_error, "saved": bool(self.turn)}}

    async def mint_turn(self, key_id, token):
        """Trade the long-lived key for short-lived logins that are safe to give to players."""
        if not TURN_ID_OK.fullmatch(key_id) or not TURN_ID_OK.fullmatch(token):
            raise ValueError("Those don't look like a key ID and secret. Copy them again.")
        try:
            async with ClientSession(timeout=ClientTimeout(total=15)) as http:
                async with http.post(TURN_API.format(key_id), json={"ttl": TURN_TTL},
                                     headers={"Authorization": f"Bearer {token}"}) as r:
                    if r.status in (400, 401, 403, 404):
                        raise ValueError("Cloudflare didn't accept that key. Check the key ID and secret.")
                    if r.status >= 300:
                        raise ConnectionError(f"Cloudflare answered with error {r.status}.")
                    servers = (await r.json())["iceServers"]
        except (ClientError, asyncio.TimeoutError) as exc:
            raise ConnectionError("Couldn't reach Cloudflare. Check this PC's internet.") from exc
        out = []
        for s in servers:
            if s.get("username"):
                urls = [s["urls"]] if isinstance(s["urls"], str) else s["urls"]
                out.append({**s, "urls": [u for u in urls if u.endswith(TURN_URLS)] or urls})
        if not out:
            raise ConnectionError("Cloudflare sent no relay addresses.")
        return out

    async def set_turn(self, m):
        get = lambda k: str(m.get(k) or "").strip()
        try:
            if get("keyId"):
                turn = {"keyId": get("keyId"), "token": get("token")}
                servers = await self.mint_turn(turn["keyId"], turn["token"])
            else:
                turn = {"server": get("server"), "username": get("username"), "password": get("password")}
                servers = [turn_login(**turn)]
            PRIVATE.mkdir(exist_ok=True)
            TURN_FILE.write_text(json.dumps(turn), "utf-8")
        except (ValueError, ConnectionError, KeyError, OSError) as exc:
            # Keep whatever was working before.
            await self.to_host({"type": "turn-failed", "error": str(exc)})
            return
        self.turn, self.turn_ice, self.turn_error = turn, servers, ""
        self.turn_changed.set()
        await self.to_host({"type": "ice", **self.ice()})

    async def clear_turn(self):
        TURN_FILE.unlink(missing_ok=True)
        self.turn, self.turn_ice, self.turn_error = {}, [], ""
        self.turn_changed.set()
        await self.to_host({"type": "ice", **self.ice()})

    async def keep_turn_fresh(self):
        while True:
            wait = TURN_REFRESH
            turn = self.turn
            if turn.get("keyId") and not self.turn_changed.is_set():
                try:
                    servers, error = await self.mint_turn(turn["keyId"], turn.get("token", "")), ""
                except Exception as exc:
                    servers, error, wait = None, str(exc), 60
                    log.warning("Mobile data relay: %s", exc)
                if turn is self.turn:
                    if servers:
                        self.turn_ice = servers  # on failure the old logins still have hours left
                    self.turn_error = error
                    await self.to_host({"type": "ice", **self.ice()})
            self.turn_changed.clear()
            try:
                await asyncio.wait_for(self.turn_changed.wait(), wait)
            except asyncio.TimeoutError:
                pass

    async def watch_network(self):
        """Tell the host page when this PC joins another network or gains IPv6."""
        last = None
        while True:
            now = await asyncio.to_thread(local_addresses)
            if last is not None and now != last:
                i = self.info()
                await self.to_host({"type": "net", **{k: i[k] for k in ("lanIps", "links", "ipv6")}})
            last = now
            await asyncio.sleep(5)

    def info(self):
        port = self.args.port
        v4, v6 = local_addresses()
        frag = "#" + self.frag()
        brokers = self.config.get("brokers")
        links = []
        phone_url = (self.config.get("phoneUrl") or "").strip()
        if phone_url:
            if not phone_url.endswith("/"):
                phone_url += "/"
            links.append({"kind": "net", "label": "Anywhere", "url": phone_url + frag})
        else:
            links.append({"kind": "net", "label": "Anywhere", "url": "", "missing": True})
        for ip in v4[:2]:
            links.append({"kind": "lan", "label": "Same Wi-Fi", "url": f"http://{ip}:{port}/phone/{frag}"})
        if phone_url and APK.is_file():
            # The website has a copy (android/build.py puts it there): downloads from anywhere.
            links.append({"kind": "app", "label": "Android app", "url": phone_url + "Couch.apk"})
        elif v4 and APK.is_file():
            links.append({"kind": "app", "label": "Android app", "url": f"http://{v4[0]}:{port}/app"})
        return {
            "type": "hello",
            "hostName": self.host_name,
            "token": self.token,
            "port": port,
            "links": links,
            "lanIps": v4 + v6,
            "ipv6": bool(v6),
            "driver": DRIVER,
            "fast": self.fast.available,
            "frameGen": self.fast.can_wgc,        # frame generation mode (Windows Graphics Capture)
            **self.ice(),
            "brokers": brokers or [],
            "maxPlayers": MAX_PLAYERS,
            "pair": self.pair_state(),
        }

    async def to_host(self, msg):
        await send_json(self.host_ws, msg)

    async def video_out(self, data):
        self.app.on_video(data)
        if self.host_fast and self.host_online:
            try:
                await self.host_ws.send_bytes(data)
            except (ConnectionError, RuntimeError):
                pass

    async def fast_state(self, msg):
        self.app.video_state(msg)
        await self.to_host(msg)

    def update_video(self):
        """One encoder for everyone: the host page's players and the app's. The lower settings win."""
        host, app = self.host_fast, self.app.wants()
        if host and app:
            heights = [h for h in (host.get("height"), app["height"]) if isinstance(h, int) and h > 0]
            pick = lambda k: min(x for x in (host.get(k), app[k]) if isinstance(x, (int, float)))
            want = {**host, "height": min(heights) if heights else 0, "fps": pick("fps"), "kbps": pick("kbps")}
        else:
            want = host or app
        self.fast.configure(want)

    # -- controller slots ---------------------------------------------------
    def claim(self, client_id):
        slot = next((s for s in self.slots if s.client_id == client_id), None)
        slot = slot or next((s for s in self.slots if s.client_id is None), None)
        if slot is None:
            return None
        if slot.release_task:
            slot.release_task.cancel()
            slot.release_task = None
        slot.client_id = client_id
        slot.last_seq = None
        if slot.pad is None:
            slot.pad = Pad(slot.index, self.on_rumble)
        return slot

    def release(self, slot: Slot, grace: bool):
        self.pc.release(slot.index, forget=True)
        if slot.pad:
            slot.pad.neutral()
        if slot.release_task:
            slot.release_task.cancel()
            slot.release_task = None
        if grace:
            slot.release_task = asyncio.ensure_future(self._release_later(slot))
        else:
            self._free(slot)

    async def _release_later(self, slot):
        try:
            await asyncio.sleep(SLOT_GRACE_SECONDS)
        except asyncio.CancelledError:
            return
        slot.release_task = None
        self._free(slot)

    def _free(self, slot):
        if slot.pad:
            slot.pad.close()
        slot.pad = None
        slot.client_id = None
        slot.last_seq = None
        slot.app = False

    def on_rumble(self, slot, large, small):
        if self.loop:
            self.loop.call_soon_threadsafe(lambda: asyncio.ensure_future(
                self.to_host({"type": "rumble", "slot": slot, "large": large, "small": small})))
            self.loop.call_soon_threadsafe(self.app.rumble, slot, large, small)

    # -- input ----------------------------------------------------------------
    def handle_input(self, data: bytes):
        if len(data) < 2 or not 1 <= data[0] <= MAX_PLAYERS:
            return
        s = self.slots[data[0] - 1]
        if s.pad is None:
            return
        if data[1] in (4, 5):
            # pcinput ignores these unless the host turned them on
            s.last_pc = time.monotonic()
            (self.pc.on_keys if data[1] == 4 else self.pc.on_touch)(s.index, data[2:])
            return
        if len(data) < 1 + INPUT_LEN:
            return
        kind, seq, buttons, lt, rt, lx, ly, rx, ry = struct.unpack_from(INPUT_FMT, data, 1)
        if kind != 1:
            return
        if s.last_seq is not None:
            delta = (seq - s.last_seq) & 0xFFFF
            if delta == 0 or delta > 0x8000:
                return
        s.last_seq = seq
        s.last_input = time.monotonic()
        s.pad.apply(buttons, lt, rt, lx, ly, rx, ry)

    async def watchdog(self):
        while True:
            await asyncio.sleep(0.2)
            now = time.monotonic()
            for s in self.slots:
                if s.pad and not s.pad.is_neutral and now - s.last_input > INPUT_STALE_SECONDS:
                    s.pad.neutral()
                if now - s.last_pc > INPUT_STALE_SECONDS and self.pc.busy(s.index):
                    self.pc.release(s.index)


# ---------------------------------------------------------------------------
# HTTP
# ---------------------------------------------------------------------------


def no_cache(resp):
    resp.headers["Cache-Control"] = "no-cache"
    return resp


async def always_check(request, resp):
    """Browsers guess how long to keep a file when nobody tells them, and then show an old page after
    an update. Make them ask each time; unchanged files still aren't sent again."""
    if request.path.startswith(("/phone/", "/static/")):
        resp.headers.setdefault("Cache-Control", "no-cache")


async def index(request):
    if is_local_request(request):
        raise web.HTTPFound("/host")
    raise web.HTTPFound("/phone/")


async def host_page(request):
    if not is_local_request(request):
        raise web.HTTPForbidden(text="The host page only opens on the PC running Couch.")
    return no_cache(web.FileResponse(WEB / "host" / "host.html"))


async def phone_page(request):
    return no_cache(web.FileResponse(PHONE / "index.html"))


async def phone_local(request):
    # Only exists when the phone page is served by Couch itself (same-Wi-Fi mode).
    return web.json_response({"local": True})


async def get_app(request):
    """The Android app, for phones on this network to install."""
    if not APK.is_file():
        raise web.HTTPNotFound(text="The Couch app isn't built on this PC. See android/build.py.")
    return web.FileResponse(APK, headers={
        "Content-Type": "application/vnd.android.package-archive",
        "Content-Disposition": 'attachment; filename="Couch.apk"',
        "Cache-Control": "no-cache",
    })


async def old_link(request):
    raise web.HTTPFound(f"/phone/#r={request.match_info['token']}")


async def qr_svg(request):
    if not is_local_request(request):
        raise web.HTTPForbidden()
    data = request.query.get("u", "")
    if segno is None or not data:
        raise web.HTTPNotFound()
    import io

    buf = io.BytesIO()
    segno.make(data, error="m").save(buf, kind="svg", scale=1, border=0, dark="#16181d",
                                     light=None, xmldecl=False, svgns=True, omitsize=True)
    return web.Response(body=buf.getvalue(), content_type="image/svg+xml")


async def host_ws(request):
    couch: Couch = request.app["couch"]
    # Only the host page itself. Without this, any website open on this PC could connect here.
    port = couch.args.port
    own = {f"localhost:{port}", f"127.0.0.1:{port}", f"[::1]:{port}"}
    if not is_local_request(request) or request.host not in own or \
            request.headers.get("Origin") != f"http://{request.host}":
        raise web.HTTPForbidden()
    ws = web.WebSocketResponse(heartbeat=15, max_msg_size=1 << 20)
    await ws.prepare(request)

    old = couch.host_ws
    couch.host_ws = ws
    if old is not None and not old.closed:
        await send_json(old, {"type": "replaced"})
        await old.close()

    couch.host_fast = None
    couch.update_video()
    couch.app.sound_state(False)          # until this page shares a screen with sound

    # The host page owns the player list. After a reload it has none, so every held
    # controller gets the grace period to be claimed again by a returning phone.
    # App players are the exception: they never went through the host page.
    for s in couch.slots:
        if s.client_id and not s.release_task and not s.app:
            couch.release(s, grace=True)

    await send_json(ws, couch.info())
    for pws in couch.lan.values():
        await send_json(pws, {"t": "host-up"})

    try:
        async for msg in ws:
            if msg.type == WSMsgType.BINARY:
                if msg.data[:1] == b"\xff":
                    couch.app.on_sound(msg.data)      # game sound for the app, from the shared screen
                else:
                    couch.handle_input(msg.data)
                continue
            if msg.type != WSMsgType.TEXT:
                continue
            try:
                m = json.loads(msg.data)
            except ValueError:
                continue
            t = m.get("type")
            if t == "claim":
                slot = couch.claim(str(m.get("clientId") or m.get("pid"))[:64])
                if slot:
                    await send_json(ws, {"type": "claimed", "pid": m.get("pid"), "slot": slot.index})
                    log.info("Player %s joined: %s (%s)", slot.index, m.get("name", "")[:24], m.get("device", "")[:24])
                else:
                    await send_json(ws, {"type": "claim-failed", "pid": m.get("pid"), "code": "full"})
            elif t == "release":
                idx = m.get("slot")
                if isinstance(idx, int) and 1 <= idx <= MAX_PLAYERS:
                    couch.release(couch.slots[idx - 1], grace=bool(m.get("grace", True)))
                    log.info("Player %s left", idx)
            elif t == "lan":
                await send_json(couch.lan.get(m.get("conn")), m.get("msg"))
            elif t == "lan-close":
                pws = couch.lan.get(m.get("conn"))
                if pws is not None:
                    await pws.close()
            elif t == "pc":
                screen = m.get("screen")
                couch.pc.configure(m.get("on") is True, m.get("touch") is True, screen if isinstance(screen, int) else None)
                couch.app.pc_changed()
                couch.update_video()      # app players see the screen the host page shares
            elif t == "fast":
                couch.host_fast = m if m.get("on") is True else None
                couch.update_video()
            elif t == "capture":
                couch.fast.set_capture("wgc" if m.get("frameGen") is True else "dda")
            elif t == "app-sound":
                couch.app.sound_state(m.get("on") is True)
            elif t == "app-kick":
                if isinstance(m.get("slot"), int):
                    couch.app.kick(m["slot"])
            elif t == "app-where":
                # The Android app looks for this PC; its addresses came over the relays.
                v4, v6 = await asyncio.to_thread(local_addresses)
                cands, knocked = couch.app.where(m.get("cands"), m.get("nonce"), v4, v6)
                await send_json(ws, {"type": "app-here", "pid": m.get("pid"), "cands": cands, "knocked": knocked,
                                     "hostName": couch.host_name, "iceServers": couch.ice()["iceServers"]})
            elif t == "fast-key":
                couch.fast.fresh_picture()
            elif t == "text":
                couch.pc.on_text(str(m.get("text", "")))
            elif t == "set-turn":
                asyncio.ensure_future(couch.set_turn(m))
            elif t == "clear-turn":
                await couch.clear_turn()
            elif t == "rotate":
                couch.rotate_token()
                await send_json(ws, couch.info())
            elif t == "pair-try":
                couch.pair_try(m.get("ok") is True)
                await send_json(ws, {"type": "pair", "pair": couch.pair_state()})
            elif t == "pair-new":
                couch.new_pair_code()
                log.info("New 6-digit code made; the old one no longer works")
                await send_json(ws, {"type": "pair", "pair": couch.pair_state()})
            elif t == "info":
                await send_json(ws, couch.info())
    finally:
        if couch.host_ws is ws:
            couch.host_ws = None
            couch.pc.configure(False, False, None)
            couch.app.pc_changed()
            couch.host_fast = None
            couch.update_video()
            for s in couch.slots:
                if s.pad and not s.app:
                    s.pad.neutral()
            for pws in couch.lan.values():
                await send_json(pws, {"t": "offline"})
    return ws


async def play_ws(request):
    """Same-Wi-Fi phones: a plain pipe to the host page."""
    couch: Couch = request.app["couch"]
    ws = web.WebSocketResponse(heartbeat=10, max_msg_size=1 << 20)
    await ws.prepare(request)
    if request.query.get("t") != couch.token:
        await send_json(ws, {"t": "error", "code": "bad-link"})
        await ws.close()
        return ws

    conn = couch.next_conn
    couch.next_conn += 1
    couch.lan[conn] = ws
    if not couch.host_online:
        await send_json(ws, {"t": "offline"})
    try:
        async for msg in ws:
            if msg.type != WSMsgType.TEXT:
                continue
            try:
                m = json.loads(msg.data)
            except ValueError:
                continue
            await couch.to_host({"type": "lan", "conn": conn, "msg": m})
    finally:
        couch.lan.pop(conn, None)
        await couch.to_host({"type": "lan-close", "conn": conn})
    return ws


# ---------------------------------------------------------------------------


def main():
    ap = argparse.ArgumentParser(description="Couch — play your PC games from any phone.")
    ap.add_argument("--port", type=int, default=8787)
    ap.add_argument("--no-browser", action="store_true", help="Don't open the host page automatically")
    ap.add_argument("--verbose", action="store_true", help="Log every controller input")
    args = ap.parse_args()

    logging.basicConfig(level=logging.DEBUG if args.verbose else logging.INFO,
                        format="%(asctime)s  %(message)s", datefmt="%H:%M:%S")
    logging.getLogger("asyncio").setLevel(logging.WARNING)

    pcinput.prepare_process()
    couch = Couch(args)
    app = web.Application()
    app["couch"] = couch
    app.on_response_prepare.append(always_check)
    app.router.add_get("/", index)
    app.router.add_get("/host", host_page)
    app.router.add_get("/phone/", phone_page)
    app.router.add_get("/phone/local.json", phone_local)
    app.router.add_get("/p/{token}", old_link)
    app.router.add_get("/app", get_app)
    app.router.add_get("/qr.svg", qr_svg)
    app.router.add_get("/ws/host", host_ws)
    app.router.add_get("/ws/play", play_ws)
    app.router.add_static("/phone/", PHONE)
    app.router.add_static("/static/", WEB / "host")

    async def serve():
        couch.loop = asyncio.get_running_loop()
        runner = web.AppRunner(app, access_log=None)
        await runner.setup()
        try:
            await web.TCPSite(runner, "0.0.0.0", args.port).start()
        except OSError as exc:
            print(f"\n  Couldn't start on port {args.port}: {exc}\n  Is Couch already running? Try --port 8788\n")
            await runner.cleanup()
            sys.exit(1)
        if socket.has_ipv6:
            try:
                await web.TCPSite(runner, "::", args.port).start()
            except OSError:
                pass
        await couch.app.start(args.port)          # the Android app: UDP, same number as the page
        watchdog = asyncio.ensure_future(couch.watchdog())
        turn_task = asyncio.ensure_future(couch.keep_turn_fresh())
        net_task = asyncio.ensure_future(couch.watch_network())

        v4, _ = local_addresses()
        print("\n  Couch is running")
        print(f"  Host page:   http://localhost:{args.port}/host")
        for ip in v4[:2]:
            print(f"  Same Wi-Fi:  http://{ip}:{args.port}/phone/#r={couch.token}")
        if not couch.config.get("phoneUrl"):
            print("  Anywhere:    set phoneUrl in config.json (see README)")
        print(f"  Controllers: {DRIVER['message']}\n")
        if not args.no_browser:
            webbrowser.open(f"http://localhost:{args.port}/host")
        try:
            await asyncio.Event().wait()
        finally:
            watchdog.cancel()
            turn_task.cancel()
            net_task.cancel()
            couch.app.stop()
            couch.fast.stop()
            for s in couch.slots:
                if s.pad:
                    s.pad.close()
            await runner.cleanup()

    try:
        asyncio.run(serve())
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
