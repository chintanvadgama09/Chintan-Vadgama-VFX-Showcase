"""
Fast video: grabs the shared monitor and encodes it on the GPU with FFmpeg.

A browser's own screen capture adds about 65 ms before a frame even leaves the PC, and often
encodes on the CPU. This path takes 10 to 20 ms. The frames go to the host page, which passes
them to phones over the same encrypted connection as the controls. Without FFmpeg, or when
anything here fails, players simply keep the browser's video.

It only runs while the host page asks for it, which it does only while a whole screen is shared.

Two ways to grab the screen. Desktop Duplication ("dda", the usual) hands over a picture at a
steady rate, repeating the last one when nothing changed. Games with frame generation (DLSS, FSR,
Lossless Scaling) can come out at their base rate that way. Windows Graphics Capture ("wgc", the
host page's frame generation mode) takes what Windows puts on the screen instead, and only when
it changes, so the phone's frame count shows what really arrives. Needs FFmpeg 8 or newer.
"""

import asyncio
import collections
import ctypes
import logging
import os
import shutil
import struct
import subprocess
import sys
import time
from pathlib import Path

import pcinput

log = logging.getLogger("couch")

WINDOWS = sys.platform == "win32"
CONFIG, KEY, DELTA = 0, 1, 2
PACKET = "<Bdd"                # kind, captured at, encoded at (unix milliseconds)
START_TIMEOUT = 8              # a sleeping laptop GPU needs up to 3 seconds to wake
STILL_TIMEOUT = 30             # "wgc" sends nothing while the screen stands still
MAX_QUEUE = 12                 # frames waiting for the host page before we skip ahead
SLOW_MS = 35                   # an encoder that takes longer than this is fighting the game
SLOW_FRAMES = 90

# Tried in this order. The card that draws the game comes last, because a game that fills it also
# holds up its encoder. In tests an Intel chip or the processor took a half to a tenth of the time.
# A processor with few cores is better left to the game, so there it goes last.
STRONG_CPU = (os.cpu_count() or 1) >= 12
ENCODERS = {
    "h264_qsv": "-preset veryfast -async_depth 1 -low_power 1 -look_ahead 0 -scenario displayremoting",
    "libx264": "-preset superfast -tune zerolatency",
    "h264_nvenc": "-preset p1 -tune ull -zerolatency 1 -delay 0 -rc cbr",
    "h264_amf": "-usage ultralowlatency -quality speed -rc cbr",
}
if not STRONG_CPU:
    ENCODERS["libx264"] = ENCODERS.pop("libx264").replace("superfast", "ultrafast")


def find_ffmpeg():
    if not WINDOWS:
        return None
    links = Path(os.environ.get("LOCALAPPDATA", "")) / "Microsoft" / "WinGet" / "Links" / "ffmpeg.exe"
    return shutil.which("ffmpeg") or (str(links) if links.is_file() else None)


# ---------------------------------------------------------------------------
# Which graphics card drives which monitor. FFmpeg wants it as two numbers.
# ---------------------------------------------------------------------------


class _OutputDesc(ctypes.Structure):
    _fields_ = [("name", ctypes.c_wchar * 32), ("left", ctypes.c_long), ("top", ctypes.c_long),
                ("right", ctypes.c_long), ("bottom", ctypes.c_long), ("attached", ctypes.c_int),
                ("rotation", ctypes.c_int), ("monitor", ctypes.c_void_p)]


def _call(obj, index, *args):
    """Calls method number `index` of a COM object."""
    table = ctypes.cast(obj, ctypes.POINTER(ctypes.POINTER(ctypes.c_void_p)))[0]
    types = [ctypes.c_uint if isinstance(a, int) else ctypes.c_void_p for a in args]
    fn = ctypes.WINFUNCTYPE(ctypes.c_long, ctypes.c_void_p, *types)(table[index])
    return fn(obj, *args)


def has_filter(ffmpeg, name):
    try:
        out = subprocess.run([ffmpeg, "-hide_banner", "-filters"], capture_output=True, timeout=10,
                             creationflags=0x08000000).stdout
    except (OSError, subprocess.TimeoutExpired):
        return False
    return any(line.split()[1:2] == [name.encode()] for line in out.splitlines())


def find_output(rect):
    """(adapter, output, monitor handle) for the monitor at this position, or (0, 0, 0)."""
    factory = ctypes.c_void_p()
    iid = (ctypes.c_ubyte * 16).from_buffer_copy(bytes.fromhex("78ae0a77" "6ff2" "ba4d" "a829253c83d1b387"))
    try:
        if ctypes.windll.dxgi.CreateDXGIFactory1(ctypes.byref(iid), ctypes.byref(factory)) < 0:
            return 0, 0, 0
        for a in range(16):
            adapter = ctypes.c_void_p()
            if _call(factory, 7, a, ctypes.byref(adapter)) < 0:
                break
            for o in range(16):
                output = ctypes.c_void_p()
                if _call(adapter, 7, o, ctypes.byref(output)) < 0:
                    break
                d = _OutputDesc()
                ok = _call(output, 7, ctypes.byref(d)) >= 0
                _call(output, 2)
                if ok and d.attached and (d.left, d.top) == tuple(rect[:2]):
                    _call(adapter, 2)
                    _call(factory, 2)
                    return a, o, d.monitor or 0
            _call(adapter, 2)
        _call(factory, 2)
    except (OSError, ValueError) as exc:
        log.debug("monitor lookup: %s", exc)
    return 0, 0, 0


def jump_the_queue(pid):
    """
    Asks Windows to run FFmpeg's GPU work ahead of the game's. With one card for both, the screen
    grab otherwise waits for the game's current frame. It's a small copy, and it helps a little:
    26 to 36 fps in the worst case tested. Not for NVENC, which can hang at this level.
    """
    try:
        kernel, gdi = ctypes.windll.kernel32, ctypes.windll.gdi32
        kernel.OpenProcess.restype = ctypes.c_void_p
        process = ctypes.c_void_p(kernel.OpenProcess(0x0600, False, pid))   # query and set information
        if not process:
            return False
        result = gdi.D3DKMTSetProcessSchedulingPriorityClass(process, 5)
        kernel.CloseHandle(process)
        return result == 0
    except (OSError, AttributeError) as exc:
        log.debug("GPU priority: %s", exc)
        return False


# ---------------------------------------------------------------------------


def fit(width, height, limit):
    """The picture size for this height limit. Encoders need even numbers."""
    h = min(height, limit) if limit else height
    return round(width * h / height / 2) * 2, h // 2 * 2


def command(ffmpeg, encoder, cfg, rect, where, base, capture="dda"):
    w, h = fit(rect[2], rect[3], cfg["height"])
    pixels = "yuv420p" if encoder == "libx264" else "nv12"
    adapter, output, monitor = where
    if capture == "wgc":
        source = (f"gfxcapture=hmonitor={monitor}" if monitor else f"gfxcapture=monitor_idx={output}") + \
                 f":max_framerate={cfg['fps']}:capture_cursor=1"
    else:
        source = f"ddagrab=output_idx={output}:framerate={cfg['fps']}:draw_mouse=1"
    # The frame's time is the PC's clock at the moment of capture, so delay can be measured.
    chain = (f"{source},"
             f"setpts=(RTCTIME/1000-{base})/1000/TB,"
             f"hwdownload,format=bgra,scale={w}:{h}:flags=fast_bilinear,format={pixels}")
    rate = cfg["kbps"]
    return [
        ffmpeg, "-hide_banner", "-loglevel", "error", "-nostdin",
        # The same card twice on purpose: with just one, FFmpeg hands the card that drives the
        # screen to the NVIDIA encoder, which fails on laptops with two cards.
        "-init_hw_device", f"d3d11va=a:{adapter}", "-init_hw_device", f"d3d11va=b:{adapter}",
        "-filter_hw_device", "a", "-filter_complex", chain,
        "-fps_mode", "passthrough", "-enc_time_base", "1:1000",
        "-c:v", encoder, *ENCODERS[encoder].split(),
        "-b:v", f"{rate}k", "-maxrate", f"{rate}k",
        "-bufsize", f"{max(200, rate * 2 // cfg['fps'])}k",      # two frames: no big spikes to wait for
        # A fresh picture every two seconds of time, however many frames that is.
        "-g", str(cfg["fps"] * 2), "-force_key_frames", "expr:gte(t,n_forced*2)", "-bf", "0",
        "-flush_packets", "1", "-f", "flv", "pipe:1",
    ]


class Stream:
    """One running FFmpeg."""

    def __init__(self, cfg, encoder, capture="dda"):
        self.cfg, self.encoder, self.capture = cfg, encoder, capture
        self.proc = None
        self.stopped = False
        self.frames = 0
        self.config = b""
        self.ahead = False                # does its GPU work go ahead of the game's?

    def stop(self):
        self.stopped = True
        if self.proc and self.proc.returncode is None:
            try:
                self.proc.kill()
            except ProcessLookupError:
                pass

    async def run(self, ffmpeg, on_packet):
        """Runs until it ends or is stopped. Returns FFmpeg's error text."""
        rect = pcinput.monitor_rect(self.cfg["screen"])
        base = int(time.time() * 1000)
        self.proc = await asyncio.create_subprocess_exec(
            *command(ffmpeg, self.encoder, self.cfg, rect, find_output(rect), base, self.capture),
            stdin=subprocess.DEVNULL, stdout=subprocess.PIPE, stderr=subprocess.PIPE, limit=1 << 22,
            creationflags=0x08000000 | 0x80)     # no console window, high priority
        errors = asyncio.ensure_future(self.proc.stderr.read())
        if self.stopped:
            self.stop()
        try:
            out = self.proc.stdout
            await asyncio.wait_for(out.readexactly(13), START_TIMEOUT)
            if self.encoder != "h264_nvenc":
                self.ahead = jump_the_queue(self.proc.pid)       # only works once it's using the GPU
            wait = STILL_TIMEOUT if self.capture == "wgc" else START_TIMEOUT
            while True:
                head = await asyncio.wait_for(out.readexactly(11), wait)
                size = int.from_bytes(head[1:4], "big")
                stamp = int.from_bytes(head[4:7], "big") | head[7] << 24
                body = await out.readexactly(size)
                await out.readexactly(4)
                if head[0] != 9 or size < 6 or self.stopped:
                    continue
                if body[1] == 0:
                    self.config = body[5:]
                elif body[1] == 1:
                    self.frames += 1
                    kind = KEY if body[0] >> 4 == 1 else DELTA
                    on_packet(self, kind, struct.pack(PACKET, kind, base + stamp, time.time() * 1000) + body[5:])
        except (asyncio.IncompleteReadError, asyncio.TimeoutError):
            pass
        finally:
            self.stop()
            await self.proc.wait()
        return (await errors).decode("utf-8", "replace").strip()[:400]


class FastVideo:
    def __init__(self, send_bytes, send_state):
        self.send_bytes = send_bytes      # async (bytes)
        self.send_state = send_state      # async (dict)
        self.ffmpeg = find_ffmpeg()
        self.encoder = None               # the one in use
        self.speeds = {}                  # encoder -> its delay, for those that got too slow
        self.lags = collections.deque(maxlen=SLOW_FRAMES)
        self.cfg = None
        self.live = None                  # the stream players see
        self.streams = set()
        self.queue = asyncio.Queue()
        self.skipping = False
        self.sender = None
        self.capture = "dda"
        self.can_wgc = bool(self.ffmpeg) and has_filter(self.ffmpeg, "gfxcapture")

    @property
    def available(self):
        return self.ffmpeg is not None

    def set_capture(self, method):
        """"dda" or "wgc" (see the top of this file). Switches without a gap."""
        if method == "wgc" and not self.can_wgc:
            method = "dda"
        if method not in ("dda", "wgc") or method == self.capture:
            return
        self.capture = method
        self.speeds.clear()               # the other capture may suit the encoders differently
        log.info("Fast video: capturing with %s", "Windows Graphics Capture" if method == "wgc" else "Desktop Duplication")
        if self.cfg:
            self._start(dict(self.cfg))

    @staticmethod
    def clean(m):
        num = lambda k, lo, hi, d: max(lo, min(hi, int(m[k]))) if isinstance(m.get(k), (int, float)) else d
        return {"screen": num("screen", 0, 63, None), "height": num("height", 0, 4320, 1080),
                "fps": num("fps", 10, 240, 60), "kbps": num("kbps", 500, 80000, 10000)}

    def configure(self, m):
        """Start, change or (with None) stop."""
        cfg = self.clean(m) if m and self.available else None
        if cfg == self.cfg:
            return
        self._start(cfg)

    def fresh_picture(self):
        """A phone lost part of the stream. A new stream starts with a complete picture."""
        if self.cfg:
            self._start(dict(self.cfg))

    def _start(self, cfg):
        self.cfg = cfg
        if cfg is None:
            self.stop()
            return
        if self.sender is None:
            self.sender = asyncio.ensure_future(self._send_loop())
        asyncio.ensure_future(self._keep_running(cfg))

    def stop(self):
        self.cfg = None
        self.live = None
        self.encoder = None
        self.speeds.clear()         # next time may be a different game, or plugged in
        for s in list(self.streams):
            s.stop()
        if self.sender:
            self.sender.cancel()
            self.sender = None
        self.queue = asyncio.Queue()

    async def _keep_running(self, cfg):
        rest = [n for n in ENCODERS if n != self.encoder and n not in self.speeds]
        names = ([self.encoder] if self.encoder else []) + rest
        tries = 0
        error = ""
        while names and self.cfg is cfg:
            s = Stream(cfg, names[0], self.capture)
            self.streams.add(s)
            began = time.monotonic()
            try:
                error = await s.run(self.ffmpeg, self._packet)
            except OSError as exc:
                error = str(exc)
            finally:
                self.streams.discard(s)
            if self.cfg is not cfg:
                return
            if s.frames == 0 and s.capture == "wgc":
                # Windows Graphics Capture didn't start here. That's no fault of the encoder.
                log.info("Fast video: Windows Graphics Capture didn't start (%s), back to Desktop Duplication",
                         error or "no details")
                self.capture, self.can_wgc = "dda", False
                continue
            # A game changing the screen mode ends the capture. Start again right away.
            tries = 0 if time.monotonic() - began > 10 else tries + 1
            log.info("Fast video stopped (%s), %s", names[0], error or "no details")
            if s.frames == 0 or tries >= 6:
                self.speeds[names[0]] = float("inf")
                names.pop(0)
                tries = 0
            elif tries > 1:
                await asyncio.sleep(0.5)
            if not names:
                # Nothing left to try. A slow encoder still beats none.
                slow = {n: ms for n, ms in self.speeds.items() if ms != float("inf")}
                names = sorted(slow, key=slow.get)[:1]
        if self.cfg is cfg:
            self.stop()
            await self.send_state({"type": "fast-state", "ok": False, "error": error})

    def _packet(self, stream, kind, data):
        if stream is not self.live:
            if stream.cfg is not self.cfg or kind != KEY:
                return
            # The new stream's first complete picture: switch to it, without a gap.
            self.live = stream
            self.encoder = stream.encoder
            self.lags.clear()
            for s in list(self.streams):
                if s is not stream:
                    s.stop()
            self.skipping = False
            self.queue.put_nowait(struct.pack(PACKET, CONFIG, 0, 0) + stream.config)
            w, h = fit(*pcinput.monitor_rect(stream.cfg["screen"])[2:], stream.cfg["height"])
            log.info("Fast video: %sx%s at %s fps, %s kbps, %s%s%s", w, h, stream.cfg["fps"], stream.cfg["kbps"],
                     stream.encoder, ", ahead of the game" if stream.ahead else "",
                     ", frame generation mode" if stream.capture == "wgc" else "")
            asyncio.ensure_future(self.send_state({"type": "fast-state", "ok": True, "encoder": stream.encoder,
                                                   "capture": stream.capture, "wgcOk": self.can_wgc,
                                                   "width": w, "height": h, **{k: stream.cfg[k] for k in ("fps", "kbps")}}))
        captured, encoded = struct.unpack_from("<dd", data, 1)
        self.lags.append(encoded - captured)
        if len(self.lags) == SLOW_FRAMES and sorted(self.lags)[SLOW_FRAMES // 2] > SLOW_MS:
            self._change_encoder(stream)
        # Old frames are useless. If the host page falls behind, skip to the next full picture.
        if self.queue.qsize() > MAX_QUEUE:
            self.skipping = True
        if self.skipping and (kind != KEY or self.queue.qsize() > 2):
            return
        self.skipping = False
        self.queue.put_nowait(data)

    def _change_encoder(self, stream):
        """This encoder can't keep up, so try the others. If all are slow, keep the quickest."""
        delay = sorted(self.lags)[SLOW_FRAMES // 2]
        self.lags.clear()
        if len(self.speeds) >= len(ENCODERS):
            return                        # already tried them all
        self.speeds[stream.encoder] = delay
        left = [n for n in ENCODERS if n not in self.speeds]
        self.encoder = left[0] if left else min(self.speeds, key=self.speeds.get)
        log.info("Fast video: %s takes %.0f ms, trying %s", stream.encoder, delay, self.encoder)
        if self.encoder != stream.encoder:
            self.fresh_picture()

    async def _send_loop(self):
        queue = self.queue
        while True:
            await self.send_bytes(await queue.get())
