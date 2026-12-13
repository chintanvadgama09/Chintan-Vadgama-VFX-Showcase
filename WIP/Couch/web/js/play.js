import { $, toast, wsUrl, paintRange, segmented, PKT, INPUT_LEN } from "./common.js";
import { TouchPad, readGamepad } from "./pad.js";

// ---------------------------------------------------------------------------
// Preferences (stay on this phone)
// ---------------------------------------------------------------------------

const prefs = {
  name: "", quality: "auto", opacity: 70, size: 100, vibrate: true, hideControls: false, fill: false,
  ...JSON.parse(localStorage.getItem("couch.play") || "{}"),
};
const savePrefs = () => localStorage.setItem("couch.play", JSON.stringify(prefs));
let clientId = localStorage.getItem("couch.clientId");
if (!clientId) {
  clientId = Math.random().toString(36).slice(2) + Date.now().toString(36);
  localStorage.setItem("couch.clientId", clientId);
}

const token = (location.pathname.match(/^\/p\/([\w-]+)/) || [])[1];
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

let hostName = "the host";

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

$("#msgBtn").onclick = () => location.reload();

$("#joinForm").onsubmit = (e) => {
  e.preventDefault();
  prefs.name = $("#name").value.trim();
  savePrefs();
  enterFullscreen();
  unlockAudio();
  startGame();
};

async function enterFullscreen() {
  const el = document.documentElement;
  try {
    if (!document.fullscreenElement && el.requestFullscreen) await el.requestFullscreen({ navigationUI: "hide" });
    else if (el.webkitRequestFullscreen) el.webkitRequestFullscreen();
  } catch {}
  try { await screen.orientation?.lock?.("landscape"); } catch {}
}

function unlockAudio() {
  const a = $("#audio");
  a.muted = false;
  a.play().catch(() => {});
}

let wakeLock = null;
async function keepAwake() {
  try { wakeLock = await navigator.wakeLock?.request("screen"); } catch {}
}
document.addEventListener("visibilitychange", () => {
  if (document.visibilityState === "visible" && playing) keepAwake();
  if (document.visibilityState === "hidden") pad.reset();
});

// ---------------------------------------------------------------------------
// Game session
// ---------------------------------------------------------------------------

let ws = null;
let pc = null;
let session = 0;
let input = null;
let ctrl = null;
let playing = false;
let leaving = false;
let retry = 0;
let pendingCandidates = [];

function startGame() {
  playing = true;
  leaving = false;
  document.body.classList.add("playing");
  $("#join").hidden = true;
  $("#message").hidden = true;
  $("#pad").hidden = prefs.hideControls;
  $("#hud").hidden = false;
  pad.layout();
  keepAwake();
  setStatus("Connecting");
  connect();
}

function leaveGame() {
  playing = false;
  leaving = true;
  document.body.classList.remove("playing");
  closePc();
  ws?.close();
  ws = null;
  $("#pad").hidden = true;
  $("#hud").hidden = true;
  setStatus("");
  closeSheet();
  wakeLock?.release?.().catch(() => {});
}

function connect() {
  ws = new WebSocket(wsUrl(`/ws/play?t=${encodeURIComponent(token)}`));
  ws.onopen = () => {
    retry = 0;
    ws.send(JSON.stringify({ type: "join", name: prefs.name || "", clientId, device: deviceName() }));
  };
  ws.onmessage = (e) => onServer(JSON.parse(e.data));
  ws.onclose = () => {
    if (!playing || leaving) return;
    closePc();
    setStatus("Reconnecting", "pulse");
    const delay = Math.min(5000, 500 * 2 ** retry++);
    setTimeout(() => { if (playing && !leaving) connect(); }, delay);
  };
}

const ERRORS = {
  "bad-link": () => ["This link has expired", `Ask for a new link from ${hostName}.`],
  full: () => ["All controllers are taken", `${hostName} already has 4 players. Try again when someone leaves.`, true],
  kicked: () => ["You were removed", `${hostName} ended your session.`, true],
  replaced: () => ["Opened somewhere else", "This controller is now active in another tab or window."],
};

let iceServers = [];

function onServer(m) {
  switch (m.type) {
    case "joined":
      hostName = m.hostName;
      iceServers = m.iceServers || [];
      setStatus(m.hostOnline ? `Connecting to ${hostName}` : `${hostName} is offline. Waiting for it to come back.`, m.hostOnline ? "pulse" : "warn");
      break;
    case "host":
      if (!m.online) { closePc(); setStatus(`${hostName} is offline. Waiting for it to come back.`, "warn"); }
      else setStatus(`Connecting to ${hostName}`);
      break;
    case "error": {
      leaving = true;
      const [title, text, canRetry] = (ERRORS[m.code] || (() => ["Disconnected", "Something went wrong."]))();
      showMessage(title, text, canRetry);
      break;
    }
    case "signal":
      onSignal(m.data);
      break;
  }
}

function sendSignal(data) {
  if (ws?.readyState === WebSocket.OPEN) ws.send(JSON.stringify({ type: "signal", data }));
}

async function onSignal(d) {
  if (!d) return;
  if (d.type === "status" && d.state === "waiting") {
    closePc();
    setStatus(`Waiting for ${hostName} to share the screen`, "warn");
    return;
  }
  if (d.type === "offer") {
    closePc();
    session = d.session;
    pc = createPc();
    await pc.setRemoteDescription({ type: "offer", sdp: d.sdp });
    for (const c of pendingCandidates.splice(0)) pc.addIceCandidate(c).catch(() => {});
    const answer = await pc.createAnswer();
    await pc.setLocalDescription(answer);
    sendSignal({ type: "answer", sdp: pc.localDescription.sdp, session });
    return;
  }
  if (d.type === "candidate" && d.session === session) {
    if (pc?.remoteDescription) pc.addIceCandidate(d.candidate).catch(() => {});
    else pendingCandidates.push(d.candidate);
  }
}

function createPc() {
  const conn = new RTCPeerConnection({ iceServers, bundlePolicy: "max-bundle" });
  const mySession = session;

  conn.ontrack = (e) => {
    // Ask the browser to show frames the moment they're decoded instead of buffering.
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
      a.play().catch(() => toast("Tap anywhere to turn on sound"));
    }
  };

  conn.ondatachannel = (e) => {
    const ch = e.channel;
    if (ch.label === "input") {
      ch.binaryType = "arraybuffer";
      ch.onmessage = onInputMessage;
      ch.onopen = () => { input = ch; sendState(); };
      ch.onclose = () => { if (input === ch) input = null; };
    } else if (ch.label === "ctrl") {
      ch.onmessage = (ev) => onCtrl(JSON.parse(ev.data));
      ch.onopen = () => { ctrl = ch; sendQuality(); };
      ch.onclose = () => { if (ctrl === ch) ctrl = null; };
    }
  };

  conn.onicecandidate = (e) => {
    if (e.candidate?.candidate) sendSignal({ type: "candidate", candidate: e.candidate.toJSON(), session: mySession });
  };

  conn.onconnectionstatechange = () => {
    if (conn !== pc) return;
    const s = conn.connectionState;
    if (s === "connected") {
      $("#hudDot").className = "dot live";
      if ($("#video").readyState >= 2) setStatus("");
    } else if (s === "disconnected") {
      $("#hudDot").className = "dot warn";
      setStatus("Connection unstable", "warn");
    } else if (s === "failed") {
      $("#hudDot").className = "dot bad";
      setStatus("Reconnecting", "pulse");
      sendSignal({ type: "restart" });
    }
  };
  return conn;
}

function closePc() {
  if (pc) {
    pc.ontrack = pc.onconnectionstatechange = null;
    pc.close();
  }
  pc = input = ctrl = null;
  pendingCandidates = [];
  $("#video").srcObject = null;
  $("#audio").srcObject = null;
  prevStats = null;
}

function onCtrl(m) {
  if (m.type === "player") {
    if (m.hostName) hostName = m.hostName;
    toast(`You're player ${m.slot} on ${hostName}`);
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
// Full state every 33 ms, so a lost packet is corrected almost immediately.
setInterval(sendState, 33);

const pad = new TouchPad($("#pad"), {
  onChange: (s) => { touchState = s; sendState(); },
  onPress: () => { if (prefs.vibrate) navigator.vibrate?.(8); },
});

// Physical controller paired to the phone
let gamepadSeen = false;
function pollGamepad() {
  const g = readGamepad();
  if (g) {
    if (!gamepadSeen) {
      gamepadSeen = true;
      if (playing && !prefs.hideControls) {
        $("#pad").hidden = true;
        toast("Controller connected. On-screen controls hidden.");
      }
    }
    const prev = padState;
    padState = g.state;
    gamepad = g.pad;
    if (!prev || Object.keys(padState).some((k) => padState[k] !== prev[k])) sendState();
  } else if (gamepadSeen) {
    gamepadSeen = false;
    padState = null;
    gamepad = null;
    if (playing) $("#pad").hidden = prefs.hideControls;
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
}

setInterval(() => {
  if (!input || input.readyState !== "open") return;
  pingView.setUint8(0, PKT.PING);
  pingView.setUint32(1, ++pingId, true);
  pingView.setFloat64(5, performance.now(), true);
  input.send(ping);
}, 1000);

let prevStats = null;
setInterval(async () => {
  if (!pc || pc.connectionState !== "connected") return;
  const r = await pc.getStats().catch(() => null);
  if (!r) return;
  let v = null;
  r.forEach((s) => { if (s.type === "inbound-rtp" && s.kind === "video") v = s; });
  const ms = inputMs != null ? Math.round(inputMs) : null;
  $("#hudPing").textContent = ms != null ? `${ms} ms` : "– ms";
  $("#stInput").textContent = ms != null ? `${ms} ms` : "–";
  if (ms != null && ctrl?.readyState === "open") ctrl.send(JSON.stringify({ type: "latency", ms }));
  if (!v) return;
  const fps = Math.round(v.framesPerSecond || 0);
  $("#hudFps").textContent = `${fps} fps`;
  $("#stVideo").textContent = v.frameHeight ? `${v.frameHeight}p at ${fps}` : "–";
  if (prevStats) {
    const dt = (v.timestamp - prevStats.timestamp) / 1000;
    if (dt > 0) $("#stRate").textContent = `${(((v.bytesReceived - prevStats.bytesReceived) * 8) / dt / 1e6).toFixed(1)} Mbps`;
    const emitted = v.jitterBufferEmittedCount - prevStats.jitterBufferEmittedCount;
    if (emitted > 0) $("#stBuffer").textContent = `${Math.round(((v.jitterBufferDelay - prevStats.jitterBufferDelay) / emitted) * 1000)} ms`;
    const frames = v.framesDecoded - prevStats.framesDecoded;
    if (frames > 0) $("#stDecode").textContent = `${((v.totalDecodeTime - prevStats.totalDecodeTime) / frames * 1000).toFixed(1)} ms`;
  }
  const codec = v.codecId && r.get(v.codecId);
  if (codec) $("#stCodec").textContent = codec.mimeType.split("/")[1] + (v.powerEfficientDecoder ? " (hardware)" : "");
  prevStats = v;
}, 1000);

// ---------------------------------------------------------------------------
// Settings sheet
// ---------------------------------------------------------------------------

function openSheet() { $("#sheet").hidden = false; $("#scrim").hidden = false; pad.reset(); }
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
  const p = $("#pad");
  p.style.setProperty("--opacity", prefs.opacity / 100);
  p.style.setProperty("--scale", prefs.size / 100);
  requestAnimationFrame(() => pad.layout());
};
for (const id of ["opacity", "size"]) {
  const el = $(`#${id}`);
  el.value = prefs[id];
  paintRange(el);
  el.oninput = () => { prefs[id] = +el.value; paintRange(el); applyLook(); savePrefs(); };
}
applyLook();

if (!navigator.vibrate) $("#vibrateRow").hidden = true;
$("#vibrate").checked = prefs.vibrate;
$("#vibrate").onchange = (e) => { prefs.vibrate = e.target.checked; savePrefs(); };

$("#fill").checked = prefs.fill;
document.body.classList.toggle("fill", prefs.fill);
$("#fill").onchange = (e) => { prefs.fill = e.target.checked; savePrefs(); document.body.classList.toggle("fill", prefs.fill); };

$("#hideCtl").checked = prefs.hideControls;
$("#hideCtl").onchange = (e) => {
  prefs.hideControls = e.target.checked;
  savePrefs();
  if (playing) { $("#pad").hidden = prefs.hideControls || gamepadSeen; pad.layout(); }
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
// Start
// ---------------------------------------------------------------------------

if (!token) {
  showMessage("Ask for a link", "Open the link or scan the QR code shown on the PC running Couch.");
} else {
  $("#name").value = prefs.name;
  if (isIOS && !standalone) $("#iosHint").hidden = false;
  fetch("/api/public").then((r) => r.json()).then((d) => {
    hostName = d.hostName;
    $("#joinTitle").textContent = `Play on ${hostName}`;
  }).catch(() => {});
}
