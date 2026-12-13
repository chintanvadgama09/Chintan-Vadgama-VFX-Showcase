"""
Keyboard, mouse and touchscreen input for this PC (Windows).

Phones send their *full state* many times a second (which keys are down, where the fingers
are, how far the mouse has moved in total), so a lost packet is repaired by the next one.
This module turns those states into the individual presses and moves Windows expects.

Only used while the host has "Touch, keyboard and mouse" turned on.
"""

import ctypes
import logging
import struct
import sys

log = logging.getLogger("couch")

KEYS_FMT = "<HBiiiB"       # seq, mouse buttons, total x, total y, total wheel, key count; then u16 scancodes
KEYS_LEN = struct.calcsize(KEYS_FMT)
TOUCH_FMT = "<HB"          # seq, finger count; then id u8, x u16, y u16 each
TOUCH_LEN = struct.calcsize(TOUCH_FMT)
FINGER_FMT = "<BHH"
FINGER_LEN = struct.calcsize(FINGER_FMT)

MAX_KEYS = 12
MAX_FINGERS = 10
MAX_STEP = 4000            # one packet never moves the mouse further than this

WINDOWS = sys.platform == "win32"


# ---------------------------------------------------------------------------
# Windows calls
# ---------------------------------------------------------------------------

if WINDOWS:
    from ctypes import wintypes as w

    user32 = ctypes.WinDLL("user32", use_last_error=True)
    ULONG_PTR = ctypes.c_size_t

    class MOUSEINPUT(ctypes.Structure):
        _fields_ = [("dx", w.LONG), ("dy", w.LONG), ("mouseData", w.DWORD), ("dwFlags", w.DWORD),
                    ("time", w.DWORD), ("dwExtraInfo", ULONG_PTR)]

    class KEYBDINPUT(ctypes.Structure):
        _fields_ = [("wVk", w.WORD), ("wScan", w.WORD), ("dwFlags", w.DWORD),
                    ("time", w.DWORD), ("dwExtraInfo", ULONG_PTR)]

    class _INPUTS(ctypes.Union):
        _fields_ = [("mi", MOUSEINPUT), ("ki", KEYBDINPUT)]

    class INPUT(ctypes.Structure):
        _fields_ = [("type", w.DWORD), ("u", _INPUTS)]

    class POINTER_INFO(ctypes.Structure):
        _fields_ = [("pointerType", ctypes.c_uint32), ("pointerId", ctypes.c_uint32),
                    ("frameId", ctypes.c_uint32), ("pointerFlags", ctypes.c_uint32),
                    ("sourceDevice", w.HANDLE), ("hwndTarget", w.HWND),
                    ("ptPixelLocation", w.POINT), ("ptHimetricLocation", w.POINT),
                    ("ptPixelLocationRaw", w.POINT), ("ptHimetricLocationRaw", w.POINT),
                    ("dwTime", w.DWORD), ("historyCount", ctypes.c_uint32), ("InputData", ctypes.c_int32),
                    ("dwKeyStates", w.DWORD), ("PerformanceCount", ctypes.c_uint64),
                    ("ButtonChangeType", ctypes.c_int32)]

    class POINTER_TOUCH_INFO(ctypes.Structure):
        _fields_ = [("pointerInfo", POINTER_INFO), ("touchFlags", ctypes.c_uint32), ("touchMask", ctypes.c_uint32),
                    ("rcContact", w.RECT), ("rcContactRaw", w.RECT),
                    ("orientation", ctypes.c_uint32), ("pressure", ctypes.c_uint32)]

    class DISPLAY_DEVICE(ctypes.Structure):
        _fields_ = [("cb", w.DWORD), ("DeviceName", w.WCHAR * 32), ("DeviceString", w.WCHAR * 128),
                    ("StateFlags", w.DWORD), ("DeviceID", w.WCHAR * 128), ("DeviceKey", w.WCHAR * 128)]

    class MONITORINFOEX(ctypes.Structure):
        _fields_ = [("cbSize", w.DWORD), ("rcMonitor", w.RECT), ("rcWork", w.RECT),
                    ("dwFlags", w.DWORD), ("szDevice", w.WCHAR * 32)]

    MONITORENUMPROC = ctypes.WINFUNCTYPE(w.BOOL, w.HMONITOR, w.HDC, ctypes.POINTER(w.RECT), w.LPARAM)
    user32.SendInput.argtypes = [w.UINT, ctypes.POINTER(INPUT), ctypes.c_int]
    user32.SendInput.restype = w.UINT
    user32.GetMonitorInfoW.argtypes = [w.HMONITOR, ctypes.POINTER(MONITORINFOEX)]
    user32.EnumDisplayMonitors.argtypes = [w.HDC, ctypes.POINTER(w.RECT), MONITORENUMPROC, w.LPARAM]
    user32.EnumDisplayDevicesW.argtypes = [w.LPCWSTR, w.DWORD, ctypes.POINTER(DISPLAY_DEVICE), w.DWORD]
    try:
        user32.InitializeTouchInjection.argtypes = [ctypes.c_uint32, w.DWORD]
        user32.InjectTouchInput.argtypes = [ctypes.c_uint32, ctypes.POINTER(POINTER_TOUCH_INFO)]
    except AttributeError:
        pass

MOVE, WHEEL = 0x0001, 0x0800
MOUSE_BUTTONS = [(1, 0x0002, 0x0004), (2, 0x0008, 0x0010), (4, 0x0020, 0x0040)]  # left, right, middle
KEY_EXT, KEY_UP, KEY_UNICODE, KEY_SCAN = 1, 2, 4, 8
TOUCH_DOWN, TOUCH_MOVE, TOUCH_UP = 0x10000 | 6, 0x20000 | 6, 0x40000


def prepare_process():
    """True pixels on scaled displays, and no waiting behind a busy game."""
    if not WINDOWS:
        return
    try:
        user32.SetProcessDpiAwarenessContext.argtypes = [ctypes.c_void_p]
        user32.SetProcessDpiAwarenessContext(ctypes.c_void_p(-4))
    except Exception:
        pass
    try:
        k = ctypes.WinDLL("kernel32")
        k.GetCurrentProcess.restype = ctypes.c_void_p
        k.SetPriorityClass.argtypes = [ctypes.c_void_p, ctypes.c_uint32]
        k.SetPriorityClass(k.GetCurrentProcess(), 0x00000080)  # HIGH_PRIORITY_CLASS
    except Exception:
        pass


def monitor_rect(screen_id=None):
    """(left, top, width, height) of the shared monitor. Chrome numbers monitors in
    EnumDisplayDevices order; anything unexpected falls back to the primary one."""
    if not WINDOWS:
        return 0, 0, 1920, 1080
    found = {}
    primary = None

    def each(handle, _dc, _rect, _data):
        nonlocal primary
        mi = MONITORINFOEX()
        mi.cbSize = ctypes.sizeof(mi)
        if user32.GetMonitorInfoW(handle, ctypes.byref(mi)):
            r = mi.rcMonitor
            found[mi.szDevice] = (r.left, r.top, r.right - r.left, r.bottom - r.top)
            if mi.dwFlags & 1:
                primary = found[mi.szDevice]
        return True

    user32.EnumDisplayMonitors(None, None, MONITORENUMPROC(each), 0)
    if isinstance(screen_id, int) and 0 <= screen_id < 64:
        dev = DISPLAY_DEVICE()
        dev.cb = ctypes.sizeof(dev)
        if user32.EnumDisplayDevicesW(None, screen_id, ctypes.byref(dev), 0) and dev.DeviceName in found:
            return found[dev.DeviceName]
    return primary or next(iter(found.values()), (0, 0, 1920, 1080))


class Windows:
    """The only part that really touches the PC. Tests swap it for a recorder."""

    def __init__(self):
        self.touch_ok = None

    def _send(self, items):
        if WINDOWS and items:
            arr = (INPUT * len(items))(*items)
            user32.SendInput(len(items), arr, ctypes.sizeof(INPUT))

    def mouse(self, dx=0, dy=0, data=0, flags=0):
        if WINDOWS:
            self._send([INPUT(0, _INPUTS(mi=MOUSEINPUT(dx, dy, data & 0xFFFFFFFF, flags, 0, 0)))])

    def key(self, code, down):
        if WINDOWS:
            flags = KEY_SCAN | (KEY_EXT if code & 0x100 else 0) | (0 if down else KEY_UP)
            self._send([INPUT(1, _INPUTS(ki=KEYBDINPUT(0, code & 0xFF, flags, 0, 0)))])

    def text(self, text):
        if not WINDOWS:
            return
        items = []
        for ch in text:
            special = {"\n": 0x0D, "\b": 0x08, "\t": 0x09}.get(ch)
            units = [0] if special else struct.unpack(f"<{len(ch.encode('utf-16-le')) // 2}H", ch.encode("utf-16-le"))
            for flags in (0, KEY_UP):
                for unit in units:
                    ki = KEYBDINPUT(special, 0, flags, 0, 0) if special else KEYBDINPUT(0, unit, KEY_UNICODE | flags, 0, 0)
                    items.append(INPUT(1, _INPUTS(ki=ki)))
        self._send(items)

    def touch(self, contacts):
        """contacts: [(pointer id, x, y, flags)], always every finger at once."""
        if not WINDOWS:
            return True
        if self.touch_ok is None:
            try:
                self.touch_ok = bool(user32.InitializeTouchInjection(MAX_FINGERS, 3))  # 3 = no visual feedback
            except AttributeError:
                self.touch_ok = False
            if not self.touch_ok:
                log.warning("This Windows can't accept touch input (error %s)", ctypes.get_last_error())
        if not self.touch_ok:
            return False
        arr = (POINTER_TOUCH_INFO * len(contacts))()
        for t, (pid, x, y, flags) in zip(arr, contacts):
            t.pointerInfo.pointerType = 2
            t.pointerInfo.pointerId = pid
            t.pointerInfo.pointerFlags = flags
            t.pointerInfo.ptPixelLocation = w.POINT(x, y)
            t.touchMask = 1 | 2 | 4
            t.rcContact = w.RECT(x - 2, y - 2, x + 2, y + 2)
            t.orientation = 90
            t.pressure = 512
        return bool(user32.InjectTouchInput(len(contacts), arr))


# ---------------------------------------------------------------------------
# States in, presses out
# ---------------------------------------------------------------------------


def newer(seq, last):
    return last is None or 0 < ((seq - last) & 0xFFFF) < 0x8000


class PcInput:
    def __init__(self, out=None):
        self.out = out or Windows()
        self.enabled = False
        self.touch_enabled = False
        self.screen_id = None
        self.rect = (0, 0, 1920, 1080)
        self.players = {}     # slot -> last state
        self.held = {}        # scancode or ("m", bit) -> slots holding it
        self.fingers = {}     # (slot, finger id) -> [pointer id, x, y]

    def configure(self, enabled, touch, screen_id):
        self.screen_id = screen_id
        if enabled:
            self.rect = monitor_rect(screen_id)
        if not enabled:
            self.release_all()
        elif not touch:
            for slot in list(self.players):
                self._fingers(slot, {})
        self.enabled, self.touch_enabled = bool(enabled), bool(enabled and touch)

    def _player(self, slot):
        return self.players.setdefault(slot, {"keys": set(), "kseq": None, "tseq": None, "pos": None})

    # -- keyboard + mouse ---------------------------------------------------
    def on_keys(self, slot, data):
        if not self.enabled or len(data) < KEYS_LEN:
            return
        seq, buttons, x, y, wheel, n = struct.unpack_from(KEYS_FMT, data)
        if n > MAX_KEYS or len(data) < KEYS_LEN + 2 * n:
            return
        p = self._player(slot)
        if not newer(seq, p["kseq"]):
            return
        p["kseq"] = seq
        if p["pos"] is not None:
            # Totals, not steps: a lost packet's movement arrives with the next one.
            dx, dy, dw = (self._step(a, b) for a, b in zip((x, y, wheel), p["pos"]))
            if dx or dy:
                self.out.mouse(dx, dy, 0, MOVE)
            if dw:
                self.out.mouse(0, 0, dw, WHEEL)
        p["pos"] = (x, y, wheel)
        codes = struct.unpack_from(f"<{n}H", data, KEYS_LEN)
        want = {c for c in codes if 0 < c & 0xFF < 0x80 and c < 0x200}
        want |= {("m", bit) for bit, _, _ in MOUSE_BUTTONS if buttons & bit}
        self._keys(slot, want)

    @staticmethod
    def _step(now, before):
        d = (now - before) & 0xFFFFFFFF
        d = d - (1 << 32) if d >= 1 << 31 else d
        return max(-MAX_STEP, min(MAX_STEP, d))

    def _keys(self, slot, want):
        p = self._player(slot)
        for k in p["keys"] - want:
            who = self.held.get(k, set())
            who.discard(slot)
            if not who:
                self.held.pop(k, None)
                self._press(k, False)
        for k in want - p["keys"]:
            who = self.held.setdefault(k, set())
            if not who:
                self._press(k, True)
            who.add(slot)
        p["keys"] = want

    def _press(self, k, down):
        if isinstance(k, tuple):
            _, on, off = next(m for m in MOUSE_BUTTONS if m[0] == k[1])
            self.out.mouse(0, 0, 0, on if down else off)
        else:
            self.out.key(k, down)

    def on_text(self, text):
        if self.enabled:
            clean = "".join(c for c in text[:500] if c in "\n\b\t" or c.isprintable())
            self.out.text(clean)

    # -- touch --------------------------------------------------------------
    def on_touch(self, slot, data):
        if not self.touch_enabled or len(data) < TOUCH_LEN:
            return
        seq, n = struct.unpack_from(TOUCH_FMT, data)
        if n > MAX_FINGERS or len(data) < TOUCH_LEN + FINGER_LEN * n:
            return
        p = self._player(slot)
        if not newer(seq, p["tseq"]):
            return
        p["tseq"] = seq
        if n and not self.fingers:
            self.rect = monitor_rect(self.screen_id)  # a game may have changed the resolution
        left, top, width, height = self.rect
        want = {}
        for i in range(n):
            fid, x, y = struct.unpack_from(FINGER_FMT, data, TOUCH_LEN + i * FINGER_LEN)
            want[fid] = (left + round(x * (width - 1) / 65535), top + round(y * (height - 1) / 65535))
        self._fingers(slot, want)

    def _fingers(self, slot, want):
        frame, ended = [], []
        changed = False
        for key, f in self.fingers.items():
            if key[0] == slot and key[1] not in want:
                frame.append((f[0], f[1], f[2], TOUCH_UP))
                ended.append(key)
                changed = True
            else:
                if key[0] == slot:
                    f[1], f[2] = want[key[1]]
                    changed = True   # also repeats a still finger, or Windows lets go of it
                frame.append((f[0], f[1], f[2], TOUCH_MOVE))
        used = {f[0] for f in self.fingers.values()}
        for fid, (x, y) in want.items():
            if (slot, fid) in self.fingers:
                continue
            pid = next((i for i in range(MAX_FINGERS) if i not in used), None)
            if pid is None:
                continue
            used.add(pid)
            self.fingers[(slot, fid)] = [pid, x, y]
            frame.append((pid, x, y, TOUCH_DOWN))
            changed = True
        for key in ended:
            del self.fingers[key]
        if changed and frame and not self.out.touch(frame):
            # Windows cancelled the gesture (for example the screen locked). Start clean.
            self.fingers.clear()

    # -- letting go ---------------------------------------------------------
    def release(self, slot, forget=False):
        if slot in self.players:
            self._keys(slot, set())
            self._fingers(slot, {})
            if forget:
                del self.players[slot]

    def release_all(self):
        for slot in list(self.players):
            self.release(slot, forget=True)

    def busy(self, slot):
        p = self.players.get(slot)
        return bool(p and p["keys"]) or any(k[0] == slot for k in self.fingers)
