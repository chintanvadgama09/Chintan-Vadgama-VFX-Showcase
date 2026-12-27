/* ==========================================================================
   Beam for Windows · main process
   The window is Beam's own page (bundled, see scripts/sync-web.js). Around it:
     overlay   reactions, chat, who's talking and drawings over whatever you're doing
     chat      a small chat box you can type in without leaving your movie or game
     helper    build/beam-input.exe: the reaction wheel on a mouse button
   The overlay, the chat and (while you share) Beam itself are hidden from every
   screen capture, so viewers never see them.
   ========================================================================== */
'use strict';
const { app, BrowserWindow, ipcMain, screen, session, desktopCapturer, protocol, shell, globalShortcut, Tray, Menu, nativeImage, clipboard, powerSaveBlocker, powerMonitor, Notification } = require('electron');
const path = require('path');
const fs = require('fs');
const os = require('os');
const { spawn } = require('child_process');

const SITE = 'https://chintanart.in/EXP/Beam/'; // invite links open here, so nobody needs the app to watch
const HOME = 'beam://app/index.html';
const ROOT = path.join(__dirname, '..');
const WEB = path.join(ROOT, 'web');
const UI = path.join(__dirname, 'ui');
const HELPER = path.join(ROOT, 'build', 'beam-input.exe').replace('app.asar', 'app.asar.unpacked');
const TEST = app.isPackaged ? '' : process.env.BEAM_TEST || ''; // set by scripts/test.js only, never in the installed app

if (TEST && process.env.BEAM_DATA) app.setPath('userData', process.env.BEAM_DATA);
app.setAppUserModelId('in.chintanart.beam');

// Keep the stream smooth while Beam is behind a game or minimised
app.commandLine.appendSwitch('disable-renderer-backgrounding');
app.commandLine.appendSwitch('disable-backgrounding-occluded-windows');
app.commandLine.appendSwitch('disable-background-timer-throttling');
app.commandLine.appendSwitch('disable-features', 'CalculateNativeWinOcclusion');
app.commandLine.appendSwitch('autoplay-policy', 'no-user-gesture-required');

protocol.registerSchemesAsPrivileged([{ scheme: 'beam', privileges: { standard: true, secure: true, supportFetchAPI: true, stream: true, codeCache: true } }]);
if (!TEST && !app.requestSingleInstanceLock()) { app.quit(); process.exit(0); }

// ---------------------------------------------------------------- settings
const DEFAULTS = {
  overlay: true, hideSelf: true, hud: 'auto', display: 'auto',
  rx: { side: 'right', size: 's', opacity: 100, calm: false, names: true },
  chat: { side: 'left', toasts: true },
  wheel: 'alt+right', chatMouse: '',
  keys: { chat: 'Alt+C', mic: 'Alt+M', talk: '', draw: 'Alt+Shift+D', pause: 'Alt+Shift+P' },
  slots: ['❤️', '😂', '😮', '😭', '👏', '🔥', '🎉', '😍'], autostart: false, trayNote: false, bounds: null
};
const FILE = () => path.join(app.getPath('userData'), 'app-settings.json');
const HIDDEN = TEST === 'hidden' || TEST === 'focus', AWAY = HIDDEN ? -9000 : 0; // tests that must not put anything on the screen
let S = structuredClone(DEFAULTS);
function loadSettings() {
  try {
    const j = JSON.parse(fs.readFileSync(FILE(), 'utf8'));
    for (const k of Object.keys(DEFAULTS)) {
      if (!(k in j)) continue;
      const d = DEFAULTS[k];
      S[k] = d && typeof d === 'object' && !Array.isArray(d) ? { ...d, ...j[k] } : j[k];
    }
  } catch { /* first run */ }
}
let saveT = null;
function saveSettings() {
  clearTimeout(saveT);
  saveT = setTimeout(() => {
    try { fs.writeFileSync(FILE() + '.tmp', JSON.stringify(S, null, 2)); fs.renameSync(FILE() + '.tmp', FILE()); } catch (e) { console.error('settings', e.message); }
  }, 200);
}

// ---------------------------------------------------------------- state
let win = null, overlay = null, chat = null, tray = null, helper = null, quitting = false;
const viewers = new Set(), choices = new Map(); // choices: what each window picked to share
const live = { live: false, paused: false, viewers: 0, mic: false, name: '', shared: null };
let people = [], drawing = false, blocker = 0, sharedRect = null, keyState = {}, lastFocus = 0;
const active = () => live.live || live.viewers > 0;
const ok = w => w && !w.isDestroyed();
const post = (w, ...a) => { if (ok(w)) w.webContents.send(...a); };
// A "Watch someone" window can share its own screen too. While it does, the overlay, the shortcuts and the tray are about that room
let sharer = null, mainState = null;
const stage = () => (ok(sharer) ? sharer : win);
const act = (name, ...a) => post(stage(), 'do', name, ...a);

// ---------------------------------------------------------------- windows
function prefs(extra) {
  return { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, sandbox: true, nodeIntegration: false, backgroundThrottling: false, spellcheck: false, ...extra };
}
// Only our own pages load inside Beam. Everything else opens in the browser.
function guard(w) {
  const open = url => {
    if (/^beam:\/\/app\//.test(url)) openViewer(url); else if (/^https?:\/\//i.test(url)) shell.openExternal(url);
  };
  w.webContents.setWindowOpenHandler(({ url }) => { open(url); return { action: 'deny' }; });
  w.webContents.on('will-navigate', (e, url) => { if (!/^beam:\/\/app\//.test(url)) { e.preventDefault(); open(url); } });
}

function createMain() {
  const b = S.bounds || {};
  const area = screen.getDisplayMatching({ x: b.x || 0, y: b.y || 0, width: b.width || 1, height: b.height || 1 }).workArea;
  const fits = b.width && b.x >= area.x - 20 && b.y >= area.y - 20 && b.x < area.x + area.width - 100 && b.y < area.y + area.height - 60;
  win = new BrowserWindow({
    width: Math.min(b.width || 1360, area.width), height: Math.min(b.height || 860, area.height), ...(fits ? { x: b.x, y: b.y } : {}),
    minWidth: 420, minHeight: 520, show: false, backgroundColor: '#09090b', title: 'Beam', icon: icon('icon.png'),
    titleBarStyle: 'hidden', titleBarOverlay: { color: '#00000000', symbolColor: '#a1a1aa', height: 52 },
    webPreferences: prefs()
  });
  if (b.max) win.maximize();
  guard(win);
  win.loadURL(HOME);
  win.once('ready-to-show', () => { if (!HIDDEN && !process.argv.includes('--tray')) win.show(); });
  const keep = () => { if (!ok(win) || win.isMinimized()) return; S.bounds = { ...win.getNormalBounds(), max: win.isMaximized() }; saveSettings(); };
  win.on('resized', keep); win.on('moved', keep); win.on('maximize', keep); win.on('unmaximize', keep);
  win.on('minimize', sleepCheck); win.on('hide', sleepCheck); win.on('restore', sleepCheck); win.on('show', sleepCheck);
  win.on('focus', () => { sleepCheck(); clearOverlay(); }); win.on('blur', sleepCheck);
  win.on('close', e => {
    if (quitting || !active()) return;
    e.preventDefault(); // still sharing: keep going in the tray
    win.hide();
    if (!S.trayNote && tray) { S.trayNote = true; saveSettings(); tray.displayBalloon({ title: 'Beam is still sharing', content: 'It keeps running down here. Right-click the icon to stop.', icon: icon('icon.png') }); }
  });
  win.on('closed', () => { win = null; quit(); });
  win.webContents.on('render-process-gone', (_, d) => { if (!quitting && d.reason !== 'clean-exit') win.reload(); });
}
// The preview costs the graphics card a little. Rest it when nobody can see it.
let sleepT = null;
function sleepCheck() {
  clearTimeout(sleepT);
  sleepT = setTimeout(() => {
    if (!ok(win)) return;
    const away = !win.isVisible() || win.isMinimized();
    const covered = !win.isFocused() && !ok(sharer) && live.live && live.shared && live.shared.kind === 'screen' && screen.getDisplayMatching(win.getBounds()).id === sharedDisplay().id;
    post(win, 'do', 'sleep', away || covered);
  }, 400);
}
function showMain() { if (!ok(win)) return; if (win.isMinimized()) win.restore(); win.show(); win.focus(); }

function openViewer(url) {
  const u = new URL(url), q = u.searchParams, w = new BrowserWindow({
    width: 1120, height: 700, minWidth: 320, minHeight: 220, backgroundColor: '#000000', title: 'Beam', icon: icon('icon.png'), autoHideMenuBar: true, show: !HIDDEN,
    titleBarStyle: 'hidden', titleBarOverlay: { color: '#00000000', symbolColor: '#a1a1aa', height: 36 }, webPreferences: prefs()
  });
  const p = new URLSearchParams();
  ['w', 'n', 'srv', 'lab'].forEach(k => { if (q.has(k)) p.set(k, q.get(k)); });
  guard(w);
  w.loadURL(HOME + '?' + p);
  viewers.add(w);
  const wake = powerSaveBlocker.start('prevent-display-sleep');
  w.setContentProtection(live.live && S.hideSelf);
  w.on('focus', () => { if (w === sharer) clearOverlay(); });
  w.on('closed', () => { viewers.delete(w); powerSaveBlocker.stop(wake); if (w === sharer) giveBack(); });
  return w;
}
// Invite links, relay setup links and room codes, from the paste box or a beamapp:// link
function openLink(text) {
  const t = String(text || '').trim();
  const turn = /[#&]turn=([A-Za-z0-9_-]{8,4000})/.exec(t);
  if (turn) { showMain(); post(win, 'do', 'relay', turn[1]); return 'relay'; }
  let w = '', q = null;
  try { q = new URL(t.replace(/^beamapp:\/\//i, 'https://x/')).searchParams; w = q.get('w') || ''; } catch { if (/^[a-z0-9]{6,32}$/i.test(t)) w = t; }
  if (!/^[a-z0-9]{6,32}$/i.test(w)) return '';
  const p = new URLSearchParams({ w });
  if (q) ['n', 'srv'].forEach(k => { if (q.get(k)) p.set(k, q.get(k)); });
  openViewer(HOME + '?' + p);
  return 'viewer';
}

// ---------------------------------------------------------------- overlay
function sharedDisplay() {
  const all = screen.getAllDisplays();
  if (S.display !== 'auto') { const d = all.find(x => String(x.id) === S.display); if (d) return d; }
  const s = live.shared;
  if (s && s.kind === 'screen') { const d = all.find(x => String(x.id) === String(s.display)); if (d) return d; }
  if (s && s.kind === 'window' && sharedRect) return screen.getDisplayMatching(screen.screenToDipRect(null, sharedRect));
  return screen.getPrimaryDisplay();
}
function floating(o) {
  const w = new BrowserWindow({
    show: false, frame: false, transparent: true, resizable: false, movable: false, minimizable: false, maximizable: false, fullscreenable: false, skipTaskbar: true,
    hasShadow: false, roundedCorners: false, thickFrame: false, backgroundColor: '#00000000', title: 'Beam overlay', webPreferences: prefs(), ...o
  });
  w.setContentProtection(true); // left out of every screen capture. Set before it's first shown.
  w.setAlwaysOnTop(true, 'screen-saver');
  w.setMenu(null);
  guard(w);
  return w;
}
let overlayOn = null, seq = 0, overlayReady = false, queue = [];
function ensureOverlay() {
  if (ok(overlay)) return;
  overlayReady = false;
  overlay = floating({ focusable: false });
  overlay.setIgnoreMouseEvents(true);
  overlay.loadURL('beam://app/_app/overlay.html');
  overlay.on('closed', () => { overlay = null; overlayReady = false; });
}
function place(d) {
  const key = JSON.stringify(d.bounds);
  if (overlayOn === key) return;
  overlayOn = key;
  // One pixel short of the full screen, or Windows takes it for a full-screen app and hides the taskbar
  overlay.setBounds({ x: d.bounds.x + AWAY, y: d.bounds.y, width: d.bounds.width, height: d.bounds.height - 1 });
}
/** wake: this is something to look at, so bring the overlay up */
function toOverlay(name, data, wake, display) {
  if (!S.overlay && !['wheel', 'draw', 'box', 'config', 'defs'].includes(name)) return;
  ensureOverlay();
  if (!overlayReady) { if (queue.length < 60) queue.push([name, data, wake, display]); return; }
  if (wake) {
    seq++;
    place(display || sharedDisplay());
    if (!overlay.isVisible()) { overlay.showInactive(); overlay.setAlwaysOnTop(true, 'screen-saver'); }
  }
  overlay.webContents.send('ev', name, data, seq);
}
/** A line of text over whatever you're doing */
const note = t => toOverlay('note', t, true);
function clearOverlay() { if (ok(overlay) && overlay.isVisible() && !drawing) toOverlay('clear'); }
// While you're looking at Beam itself, it already shows everything
const inBeam = () => { const w = stage(); return ok(w) && w.isVisible() && w.isFocused(); };
function overlayConfig() {
  toOverlay('config', { rx: S.rx, chat: S.chat, hud: S.hud, slots: S.slots, chatKey: S.keys.chat });
}
function overlayBox() { // the shared picture, in overlay coordinates
  const o = ok(overlay) ? overlay.getBounds() : screen.getPrimaryDisplay().bounds, d = sharedDisplay().bounds;
  if (live.shared && live.shared.kind === 'window' && sharedRect) { const r = screen.screenToDipRect(null, sharedRect); return { x: r.x - o.x + AWAY, y: r.y - o.y, w: r.width, h: r.height }; }
  return { x: d.x - o.x + AWAY, y: d.y - o.y, w: d.width, h: d.height };
}
function setDrawing(on) {
  on = !!on && live.live;
  if (on === drawing) return;
  drawing = on;
  ensureOverlay();
  if (on) toOverlay('box', overlayBox(), true);
  toOverlay('draw', on, on);
  overlay.setIgnoreMouseEvents(!on);
  if (on) { try { globalShortcut.register('Escape', () => setDrawing(false)); } catch { /* the Done button still works */ } } else globalShortcut.unregister('Escape');
}

// ---------------------------------------------------------------- quick chat
function ensureChat() {
  if (ok(chat)) return;
  chat = floating({ width: 372, height: 470, title: 'Beam chat' });
  chat.loadURL('beam://app/_app/chat.html');
  chat.on('closed', () => { chat = null; });
  chat.on('blur', () => { if (!chatPinned) setTimeout(() => { if (ok(chat) && !chat.isFocused() && chat.isVisible()) closeChat(false); }, 120); });
}
let chatPinned = false;
function placeChat() {
  const a = sharedDisplay().workArea, m = 16, b = chat.getBounds();
  chat.setBounds({ x: S.chat.side === 'left' ? a.x + m + AWAY : a.x + a.width - b.width - m + AWAY, y: a.y + a.height - b.height - m, width: b.width, height: b.height });
}
let fgKnown = null;
/** Remembers the window you're in, to put you back there afterwards. Has to be answered before the chat takes over. */
const noteFocus = () => new Promise(res => { if (!helper) { res(); return; } fgKnown = res; tell('fg'); setTimeout(res, 80); });
async function openChat() {
  ensureChat();
  if (!chat.isFocused()) await noteFocus();
  if (!ok(chat)) return;
  placeChat();
  if (TEST === 'hidden') chat.showInactive(); else { chat.show(); chat.focus(); }
  chat.webContents.send('ev', 'open');
  toOverlay('hush', true);
  // Electron can believe the chat has the keyboard when Windows didn't allow it. The helper knows, and does nothing if it's fine.
  setTimeout(() => { if (ok(chat) && chat.isVisible() && TEST !== 'hidden') tell('focus ' + hwnd(chat)); }, 60);
}
function closeChat(back = true) {
  if (!ok(chat) || !chat.isVisible()) return;
  const had = chat.isFocused();
  chat.webContents.send('ev', 'close');
  // Hand over while Beam is still in front: once the chat is hidden, Windows no longer lets it choose who's next
  if (back && had && lastFocus) tell('focus ' + lastFocus);
  setTimeout(() => { if (ok(chat)) chat.hide(); }, 110);
  toOverlay('hush', false);
}
function toggleChat() { if (ok(chat) && chat.isVisible() && chat.isFocused()) closeChat(); else openChat(); }
const hwnd = w => { const b = w.getNativeWindowHandle(); return b.length >= 8 ? Number(b.readBigInt64LE()) : b.readInt32LE(); };

// ---------------------------------------------------------------- mouse helper
const BTN = { left: 1, right: 2, middle: 3, back: 4, forward: 5 }, MOD = { ctrl: 1, shift: 2, alt: 4, win: 8 };
function trigger(s) {
  const p = String(s || '').toLowerCase().split('+').filter(Boolean), b = BTN[p.pop()] || 0;
  return `${b} ${p.reduce((n, m) => n | (MOD[m] || 0), 0)}`;
}
const tell = line => { if (helper && helper.stdin.writable) helper.stdin.write(line + '\n'); };
let helperFails = 0;
function startHelper() {
  if (helper || process.platform !== 'win32' || !fs.existsSync(HELPER)) return;
  const h = helper = spawn(HELPER, [], { stdio: ['pipe', 'pipe', 'ignore'], windowsHide: true });
  let buf = '';
  h.stdout.setEncoding('utf8');
  h.stdout.on('data', d => {
    buf += d;
    let i;
    while ((i = buf.indexOf('\n')) >= 0) { const l = buf.slice(0, i); buf = buf.slice(i + 1); try { onHelper(JSON.parse(l)); } catch { /* skip a bad line */ } }
  });
  h.stdin.on('error', () => {});
  h.on('error', () => {});
  h.on('exit', () => { if (helper !== h) return; helper = null; if (!quitting && helperFails++ < 5) setTimeout(() => { startHelper(); syncInput(); }, 1000); });
  try { os.setPriority(h.pid, os.constants.priority.PRIORITY_HIGH); } catch { /* fine without */ }
}
const waiting = new Map();
let wheel = null;
function onHelper(m) {
  if (m.e === 'wheel') {
    if (m.s === 'open') {
      const p = screen.screenToDipPoint({ x: m.x, y: m.y }), d = screen.getDisplayNearestPoint(p);
      wheel = { k: 1 / d.scaleFactor };
      toOverlay('wheel', { s: 'open', x: p.x - d.bounds.x, y: p.y - d.bounds.y }, true, d);
    } else if (wheel) {
      toOverlay('wheel', m.s === 'move' ? { s: 'move', x: m.x * wheel.k, y: m.y * wheel.k } : m);
      if (m.s === 'close' || m.s === 'cancel') wheel = null;
    }
  } else if (m.e === 'chat') toggleChat();
  else if (m.e === 'rect') {
    sharedRect = m.min || m.w < 2 ? sharedRect : { x: m.x, y: m.y, width: m.w, height: m.h };
    if (ok(overlay) && overlay.isVisible()) toOverlay('box', overlayBox());
  } else if (m.e === 'fg') { const own = [win, overlay, chat].filter(ok).map(hwnd); if (!own.includes(m.hwnd) || m.hwnd === (ok(win) && hwnd(win))) lastFocus = m.hwnd; if (fgKnown) { fgKnown(); fgKnown = null; } }
  else if (m.e === 'pid') { const f = waiting.get('pid' + m.hwnd); if (f) { waiting.delete('pid' + m.hwnd); f(m.pid); } }
  else if (m.e === 'release') { if (m.id === 1) { released('talk'); act('mic', false); } else released(ORDER[m.id - 10]); }
}
function pidOf(h) {
  return new Promise(res => { if (!helper) { res(0); return; } waiting.set('pid' + h, res); tell('pid ' + h); setTimeout(() => { if (waiting.delete('pid' + h)) res(0); }, 800); });
}

// ---------------------------------------------------------------- shortcuts
const VK = { Space: 32, Tab: 9, Insert: 45, Delete: 46, Home: 36, End: 35, PageUp: 33, PageDown: 34, Up: 38, Down: 40, Left: 37, Right: 39, '`': 192, '-': 189, '=': 187, '[': 219, ']': 221, '\\': 220, ';': 186, "'": 222, ',': 188, '.': 190, '/': 191 };
function vkOf(acc) { const k = acc.split('+').pop(); if (/^[A-Z0-9]$/.test(k)) return k.charCodeAt(0); const f = /^F(\d+)$/.exec(k); return f ? 111 + Number(f[1]) : VK[k] || 0; }
// In Beam's own window the chat and the picture are right there, so use those
const KEYS = {
  chat: () => { if (inBeam() && !(ok(chat) && chat.isVisible())) act('chat'); else toggleChat(); },
  draw: () => {
    if (drawing) setDrawing(false);
    else if (inBeam()) act('draw');
    else if (!live.live) note('Start sharing first, then you can draw on your screen');
    else setDrawing(true);
  },
  mic: () => act('mic'), pause: () => act('pause'),
  talk: () => { if (live.mic) return; act('mic', true); tell(`release ${vkOf(S.keys.talk)} 1`); }
};
// Windows repeats a shortcut for as long as you hold it, which would switch things on, off and on again
const held = new Map(), ORDER = Object.keys(KEYS);
function firstPress(id, acc) {
  const again = held.has(id), vk = vkOf(acc);
  clearTimeout(held.get(id));
  held.set(id, setTimeout(() => held.delete(id), helper && vk ? 20000 : 900));
  if (!again && helper && vk && id !== 'talk') tell(`release ${vk} ${10 + ORDER.indexOf(id)}`);
  return !again;
}
function released(id) { clearTimeout(held.get(id)); held.delete(id); }
// Mouse and keys belong to other apps unless there's someone to react to
function syncInput() {
  const on = active();
  tell('wheel ' + trigger(S.wheel)); tell('chat ' + trigger(S.chatMouse)); tell(on ? 'on' : 'off');
  globalShortcut.unregisterAll();
  keyState = {};
  if (!on) return;
  for (const [id, fn] of Object.entries(KEYS)) {
    const acc = S.keys[id];
    if (!acc) continue;
    let done = false;
    try { done = globalShortcut.register(acc, () => { if (!firstPress(id, acc)) return; if (/Alt|Super/.test(acc)) tell('mask'); fn(); }); } catch { /* not a valid shortcut */ }
    if (!done) keyState[id] = 'taken';
  }
  if (drawing) globalShortcut.register('Escape', () => setDrawing(false));
  post(win, 'do', 'keys', keyState);
}

// ---------------------------------------------------------------- what happens in the room
let wasActive = false, liveKey = '', defs = [], awake = 0;
/** Which window is talking? Only one room at a time gets the overlay */
function onPage(w, name, d) {
  if (name === 'quit') { closeFor(w); return; }
  if (w === win) {
    if (name === 'state') mainState = d;
    if (name === 'awake') { if (d && !awake) awake = powerSaveBlocker.start('prevent-display-sleep'); else if (!d && awake) { powerSaveBlocker.stop(awake); awake = 0; } return; }
    if (ok(sharer) && name !== 'defs') return;
  } else if (name === 'state') {
    if (d && d.live) sharer = w; else { if (w === sharer) giveBack(); return; }
  } else if (w !== sharer) return;
  onEvent(name, d);
}
/** That window stopped sharing: back to our own room */
function giveBack() {
  sharer = null;
  setDrawing(false);
  onEvent('people', []);
  onEvent('state', mainState || { live: false, paused: false, viewers: 0, mic: false, name: '', shared: null });
  act('people');
}
// Beam's own windows stay out of the picture you share
function protect() { [win, ...viewers].filter(ok).forEach(w => w.setContentProtection(live.live && S.hideSelf)); }
function onEvent(name, d) {
  switch (name) {
    case 'state': {
      Object.assign(live, d);
      const s = live.shared, key = live.live ? [ok(sharer) ? sharer.id : 0, s && s.id].join() : '';
      if (key !== liveKey) {
        liveKey = key;
        tell('watch ' + (live.live && s && s.kind === 'window' ? s.hwnd : 0));
        sharedRect = null;
        if (!live.live) setDrawing(false);
        protect();
        if (live.live && !blocker) blocker = powerSaveBlocker.start('prevent-display-sleep'); else if (!live.live && blocker) { powerSaveBlocker.stop(blocker); blocker = 0; }
        boost(live.live);
        sleepCheck(); drawTray();
      }
      if (active() !== wasActive) { wasActive = active(); if (wasActive) { ensureOverlay(); ensureChat(); } syncInput(); }
      toOverlay('state', d, active() && !inBeam() && (S.hud !== 'off'));
      post(chat, 'ev', 'state', d);
      drawTray();
      break;
    }
    case 'people': people = d; toOverlay('people', d); post(chat, 'ev', 'people', d); break;
    case 'levels': if (!inBeam() || Object.keys(d).length === 0) toOverlay('levels', d, Object.keys(d).length > 0 && S.hud !== 'off'); break;
    case 'chat': post(chat, 'ev', 'chat', d); if (!inBeam()) toOverlay('chat', d, !d.sys && S.chat.toasts && d.from !== 'host'); break;
    case 'mrx': post(chat, 'ev', name, d); if (d.mine && !inBeam() && !(ok(chat) && chat.isVisible())) toOverlay(name, d, S.chat.toasts); break;
    case 'mseen': post(chat, 'ev', name, d); break;
    case 'react': if (!inBeam() || !d.self) toOverlay('react', d, !inBeam()); break;
    case 'ink': if (!inBeam()) { toOverlay('box', overlayBox()); toOverlay('ink', d, true); } break;
    case 'poll': case 'ready': post(chat, 'ev', name, d); if (!inBeam()) toOverlay(name, d, true); break;
    case 'screen': if (!inBeam()) note(`${d.name} is sharing their screen too`); break;
    case 'join': case 'knock':
      if (inBeam()) break;
      if (S.overlay) toOverlay(name, d, true);
      else { const n = new Notification({ title: `${d.name} ${name === 'join' ? 'joined' : 'wants to join'}`, body: name === 'join' ? 'Someone is watching with you' : 'Open Beam to let them in', silent: true }); n.on('click', showMain); n.show(); }
      break;
    case 'closing': if (!inBeam()) note(d.s ? `Beam closes in ${d.s > 50 ? 'a minute' : d.s + ' seconds'}. Open it to stay longer` : 'Beam stays open'); break;
    case 'leave': case 'ask': case 'count': if (!inBeam()) toOverlay(name, d, true); break;
    case 'typing': post(chat, 'ev', name, d); break;
    case 'defs': defs = Array.isArray(d) ? d : []; if (overlayReady) toOverlay('defs', defs); post(chat, 'ev', 'rdefs', defs); break;
  }
}
// A busy game can starve the encoder of processor time. Windows gives these a little more while you share.
function boost(on) {
  const p = on ? os.constants.priority.PRIORITY_ABOVE_NORMAL : os.constants.priority.PRIORITY_NORMAL;
  const pids = app.getAppMetrics().filter(m => m.type === 'GPU' || (m.type === 'Utility')).map(m => m.pid);
  if (ok(stage())) pids.push(stage().webContents.getOSProcessId());
  pids.push(process.pid);
  pids.forEach(id => { try { os.setPriority(id, p); } catch { /* it may just have closed */ } });
}

// ---------------------------------------------------------------- tray
const icon = f => nativeImage.createFromPath(path.join(UI, 'img', f));
let trayKey = '';
function drawTray() {
  if (!tray) return;
  const key = [live.live, live.paused, live.mic, live.viewers, S.overlay, ok(sharer) ? sharer.id : 0].join();
  if (key === trayKey) return;
  trayKey = key;
  tray.setImage(icon(live.live ? 'tray-live.png' : 'tray.png'));
  tray.setToolTip(live.live ? `Beam · ${live.paused ? 'paused' : 'sharing'} · ${live.viewers} watching` : 'Beam');
  [win, ...viewers].filter(ok).forEach(w => { const on = live.live && w === stage(); w.setOverlayIcon(on ? icon('dot.png') : null, on ? 'Sharing' : ''); });
  tray.setContextMenu(Menu.buildFromTemplate([
    { label: 'Open Beam', click: showMain },
    { type: 'separator' },
    live.live ? { label: 'Stop sharing', click: () => act('stop') } : { label: 'Start sharing…', click: () => { showMain(); act('start'); } },
    { label: live.paused ? 'Resume' : 'Pause', enabled: live.live, click: () => act('pause') },
    { label: 'Microphone', type: 'checkbox', checked: live.mic, enabled: active(), click: () => act('mic') },
    { label: 'Overlay', type: 'checkbox', checked: S.overlay, click: () => change({ overlay: !S.overlay }) },
    { type: 'separator' },
    { label: 'Quit Beam', click: quit }
  ]));
}
function quit() { quitting = true; app.quit(); }
/** A timer ran out in this window. Watching someone while people watch you: only that window goes */
function closeFor(w) { if (w !== win && mainState && (mainState.live || mainState.viewers > 0)) w.close(); else quit(); }

function change(p) {
  for (const [k, v] of Object.entries(p)) {
    if (!(k in DEFAULTS)) continue;
    const d = DEFAULTS[k];
    S[k] = d && typeof d === 'object' && !Array.isArray(d) && v && typeof v === 'object' ? { ...S[k], ...v } : v;
  }
  saveSettings();
  if ('hideSelf' in p) protect();
  if ('autostart' in p) app.setLoginItemSettings({ openAtLogin: !!S.autostart, args: ['--tray'] });
  if ('overlay' in p && !S.overlay && ok(overlay) && !drawing) overlay.hide();
  if ('wheel' in p || 'chatMouse' in p || 'keys' in p) syncInput();
  overlayConfig(); drawTray();
  post(win, 'do', 'app', S, keyState);
  return S;
}

// ---------------------------------------------------------------- messages from the pages
const from = (e, w) => ok(w) && e.sender === w.webContents;
ipcMain.on('ev', (e, name, d) => { const w = [win, ...viewers].find(x => from(e, x)); if (w) onPage(w, name, d); });
ipcMain.on('act', (e, name, ...a) => {
  if (!from(e, overlay) && !from(e, chat)) return;
  if (name === 'ready') {
    if (from(e, overlay)) { overlayReady = true; overlayConfig(); toOverlay('defs', defs); toOverlay('people', people); toOverlay('state', live); const q = queue; queue = []; q.forEach(x => toOverlay(...x)); } else { act('history'); post(chat, 'ev', 'people', people); post(chat, 'ev', 'state', live); }
  } else if (name === 'idle') { if (a[0] === seq && ok(overlay) && !drawing && !wheel) overlay.hide(); }
  else if (name === 'draw') setDrawing(a[0]);
  else if (name === 'close') closeChat();
  else if (name === 'pin') chatPinned = !!a[0];
  else if (name === 'seen') { if (powerMonitor.getSystemIdleState(3600) !== 'locked') act(name, ...a); } // nobody reads behind a locked screen
  else if (['react', 'say', 'mrx', 'typing', 'ink', 'vote', 'mic', 'pause'].includes(name)) act(name, ...a);
});
ipcMain.on('history', (e, list) => { if (from(e, stage())) post(chat, 'ev', 'history', list); });
ipcMain.handle('app', (e, name, a) => {
  switch (name) {
    case 'settings': return { S, keyState, displays: screen.getAllDisplays().map((d, i) => ({ id: String(d.id), name: `Screen ${i + 1} · ${d.size.width}×${d.size.height}` })), version: app.getVersion(), helper: !!helper };
    case 'set': return change(a || {});
    case 'link': return openLink(a);
    case 'paste': { const t = clipboard.readText().slice(0, 6000); return /[?&]w=[a-z0-9]{6,}|[#&]turn=/i.test(t) ? t : ''; }
    case 'copy': clipboard.writeText(String(a).slice(0, 4000)); return true;
    case 'pin': { const w = BrowserWindow.fromWebContents(e.sender); w.setAlwaysOnTop(!!a, 'floating'); return !!a; }
    case 'show': shell.showItemInFolder(String(a)); return true;
    case 'demo': demo(a); return true;
    case 'sources': return sources();
    case 'choose': choices.set(e.sender.id, a); return true;
  }
  return null;
});

// ---------------------------------------------------------------- capture
async function sources() {
  const own = new Set([win, overlay, chat, ...viewers].filter(ok).map(w => w.getMediaSourceId()));
  const list = await desktopCapturer.getSources({ types: ['screen', 'window'], thumbnailSize: { width: 384, height: 216 }, fetchWindowIcons: true });
  const all = screen.getAllDisplays();
  return list.filter(s => !own.has(s.id)).map(s => {
    const kind = s.id.startsWith('screen') ? 'screen' : 'window';
    const d = kind === 'screen' ? all.find(x => String(x.id) === s.display_id) || all[0] : null;
    return { id: s.id, kind, name: kind === 'screen' && all.length === 1 ? 'Your screen' : s.name, thumb: s.thumbnail.isEmpty() ? '' : s.thumbnail.toDataURL(), icon: s.appIcon && !s.appIcon.isEmpty() ? s.appIcon.toDataURL() : '', display: d ? String(d.id) : '', hwnd: kind === 'window' ? Number(s.id.split(':')[1]) : 0, size: d ? `${Math.round(d.size.width * d.scaleFactor)}×${Math.round(d.size.height * d.scaleFactor)}` : '' };
  });
}
async function onDisplayMedia(req, cb) {
  const w = [win, ...viewers].find(x => ok(x) && x.webContents.mainFrame === req.frame), c = w && choices.get(w.webContents.id);
  if (w) choices.delete(w.webContents.id);
  if (!c || !c.id) { cb(null); return; }
  const r = { video: { id: c.id, name: c.name || 'Screen' } };
  if (req.audioRequested && c.sound !== 'none') {
    let id = 'loopbackWithoutChrome'; // all the PC's sound except Beam's own, so friends don't hear themselves
    if (c.sound === 'app' && c.hwnd) { const pid = await pidOf(c.hwnd); if (pid) id = 'applicationLoopback:' + pid; }
    r.audio = id;
  }
  cb(r);
}

// ---------------------------------------------------------------- try-out buttons in the settings
function demo(what) {
  const e = ['❤️', '😂', '🔥', '🎉', '😮'][Math.floor(Math.random() * 5)];
  if (what === 'react') post(win, 'do', 'sample', e);
  else if (what === 'chat') toOverlay('chat', { id: 'd' + Date.now(), name: 'Maya', text: 'This is what a message looks like 👋', from: 'demo' }, true);
}
ipcMain.on('sample', (e, def) => { if (from(e, win)) toOverlay('react', { def, name: 'Maya' }, true); });

// ---------------------------------------------------------------- go
const MIME = { '.html': 'text/html; charset=utf-8', '.js': 'text/javascript; charset=utf-8', '.css': 'text/css; charset=utf-8', '.wasm': 'application/wasm', '.png': 'image/png', '.svg': 'image/svg+xml', '.ttf': 'font/ttf' };
const CSP = "default-src 'self'; script-src 'self' 'wasm-unsafe-eval'; worker-src 'self' blob:; style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; font-src 'self' https://fonts.gstatic.com; img-src 'self' data: blob:; media-src 'self' data: blob: https:; connect-src 'self' data: blob: https: wss: ws:; object-src 'none'; base-uri 'none'; frame-src 'none'";
async function serve(req) {
  const u = new URL(req.url);
  if (u.host !== 'app') return new Response('', { status: 404 });
  const rel = path.posix.normalize(decodeURIComponent(u.pathname)).replace(/^\/+/, '') || 'index.html';
  const own = rel.startsWith('_app/'), base = own ? UI : WEB, file = path.join(base, own ? rel.slice(5) : rel);
  if (!file.startsWith(base + path.sep)) return new Response('', { status: 403 });
  const type = MIME[path.extname(file).toLowerCase()];
  if (!type) return new Response('', { status: 404 });
  try {
    const body = await fs.promises.readFile(file);
    return new Response(body, { headers: { 'content-type': type, 'content-security-policy': CSP, 'cache-control': 'no-cache' } });
  } catch { return new Response('', { status: 404 }); }
}

app.on('second-instance', (_, argv) => { const l = argv.find(a => /^beamapp:\/\//i.test(a)); if (l) openLink(l); else showMain(); });
app.on('before-quit', () => { quitting = true; });
app.on('will-quit', () => { globalShortcut.unregisterAll(); if (helper) { helper.stdin.end(); helper = null; } });
app.on('window-all-closed', () => app.quit());

app.whenReady().then(() => {
  loadSettings();
  if (app.isPackaged) app.setAsDefaultProtocolClient('beamapp');
  protocol.handle('beam', serve);
  const ses = session.defaultSession;
  const allowed = ['media', 'display-capture', 'clipboard-sanitized-write', 'fullscreen', 'screen-wake-lock', 'pointerLock', 'speaker-selection'];
  ses.setPermissionRequestHandler((wc, p, cb, d) => cb(allowed.includes(p) && /^beam:\/\/app\//.test(d.requestingUrl || wc.getURL())));
  ses.setPermissionCheckHandler((wc, p, origin) => allowed.includes(p) && /^beam:\/\/app/.test(origin || ''));
  ses.setDisplayMediaRequestHandler((req, cb) => { onDisplayMedia(req, cb).catch(() => cb(null)); });
  // Snapshots go to Pictures\Beam
  ses.on('will-download', (e, item, wc) => {
    const name = path.basename(item.getFilename()), dir = path.join(app.getPath('pictures'), 'Beam');
    fs.mkdirSync(dir, { recursive: true });
    let file = path.join(dir, name);
    for (let i = 2; fs.existsSync(file); i++) file = path.join(dir, name.replace(/(\.\w+)$/, ` (${i})$1`));
    item.setSavePath(file);
    item.once('done', (_, st) => { if (!wc.isDestroyed()) wc.send('do', 'saved', st === 'completed' ? file : ''); });
  });
  startHelper();
  createMain();
  if (!HIDDEN) { tray = new Tray(icon('tray.png')); tray.on('click', showMain); drawTray(); }
  screen.on('display-metrics-changed', () => { overlayOn = null; if (ok(overlay) && overlay.isVisible()) place(sharedDisplay()); });
  screen.on('display-removed', () => { overlayOn = null; });
  const l = process.argv.find(a => /^beamapp:\/\//i.test(a));
  if (l) openLink(l);
  if (TEST) require(process.env.BEAM_TEST_FILE)({ get win() { return win; }, get overlay() { return overlay; }, get chat() { return chat; }, openViewer, openLink, change, tell, live, S: () => S, onHelper, get helper() { return helper; }, setDrawing, press: id => KEYS[id](), firstPress, note, toggleChat, fire: onEvent, get lastFocus() { return lastFocus; }, hwnd });
});
