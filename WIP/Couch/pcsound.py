"""
The PC's own sound for app players, without sharing the screen in the browser.

Windows lets a program hear what the PC plays ("loopback" on the default speakers, through the
WASAPI audio API). FFmpeg turns it into Opus, 10 ms a piece, the same pieces the host page makes
from a shared screen. One thread reads the sound into FFmpeg, another reads the pieces back out.
Runs only while an app player has sound on. When this can't work (no FFmpeg Opus encoder, no
sound device), the host page's shared-screen sound is still there as before.
"""

import ctypes
import logging
import subprocess
import threading
import time
import uuid
from ctypes import wintypes

log = logging.getLogger("couch")

CLSCTX_ALL = 0x17
LOOPBACK = 0x00020000                  # AUDCLNT_STREAMFLAGS_LOOPBACK
SILENT = 0x2                           # AUDCLNT_BUFFERFLAGS_SILENT
BUFFER = 500000                        # 50 ms, in 100 ns units: room, not delay
FLOAT = uuid.UUID("00000003-0000-0010-8000-00aa00389b71")


def _guid(text):
    return (ctypes.c_ubyte * 16).from_buffer_copy(uuid.UUID(text).bytes_le)


CLSID_ENUMERATOR = _guid("bcde0395-e52f-467c-8e3d-c4579291692e")
IID_ENUMERATOR = _guid("a95664d2-9614-4f35-a746-de8db63617e6")
IID_CLIENT = _guid("1cb9ad4c-dbfa-4c32-b178-c2f568a703b2")
IID_CAPTURE = _guid("c8adbd64-e71e-48a0-a4de-185c395cd317")


def _method(obj, index, *argtypes):
    """Method number `index` of a COM object, as a function taking the remaining arguments."""
    table = ctypes.cast(obj, ctypes.POINTER(ctypes.POINTER(ctypes.c_void_p)))[0]
    fn = ctypes.WINFUNCTYPE(ctypes.c_long, ctypes.c_void_p, *argtypes)(table[index])
    return lambda *args: fn(obj, *args)


def _check(hr, what):
    if hr < 0:
        raise OSError(f"{what} failed (0x{hr & 0xFFFFFFFF:08x})")


def _release(*objs):
    for o in objs:
        if o:
            _method(o, 2)()


class _Loopback:
    """What the default speakers play, as raw samples."""

    def __init__(self):
        self.enumerator = self.device = self.client = self.capture = None
        enumerator, device, client, capture = (ctypes.c_void_p() for _ in range(4))
        ole = ctypes.windll.ole32
        _check(ole.CoCreateInstance(ctypes.byref(CLSID_ENUMERATOR), None, CLSCTX_ALL,
                                    ctypes.byref(IID_ENUMERATOR), ctypes.byref(enumerator)), "audio devices")
        self.enumerator = enumerator
        _check(_method(enumerator, 4, ctypes.c_int, ctypes.c_int, ctypes.POINTER(ctypes.c_void_p))(
            0, 0, ctypes.byref(device)), "default speakers")      # eRender, eConsole
        self.device = device
        self.device_id = self._id(device)
        _check(_method(device, 3, ctypes.c_void_p, ctypes.c_uint, ctypes.c_void_p, ctypes.POINTER(ctypes.c_void_p))(
            ctypes.byref(IID_CLIENT), CLSCTX_ALL, None, ctypes.byref(client)), "audio client")
        self.client = client
        fmt = ctypes.c_void_p()
        _check(_method(client, 8, ctypes.POINTER(ctypes.c_void_p))(ctypes.byref(fmt)), "sound format")
        try:
            raw = ctypes.string_at(fmt, 18)                         # WAVEFORMATEX
            if raw[0:2] == b"\xfe\xff":
                raw = ctypes.string_at(fmt, 40)                     # WAVEFORMATEXTENSIBLE
            self.format = raw if raw[0:2] == b"\xfe\xff" else raw[:16] + b"\0\0"
            tag, self.channels, self.rate = int.from_bytes(raw[0:2], "little"), \
                int.from_bytes(raw[2:4], "little"), int.from_bytes(raw[4:8], "little")
            self.block, bits = int.from_bytes(raw[12:14], "little"), int.from_bytes(raw[14:16], "little")
            is_float = tag == 3 or (tag == 0xFFFE and uuid.UUID(bytes_le=raw[24:40]) == FLOAT)
            self.sample = "f32le" if is_float else {16: "s16le", 24: "s24le", 32: "s32le"}.get(bits)
            if not self.sample:
                raise OSError(f"sound format with {bits}-bit samples")
            _check(_method(client, 3, ctypes.c_int, ctypes.c_uint, ctypes.c_longlong, ctypes.c_longlong,
                           ctypes.c_void_p, ctypes.c_void_p)(0, LOOPBACK, BUFFER, 0, fmt, None), "loopback")
        finally:
            ole.CoTaskMemFree(fmt)
        _check(_method(client, 14, ctypes.c_void_p, ctypes.POINTER(ctypes.c_void_p))(
            ctypes.byref(IID_CAPTURE), ctypes.byref(capture)), "capture")
        self.capture = capture
        self.next_size = _method(capture, 5, ctypes.POINTER(ctypes.c_uint))
        self.get = _method(capture, 3, ctypes.POINTER(ctypes.c_void_p), ctypes.POINTER(ctypes.c_uint),
                           ctypes.POINTER(ctypes.c_uint), ctypes.c_void_p, ctypes.c_void_p)
        self.free = _method(capture, 4, ctypes.c_uint)
        _check(_method(client, 10)(), "start")

    def _id(self, device):
        text = ctypes.c_wchar_p()
        if _method(device, 5, ctypes.POINTER(ctypes.c_wchar_p))(ctypes.byref(text)) < 0:
            return None
        value = text.value
        ctypes.windll.ole32.CoTaskMemFree(text)
        return value

    def default_changed(self):
        """Did Windows switch to other speakers (headphones plugged in, say)?"""
        device = ctypes.c_void_p()
        if _method(self.enumerator, 4, ctypes.c_int, ctypes.c_int, ctypes.POINTER(ctypes.c_void_p))(
                0, 0, ctypes.byref(device)) < 0:
            return False
        try:
            return self._id(device) != self.device_id
        finally:
            _release(device)

    def read(self):
        """Everything captured since last time (nothing while the PC is quiet)."""
        out = []
        size, data, frames, flags = ctypes.c_uint(), ctypes.c_void_p(), ctypes.c_uint(), ctypes.c_uint()
        while True:
            _check(self.next_size(ctypes.byref(size)), "reading sound")
            if not size.value:
                return b"".join(out)
            _check(self.get(ctypes.byref(data), ctypes.byref(frames), ctypes.byref(flags), None, None), "reading sound")
            n = frames.value * self.block
            out.append(bytes(n) if flags.value & SILENT else ctypes.string_at(data, n))
            self.free(frames.value)

    def close(self):
        if self.client:
            _method(self.client, 11)()
        _release(self.capture, self.client, self.device, self.enumerator)
        self.capture = self.client = self.device = self.enumerator = None


class PcSound:
    def __init__(self, ffmpeg, on_piece):
        self.ffmpeg = ffmpeg
        self.on_piece = on_piece          # (channels, opus bytes), from another thread
        self.thread = None
        self.stopping = threading.Event()
        self.failed_at = 0.0
        self.working = False              # pieces are coming out

    @property
    def running(self):
        return self.thread is not None and self.thread.is_alive()

    def start(self):
        if self.running or not self.ffmpeg or time.monotonic() - self.failed_at < 30:
            return
        self.stopping.clear()
        self.thread = threading.Thread(target=self._run, name="couch-sound", daemon=True)
        self.thread.start()

    def stop(self):
        self.stopping.set()
        self.working = False

    def _run(self):
        ctypes.windll.ole32.CoInitializeEx(None, 0)
        try:
            while not self.stopping.is_set():
                self._capture()           # returns when the speakers change; starts again on the new ones
        except Exception as exc:          # noqa: BLE001 - any failure: fall back to the host page's sound
            log.info("PC sound for the app isn't available: %s", exc)
            self.failed_at = time.monotonic()
        finally:
            self.working = False
            ctypes.windll.ole32.CoUninitialize()

    def _capture(self):
        loop = _Loopback()
        proc = None
        try:
            channels = 1 if loop.channels == 1 else 2
            proc = subprocess.Popen(
                [self.ffmpeg, "-hide_banner", "-loglevel", "error",
                 # Sent as an endless WAV file, because FFmpeg reads that in pieces of a size we
                 # choose (5 ms). Plain raw samples it reads 85 ms at a time, which was the delay.
                 "-probesize", "32", "-analyzeduration", "0", "-fflags", "nobuffer",
                 "-f", "wav", "-ignore_length", "1", "-max_size", str(max(1024, loop.block * loop.rate // 200)),
                 "-i", "pipe:0",
                 "-ac", str(channels), "-ar", "48000", "-c:a", "libopus", "-b:a", "128k",
                 "-application", "lowdelay", "-frame_duration", "10",
                 "-flush_packets", "1", "-page_duration", "10000", "-f", "ogg", "pipe:1"],
                stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                creationflags=0x08000000 | 0x80)          # no console window, high priority
            reader = threading.Thread(target=self._pieces, args=(proc, channels), daemon=True)
            reader.start()
            endless = 0xFFFFFFFF
            proc.stdin.write(b"RIFF" + endless.to_bytes(4, "little") + b"WAVEfmt " + len(loop.format).to_bytes(4, "little")
                             + loop.format + b"data" + endless.to_bytes(4, "little"))
            proc.stdin.flush()
            log.info("PC sound for the app: %s Hz, %s channel%s", loop.rate, loop.channels, "" if loop.channels == 1 else "s")
            checked = time.monotonic()
            while not self.stopping.is_set() and proc.poll() is None:
                data = loop.read()
                if data:
                    proc.stdin.write(data)
                    proc.stdin.flush()
                if time.monotonic() - checked > 3:
                    checked = time.monotonic()
                    if loop.default_changed():
                        log.info("PC sound: the speakers changed")
                        return
                time.sleep(0.004)
            if proc.poll() is not None:
                raise OSError(proc.stderr.read().decode("utf-8", "replace").strip()[:300] or "FFmpeg stopped")
        finally:
            loop.close()
            if proc:
                try:
                    proc.stdin.close()
                except OSError:
                    pass
                proc.kill()

    def _pieces(self, proc, channels):
        """Opus pieces out of FFmpeg's Ogg pages."""
        out = proc.stdout
        part = b""
        try:
            while True:
                head = out.read(27)
                if len(head) < 27 or head[:4] != b"OggS":
                    return
                table = out.read(head[26])
                body = out.read(sum(table))
                at = 0
                for lace in table:
                    part += body[at:at + lace]
                    at += lace
                    if lace < 255:            # a piece ends here
                        if part and not part.startswith((b"OpusHead", b"OpusTags")):
                            self.working = True
                            self.on_piece(channels, part)
                        part = b""
        except (OSError, ValueError):
            return
