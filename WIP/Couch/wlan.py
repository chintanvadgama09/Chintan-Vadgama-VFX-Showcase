"""
Keeps this PC's Wi-Fi from wandering off while someone plays.

Every minute or so Windows has the Wi-Fi card look around for other networks. While it listens on
other channels nothing gets sent, and a game stream feels it as a hitch of 100 to 300 ms. Windows
can be asked to skip those scans, and to treat the connection as a media stream, for as long as
Couch asks. Only while a player is connected, and only on a PC that's on Wi-Fi: on Ethernet this
does nothing. Both settings switch back by themselves when Couch lets go, or when the Wi-Fi
disconnects.
"""

import ctypes
import logging
import sys
from ctypes import wintypes

log = logging.getLogger("couch")

BACKGROUND_SCAN, STREAMING_MODE = 2, 3          # WLAN_INTF_OPCODE
CONNECTED = 1                                   # WLAN_INTERFACE_STATE


class _Guid(ctypes.Structure):
    _fields_ = [("a", ctypes.c_ulong), ("b", ctypes.c_ushort), ("c", ctypes.c_ushort), ("d", ctypes.c_ubyte * 8)]


class _Interface(ctypes.Structure):
    _fields_ = [("guid", _Guid), ("description", ctypes.c_wchar * 256), ("state", ctypes.c_int)]


class _List(ctypes.Structure):
    _fields_ = [("count", wintypes.DWORD), ("index", wintypes.DWORD), ("items", _Interface * 1)]


class QuietWifi:
    def __init__(self):
        self.handle = None
        self.held = []                  # Wi-Fi cards we changed
        self.failed = False

    def hold(self, on):
        """While on, connected Wi-Fi cards don't scan and stream with priority."""
        if sys.platform != "win32" or self.failed:
            return
        if on and self.handle is None:
            self._start()
        elif not on and self.handle is not None:
            self._stop()

    def _start(self):
        try:
            api = ctypes.windll.wlanapi
        except OSError:
            self.failed = True              # no Wi-Fi service on this PC
            return
        handle, version = wintypes.HANDLE(), wintypes.DWORD()
        if api.WlanOpenHandle(2, None, ctypes.byref(version), ctypes.byref(handle)) != 0:
            self.failed = True
            return
        self.handle = handle
        found = ctypes.POINTER(_List)()
        if api.WlanEnumInterfaces(handle, None, ctypes.byref(found)) != 0:
            return
        try:
            items = ctypes.cast(ctypes.byref(found.contents.items), ctypes.POINTER(_Interface))
            for i in range(found.contents.count):
                card = items[i]
                if card.state != CONNECTED:
                    continue
                guid = _Guid.from_buffer_copy(card.guid)
                scan = self._set(api, guid, BACKGROUND_SCAN, False)
                stream = self._set(api, guid, STREAMING_MODE, True)
                if scan or stream:
                    self.held.append(guid)
                    log.info("Wi-Fi: %s won't scan for other networks while you play", card.description)
                else:
                    log.info("Wi-Fi: Windows didn't let Couch stop %s's scans", card.description)
        finally:
            api.WlanFreeMemory(found)

    def _stop(self):
        api = ctypes.windll.wlanapi
        for guid in self.held:
            self._set(api, guid, BACKGROUND_SCAN, True)
            self._set(api, guid, STREAMING_MODE, False)
        self.held = []
        api.WlanCloseHandle(self.handle, None)
        self.handle = None

    def _set(self, api, guid, what, value):
        data = wintypes.BOOL(value)
        return api.WlanSetInterface(self.handle, ctypes.byref(guid), what, ctypes.sizeof(data),
                                    ctypes.byref(data), None) == 0
