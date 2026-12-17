import { $, toast, wsUrl, paintRange, segmented, PKT, INPUT_LEN, linkCode, hasTurn } from "./common.js";
import { TouchPad, readGamepad } from "./pad.js";
import { DrivePad, TiltSteering, TouchScreen, KeyMouse, bindTyping } from "./modes.js";
import { FastVideo, Clock, canFastVideo, canBoxVideo } from "./fast.js";
import { Relay, canUseRelay, randomId } from "./signal.js";
import { pairWithCode, readCode, canPair } from "./pair.js";
import { nameControls, applyLayout, editLayout } from "./layout.js";

// ---------------------------------------------------------------------------
// Preferences (stay on this phone)
// ---------------------------------------------------------------------------

const prefs = {
  name: "", quality: "auto", opacity: 70, size: 100, vibrate: true, hideControls: false, fill: false, sound: true,
  stats: "short", mode: "pad", steer: 90, tilt: false, mouseSpeed: 160, layout: {},
  ...JSON.parse(localStorage.getItem("couch.play") || "{}"),
};
const savePrefs = () => localStorage.setItem("couch.play", JSON.stringify(prefs));
let clientId = localStorage.getItem("couch.clientId");
if (!clientId) {
  clientId = Math.random().toString(36).slice(2) + Date.now().toString(36);
  localStorage.setItem("couch.clientId", clientId);
}

/** The part of a link that says which PC: r=<code>&n=<PC name>[&b=<relays>]. Takes a whole link, a
 *  message with a link in it, or just the code. Null if there's none. */
function readLink(text) {
  const part = text.match(/#(\S+)/)?.[1];
  if (part && new URLSearchParams(part).get("r")) return part;
  const code = (part || text).trim();
  return /^[\w-]{12,64}$/.test(code) ? `r=${code}` : null;
}

// Everything after # stays on the phone: it is never sent to GitHub or any server. It also stays in
// the address bar, so a bookmark, a copied address or a home-screen icon leads to the same PC.
const linked = readLink(location.hash);
const hash = new URLSearchParams(linked || "");
const saved = JSON.parse(localStorage.getItem("couch.room") || "null");
const room = hash.get("r")
  ? { secret: hash.get("r"), name: hash.get("n") || "", brokers: (hash.get("b") || "").split(",").filter(Boolean) }
  : saved;
if (linked) localStorage.setItem("couch.room", JSON.stringify(room));

// Opening another Couch link in this same tab only changes the part after #, which browsers
// don't treat as a new page. Reload so the new link is really used.
addEventListener("hashchange", () => {
  if (readLink(location.hash)) location.reload();
});

// Inside the Couch app for Android, which draws the video itself and keeps its own connection to
// the PC. This page then only does the controls and menus, on top of the video.
const inApp = typeof window.CouchApp === "object";
if (inApp) document.documentElement.classList.add("app");

const isIOS = /iPad|iPhone|iPod/.test(navigator.userAgent) || (navigator.platform === "MacIntel" && navigator.maxTouchPoints > 1);
const standalone = matchMedia("(display-mode: standalone), (display-mode: fullscreen)").matches || navigator.standalone;

function deviceName() {
  const ua = navigator.userAgent;
  if (/iPad/.test(ua) || (isIOS && !/iPhone/.test(ua))) return "iPad";
  if (/iPhone/.test(ua)) return "iPhone";
  if (/Android/.test(ua)) return /Mobile/.test(ua) ? "Android phone" : "Android tablet";
  if (/Windows/.test(ua)) return "Windows";
  if (/Mac/.test(ua)) return "Mac";
  return "Browser";
}

// ---------------------------------------------------------------------------
// Screens
// ---------------------------------------------------------------------------

let hostName = room?.name || "the PC";

function showMessage(title, text, retry = false) {
  leaveGame();
  $("#join").hidden = true;
  $("#message").hidden = false;
  $("#msgTitle").textContent = title;
  $("#msgText").textContent = text;
  $("#msgBtn").hidden = !retry;
}

function setStatus(text, tone = "pulse") {
  if (!text) { $("#status").hidden = true; return; }
  $("#status").hidden = false;
  $("#statusText").textContent = text;
  $("#statusDot").className = "dot " + tone;
}

$("#msgBtn").onclick = () => {
  $("#message").hidden = true;
  startGame();
};

$("#joinForm").onsubmit = (e) => {
  e.preventDefault();
  prefs.name = $("#name").value.trim();
  savePrefs();
  enterFullscreen();
  unlockAudio();
  startGame();
};

async function enterFullscreen() {
  if (inApp) return;               // the app is always full screen
  const el = document.documentElement;
  try {
    if (!document.fullscreenElement && el.requestFullscreen) await el.requestFullscreen({ navigationUI: "hide" });
    else if (el.webkitRequestFullscreen) el.webkitRequestFullscreen();
  } catch {}
  try { await screen.orientation?.lock?.("landscape"); } catch {}
}

function unlockAudio() {
  if (inApp) return;
  const a = $("#audio");
  a.muted = !prefs.sound;
  a.play().catch(() => {});
}

// Game sound on and off. In the app the PC then stops sending it; in a browser it's only muted.
function applySound() {
  $("#soundBtn").setAttribute("aria-pressed", String(prefs.sound));
  $("#soundBtn").setAttribute("aria-label", prefs.sound ? "Game sound on" : "Game sound off");
  if (inApp) {
    if (typeof CouchApp.sound === "function") CouchApp.sound(prefs.sound);
  } else {
    const a = $("#audio");
    a.muted = !prefs.sound;
    if (prefs.sound && a.srcObject && a.paused) a.play().catch(() => {});
  }
}
$("#soundBtn").onclick = () => {
  prefs.sound = !prefs.sound;
  savePrefs();
  applySound();
  toast(prefs.sound ? "Sound on" : "Sound off", 1500);
};
$("#soundBtn").setAttribute("aria-pressed", String(prefs.sound));

let wakeLock = null;
async function keepAwake() {
  try { wakeLock = await navigator.wakeLock?.request("screen"); } catch {}
}
document.addEventListener("visibilitychange", () => {
  if (document.visibilityState === "visible" && playing) keepAwake();
  if (document.visibilityState === "hidden") resetControls();
});

// ---------------------------------------------------------------------------
// Reaching the PC: straight to Couch on the same Wi-Fi, or through the relays
// ---------------------------------------------------------------------------

class LanRoute {
  constructor(onMessage) {
    this.onMessage = onMessage;
    this.retry = 0;
    this.closed = false;
    this.open();
  }
  open() {
    const ws = new WebSocket(wsUrl(`/ws/play?t=${encodeURIComponent(room.secret)}`));
    this.ws = ws;
    ws.onopen = () => { this.retry = 0; this.onMessage({ t: "route-up" }); };
    ws.onmessage = (e) => this.onMessage(JSON.parse(e.data));
    ws.onclose = () => {
      if (this.closed) return;
      this.onMessage({ t: "route-down" });
      setTimeout(() => this.open(), Math.min(5000, 500 * 2 ** this.retry++));
    };
  }
  send(msg) {
    if (this.ws?.readyState === WebSocket.OPEN) this.ws.send(JSON.stringify(msg));
  }
  close() {
    this.closed = true;
    this.ws?.close();
  }
}

class NetRoute {
  constructor(onMessage) {
    this.relay = new Relay({
      secret: room.secret, role: "phone", pid, brokers: room.brokers, onMessage,
      onStatus: (n) => onMessage({ t: n > 0 ? "route-up" : "route-down" }),
    });
    this.relay.start();
  }
  send(msg) { this.relay.send(msg); }
  close() { this.relay.stop(); }
}

async function servedByCouch() {
  try {
    const r = await fetch("local.json", { cache: "no-store" });
    return r.ok && (await r.json()).local === true;
  } catch {
    return false;
  }
}

// ---------------------------------------------------------------------------
// Game session
// ---------------------------------------------------------------------------

const pid = randomId(8);          // this page visit
let route = null;
let joined = false;
let joinTimer = null;
let pc = null;
let session = 0;
let input = null;
let ctrl = null;
let playing = false;
let pendingCandidates = [];
let iceServers = [];
let connectTimer = null;
let restartTimer = null;
let relaysUp = 0;
let failures = 0;

async function startGame() {
  playing = true;
  joined = false;
  failures = 0;
  document.body.classList.add("playing");
  $("#join").hidden = true;
  $("#message").hidden = true;
  $("#hud").hidden = false;
  showMode();
  keepAwake();
  setStatus(`Looking for ${hostName}`);
  if (inApp) { startInApp(); return; }

  const local = await servedByCouch();
  if (!local && !canUseRelay()) {
    showMessage("Open the secure link", "This page needs to be opened from its https:// address to reach the PC over the internet.");
    return;
  }
  route?.close();
  route = local ? new LanRoute(onHost) : new NetRoute(onHost);
  sendJoin();
}

function leaveGame() {
  if (playing) send({ t: "leave" });
  if (playing && inApp) { CouchApp.leave(); stopFindingPc(); }
  playing = false;
  clearInterval(joinTimer);
  clearTimeout(connectTimer);
  clearInterval(restartTimer);
  document.body.classList.remove("playing");
  closePc();
  setTimeout(() => { if (!playing) { route?.close(); route = null; } }, 300);
  $("#hud").hidden = true;
  showMode();
  setStatus("");
  closeSheet();
  wakeLock?.release?.().catch(() => {});
}

function send(msg) {
  route?.send({ ...msg, pid });
}

function sendJoin() {
  const join = () => send({ t: "join", name: prefs.name, clientId, device: deviceName(), box: canBoxVideo() });
  join();
  clearInterval(joinTimer);
  let tries = 0;
  joinTimer = setInterval(() => {
    if (!playing || joined) return clearInterval(joinTimer);
    tries++;
    join();
    if (tries < 2) return;
    // Two different problems: this phone is cut off, or the PC isn't answering.
    setStatus(relaysUp
      ? `${hostName} isn't answering. Check that Couch is open there and shows check code ${linkCode(room.secret)}.`
      : "This network is blocking Couch. Try mobile data instead of Wi-Fi, or the other way round.", "warn");
  }, 4000);
}

// Keeps our controller reserved while we wait for the PC to share its screen.
// Also sent while connecting, so a slow attempt doesn't make the PC forget us.
setInterval(() => { if (playing && joined && pc?.connectionState !== "connected") send({ t: "alive" }); }, 8000);
addEventListener("pagehide", () => { if (playing) send({ t: "leave" }); });

const ERRORS = {
  "bad-link": () => ["This link has expired", `Ask for a new link from ${hostName}.`],
  full: () => ["All controllers are taken", `${hostName} already has 4 players. Try again when someone leaves.`, true],
  kicked: () => ["You were removed", `${hostName} ended your session.`, true],
};

function onHost(m) {
  if (!playing) return;
  if (m.pid && m.pid !== pid) return;
  switch (m.t) {
    case "route-up":
      relaysUp = 1;
      if (!joined) sendJoin();
      break;
    case "route-down":
      relaysUp = 0;
      if (!pc || pc.connectionState !== "connected") setStatus("Reconnecting", "pulse");
      break;
    case "host-up":
      if (m.hostName) hostName = m.hostName;
      if (!joined || !pc || pc.connectionState !== "connected") { joined = false; sendJoin(); }
      break;
    case "host-down":
    case "offline":
      joined = false;
      closePc();
      setStatus(`${hostName} is offline. Waiting for it to come back.`, "warn");
      break;
    case "joined":
      if (m.hostName) hostName = m.hostName;
      iceServers = m.iceServers || [];
      if (!joined) {
        joined = true;
        clearInterval(joinTimer);
        if (!pc) setStatus(`Connecting to ${hostName}`);
      }
      break;
    case "error": {
      const [title, text, canRetry] = (ERRORS[m.code] || (() => ["Disconnected", "Something went wrong."]))();
      showMessage(title, text, canRetry);
      break;
    }
    case "signal":
      onSignal(m.data);
      break;
  }
}

async function onSignal(d) {
  if (!d) return;
  if (d.type === "status" && d.state === "waiting") {
    closePc();
    setStatus(`Waiting for ${hostName} to share the screen`, "warn");
    return;
  }
  if (d.type === "offer") {
    if (d.session === session && pc) return; // duplicate from another relay
    const early = pendingCandidates.filter((x) => x.s === d.session);
    closePc();
    pendingCandidates = early;
    session = d.session;
    const conn = pc = createPc(d.box);
    setStatus(`Connecting to ${hostName}`);
    connectTimer = setTimeout(() => { if (pc === conn && conn.connectionState !== "connected") connectionFailed(); }, CONNECT_TIMEOUT);
    try {
      await conn.setRemoteDescription({ type: "offer", sdp: d.sdp });
      if (pc !== conn) return; // replaced by a newer offer meanwhile
      // The PC's addresses usually land while the line above is still working, so
      // collect them only now. Without them this phone has nowhere to connect to.
      for (const x of pendingCandidates.splice(0)) {
        if (x.s === session) conn.addIceCandidate(x.c).catch(() => {});
      }
      await conn.setLocalDescription(await conn.createAnswer());
      if (pc !== conn) return;
      send({ t: "signal", data: { type: "answer", sdp: conn.localDescription.sdp, session } });
    } catch (err) {
      console.warn("offer", err);
      if (pc === conn) connectionFailed();
    }
    return;
  }
  if (d.type === "candidate") {
    if (d.session === session && pc?.remoteDescription) pc.addIceCandidate(d.candidate).catch(() => {});
    else if (d.session >= session) pendingCandidates.push({ s: d.session, c: d.candidate }); // offer still on its way
  }
}

const CONNECT_TIMEOUT = 12000;

function connectionFailed() {
  failures++;
  closePc();
  if (failures >= 3) {
    showMessage(
      "Couldn't connect to " + hostName,
      hasTurn(iceServers)
        ? "The PC answered, but the video couldn't get through, even with the relay. Check that the PC still has internet, or try another network."
        : "The PC answered, but this network blocks a direct path to it, which is common on mobile data. On the PC, open Mobile data on the Couch page and follow the steps there. Or use the PC's Wi-Fi.",
      true,
    );
    return;
  }
  setStatus("Reconnecting", "pulse");
  // Keep asking until a new offer arrives: one lost message must not strand us here.
  const restart = () => send({ t: "signal", data: { type: "restart" } });
  restart();
  restartTimer = setInterval(restart, 7000);
}

function createPc(boxMid) {
  const conn = new RTCPeerConnection({ iceServers, bundlePolicy: "max-bundle" });
  const mySession = session;
  conn.boxMid = boxMid;

  conn.ontrack = (e) => {
    if (boxMid != null && e.transceiver.mid === boxMid) { fast.attachBox(e.receiver, e.track); return; }
    // Show frames the moment they're decoded instead of buffering.
    try { e.receiver.jitterBufferTarget = 0; } catch {}
    try { e.receiver.playoutDelayHint = 0; } catch {}
    const stream = new MediaStream([e.track]);
    if (e.track.kind === "video") {
      const v = $("#video");
      v.srcObject = stream;
      v.play().catch(() => {});
      v.onplaying = () => setStatus("");
    } else {
      try { e.receiver.jitterBufferTarget = 20; } catch {}
      const a = $("#audio");
      a.srcObject = stream;
      a.muted = !prefs.sound;
      if (prefs.sound) a.play().catch(() => toast("Tap anywhere to turn on sound"));
    }
  };

  conn.ondatachannel = (e) => {
    const ch = e.channel;
    if (ch.label === "input") {
      ch.binaryType = "arraybuffer";
      ch.onmessage = onInputMessage;
      ch.onopen = () => { input = ch; sendState(); for (let i = 0; i < 5; i++) setTimeout(sendPing, i * 120); };
      ch.onclose = () => { if (input === ch) input = null; };
    } else if (ch.label === "ctrl") {
      ch.onmessage = (ev) => onCtrl(JSON.parse(ev.data));
      ch.onopen = () => { ctrl = ch; sendQuality(); tell({ type: "fast", can: canFastVideo() }); };
      ch.onclose = () => { if (ctrl === ch) ctrl = null; };
    } else if (ch.label === "video" && canFastVideo()) {
      fast.attach(ch);
    }
  };

  conn.onicecandidate = (e) => {
    if (e.candidate?.candidate) send({ t: "signal", data: { type: "candidate", candidate: e.candidate.toJSON(), session: mySession } });
  };

  conn.onconnectionstatechange = () => {
    if (conn !== pc) return;
    const s = conn.connectionState;
    if (s === "connected") {
      failures = 0;
      clearTimeout(connectTimer);
      $("#hudDot").className = "dot live";
      if ($("#video").readyState >= 2) setStatus("");
    } else if (s === "disconnected") {
      $("#hudDot").className = "dot warn";
      setStatus("Connection unstable", "warn");
    } else if (s === "failed") {
      $("#hudDot").className = "dot bad";
      connectionFailed();
    }
  };
  return conn;
}

function closePc() {
  clearTimeout(connectTimer);
  clearInterval(restartTimer);
  if (pc) {
    pc.ontrack = pc.onconnectionstatechange = null;
    pc.close();
  }
  pc = input = ctrl = null;
  pendingCandidates = [];
  pcAllowed = { on: false, touch: false };
  $("#modeNote").hidden = true;
  $("#hudDot").className = "dot";
  $("#video").srcObject = null;
  $("#audio").srcObject = null;
  prevStats = null;
  fast.stop();
  $("#picture").hidden = true;
  clock.reset();
}

let soundHintSaid = false;

function onCtrl(m) {
  if (m.type === "player") {
    if (m.hostName) hostName = m.hostName;
    toast([`You're player ${m.slot} on ${hostName}`, tapHint].filter(Boolean).join(". "), tapHint ? 6000 : undefined);
  } else if (m.type === "pc") {
    pcAllowed = { on: m.on === true, touch: m.touch === true };
    showMode();
    if (inApp && m.sound === false && prefs.sound && !soundHintSaid) {
      soundHintSaid = true;
      toast(`No game sound from ${hostName}. On the PC, share the screen again with system audio turned on.`, 6000);
    }
  } else if (m.type === "fast" && m.on === false) {
    fast.pause();
  } else if (m.type === "path") {
    stats.path = m.route === "Relayed" ? "Relay" : "Direct";
    $("#pathTip").hidden = m.route !== "Relayed";
  } else if (m.type === "rumble") {
    rumble(m.large / 255, m.small / 255);
  }
}

// ---------------------------------------------------------------------------
// Input
// ---------------------------------------------------------------------------

const buf = new ArrayBuffer(INPUT_LEN);
const view = new DataView(buf);
let seq = 0;
let touchState = { buttons: 0, lt: 0, rt: 0, lx: 0, ly: 0, rx: 0, ry: 0 };
let padState = null;

function merged() {
  if (!padState) return touchState;
  const t = touchState, g = padState;
  const pick = (a, b) => (Math.abs(a) >= Math.abs(b) ? a : b);
  const lt = Math.hypot(t.lx, t.ly) >= Math.hypot(g.lx, g.ly);
  const rt = Math.hypot(t.rx, t.ry) >= Math.hypot(g.rx, g.ry);
  return {
    buttons: t.buttons | g.buttons,
    lt: Math.max(t.lt, g.lt), rt: Math.max(t.rt, g.rt),
    lx: lt ? t.lx : g.lx, ly: lt ? t.ly : g.ly,
    rx: rt ? t.rx : g.rx, ry: rt ? t.ry : g.ry,
  };
}

function sendState() {
  if (!input || input.readyState !== "open") return;
  if (input.bufferedAmount > 512) return; // never queue stale input
  const s = merged();
  view.setUint8(0, PKT.STATE);
  view.setUint16(1, seq = (seq + 1) & 0xffff, true);
  view.setUint16(3, s.buttons, true);
  view.setUint8(5, s.lt);
  view.setUint8(6, s.rt);
  view.setInt16(7, s.lx, true);
  view.setInt16(9, s.ly, true);
  view.setInt16(11, s.rx, true);
  view.setInt16(13, s.ry, true);
  input.send(buf);
}
// Full state over and over, so a lost packet is corrected almost immediately.
setInterval(() => { if (!pcMode()) sendState(); }, 16);
setInterval(() => { if (pcMode()) { sendState(); sendPc(); } }, 33);

// Touch, keyboard and mouse. The PC ignores these unless its owner switched them on.
const pcMode = () => prefs.mode === "touch" || prefs.mode === "keys";
function sendPc() {
  if (!input || input.readyState !== "open" || input.bufferedAmount > 1024 || !pcAllowed.on) return;
  if (prefs.mode === "touch") input.send(touch.packet());
  else if (prefs.mode === "keys") input.send(keys.packet());
}

// Whichever picture is showing, for finding where a finger is on the PC's screen.
const picture = {
  get videoWidth() { return inApp ? appVideo.w : $("#picture").hidden ? $("#video").videoWidth : $("#picture").width; },
  get videoHeight() { return inApp ? appVideo.h : $("#picture").hidden ? $("#video").videoHeight : $("#picture").height; },
  getBoundingClientRect: () => (inApp ? new DOMRect(0, 0, innerWidth, innerHeight) : $("#video").getBoundingClientRect()),
};

const buzz = () => { if (prefs.vibrate) navigator.vibrate?.(8); };
const onPadState = (s) => { touchState = s; sendState(); };
const pad = new TouchPad($("#pad"), { onChange: onPadState, onPress: buzz });
const drive = new DrivePad($("#drive"), { onChange: onPadState, onPress: buzz });
const touch = new TouchScreen($("#touch"), { video: picture, isFill: () => prefs.fill, onChange: sendPc });
const keys = new KeyMouse($("#keys"), { onChange: sendPc, onPress: buzz });
const tilt = new TiltSteering((v) => drive.setTilt(v));

function resetControls() {
  pad.reset(); drive.reset(); touch.reset(); keys.reset();
  sendState();
  sendPc();
}

// ---------------------------------------------------------------------------
// Control modes
// ---------------------------------------------------------------------------

let pcAllowed = { on: false, touch: false };
let editingLayout = false;

/** Shows the controls for the chosen mode, or says why they can't be used. */
function showMode() {
  if (editingLayout) return;          // the layout editor shows what it edits
  const { mode } = prefs;
  const padsHidden = prefs.hideControls || controllerOn();
  const show = {
    pad: playing && mode === "pad" && !padsHidden,
    drive: playing && mode === "drive" && !padsHidden,
    touch: playing && mode === "touch" && pcAllowed.touch,
    keys: playing && mode === "keys" && pcAllowed.on,
  };
  for (const [id, on] of Object.entries(show)) $(`#${id}`).hidden = !on;
  keys.active = show.keys;
  if (!show.keys) $("#typebar").hidden = true;
  applyStats();
  const note = !playing || !ctrl || !pcMode() || show[mode] ? ""
    : !pcAllowed.on ? `This is switched off on ${hostName}. On the Couch page there, turn on "Touch, keyboard and mouse".`
    : `Touch needs the whole screen. On ${hostName}, click Change screen and pick Entire screen.`;
  $("#modeNote").hidden = !note;
  $("#modeNote").textContent = note;
  for (const c of [pad, drive, keys]) c.layout();
  if (show.drive && prefs.tilt) tilt.start(); else tilt.stop();
}

function setMode(mode) {
  resetControls();     // before switching, so nothing stays pressed on the PC
  prefs.mode = mode;
  savePrefs();
  markMode(mode);
  showMode();
}
const markMode = segmented($("#modes"), setMode);
if (!["pad", "drive", "touch", "keys"].includes(prefs.mode)) prefs.mode = "pad";
markMode(prefs.mode);

// Extra keys, and typing with the phone's own keyboard
const MORE = "Enter:Enter Backspace:⌫ Delete:Del AltLeft:Alt:s MetaLeft:Win CapsLock:Caps ArrowLeft:← ArrowUp:↑ ArrowDown:↓ ArrowRight:→ Digit5:5 Digit6:6 Digit7:7 Digit8:8 Digit9:9 Digit0:0 KeyB:B KeyI:I KeyJ:J KeyK:K KeyL:L KeyN:N KeyO:O KeyP:P KeyT:T KeyU:U KeyY:Y KeyZ:Z PageUp:PgUp PageDown:PgDn F1:F1 F2:F2 F3:F3 F4:F4 F5:F5 F6:F6 F7:F7 F8:F8 F9:F9 F10:F10 F11:F11 F12:F12";
for (const item of MORE.split(" ")) {
  const [code, label, sticky] = item.split(":");
  const el = document.createElement("div");
  el.className = "k";
  el.dataset.b = "";
  el.dataset.k = code;
  if (sticky) el.dataset.sticky = "";
  el.textContent = label;
  $("#morePanel").append(el);
}
const clearTyping = bindTyping($("#typeInput"), (text) => {
  if (ctrl?.readyState === "open") ctrl.send(JSON.stringify({ type: "text", text }));
});
$("#keys").addEventListener("act", (e) => {
  if (e.detail === "more") {
    $("#morePanel").hidden = !$("#morePanel").hidden;
    $("#moreKeys").classList.toggle("lock", !$("#morePanel").hidden);
    keys.layout();
  } else {
    clearTyping();
    $("#typebar").hidden = false;
    $("#typeInput").focus();
  }
});
$("#typeDone").onclick = () => { $("#typeInput").blur(); $("#typebar").hidden = true; };

// Physical controller connected to the phone. In a browser, the page reads it. In the app, the
// app reads it (Controller.java) and mixes it into what the page sends; the page only hears that
// one is there, to hide its own controls.
let gamepadSeen = false;
let appController = "";
const controllerOn = () => gamepadSeen || !!appController;
function controllerCame(was) {
  if (was === controllerOn()) return;
  showMode();
  if (!playing || pcMode()) return;
  if (controllerOn()) {
    if (!prefs.hideControls) toast("Controller connected. On-screen controls hidden.");
  } else {
    toast(prefs.hideControls ? "Controller disconnected." : "Controller disconnected. On-screen controls are back.");
  }
}
function pollGamepad() {
  const g = inApp ? null : readGamepad();
  if (g) {
    if (!gamepadSeen) {
      const was = controllerOn();
      gamepadSeen = true;
      controllerCame(was);
    }
    const prev = padState;
    padState = g.state;
    gamepad = g.pad;
    if (!prev || Object.keys(padState).some((k) => padState[k] !== prev[k])) sendState();
  } else if (gamepadSeen) {
    const was = controllerOn();
    gamepadSeen = false;
    padState = null;
    gamepad = null;
    controllerCame(was);
    sendState();
  }
  requestAnimationFrame(pollGamepad);
}
let gamepad = null;
addEventListener("gamepadconnected", () => {});
requestAnimationFrame(pollGamepad);

// Rumble: real controller if present, otherwise the phone's motor (Android).
let rumbleTimer = null;
function rumble(large, small) {
  const strength = Math.max(large, small * 0.7);
  if (inApp && appController && CouchApp.rumble) {
    CouchApp.rumble(large, small);
    return;
  }
  if (gamepad?.vibrationActuator) {
    gamepad.vibrationActuator.playEffect("dual-rumble", {
      duration: strength ? 1000 : 0, strongMagnitude: large, weakMagnitude: small,
    }).catch(() => {});
    return;
  }
  if (!prefs.vibrate || !navigator.vibrate) return;
  clearInterval(rumbleTimer);
  if (strength < 0.05) { navigator.vibrate(0); return; }
  const on = Math.round(20 + strength * 60), off = Math.round(60 - strength * 50);
  const pulse = () => navigator.vibrate(on);
  pulse();
  rumbleTimer = setInterval(pulse, on + off);
  setTimeout(() => clearInterval(rumbleTimer), 2000); // games refresh rumble while it's active
}

// ---------------------------------------------------------------------------
// Latency + stats
// ---------------------------------------------------------------------------

let pingId = 0;
let inputMs = null;
const ping = new ArrayBuffer(13);
const pingView = new DataView(ping);

function onInputMessage(e) {
  const v = new DataView(e.data);
  if (v.getUint8(0) !== PKT.PONG) return;
  const rtt = performance.now() - v.getFloat64(5, true);
  inputMs = inputMs == null ? rtt : inputMs * 0.7 + rtt * 0.3;
  if (v.byteLength >= 21) clock.add(rtt, v.getFloat64(13, true), performance.now());
}

setInterval(sendPing, 1000);
function sendPing() {
  if (inApp || !input || input.readyState !== "open") return;     // the app measures this itself
  pingView.setUint8(0, PKT.PING);
  pingView.setUint32(1, ++pingId, true);
  pingView.setFloat64(5, performance.now(), true);
  input.send(ping);
}

// Fast video: drawn on a canvas in front of the normal video, which stays as the fallback.
const clock = new Clock();
const tell = (msg) => { if (ctrl?.readyState === "open") ctrl.send(JSON.stringify(msg)); };
const fast = new FastVideo($("#picture"), {
  clock,
  onLive(on) {
    tell({ type: "fast", live: on });
    if (on) {
      $("#picture").hidden = false;
      setStatus("");
      return;
    }
    // Leave the last picture up until the normal video moves again.
    const done = () => { if (!fast.live) $("#picture").hidden = true; };
    $("#video").requestVideoFrameCallback?.(done);
    setTimeout(done, 1500);
  },
  onBroken: () => tell({ type: "fast", broken: true }),
  onLost: () => tell({ type: "fast", key: true }),
});

// How old the normal video's frames are. Browsers leave out the time the PC's browser took to
// capture the screen, so the real delay is higher.
let normalAge = [];
(function watchVideo() {
  const v = $("#video");
  const each = (_now, meta) => {
    if (meta.captureTime && !fast.live) normalAge.push(performance.now() - meta.captureTime);
    if (normalAge.length > 200) normalAge = [];
    v.requestVideoFrameCallback(each);
  };
  v.requestVideoFrameCallback?.(each);
})();

const stats = { path: "–" };
let prevStats = null;
let lastPoll = performance.now();

setInterval(async () => {
  if (!pc || pc.connectionState !== "connected") return;
  const r = await pc.getStats().catch(() => null);
  if (!r) return;
  let v = null;
  r.forEach((s) => { if (s.type === "inbound-rtp" && s.kind === "video" && s.mid !== pc.boxMid) v = s; });
  const now = performance.now();
  const seconds = (now - lastPoll) / 1000;
  lastPoll = now;
  stats.controls = inputMs;
  const f = fast.take();
  if (fast.live) {
    Object.assign(stats, {
      kind: "Fast", delay: f.total, pc: f.pc, travel: f.travel, phone: f.phone,
      fps: Math.round(f.frames / seconds), height: $("#picture").height, mbps: (f.bytes * 8) / seconds / 1e6,
    });
  } else if (v) {
    const p = prevStats || {};
    const per = (sum, count) => (v[count] - p[count] > 0 ? ((v[sum] - p[sum]) / (v[count] - p[count])) * 1000 : 0);
    const known = normalAge.filter((x) => x >= 0 && x < 5000);
    Object.assign(stats, {
      kind: "Standard", pc: null, travel: null,
      delay: known.length ? known.reduce((a, b) => a + b, 0) / known.length : null,
      phone: prevStats ? per("jitterBufferDelay", "jitterBufferEmittedCount") + per("totalDecodeTime", "framesDecoded") : null,
      fps: Math.round(v.framesPerSecond || 0), height: v.frameHeight,
      mbps: prevStats ? ((v.bytesReceived - p.bytesReceived) * 8) / (v.timestamp - p.timestamp) / 1000 : null,
    });
  }
  normalAge = [];
  prevStats = v;
  tell({ type: "latency", ms: Math.round(inputMs ?? 0), video: stats.delay, travel: fast.live ? f.travel : null });
  showStats();
}, 1000);

const ms = (n) => (n == null || !Number.isFinite(n) ? "– ms" : `${Math.round(n)} ms`);

// Moments the picture came late or stood still since joining, by where the time went.
const HITCH_NAMES = { network: "network", PC: "PC", phone: "phone", lost: "lost frame" };
function hitchText() {
  const parts = Object.entries(stats.hitches).filter(([, n]) => n > 0).map(([k, n]) => `${n} ${HITCH_NAMES[k] || k}`);
  if (!parts.length) return "none";
  const [kind, size] = stats.lastHitch || [];
  return parts.join(", ") + (kind ? `; last ${ms(size)}, ${HITCH_NAMES[kind] || kind}` : "");
}

function showStats() {
  const normal = stats.kind === "Standard";
  const delay = stats.delay == null ? "– ms" : normal ? `${Math.round(stats.delay)}+ ms` : ms(stats.delay);
  $("#hudPing").textContent = ms(stats.controls);
  $("#hudVideo").textContent = delay;
  $("#hudFps").textContent = `${stats.fps ?? "–"} fps`;
  const rows = [
    ["Controls", ms(stats.controls)], ["Video delay", delay], ["Frames", `${stats.fps ?? "–"} fps`],
    ["On the PC", ms(stats.pc)], ["Travel", ms(stats.travel)], ["On this phone", ms(stats.phone)],
    ["Picture", stats.height ? `${stats.height}p` : "–"], ["Data", stats.mbps == null ? "–" : `${stats.mbps.toFixed(1)} Mbps`],
    ["Video", `${stats.kind || "–"}, ${stats.path.toLowerCase()}`],
  ];
  if (stats.hitches) rows.push(["Hitches", hitchText()]);
  const html = rows.map(([k, x]) => `<div><dt>${k}</dt><dd>${x}</dd></div>`).join("");
  if (prefs.stats === "full") $("#hudFull").innerHTML = html;
  if ($("#sheet").hidden) return;
  $("#stats").innerHTML = html;
  $("#delayTip").textContent = !normal ? "Video delay runs from the PC's screen to this phone's."
    : !canFastVideo() ? "This browser can't play fast video. Open the Anywhere link in an up-to-date browser."
    : "Standard video. The real delay is higher, because the time the PC's browser takes to capture the screen can't be measured.";
}

function applyStats() {
  $("#hud").classList.toggle("no-stats", prefs.stats === "off");
  $("#hudFull").hidden = prefs.stats !== "full" || !playing;
  showStats();
}
const markStats = segmented($("#statsSeg"), (v) => { prefs.stats = v; savePrefs(); applyStats(); });
markStats(prefs.stats);
// ---------------------------------------------------------------------------
// Settings sheet
// ---------------------------------------------------------------------------

function openSheet() { $("#sheet").hidden = false; showStats(); $("#scrim").hidden = false; resetControls(); }
function closeSheet() { $("#sheet").hidden = true; $("#scrim").hidden = true; }
$("#hudPill").onclick = openSheet;
$("#sheetClose").onclick = closeSheet;
$("#scrim").onclick = closeSheet;

function sendQuality() {
  if (ctrl?.readyState === "open") ctrl.send(JSON.stringify({ type: "quality", value: prefs.quality }));
}
const setQuality = segmented($("#qualitySeg"), (v) => { prefs.quality = v; savePrefs(); sendQuality(); });
setQuality(prefs.quality);

const applyLook = () => {
  for (const p of document.querySelectorAll(".pad")) {
    p.style.setProperty("--opacity", prefs.opacity / 100);
    p.style.setProperty("--scale", prefs.size / 100);
  }
  requestAnimationFrame(() => { for (const c of [pad, drive, keys]) c.layout(); });
};

// Your own layout for each mode's controls (see layout.js).
const LAYOUT_MODES = ["pad", "drive", "keys"];
for (const id of LAYOUT_MODES) {
  nameControls($(`#${id}`));
  applyLayout($(`#${id}`), prefs.layout?.[id]);
}
// Every mode's layout can be changed from any mode, also while the controls are hidden (a
// controller connected, or keyboard and mouse switched off on the PC): they show while editing.
function openLayout() {
  if (!playing) { toast("Join a game first: the controls show up then."); return; }
  if (editingLayout) return;
  closeSheet();
  resetControls();
  editingLayout = true;
  $("#touch").hidden = $("#typebar").hidden = true;
  keys.active = false;
  const roots = Object.fromEntries(LAYOUT_MODES.map((id) => [id, $(`#${id}`)]));
  editLayout(roots, prefs.layout, LAYOUT_MODES.includes(prefs.mode) ? prefs.mode : "pad", {
    shield: $("#layShield"), bar: $("#layBar"), modes: $("#layModes"), hint: $("#layHint"), size: $("#laySize"),
    reset: $("#layReset"), cancel: $("#layCancel"), done: $("#layDone"), paint: paintRange,
    show(mode) {
      for (const id of LAYOUT_MODES) $(`#${id}`).hidden = id !== mode;
      for (const c of [pad, drive, keys]) c.layout();
    },
  }, (result) => {
    editingLayout = false;
    if (result) {
      prefs.layout = result;
      savePrefs();
      toast("Layout saved", 1500);
    }
    showMode();
    applyLook();          // the controls measure where they are again
  });
}
$("#layoutBtn").onclick = openLayout;
$("#layoutHud").onclick = openLayout;
for (const id of ["opacity", "size"]) {
  const el = $(`#${id}`);
  el.value = prefs[id];
  paintRange(el);
  el.oninput = () => { prefs[id] = +el.value; paintRange(el); applyLook(); savePrefs(); };
}
applyLook();

for (const [id, apply] of [["steer", (v) => { drive.lock = v; }], ["mouseSpeed", (v) => { keys.speed = v / 100; }]]) {
  const el = $(`#${id}`);
  el.value = prefs[id];
  paintRange(el);
  apply(prefs[id]);
  el.oninput = () => { prefs[id] = +el.value; paintRange(el); apply(prefs[id]); savePrefs(); };
}
$("#tilt").checked = prefs.tilt;
$("#tilt").onchange = async (e) => {
  prefs.tilt = e.target.checked;
  if (prefs.tilt && !(await tilt.start())) {
    prefs.tilt = e.target.checked = false;
    toast("This phone didn't allow tilt steering");
  }
  savePrefs();
  showMode();
};

if (!navigator.vibrate) $("#vibrateRow").hidden = true;
$("#vibrate").checked = prefs.vibrate;
$("#vibrate").onchange = (e) => { prefs.vibrate = e.target.checked; savePrefs(); };

$("#fill").checked = prefs.fill;
document.body.classList.toggle("fill", prefs.fill);
$("#fill").onchange = (e) => {
  prefs.fill = e.target.checked;
  savePrefs();
  document.body.classList.toggle("fill", prefs.fill);
  if (inApp) CouchApp.setFill(prefs.fill);
};

$("#hideCtl").checked = prefs.hideControls;
$("#hideCtl").onchange = (e) => {
  prefs.hideControls = e.target.checked;
  savePrefs();
  showMode();
};

$("#fsBtn").onclick = () => { enterFullscreen(); closeSheet(); };
$("#leaveBtn").onclick = () => {
  leaveGame();
  $("#join").hidden = false;
};

// Sound needs a tap on some phones.
document.addEventListener("pointerdown", () => {
  const a = $("#audio");
  if (a.srcObject && a.paused) a.play().catch(() => {});
}, { capture: true });


// ---------------------------------------------------------------------------
// In the Android app
// ---------------------------------------------------------------------------

const appVideo = { w: 0, h: 0 };
// Stand-ins for the WebRTC channels: the app sends these to the PC over its own connection.
const appInput = {
  readyState: "open",
  bufferedAmount: 0,
  send(buf) {
    let s = "";
    for (const x of new Uint8Array(buf)) s += String.fromCharCode(x);
    CouchApp.input(btoa(s));
  },
};
const appCtrl = { readyState: "open", send: (text) => CouchApp.ctrl(text) };

function startInApp() {
  if (CouchApp.controller) {
    const was = controllerOn();
    appController = CouchApp.controller() || "";
    controllerCame(was);
  }
  CouchApp.setFill(!!prefs.fill);
  CouchApp.connect(JSON.stringify({ secret: room.secret, name: prefs.name, clientId, device: deviceName() }));
  findPcForApp();
}

// On the same Wi-Fi the app finds the PC by itself. Over the internet, or when the router keeps
// devices apart, each side needs the other's addresses first: they go over the encrypted relays,
// through the PC's host page. Then both knock at once, which opens both routers, and if that can't
// work the app goes through the PC's TURN relay (Mobile data on the PC's Couch page).
let pcFinder = null;
let pcFinderTimer = null;
let pcAddresses = [];
let pcAnswered = false;
let appCands = null;     // {nonce, cands, relay}: where the PC can reach the app
let appVia = "Direct";
let appState = "";

function askWhere() {
  pcFinder?.send({ t: "app-where", pid, nonce: appCands?.nonce, cands: appCands?.cands || [] });
}

function findPcForApp() {
  if (pcFinder || !canUseRelay()) return;
  pcFinder = new NetRoute((m) => {
    if (m.pid && m.pid !== pid) return;
    if (m.t === "route-up" || m.t === "host-up") askWhere();
    if (m.t === "host-up" && m.hostName) hostName = m.hostName;
    if (m.t === "app-here") {
      const cands = Array.isArray(m.cands) ? m.cands
        : Array.isArray(m.ips) && Number.isInteger(m.port) ? m.ips.map((ip) => `${ip}:${m.port}`) : null;  // an older Couch
      if (!cands) return;
      pcAnswered = true;
      pcAddresses = cands.filter((c) => typeof c === "string").slice(0, 16);
      CouchApp.hint(JSON.stringify({
        cands: pcAddresses,
        iceServers: Array.isArray(m.iceServers) ? m.iceServers : [],
        knocked: Array.isArray(m.knocked) ? m.knocked.filter((c) => typeof c === "string").slice(0, 16) : [],
      }));
    }
  });
  pcFinderTimer = setInterval(askWhere, 3000);
}

function stopFindingPc() {
  clearInterval(pcFinderTimer);
  pcFinder?.close();
  pcFinder = null;
}

const APP_STATES = {
  looking: () => [`Looking for ${hostName}`, "pulse"],
  notfound: () => {
    if (!pcAnswered) return [`Can't reach ${hostName}. Check that Couch is running on the PC and shows check code ${linkCode(room.secret)}.`, "warn"];
    const relay = appCands?.relay || "none";
    if (relay === "none") return [`${hostName} answered, but the networks won't let the app through directly. On the PC's Couch page, open Mobile data and set up the free relay. Still trying.`, "warn"];
    if (relay.startsWith("failed")) return [`${hostName} answered, but the app can't get through, and the relay won't work (${relay.slice(8)}). Check the relay under Mobile data on the PC's Couch page. Still trying.`, "warn"];
    if (relay === "starting") return [`Reaching ${hostName} over the internet`, "pulse"];
    return [`${hostName} answered, but the app can't get through yet, not even through the relay. Still trying.`, "warn"];
  },
  lost: () => ["Reconnecting", "pulse"],
  paused: () => ["Paused", "warn"],
};

/** Messages from the app. */
window.couchApp = {
  on(e) {
    if (e.t === "stats") { appStats(e.stats); return; }
    if (e.t === "controller") {
      const was = controllerOn();
      appController = typeof e.name === "string" ? e.name : "";
      controllerCame(was);
      return;
    }
    if (e.t === "cands") {
      const fresh = e.nonce !== appCands?.nonce || JSON.stringify(e.cands) !== JSON.stringify(appCands?.cands);
      appCands = e;
      if (fresh) askWhere();      // the PC knocks back at once
      if (appState === "notfound") setStatus(...APP_STATES.notfound());
      return;
    }
    if (e.t === "scan") {
      $("#linkWait").textContent = "";
      $("#linkError").textContent = e.error || "";
      return;
    }
    if (!playing) return;
    if (e.t === "state") {
      appState = e.state;
      if (e.state === "live") {
        stopFindingPc();
        input = appInput;
        ctrl = appCtrl;
        $("#hudDot").className = "dot live";
        sendState();
        sendQuality();
        applySound();             // tells the PC whether to send sound
      } else if (e.state === "full") {
        showMessage(...ERRORS.full());
      } else if (APP_STATES[e.state]) {
        if (e.state === "paused") stopFindingPc(); else findPcForApp();
        input = ctrl = null;
        $("#hudDot").className = "dot warn";
        setStatus(...APP_STATES[e.state]());
      }
    } else if (e.t === "welcome") {
      if (e.hostName) hostName = e.hostName;
      appVia = e.via === "relay" ? "Relay" : "Direct";
      setStatus(`Connecting to ${hostName}`);
    } else if (e.t === "picture") {
      setStatus("");
    } else if (e.t === "size") {
      appVideo.w = e.w;
      appVideo.h = e.h;
    } else if (e.t === "ctrl") {
      onAppCtrl(e.msg);
    }
  },
  /** The phone's back button. False lets the app close. */
  back() {
    if (!$("#sheet").hidden) { closeSheet(); return true; }
    if (playing) { leaveGame(); $("#join").hidden = false; return true; }
    return false;
  },
};

function onAppCtrl(m) {
  if (m.type === "error" && m.code === "no-video") {
    setStatus(m.detail === "ffmpeg"
      ? `${hostName} can't make video for the app yet. On the PC, run winget install Gyan.FFmpeg, then restart Couch.`
      : `${hostName} couldn't start its video. Restart Couch on the PC.`, "warn");
  } else if (m.type === "error") {
    const [title, text, canRetry] = (ERRORS[m.code] || (() => ["Disconnected", "Something went wrong."]))();
    showMessage(title, text, canRetry);
  } else if (m.type === "offline") {
    setStatus(`${hostName} is offline. Waiting for it to come back.`, "warn");
  } else {
    onCtrl(m);
  }
}

function appStats(s) {
  Object.assign(stats, {
    kind: "App", path: appVia, delay: s.delay, pc: s.pc, travel: s.travel, phone: s.phone,
    fps: s.fps, height: s.height || null, mbps: s.mbps, controls: s.controls,
    hitches: s.hitches || null, lastHitch: s.lastHitch ? [s.lastHitch, s.lastHitchMs] : null,
  });
  inputMs = s.controls;
  showStats();
}

// ---------------------------------------------------------------------------
// Start
// ---------------------------------------------------------------------------

function askForLink() {
  $("#joinForm").hidden = true;
  $("#linkForm").hidden = false;
  $("#joinTitle").textContent = "Connect to your PC";
  $("#scanRow").hidden = !inApp;
  $("#linkGo").classList.toggle("primary", !inApp);
  $("#linkHint").textContent = inApp
    ? "Scan the QR code on the Couch page on your PC, or type the 6-digit code under it. You only do this once."
    : "Type the 6-digit code from the Couch page on your PC, or paste its link. You only do this once.";
}
$("#otherLink").onclick = () => { askForLink(); if (!inApp) $("#linkField").focus(); };
$("#scanBtn").onclick = () => { clearLinkNotes(); CouchApp.scan("camera"); };
$("#photoBtn").onclick = () => { clearLinkNotes(); CouchApp.scan("photo"); };

function clearLinkNotes() {
  $("#linkError").textContent = "";
  $("#linkWait").textContent = "";
}

function openLink(part) {
  if (location.hash === `#${part}`) location.reload();
  else location.hash = part;                 // reloads the page, see above
}

$("#linkForm").onsubmit = (e) => {
  e.preventDefault();
  const text = $("#linkField").value.trim();
  const part = readLink(text);
  if (part) { openLink(part); return; }
  const code = readCode(text);
  if (code) { joinWithCode(code); return; }
  const digits = text.replace(/[\s-]/g, "");
  $("#linkError").textContent = /^\d+$/.test(digits)
    ? "The code has 6 digits. It's under the QR code on the Couch page on your PC."
    : /^\w{4}$/.test(text) ? "That's the check code. Type the 6-digit code from the Couch page instead, or paste the link."
    : /^https?:|\w\.\w+\//.test(text) ? "That link is missing its code at the end. Press Copy link on the PC to get all of it."
    : "That isn't a Couch code or link. Look on the Couch page on your PC.";
};
$("#linkField").oninput = () => {
  $("#linkError").textContent = "";
  if (readCode($("#linkField").value)) $("#linkForm").requestSubmit();     // all 6 digits typed
};

let pairing = false;

/** Asks the PC with this code for its link, through the relays. The code never leaves the phone. */
async function joinWithCode(code) {
  if (pairing) return;
  clearLinkNotes();
  if (!canPair()) {
    $("#linkError").textContent = "Codes don't work on this page. Paste the link from the PC instead.";
    return;
  }
  pairing = true;
  const parts = $("#linkForm").querySelectorAll("input, button");
  parts.forEach((el) => { el.disabled = true; });
  $("#linkWait").textContent = "Asking your PC";
  try {
    const frag = await pairWithCode(code);
    $("#linkWait").textContent = "Found it. Connecting";
    openLink(frag);
  } catch (err) {
    $("#linkWait").textContent = "";
    $("#linkError").textContent = {
      wrong: "That code didn't work. Check the 6 digits under the QR code on the PC.",
      locked: "The PC stopped taking codes after too many wrong ones. On the PC, press New code.",
      offline: "Can't reach the internet. Check this phone's connection and try again.",
    }[err.message] || "No PC answered. Check that Couch is running on the PC with its page open.";
  } finally {
    pairing = false;
    parts.forEach((el) => { el.disabled = false; });
  }
}
$("#linkField").onpaste = () => setTimeout(() => { if (readLink($("#linkField").value)) $("#linkForm").requestSubmit(); });

let tapHint = "";          // full screen and sound only start after a tap

/** Opened from a link: go straight to the PC. */
function joinFromLink() {
  // Browsers may load a page before you look at it. Don't take a controller until you do.
  if (document.visibilityState !== "visible") {
    document.addEventListener("visibilitychange", joinFromLink, { once: true });
    return;
  }
  startGame();
  if (inApp) return;
  const canFill = document.fullscreenEnabled && !standalone;
  tapHint = canFill ? "Tap for full screen and sound" : "Tap for sound";
  const onTap = async () => {
    if (!playing) return;
    tapHint = "";
    unlockAudio();
    if (canFill) await enterFullscreen();
    if (!canFill || document.fullscreenElement) document.removeEventListener("pointerup", onTap, true);
  };
  document.addEventListener("pointerup", onTap, true);
}

if (!room?.secret) {
  askForLink();
} else {
  $("#name").value = prefs.name;
  $("#joinTitle").textContent = room.name ? `Play on ${room.name}` : "Play on your PC";
  $("#linkHint").textContent = `Check code ${linkCode(room.secret)}. The PC shows the same one.`;
  if (isIOS && !standalone) $("#iosHint").hidden = false;
  // A new link joins at once in a browser you've played in before. In the app (a scan, a code or
  // a link), and the first time anywhere, there's the name to fill in first: Join starts it.
  if (linked && !inApp && prefs.name) joinFromLink();
  else if (linked && !prefs.name) $("#name").focus();
}
