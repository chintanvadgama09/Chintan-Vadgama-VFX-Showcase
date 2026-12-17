import { $, toast, wsUrl, paintRange, segmented, PKT, linkCode, hasTurn } from "/phone/js/common.js";
import { Relay, canUseRelay } from "/phone/js/signal.js";
import { PairHost, MAX_TRIES, canPair } from "/phone/js/pair.js";

// ---------------------------------------------------------------------------
// Settings
// ---------------------------------------------------------------------------

const DEFAULTS = { res: 1080, fps: 60, bitrate: 15, codec: "auto", audio: true, smooth: true, linkKind: "net", pc: false, fast: true, frameGen: false };
const settings = { ...DEFAULTS, ...JSON.parse(localStorage.getItem("couch.host") || "{}") };
const save = () => localStorage.setItem("couch.host", JSON.stringify(settings));

// What a phone can ask for. The host settings are always the ceiling.
const CLIENT_QUALITY = {
  auto: {},
  high: { h: 1080, fps: 60, mbps: 20 },
  medium: { h: 720, fps: 60, mbps: 8 },
  low: { h: 540, fps: 30, mbps: 3 },
};
// Through a far relay. Smaller frames keep the lag down.
const RELAY_QUALITY = { h: 720, fps: 60, mbps: 6 };

// ---------------------------------------------------------------------------
// State
// ---------------------------------------------------------------------------

let info = null;
let ws = null;
let replaced = false;
let relay = null;
let relaySecret = null;
let relayUp = 0;
let pairHost = null;              // answers phones that type this PC's 6-digit code
let videoTrack = null;
let audioTrack = null;
let videoStream = null;
let audioStream = null;
const peers = new Map();          // pid -> player
const pendingClaims = new Map();  // pid -> { m, route }
let appPlayers = [];              // players in the Android app, which talk to Couch directly
const appAsking = new Map();      // pid -> route: apps waiting for this PC's addresses

// ---------------------------------------------------------------------------
// Local server (controllers + same-Wi-Fi phones)
// ---------------------------------------------------------------------------

function connect() {
  ws = new WebSocket(wsUrl("/ws/host"));
  ws.binaryType = "arraybuffer";
  ws.onmessage = (e) => (typeof e.data === "string" ? onServer(JSON.parse(e.data)) : onFastFrame(e.data));
  ws.onclose = () => {
    if (replaced) return;
    setDriver(false, "Couch isn't running on this PC. Start it with start.bat.");
    setTimeout(connect, 1500);
  };
}

function send(msg) {
  if (ws?.readyState === WebSocket.OPEN) ws.send(JSON.stringify(msg));
}

function onServer(m) {
  switch (m.type) {
    case "hello":
      info = m;
      $("#pcName").textContent = m.hostName;
      document.title = `Couch — ${m.hostName}`;
      setDriver(m.driver.ok, m.driver.message);
      renderLinks();
      onIce(m);
      sendPcControl();
      showFast();
      fast.sent = "";
      updateFast();
      appSound.said = null;
      updateAppSound();
      startRelay(m.token);
      if (!pairHost && canPair()) {
        pairHost = new PairHost({
          brokers: m.brokers,
          state: () => info?.pair,
          onTry: (ok) => send({ type: "pair-try", ok }),
        }).start();
      }
      // Controllers were reset on the server; players re-claim theirs.
      for (const p of peers.values()) send({ type: "claim", pid: p.pid, clientId: p.clientId, name: p.name, device: p.device });
      break;
    case "replaced":
      replaced = true;
      relay?.stop();
      pairHost?.stop();
      pairHost = null;
      toast("Couch was opened in another tab. This one is now inactive.", 6000);
      break;
    case "pair":
      info.pair = m.pair;
      renderPair();
      break;
    case "ice":
      onIce(m);
      break;
    case "net":
      info.lanIps = m.lanIps; info.links = m.links; info.ipv6 = m.ipv6;
      showMobile();
      break;
    case "fast-state":
      onFastState(m);
      break;
    case "turn-failed":
      relayBusy(false);
      relayMessage(m.error, true);
      break;
    case "claimed": {
      const pend = pendingClaims.get(m.pid);
      pendingClaims.delete(m.pid);
      const existing = peers.get(m.pid);
      if (existing) { existing.slot = m.slot; renderPlayers(); break; }
      if (!pend) { send({ type: "release", slot: m.slot, grace: true }); break; }
      for (const other of peers.values()) {
        if (other.slot === m.slot) { closePeer(other); peers.delete(other.pid); }
      }
      const { m: j, route } = pend;
      const p = {
        pid: j.pid, route, slot: m.slot, clientId: j.clientId, name: (j.name || `Player ${m.slot}`).slice(0, 24),
        device: (j.device || "").slice(0, 24), quality: "auto", session: 0, pc: null, stats: null, canBox: j.box === true,
        lastSeen: Date.now(), fails: 0,
      };
      peers.set(p.pid, p);
      welcome(p);
      renderPlayers();
      break;
    }
    case "claim-failed": {
      const pend = pendingClaims.get(m.pid);
      pendingClaims.delete(m.pid);
      if (pend) toPhone(pend.route, m.pid, { t: "error", code: m.code });
      break;
    }
    case "lan":
      onPhone(m.msg, { kind: "lan", conn: m.conn });
      break;
    case "lan-close":
      for (const p of [...peers.values()]) if (p.route.kind === "lan" && p.route.conn === m.conn) lostPeer(p);
      break;
    case "app-here": {
      const r = appAsking.get(m.pid);
      appAsking.delete(m.pid);
      if (r) toPhone(r, m.pid, { t: "app-here", cands: m.cands, knocked: m.knocked, hostName: m.hostName, iceServers: m.iceServers });
      break;
    }
    case "app-players":
      if (JSON.stringify(m.players) !== JSON.stringify(appPlayers)) { appPlayers = m.players || []; renderPlayers(); }
      updateAppSound();
      break;
    case "rumble":
      for (const p of peers.values()) {
        if (p.slot === m.slot && p.ctrl?.readyState === "open") {
          p.ctrl.send(JSON.stringify({ type: "rumble", large: m.large, small: m.small }));
        }
      }
      break;
  }
}

function setDriver(ok, text) {
  $("#driverDot").className = "dot " + (ok ? "live" : "warn");
  $("#driverText").textContent = ok ? "Controllers ready" : "Controllers off";
  $("#driverPill").title = text;
}

// ---------------------------------------------------------------------------
// Internet relays (phones anywhere)
// ---------------------------------------------------------------------------

async function startRelay(secret) {
  if (relay && relaySecret === secret) return;
  relay?.stop();
  relay = null;
  relaySecret = secret;
  if (!canUseRelay()) { setNet(-1); return; }
  relayUp = 0;
  setNet(0);
  const r = new Relay({
    secret,
    role: "host",
    brokers: info?.brokers,
    onMessage: (m) => onPhone(m, { kind: "net" }),
    onStatus: (n) => {
      if (r !== relay) return;
      if (n > relayUp) r.send({ t: "host-up", hostName: info?.hostName }); // phones waiting for us re-join now
      relayUp = n;
      setNet(n);
    },
  });
  relay = r;
  await r.start();
}

function setNet(n) {
  const total = relay?.urls?.length || 3;
  $("#netDot").className = "dot " + (n > 0 ? "live" : n === 0 ? "warn" : "bad");
  $("#netText").textContent = n > 0 ? "Reachable anywhere" : n === 0 ? "Connecting to internet" : "Internet play off";
  $("#netPill").title = n >= 0 ? `Connected to ${Math.max(n, 0)} of ${total} relays` : "This browser can't use the relays";
  if (info) renderLinks();
}

// ---------------------------------------------------------------------------
// Phone messages (same shape from both routes)
// ---------------------------------------------------------------------------

function toPhone(route, pid, msg) {
  msg.pid = pid;
  if (route.kind === "lan") send({ type: "lan", conn: route.conn, msg });
  else relay?.send(msg, pid);
}
const toPeer = (p, msg) => toPhone(p.route, p.pid, msg);
const signal = (p, data) => toPeer(p, { t: "signal", data });

const joinedMsg = (p) => ({ t: "joined", slot: p.slot, hostName: info?.hostName, iceServers: info?.iceServers || [] });

function welcome(p) {
  toPeer(p, joinedMsg(p));
  if (videoTrack) startPeer(p);
  else signal(p, { type: "status", state: "waiting" });
}

function onPhone(m, route) {
  if (!m || typeof m.pid !== "string" || !m.t) return;
  const p = peers.get(m.pid);
  if (p) {
    p.lastSeen = Date.now();
    if (route.kind === "lan" || p.route.kind !== "lan") p.route = route;
  }
  switch (m.t) {
    case "join":
      if (p) {
        // A repeat (the phone didn't hear us yet). Answer again without starting over.
        p.canBox = m.box === true;
        toPeer(p, joinedMsg(p));
        if (!videoTrack) signal(p, { type: "status", state: "waiting" });
        else if (!p.pc || p.state === "failed") startPeer(p);
      } else if (!pendingClaims.has(m.pid)) {
        if (!ws || ws.readyState !== WebSocket.OPEN) return;
        pendingClaims.set(m.pid, { m, route });
        send({ type: "claim", pid: m.pid, clientId: String(m.clientId || m.pid).slice(0, 64), name: m.name, device: m.device });
      }
      break;
    case "alive":
      if (!p) askToRejoin(m.pid, route);
      break;
    case "signal":
      if (p) onPeerSignal(p, m.data);
      else if (m.data?.type === "restart") askToRejoin(m.pid, route);
      break;
    case "leave":
      if (p) lostPeer(p);
      break;
    case "app-where":
      // The Android app looks for this PC. Couch knocks toward the app's addresses, which opens
      // this PC's router to it, and answers with its own and the relay login. Only phones with the
      // link can ask: the relays carry it encrypted with it.
      if (!ws || ws.readyState !== WebSocket.OPEN) return;
      appAsking.set(m.pid, route);
      send({ type: "app-where", pid: m.pid, nonce: typeof m.nonce === "string" ? m.nonce : "",
        cands: Array.isArray(m.cands) ? m.cands.filter((c) => typeof c === "string").slice(0, 16) : [] });
      break;
  }
}

/** This page was reloaded or gave up on that phone, but the phone is still trying. */
function askToRejoin(pid, route) {
  if (!pendingClaims.has(pid)) toPhone(route, pid, { t: "host-up", hostName: info?.hostName });
}

function lostPeer(p) {
  closePeer(p);
  peers.delete(p.pid);
  send({ type: "release", slot: p.slot, grace: true });
  renderPlayers();
}

function kickPeer(p) {
  toPeer(p, { t: "error", code: "kicked" });
  if (p.route.kind === "lan") setTimeout(() => send({ type: "lan-close", conn: p.route.conn }), 300);
  closePeer(p);
  peers.delete(p.pid);
  send({ type: "release", slot: p.slot, grace: false });
  renderPlayers();
}

// Phones on the internet route can vanish without a goodbye.
setInterval(() => {
  const now = Date.now();
  for (const p of [...peers.values()]) {
    if (p.pc?.connectionState === "connected") p.lastSeen = now;
    else if (p.route.kind === "net" && now - p.lastSeen > 30000) lostPeer(p);
  }
}, 5000);

// ---------------------------------------------------------------------------
// Mobile data relay (TURN)
// ---------------------------------------------------------------------------

let relayTest = 0;

function relayMessage(text, bad = false) {
  $("#relayMsg").hidden = !text;
  $("#relayMsg").textContent = text || "";
  $("#relayMsg").classList.toggle("bad", bad);
}

/** The one-line summary: can phones on mobile data get through? */
function showMobile() {
  const r = info.relay;
  $("#v6State").textContent = info.ipv6 ? "available" : "not available";
  $("#v6Text").textContent = info.ipv6
    ? "This PC can be reached directly by phones whose mobile network also has IPv6. This is the fastest way, with nothing to set up."
    : "Your router isn't giving this PC an IPv6 address. Turn on IPv6 in the router's settings, or join the Wi-Fi of the router closest to your internet line. This changes by itself when it works.";
  const label = { off: "not set up", checking: "testing", ok: "working", bad: "not working" }[r.state] || "";
  $("#turnState").textContent = label;
  const [dot, text] = r.state === "ok" ? ["live", "Ready"]
    : info.ipv6 ? ["live", "Direct only"]
    : r.state === "checking" ? ["warn", "Testing"]
    : r.state === "bad" ? ["bad", "Not working"] : ["warn", "Needs setup"];
  $("#relayDot").className = "dot " + dot;
  $("#relayState").textContent = text;
  renderLinks();
}

const relayBusy = (on) => document.querySelectorAll("#relaySetup form button").forEach((b) => { b.disabled = on; });

async function onIce(m) {
  info.iceServers = m.iceServers;
  info.relay = m.relay;
  // Phones already waiting get the new servers too.
  for (const p of peers.values()) if (p.state !== "connected") toPeer(p, joinedMsg(p));
  const { status, error, saved } = m.relay;
  const run = ++relayTest;
  relayBusy(false);
  $("#relaySetup").hidden = status === "ready" || status === "checking";
  $("#relayRemove").hidden = !saved;
  m.relay.state = { off: "off", error: "bad" }[status] || "checking";
  relayMessage(status === "error" ? error : "", true);
  showMobile();
  if (status !== "ready") return;
  const ok = await testRelay(m.iceServers);
  if (run !== relayTest) return;
  info.relay.state = ok ? "ok" : "bad";
  relayMessage(ok ? "Phones on mobile data can connect now."
    : "This PC couldn't use the relay. Check the details (Remove relay lets you enter them again), and turn off any VPN.", !ok);
  showMobile();
}
/** Really reserves an address on the relay, so "Working" means it works. */
function testRelay(iceServers) {
  return new Promise((resolve) => {
    const pc = new RTCPeerConnection({ iceServers, iceTransportPolicy: "relay" });
    const done = (ok) => { clearTimeout(timer); pc.onicecandidate = null; pc.close(); resolve(ok); };
    const timer = setTimeout(() => done(false), 12000);
    pc.onicecandidate = (e) => { if (e.candidate?.type === "relay") done(true); };
    pc.createDataChannel("test");
    pc.setLocalDescription().catch(() => done(false));
  });
}

const setRelayKind = segmented($("#relayKind"), (v) => {
  $("#loginForm").hidden = v !== "login";
  $("#cfForm").hidden = v !== "cf";
  relayMessage("");
});
setRelayKind("login");

$("#loginForm").onsubmit = (e) => {
  e.preventDefault();
  relayBusy(true);
  relayMessage("Testing the relay");
  send({ type: "set-turn", server: $("#turnServer").value, username: $("#turnUser").value, password: $("#turnPass").value });
  $("#turnPass").value = "";
};
$("#cfForm").onsubmit = (e) => {
  e.preventDefault();
  relayBusy(true);
  relayMessage("Checking with Cloudflare");
  send({ type: "set-turn", keyId: $("#relayId").value, token: $("#relayToken").value });
  $("#relayToken").value = "";
};
$("#relayRemove").onclick = () => send({ type: "clear-turn" });

// ---------------------------------------------------------------------------
// Links + QR
// ---------------------------------------------------------------------------

function renderLinks() {
  const tabs = $("#linkTabs");
  const kinds = [...new Set(info.links.map((l) => l.kind))];
  if (!kinds.includes(settings.linkKind)) settings.linkKind = kinds[0];
  tabs.innerHTML = "";
  if (kinds.length > 1) {
    for (const k of kinds) {
      const b = document.createElement("button");
      b.dataset.value = k;
      b.textContent = info.links.find((l) => l.kind === k).label;
      b.setAttribute("aria-pressed", String(k === settings.linkKind));
      b.onclick = () => { settings.linkKind = k; save(); renderLinks(); };
      tabs.appendChild(b);
    }
  }
  const link = info.links.find((l) => l.kind === settings.linkKind);
  const missing = !link || link.missing;
  renderPair();
  $("#rotateBtn").hidden = link?.kind === "app";
  $("#qr").hidden = missing;
  $("#qrEmpty").hidden = !missing || !link;
  $(".link-row").hidden = missing;
  $("#copyBtn").hidden = missing;
  $("#shareBtn").hidden = missing || !navigator.share;
  if (missing) {
    $("#qr").removeAttribute("src");
    $("#linkNote").textContent = link ? "" : "No network found. Connect this PC to Wi-Fi or Ethernet.";
    return;
  }
  if (link.kind === "app") {
    $("#linkText").replaceChildren(link.url);
  } else {
    const [before, after] = link.url.split(info.token);
    const code = document.createElement("b");
    code.textContent = info.token;
    $("#linkText").replaceChildren(before, code, after ?? "");
  }
  $("#qr").src = `/qr.svg?u=${encodeURIComponent(link.url)}`;
  if (link.kind === "app") {
    $("#linkNote").textContent = link.url.startsWith("https:")
      ? "Installs Couch for Android: faster video than the browser, on any network. The download works "
        + "anywhere, so send this link to a friend. Android asks once to allow installs from the browser. Then open "
        + "Couch and scan the QR code on the Anywhere tab, or type the code below."
      : "Installs Couch for Android: faster video than the browser, on any network. This download works on this "
        + "Wi-Fi only, and not if the router keeps devices apart: then send the phone the file Couch.apk from the "
        + "app folder next to Couch, for example on WhatsApp. Android asks once to allow installs. Then open Couch "
        + "and scan the QR code on the Anywhere tab, or type the code below.";
    return;
  }
  if (link.kind === "net") {
    $("#linkNote").textContent = relayUp > 0
      ? info.relay?.state === "ok"
        ? "Works on mobile data and any Wi-Fi. Keep this tab open."
        : info.ipv6
          ? "Works on Wi-Fi and most mobile data. Keep this tab open."
          : "Works on most Wi-Fi. For mobile data, see Mobile data below."
      : "Waiting for an internet connection. Same-Wi-Fi play still works.";
  } else {
    $("#linkNote").textContent = "For phones on the same Wi-Fi as this PC. Works without internet.";
  }
  $("#linkNote").textContent += ` Check code ${linkCode(info.token)}: a phone with a different one has an old link.`;
}

/** The 6-digit code: phones type it instead of the link (in the app, or on the Anywhere page). */
function renderPair() {
  const p = info?.pair;
  const link = info?.links.find((l) => l.kind === settings.linkKind);
  const show = !!p && canPair() && !!link && !link.missing && (link.kind === "net" || link.kind === "app");
  $("#pairRow").hidden = !show;
  if (!show) return;
  $("#pairRow").classList.toggle("locked", p.locked);
  $("#pairLabel").textContent = p.locked
    ? `Codes are off: a wrong one was typed ${MAX_TRIES} times. Make a new one.`
    : link.kind === "app" ? "Then type this code in the app" : "Or type this code on the phone";
  $("#pairCode").hidden = p.locked;
  $("#pairCode").textContent = `${p.code.slice(0, 3)} ${p.code.slice(3)}`;
}

$("#pairNew").onclick = () => {
  send({ type: "pair-new" });
  toast("New code ready. The old one no longer works.");
};

$("#copyBtn").onclick = async () => {
  const link = info?.links.find((l) => l.kind === settings.linkKind);
  if (!link?.url) return;
  try {
    await navigator.clipboard.writeText(link.url);
    toast("Link copied. Send it to your phone or a friend.");
  } catch {
    toast(link.url, 6000);
  }
};
$("#shareBtn").onclick = () => {
  const link = info?.links.find((l) => l.kind === settings.linkKind);
  if (link?.url) navigator.share({ title: "Couch", text: `Play on ${info.hostName}`, url: link.url }).catch(() => {});
};

$("#rotateBtn").onclick = () => {
  send({ type: "rotate" });
  toast("New link and QR code ready. The old one no longer works.");
};

// ---------------------------------------------------------------------------
// Capture
// ---------------------------------------------------------------------------

function videoConstraints() {
  // While every player watches fast video, this capture only feeds the preview.
  const fps = fast.only ? 5 : settings.fps;
  const v = { frameRate: { ideal: fps, max: fps } };
  if (settings.res > 0) v.height = { max: settings.res };
  return v;
}

async function startCapture() {
  let stream;
  try {
    stream = await navigator.mediaDevices.getDisplayMedia({
      video: { ...videoConstraints(), displaySurface: "monitor" },
      audio: settings.audio
        ? { echoCancellation: false, noiseSuppression: false, autoGainControl: false, suppressLocalAudioPlayback: false }
        : false,
      systemAudio: settings.audio ? "include" : "exclude",
      selfBrowserSurface: "exclude",
      surfaceSwitching: "include",
      monitorTypeSurfaces: "include",
    });
  } catch (err) {
    if (err.name !== "NotAllowedError") toast(`Couldn't share the screen: ${err.message}`, 4000);
    return;
  }
  stopCapture(false);

  videoTrack = stream.getVideoTracks()[0];
  audioTrack = stream.getAudioTracks()[0] || null;
  videoTrack.contentHint = "motion";
  videoTrack.onended = () => stopCapture(true);
  // Separate streams on purpose: no lip-sync, so video never waits for audio.
  videoStream = new MediaStream([videoTrack]);
  audioStream = audioTrack ? new MediaStream([audioTrack]) : null;

  $("#previewVideo").srcObject = videoStream;
  $("#previewEmpty").hidden = true;
  $("#previewBar").hidden = false;
  if (settings.audio && !audioTrack) toast("No audio in this share. Pick Entire screen and turn on system audio.", 5000);
  fast.broken = false;
  updateLive();
  sendPcControl();
  for (const p of peers.values()) startPeer(p);
  updateFast();
  updateAppSound();
}

function stopCapture(notify) {
  if (!videoTrack) return;
  videoTrack.onended = null;
  videoTrack.stop();
  audioTrack?.stop();
  videoTrack = audioTrack = videoStream = audioStream = null;
  $("#previewVideo").srcObject = null;
  $("#previewEmpty").hidden = false;
  $("#previewBar").hidden = true;
  for (const p of peers.values()) {
    closePeer(p);
    if (notify) signal(p, { type: "status", state: "waiting" });
  }
  updateFast();
  updateAppSound();
  updateLive();
  renderPlayers();
}

// ---------------------------------------------------------------------------
// Game sound for the Android app. Browser players get it over WebRTC. The app gets it from Couch:
// Chrome encodes the shared screen's sound to Opus here, 10 ms a piece, and Couch sends it on.
// Only while an app player has sound on.
// ---------------------------------------------------------------------------

const appSound = { run: null, said: null };
const canEncodeSound = () => typeof AudioEncoder === "function" && typeof MediaStreamTrackProcessor === "function";

function updateAppSound() {
  const has = !!audioTrack && canEncodeSound();
  if (has !== appSound.said && ws?.readyState === WebSocket.OPEN) {
    appSound.said = has;
    send({ type: "app-sound", on: has });
  }
  const want = has && appPlayers.some((a) => a.sound !== false);
  if (!want) stopAppSound();
  else if (appSound.run?.track !== audioTrack) startAppSound(audioTrack);
}

function stopAppSound() {
  const run = appSound.run;
  if (!run) return;
  appSound.run = null;
  run.reader.cancel().catch(() => {});
  run.copy.stop();
  if (run.encoder.state !== "closed") run.encoder.close();
}

function startAppSound(track) {
  stopAppSound();
  const copy = track.clone();          // the browser players' WebRTC keeps the original
  const run = { track, copy, reader: new MediaStreamTrackProcessor({ track: copy }).readable.getReader(), channels: 2 };
  appSound.run = run;
  run.encoder = new AudioEncoder({
    output: (chunk) => {
      if (appSound.run !== run || ws?.readyState !== WebSocket.OPEN || ws.bufferedAmount > 32768) return;
      const out = new Uint8Array(4 + chunk.byteLength);
      out.set([0xff, 1, run.channels, 0]);
      chunk.copyTo(out.subarray(4));
      ws.send(out);
    },
    error: (err) => {
      console.warn("App sound stopped:", err);
      if (appSound.run === run) stopAppSound();
    },
  });
  (async () => {
    try {
      for (;;) {
        const { value, done } = await run.reader.read();
        if (done || appSound.run !== run) { value?.close(); return; }
        if (run.encoder.state === "unconfigured") {
          run.channels = Math.min(2, value.numberOfChannels);
          run.encoder.configure({
            codec: "opus", sampleRate: value.sampleRate, numberOfChannels: run.channels, bitrate: 128000,
            opus: { frameDuration: 10000, complexity: 5 },
          });
        }
        // More than 2 channels: Opus here takes stereo, so keep the first two.
        const data = value.numberOfChannels > 2 ? firstChannels(value, 2) : value;
        if (run.encoder.encodeQueueSize < 8) run.encoder.encode(data);    // never queue stale sound
        if (data !== value) data.close();
        value.close();
      }
    } catch (err) {
      if (appSound.run === run) { console.warn("App sound stopped:", err); stopAppSound(); }
    }
  })();
}

function firstChannels(a, n) {
  const frames = a.numberOfFrames;
  const buf = new Float32Array(frames * n);
  for (let c = 0; c < n; c++) a.copyTo(buf.subarray(c * frames, (c + 1) * frames), { planeIndex: c, format: "f32-planar" });
  return new AudioData({ format: "f32-planar", sampleRate: a.sampleRate, numberOfFrames: frames, numberOfChannels: n, timestamp: a.timestamp, data: buf });
}

$("#startBtn").onclick = startCapture;
$("#switchBtn").onclick = startCapture;
$("#stopBtn").onclick = () => stopCapture(true);

function updateLive() {
  $("#liveDot").className = "dot " + (videoTrack ? "live" : "");
  if (!videoTrack) { $("#liveText").textContent = "Not sharing"; return; }
  const s = videoTrack.getSettings();
  $("#liveText").textContent = `Live, ${s.height}p`;
  $("#previewMeta").textContent = `${s.width}×${s.height} at ${Math.round(s.frameRate || settings.fps)} fps` +
    (audioTrack ? ", with audio" : ", no audio");
}

async function applyCaptureSettings() {
  if (!videoTrack) return;
  try { await videoTrack.applyConstraints(videoConstraints()); } catch (err) { console.warn("applyConstraints", err); }
  updateLive();
  for (const p of peers.values()) applySender(p);
  updateFast();
}

// ---------------------------------------------------------------------------
// Touch, keyboard and mouse from phones (off unless switched on here)
// ---------------------------------------------------------------------------

/** Touch needs to know which monitor the player sees, so it only works with a whole screen. */
function pcControl() {
  const whole = videoTrack?.getSettings().displaySurface === "monitor";
  const id = /^screen:(\d+)/.exec(videoTrack?.label || "");
  return { on: settings.pc, touch: settings.pc && whole, screen: id ? +id[1] : null };
}

function tellPc(p) {
  const { on, touch } = pcControl();
  if (p.ctrl?.readyState === "open") p.ctrl.send(JSON.stringify({ type: "pc", on, touch }));
}

function sendPcControl() {
  send({ type: "pc", ...pcControl() });
  for (const p of peers.values()) tellPc(p);
}

// ---------------------------------------------------------------------------
// Fast video: server.py captures and encodes on the GPU, and we pass the frames on.
// Phones that can't use it (or are behind a relay) stay on the browser's video.
// ---------------------------------------------------------------------------

const fast = { on: false, sent: "", config: null, kbps: 0, top: 0, only: false, broken: false, holdUntil: 0, calm: 0, calmGoal: 20 };
const FAST_MIN_KBPS = 1500;
const PIECE = 16000;            // small enough that control messages slip in between

const qualityOf = (p) => (p.quality === "auto" && p.relayed ? RELAY_QUALITY : CLIENT_QUALITY[p.quality] || {});
const fastCeiling = (users) => Math.min(settings.bitrate, ...users.map((p) => qualityOf(p).mbps || 99)) * 1000;

// Two ways to send the frames. On the same network, a data channel: nothing is quicker. Over the
// internet, inside a normal video stream (see box-worker.js), which copes with lost packets.
const usesBox = (p) => !!p.box && (!p.sameNetwork || p.leftChannel);

/** Few bits spread over many pixels look worse than a smaller, clean picture. */
const heightFor = (kbps) => (kbps < 1800 ? 540 : kbps < 4000 ? 720 : 9999);

function canBeFast(p) {
  return settings.fast && info?.fast && !fast.broken && p.canFast && !p.fastFailed && p.relayed !== undefined
    && p.pc?.connectionState === "connected" && (p.box || (!p.relayed && p.video?.readyState === "open"))
    && videoTrack?.getSettings().displaySurface === "monitor";
}

function updateFast() {
  const users = [];
  for (const p of peers.values()) {
    const now = canBeFast(p);
    if (now) users.push(p);
    if (now === !!p.fast) continue;
    p.fast = now;
    p.waitKey = true;
    p.hasConfig = false;
    p.worstMs = 0;
    p.lagBase = null;
    p.fastSince = Date.now();
    activateBox(p);
    if (!now) {
      p.fastLive = false;
      if (p.ctrl?.readyState === "open") p.ctrl.send(JSON.stringify({ type: "fast", on: false }));
      applySender(p);
    }
  }
  if (users.length) {
    const top = fastCeiling(users);
    // Over the internet, start gently. It climbs by itself if there's room.
    if (!fast.on || top > fast.top) fast.kbps = Math.min(top, ...users.map((p) => (p.sameNetwork ? top : Math.max(FAST_MIN_KBPS, (roomFor(p) || 4000) * 0.6))));   // the first estimate is a guess
    fast.top = top;
    fast.kbps = Math.max(Math.min(fast.kbps, top), Math.min(FAST_MIN_KBPS, top));
    const limit = Math.min(settings.res || 9999, heightFor(fast.kbps), ...users.map((p) => qualityOf(p).h || 9999));
    const msg = JSON.stringify({
      type: "fast", on: true, screen: pcControl().screen, height: limit === 9999 ? 0 : limit,
      fps: Math.min(settings.fps, ...users.map((p) => qualityOf(p).fps || 999)), kbps: Math.round(fast.kbps),
    });
    if (msg !== fast.sent && ws?.readyState === WebSocket.OPEN) { fast.sent = msg; ws.send(msg); }
    fast.on = true;
  } else if (fast.on) {
    fast.on = false;
    fast.sent = "";
    fast.config = null;
    send({ type: "fast", on: false });
  }
  restCapture();
}

/** The browser's own capture costs time the game could use, so slow it down when nobody needs it. */
function restCapture() {
  const here = [...peers.values()].filter((p) => p.pc);
  const only = here.length > 0 && here.every((p) => p.fastLive);
  if (only === fast.only) return;
  fast.only = only;
  videoTrack?.applyConstraints(videoConstraints()).catch(() => {});
}

function onFastFrame(buf) {
  const data = new Uint8Array(buf);
  const kind = data[0];         // 0 decoder setup, 1 full picture, 2 change since the last one
  if (kind === 0) fast.config = data;
  let tick = false;
  for (const p of peers.values()) {
    if (!p.fast) continue;
    if (usesBox(p)) {
      if (Date.now() < (p.skipUntil || 0)) { p.waitKey = true; continue; }
      if (kind === 0) { p.waitKey = true; continue; }
      if (p.waitKey && (kind !== 1 || !fast.config)) continue;
      p.waitKey = false;
      // The setup goes along with every full picture, in case the first one got lost.
      if (kind === 1) boxUp(p, fast.config);
      boxUp(p, data);
      tick = true;
      continue;
    }
    if (p.video?.readyState !== "open") continue;
    if (kind === 0) { p.hasConfig = false; p.waitKey = true; continue; }
    const queuedMs = (p.video.bufferedAmount * 8) / fast.kbps;
    p.worstMs = Math.max(p.worstMs || 0, queuedMs);
    if (queuedMs > 400) { p.waitKey = true; continue; }   // hopelessly behind: skip ahead
    if (p.waitKey) {
      if (kind !== 1 || !fast.config) continue;
      if (!p.hasConfig) { sendPieces(p, fast.config); p.hasConfig = true; }
      p.waitKey = false;
    }
    sendPieces(p, data);
  }
  if (tick) dummyFrame();
}

// -- the video stream that carries our frames -------------------------------

const canBox = "MediaStreamTrackGenerator" in window && "RTCRtpScriptTransform" in window;
let dummyTrack = null, dummyWriter = null;
const dummyPixels = new Uint8Array(64 * 64 * 4).fill(80);

/** Every dummy picture that gets encoded takes our waiting frames along. */
function dummyFrame() {
  const f = new VideoFrame(dummyPixels, { format: "RGBA", codedWidth: 64, codedHeight: 64, timestamp: Math.round(performance.now() * 1000) });
  dummyWriter.write(f).catch(() => f.close());
}

function addBox(p, pc) {
  p.box = null;
  if (!canBox || !p.canBox) return;
  try {
    if (!dummyTrack || dummyTrack.readyState === "ended") {
      dummyTrack = new MediaStreamTrackGenerator({ kind: "video" });
      dummyWriter = dummyTrack.writable.getWriter();
    }
    const tx = pc.addTransceiver(dummyTrack, { direction: "sendonly", sendEncodings: [{ active: false, maxBitrate: 40_000_000 }] });
    const codecs = RTCRtpSender.getCapabilities("video").codecs;
    // VP8, because its packets may hold anything. The frames inside are still H.264.
    tx.setCodecPreferences([...codecs.filter((c) => c.mimeType === "video/VP8"), ...codecs.filter((c) => /\/(rtx|red|ulpfec)$/.test(c.mimeType))]);
    const worker = new Worker("/phone/js/box-worker.js");
    worker.onmessage = () => { p.waitKey = true; };
    tx.sender.transform = new RTCRtpScriptTransform(worker, { side: "pack" });
    p.box = { tx, worker, seq: 0 };
  } catch (err) { console.warn("box", err); }
}

function boxUp(p, data) {
  const out = new Uint8Array(data.length + 4);
  new DataView(out.buffer).setUint32(0, ++p.box.seq);
  out.set(data, 4);
  p.fastBytes = (p.fastBytes || 0) + out.length;
  p.box.worker.postMessage(out.buffer, [out.buffer]);
}

async function activateBox(p) {
  if (!p.box || p.state !== "connected") return;
  const { sender } = p.box.tx;
  const params = sender.getParameters();
  if (!params.encodings?.length) return;
  params.encodings[0].active = !!p.fast && usesBox(p);
  params.encodings[0].maxBitrate = 40_000_000;
  params.encodings[0].priority = params.encodings[0].networkPriority = "high";
  params.degradationPreference = "maintain-framerate";
  await sender.setParameters(params).catch((err) => console.warn("box", err));
}

/** What this player's connection can take right now, in kbps, with some room to breathe. */
const roomFor = (p) => (p.roomKbps ? Math.max(FAST_MIN_KBPS, Math.min(p.cap || Infinity, p.roomKbps * 0.75 - 160)) : null);

function sendPieces(p, data) {
  p.fastBytes = (p.fastBytes || 0) + data.length;
  try {
    for (let at = 0; at < data.length; at += PIECE) {
      const part = data.subarray(at, at + PIECE);
      const out = new Uint8Array(part.length + 1);
      out[0] = (at === 0 ? 1 : 0) | (at + PIECE >= data.length ? 2 : 0);
      out.set(part, 1);
      p.video.send(out);
    }
  } catch { p.waitKey = true; }
}

function onFastState(m) {
  fast.state = m;
  if (m.ok && m.wgcOk === false && settings.frameGen && info?.frameGen) {
    $("#frameGenHint").textContent = "Windows Graphics Capture didn't start on this PC, so the usual capture is in use.";
  }
  if (m.ok) return;
  console.warn("fast video", m.error);
  fast.broken = true;
  fast.sent = "";
  updateFast();
  toast("Fast video isn't working on this PC right now. Using standard video.", 5000);
}

// Once a second: lower the bitrate when frames pile up on the way, raise it when all is calm.
setInterval(() => {
  const users = [...peers.values()].filter((p) => p.fast);
  if (!users.length) return;
  const now = Date.now();
  let jam = null;
  for (const p of users) {
    if (!p.fastLive && now - p.fastSince > 12000) {      // it isn't getting through
      p.fastFailed = true;
      setTimeout(() => { p.fastFailed = false; updateFast(); }, 30000);
      updateFast();
      return;
    }
    if (p.travelMs != null) {
      // The quickest trip so far is this network's normal. Let it drift up slowly.
      p.lagBase = Math.min(p.lagBase == null ? Infinity : p.lagBase + 0.5, p.travelMs, p.rttMin ? p.rttMin / 2 + 20 : Infinity);
    }
    const behind = p.travelMs != null ? p.travelMs - p.lagBase : 0;
    const late = behind > 70;
    p.jams = p.worstMs > 90 || late ? (p.jams || 0) + 1 : 0;
    p.worstMs = 0;
    p.travelMs = null;
    if (p.cap) p.cap *= 1.02;
    if (behind > 300 && usesBox(p) && now > (p.skipHold || 0)) {
      // Far behind. Let what's on its way arrive, then carry on with a fresh picture.
      const rest = Math.min(900, behind);
      p.skipUntil = now + rest;
      p.skipHold = now + 5000;
      p.cap = Math.max(FAST_MIN_KBPS, fast.kbps * 0.6);
      p.capHold = now + 5000;
      p.jams = 0;
      setTimeout(() => send({ type: "fast-key" }), rest);
      continue;
    }
    if (p.jams < 2) continue;
    if (!usesBox(p)) jam = p;
    else if (now > (p.capHold || 0)) {
      // WebRTC's estimate leaves out some of its own repair data, so the delay has a say too.
      p.cap = Math.max(FAST_MIN_KBPS, fast.kbps * 0.7);
      p.capHold = now + 5000;
    }
  }
  if (jam?.box && now >= fast.holdUntil && fast.kbps < 8000) {
    // Lowering the bitrate didn't help enough: poor Wi-Fi. The other way of sending handles that
    // better. It starts low, because nothing is known about that path yet.
    jam.leftChannel = true;
    jam.jams = 0;
    jam.waitKey = true;
    activateBox(jam);
    fast.kbps = Math.min(fast.kbps, 2500);
    fast.holdUntil = now + 4000;
    fast.sent = "";
    updateFast();
    return;
  }
  if (now < fast.holdUntil) return;
  const boxed = users.filter(usesBox);
  if (boxed.length) {
    // Every change restarts the encoder, so only follow real differences: down at once, up calmly.
    const goal = Math.min(fastCeiling(users), ...boxed.map((p) => roomFor(p) || fast.kbps));
    const up = goal > fast.kbps * 1.35 || (goal > fast.kbps * 1.05 && goal === fastCeiling(users));
    if (goal < fast.kbps * 0.85 || (up && ++fast.calm >= 4)) {
      fast.kbps = goal;
      fast.calm = 0;
      fast.holdUntil = now + 2500;
      updateFast();
    } else if (!up) fast.calm = 0;
    return;
  }
  if (jam) {
    fast.calm = 0;
    fast.calmGoal = Math.min(180, fast.calmGoal * 2);
    fast.holdUntil = now + 4000;
    if (fast.kbps <= FAST_MIN_KBPS) { jam.fastFailed = true; }   // the browser's video copes better here
    else fast.kbps = Math.max(FAST_MIN_KBPS, fast.kbps * 0.65);
    updateFast();
  } else if (++fast.calm >= fast.calmGoal && fast.kbps < fastCeiling(users)) {
    fast.calm = 0;
    fast.kbps *= 1.35;
    updateFast();
  }
}, 1000);

function showFast() {
  $("#fast").disabled = !info.fast;
  $("#fast").checked = settings.fast && info.fast;
  if (!info.fast) $("#fastHint").textContent = "Needs FFmpeg. Run this once, then restart Couch: winget install Gyan.FFmpeg";
  $("#frameGen").disabled = !info.frameGen;
  $("#frameGen").checked = settings.frameGen && !!info.frameGen;
  if (info.fast && !info.frameGen) {
    $("#frameGenHint").textContent = "Needs FFmpeg 8 or newer. Run this once, then restart Couch: winget upgrade Gyan.FFmpeg";
  }
  send({ type: "capture", frameGen: settings.frameGen && !!info.frameGen });
}
$("#fast").onchange = () => { settings.fast = $("#fast").checked; fast.broken = false; save(); updateFast(); };
$("#frameGen").onchange = () => {
  settings.frameGen = $("#frameGen").checked;
  save();
  send({ type: "capture", frameGen: settings.frameGen });
};

// ---------------------------------------------------------------------------
// WebRTC
// ---------------------------------------------------------------------------

function codecPreferences() {
  const caps = RTCRtpSender.getCapabilities?.("video")?.codecs || [];
  const want = settings.codec === "auto" ? ["video/H264", "video/VP8", "video/VP9", "video/AV1"] : [settings.codec];
  const first = want.flatMap((mime) => caps.filter((c) => c.mimeType.toLowerCase() === mime.toLowerCase()));
  return [...first, ...caps.filter((c) => !first.includes(c))];
}

/** Chrome hides this PC's addresses behind random .local names, which a phone on another
 *  network can't look up. The server knows the real ones (including public IPv6), so we
 *  offer those as well. */
function expandCandidate(c) {
  const parts = c.candidate.split(" ");
  if (parts.length < 8 || !parts[4]?.endsWith(".local") || !info?.lanIps?.length) return [c];
  return [
    ...info.lanIps.map((ip) => {
      const q = [...parts];
      q[4] = ip;
      return { ...c, candidate: q.join(" ") };
    }),
    c,
  ];
}

/** Start video high instead of ramping up from ~300 kbps, and send stereo game audio. */
function mungeAnswer(sdp, far) {
  // Too high a start on a mobile link fills its buffers, and that lag takes seconds to drain.
  const startKbps = Math.round(Math.min(settings.bitrate * 1000 * 0.5, far ? 5000 : 8000));
  const out = [];
  let media = "";
  const fmtpSeen = new Set();
  const videoPts = new Map();
  for (const line of sdp.split("\r\n")) {
    if (line.startsWith("m=")) media = line.slice(2).split(" ")[0];
    let l = line;
    const rtp = /^a=rtpmap:(\d+) ([\w-]+)\//.exec(line);
    if (rtp && media === "video" && !/^(rtx|red|ulpfec|flexfec-03)$/i.test(rtp[2])) videoPts.set(rtp[1], out.length);
    const fmtp = /^a=fmtp:(\d+) (.*)$/.exec(line);
    if (fmtp && media === "video" && videoPts.has(fmtp[1])) {
      fmtpSeen.add(fmtp[1]);
      l += `;x-google-start-bitrate=${startKbps};x-google-min-bitrate=600`;
    }
    if (fmtp && media === "audio" && /useinbandfec/.test(fmtp[2]) && !/stereo=1/.test(fmtp[2])) {
      l += ";stereo=1;sprop-stereo=1;maxaveragebitrate=160000";
    }
    out.push(l);
  }
  const missing = [...videoPts.entries()].filter(([pt]) => !fmtpSeen.has(pt)).sort((a, b) => b[1] - a[1]);
  for (const [pt, idx] of missing) out.splice(idx + 1, 0, `a=fmtp:${pt} x-google-start-bitrate=${startKbps};x-google-min-bitrate=600`);
  return out.join("\r\n");
}

async function startPeer(p) {
  closePeer(p);
  if (!videoTrack) return;
  // Clock-based so it keeps rising after this page reloads; phones ignore a number they've seen.
  const session = p.session = Math.max(p.session + 1, Date.now());
  const pc = new RTCPeerConnection({ iceServers: info?.iceServers || [], bundlePolicy: "max-bundle" });
  p.pc = pc;
  p.remoteReady = false;
  p.pending = [];
  p.prev = null;

  // Input: unordered, no retransmits. The phone resends its full state every 33 ms.
  p.input = pc.createDataChannel("input", { ordered: false, maxRetransmits: 0 });
  p.input.binaryType = "arraybuffer";
  p.input.onmessage = (e) => {
    const b = new Uint8Array(e.data);
    if (b[0] === PKT.STATE || (settings.pc && (b[0] === PKT.KEYS || b[0] === PKT.TOUCH))) {
      if (ws?.readyState !== WebSocket.OPEN) return;
      const out = new Uint8Array(b.length + 1);
      out[0] = p.slot;
      out.set(b, 1);
      ws.send(out);
    } else if (b[0] === PKT.PING) {
      // Our clock goes along, so the phone can tell how old each frame is.
      const out = new Uint8Array(21);
      out.set(b.subarray(0, 13));
      out[0] = PKT.PONG;
      new DataView(out.buffer).setFloat64(13, Date.now(), true);
      if (p.input.readyState === "open") p.input.send(out);
    }
  };

  p.ctrl = pc.createDataChannel("ctrl");
  p.video = pc.createDataChannel("video");
  p.video.onopen = () => updateFast();
  p.canFast = p.fast = p.fastLive = p.fastFailed = p.leftChannel = false;
  p.travelMs = p.roomKbps = p.cap = p.rttMin = p.skipUntil = null;
  p.ctrl.onopen = () => {
    p.ctrl.send(JSON.stringify({ type: "player", slot: p.slot, hostName: info?.hostName }));
    tellPc(p);
    if (p.relayed !== undefined) p.ctrl.send(JSON.stringify({ type: "path", route: p.relayed ? "Relayed" : "Direct" }));
  };
  p.ctrl.onmessage = (e) => {
    const m = JSON.parse(e.data);
    if (m.type === "quality" && CLIENT_QUALITY[m.value]) { p.quality = m.value; applySender(p); updateFast(); }
    else if (m.type === "latency") {
      p.inputMs = m.ms;
      p.videoMs = Number.isFinite(m.video) ? m.video : null;
      if (Number.isFinite(m.travel)) p.travelMs = m.travel;
      if (m.ms > 0) p.rttMin = Math.min((p.rttMin || Infinity) + 0.5, m.ms);
    } else if (m.type === "fast") {
      if (m.can !== undefined) p.canFast = m.can === true;
      if (m.broken) p.fastFailed = true;
      if (m.key && p.fast && Date.now() - (fast.lastKey || 0) > 1200) { fast.lastKey = Date.now(); send({ type: "fast-key" }); }
      if (m.live !== undefined) { p.fastSince = Date.now(); p.fastLive = m.live === true && !!p.fast; applySender(p); restCapture(); }
      updateFast();
    }
    else if (m.type === "text" && settings.pc) send({ type: "text", text: String(m.text).slice(0, 500) });
  };

  const vt = pc.addTransceiver(videoTrack, { direction: "sendonly", streams: [videoStream] });
  try { vt.setCodecPreferences(codecPreferences()); } catch (err) { console.warn("codec prefs", err); }
  p.videoSender = vt.sender;
  if (audioTrack) pc.addTransceiver(audioTrack, { direction: "sendonly", streams: [audioStream] });
  addBox(p, pc);

  pc.onicecandidate = (e) => {
    if (!e.candidate?.candidate) return;
    for (const c of expandCandidate(e.candidate.toJSON())) signal(p, { type: "candidate", candidate: c, session });
  };
  pc.onconnectionstatechange = () => {
    if (p.pc !== pc) return;
    p.state = pc.connectionState;
    if (p.state === "connected") p.fails = 0;
    if (p.state === "failed") p.fails++;
    renderPlayers();
    updateFast();
  };

  p.state = "connecting";
  renderPlayers();
  try {
    await pc.setLocalDescription(await pc.createOffer());
  } catch (err) {
    if (p.pc === pc) console.warn("offer", err);
    return;
  }
  if (p.pc !== pc) return; // restarted meanwhile
  signal(p, { type: "offer", sdp: pc.localDescription.sdp, session, box: p.box?.tx.mid });
}

async function onPeerSignal(p, d) {
  if (!d) return;
  if (d.type === "restart") {
    if (p.state !== "failed") p.fails++; // the phone gave up before we noticed
    if (videoTrack) startPeer(p);
    return;
  }
  if (!p.pc || d.session !== p.session) return;
  try {
    if (d.type === "answer") {
      if (p.remoteReady) return; // duplicate
      p.remoteReady = true;
      await p.pc.setRemoteDescription({ type: "answer", sdp: mungeAnswer(d.sdp, p.route.kind === "net") });
      for (const c of p.pending.splice(0)) p.pc.addIceCandidate(c).catch(() => {});
      applySender(p);
    } else if (d.type === "candidate") {
      if (p.remoteReady && p.pc.remoteDescription) p.pc.addIceCandidate(d.candidate).catch(() => {});
      else p.pending.push(d.candidate);
    }
  } catch (err) {
    console.warn("signal", err);
  }
}

async function applySender(p) {
  const sender = p.videoSender;
  if (!sender || !videoTrack) return;
  const params = sender.getParameters();
  if (!params.encodings?.length) return;
  const trackH = videoTrack.getSettings().height || 1080;
  const q = p.quality === "auto" && p.relayed ? RELAY_QUALITY : CLIENT_QUALITY[p.quality] || {};
  const enc = params.encodings[0];
  enc.active = !p.fastLive;
  enc.scaleResolutionDownBy = Math.max(1, trackH / Math.min(trackH, q.h || trackH));
  enc.maxFramerate = Math.min(settings.fps, q.fps || settings.fps);
  enc.maxBitrate = Math.min(settings.bitrate, q.mbps || settings.bitrate) * 1_000_000;
  enc.priority = "high";
  enc.networkPriority = "high";
  params.degradationPreference = settings.smooth ? "maintain-framerate" : "balanced";
  try {
    await sender.setParameters(params);
  } catch {
    delete params.degradationPreference;
    try { await sender.setParameters(params); } catch (err) { console.warn("setParameters", err); }
  }
}

function closePeer(p) {
  if (p.pc) { p.pc.onconnectionstatechange = null; p.pc.close(); }
  p.box?.worker.terminate();
  p.box = null;
  p.pc = p.input = p.ctrl = p.video = p.videoSender = null;
  p.fast = p.fastLive = p.canFast = false;
  p.state = null;
  p.stats = null;
  p.relayed = undefined;
  queueMicrotask(updateFast);   // stops the encoder when the last player leaves
}

// ---------------------------------------------------------------------------
// Stats
// ---------------------------------------------------------------------------

async function pollStats() {
  for (const p of peers.values()) {
    if (!p.pc || p.pc.connectionState !== "connected") continue;
    const all = await p.pc.getStats().catch(() => null);
    if (!all) continue;
    let out = null, pair = null;
    all.forEach((s) => {
      if (s.type === "outbound-rtp" && s.kind === "video" && s.mid !== p.box?.tx.mid && (!out || s.bytesSent > out.bytesSent)) out = s;
      if (s.type === "transport" && s.selectedCandidatePairId) pair = all.get(s.selectedCandidatePairId);
    });
    if (!pair) all.forEach((s) => { if (s.type === "candidate-pair" && s.nominated && s.state === "succeeded") pair = s; });
    p.roomKbps = pair?.availableOutgoingBitrate ? pair.availableOutgoingBitrate / 1000 : null;
    const local = pair && all.get(pair.localCandidateId);
    const remote = pair && all.get(pair.remoteCandidateId);
    const types = [local?.candidateType, remote?.candidateType];
    const isPrivate = (a) => !a || a.endsWith(".local") || /^(10\.|192\.168\.|172\.(1[6-9]|2\d|3[01])\.|f[cd])/i.test(a);
    let route = "Internet";
    if (types.includes("relay")) route = "Relayed";
    else if (!types.includes("srflx") && isPrivate(remote?.address || remote?.ip)) route = "Same network";

    const st = { route };
    const relayed = route === "Relayed";
    p.sameNetwork = route === "Same network";
    if (p.relayed !== relayed) {
      p.relayed = relayed;
      updateFast();
      applySender(p);
      if (p.ctrl?.readyState === "open") p.ctrl.send(JSON.stringify({ type: "path", route }));
    }
    if (pair?.currentRoundTripTime != null) st.rtt = Math.round(pair.currentRoundTripTime * 1000);
    if (out) {
      if (p.prev && out.timestamp > p.prev.timestamp) {
        st.mbps = ((out.bytesSent - p.prev.bytesSent) * 8) / ((out.timestamp - p.prev.timestamp) / 1000) / 1e6;
      }
      p.prev = { bytesSent: out.bytesSent, timestamp: out.timestamp };
      st.h = out.frameHeight;
      st.fps = Math.round(out.framesPerSecond || 0);
      st.hw = out.powerEfficientEncoder === true;
      st.limit = out.qualityLimitationReason && out.qualityLimitationReason !== "none" ? out.qualityLimitationReason : "";
      st.codec = out.codecId && all.get(out.codecId)?.mimeType?.split("/")[1];
    }
    if (p.fastLive && fast.state?.ok) {
      const s = fast.state;
      Object.assign(st, { h: s.height, fps: s.fps, hw: s.encoder !== "libx264", codec: "Fast video", limit: "", mbps: ((p.fastBytes || 0) * 8) / 1e6 });
    }
    p.fastBytes = 0;
    st.videoMs = p.videoMs;
    p.stats = st;
  }
  renderPlayers();
}
setInterval(pollStats, 1000);

// ---------------------------------------------------------------------------
// Players list
// ---------------------------------------------------------------------------

const KICK_ICON = `<svg viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.6"><path d="M4 4l8 8M12 4l-8 8"/></svg>`;

function renderPlayers() {
  const list = $("#slots");
  const bySlot = new Map([...peers.values()].map((p) => [p.slot, p]));
  const inApp = new Map(appPlayers.map((a) => [a.slot, a]));
  const max = info?.maxPlayers || 4;
  $("#playerCount").textContent = `${new Set([...bySlot.keys(), ...inApp.keys()]).size} of ${max}`;
  list.innerHTML = "";
  for (let i = 1; i <= max; i++) {
    const p = bySlot.get(i);
    const a = !p && inApp.get(i);
    const li = document.createElement("li");
    li.className = "slot " + (p || a ? "on" : "empty");
    li.dataset.slot = i;
    if (a) {
      const bits = [`<span>App, ${a.lan ? "same network" : "internet"}</span>`];
      if (a.rtt) bits.push(`<span>${a.rtt} ms</span>`);
      if (a.video) bits.push(`<span title="From this screen to the player's">Video ${a.video} ms</span>`);
      if (a.fps != null) bits.push(`<span>${a.fps} fps</span>`);
      if (a.mbps != null) bits.push(`<span>${a.mbps.toFixed(1)} Mbps</span>`);
      if (a.loss >= 1) bits.push(`<span class="limited">${Math.round(a.loss)}% lost on the way</span>`);
      li.innerHTML = `
        <span class="slot-num">${i}</span>
        <div class="slot-main"><div class="slot-name"></div><div class="slot-stats">${bits.join("")}</div></div>
        <button class="icon-btn" aria-label="Remove player" title="Remove player">${KICK_ICON}</button>`;
      li.querySelector(".slot-name").textContent = a.name + (a.device ? `, ${a.device}` : "");
      li.querySelector("button").onclick = () => send({ type: "app-kick", slot: i });
      list.appendChild(li);
      continue;
    }
    if (!p) {
      li.innerHTML = `<span class="slot-num">${i}</span><span class="slot-main">Open</span><span></span>`;
      list.appendChild(li);
      continue;
    }
    const bits = [];
    if (!videoTrack) bits.push(`<span>Waiting for you to share</span>`);
    else if (p.state !== "connected" && p.fails > 0) {
      bits.push(`<span class="limited">${hasTurn(info?.iceServers) ? "Couldn't connect, retrying" : "No direct path. See Mobile data"}</span>`);
    }
    else if (p.state !== "connected") bits.push(`<span>Connecting${p.route.kind === "net" ? " over the internet" : ""}</span>`);
    else if (p.stats) {
      const s = p.stats;
      bits.push(`<span>${s.route}</span>`);
      if (s.rtt != null) bits.push(`<span>${s.rtt} ms</span>`);
      if (s.videoMs != null) bits.push(`<span title="From this screen to the player's">Video ${Math.round(s.videoMs)} ms</span>`);
      if (s.h) bits.push(`<span>${s.h}p${s.fps || ""}</span>`);
      if (s.mbps != null) bits.push(`<span>${s.mbps.toFixed(1)} Mbps</span>`);
      if (s.codec) bits.push(`<span class="${s.hw ? "hw" : ""}" title="${s.hw ? "Encoded on the GPU" : "Encoded on the CPU"}">${s.codec}${s.hw ? " on GPU" : ""}</span>`);
      if (s.limit) bits.push(`<span class="limited">Limited by ${s.limit}</span>`);
    }
    if (p.quality !== "auto") bits.push(`<span>Asked for ${p.quality}</span>`);
    li.innerHTML = `
      <span class="slot-num">${i}</span>
      <div class="slot-main"><div class="slot-name"></div><div class="slot-stats">${bits.join("")}</div></div>
      <button class="icon-btn" aria-label="Remove player" title="Remove player">${KICK_ICON}</button>`;
    li.querySelector(".slot-name").textContent = p.name + (p.device ? `, ${p.device}` : "");
    li.querySelector("button").onclick = () => kickPeer(p);
    list.appendChild(li);
  }
}

// ---------------------------------------------------------------------------
// Settings UI
// ---------------------------------------------------------------------------

const setRes = segmented($("#resSeg"), (v) => { settings.res = +v; save(); applyCaptureSettings(); });
const setFps = segmented($("#fpsSeg"), (v) => { settings.fps = +v; save(); applyCaptureSettings(); });
setRes(settings.res);
setFps(settings.fps);

const bitrate = $("#bitrate");
bitrate.value = settings.bitrate;
const showBitrate = () => { $("#bitrateOut").textContent = `${bitrate.value} Mbps`; paintRange(bitrate); };
showBitrate();
bitrate.oninput = showBitrate;
bitrate.onchange = () => { settings.bitrate = +bitrate.value; save(); fast.kbps = settings.bitrate * 1000; applyCaptureSettings(); };

const codec = $("#codec");
const supported = (RTCRtpSender.getCapabilities?.("video")?.codecs || []).map((c) => c.mimeType.toLowerCase());
for (const opt of codec.options) if (opt.value !== "auto" && !supported.includes(opt.value.toLowerCase())) opt.disabled = true;
codec.value = settings.codec;
codec.onchange = () => { settings.codec = codec.value; save(); for (const p of peers.values()) if (p.pc) startPeer(p); };

const audio = $("#audio");
audio.checked = settings.audio;
audio.onchange = () => { settings.audio = audio.checked; save(); };

const pcBox = $("#pcControl");
pcBox.checked = settings.pc;
pcBox.onchange = () => {
  settings.pc = pcBox.checked;
  save();
  sendPcControl();
  if (settings.pc) toast("On. Anyone who joins with your link can now control this PC.", 4000);
};

const smooth = $("#smooth");
smooth.checked = settings.smooth;
smooth.onchange = () => { settings.smooth = smooth.checked; save(); for (const p of peers.values()) applySender(p); };

// Tell phones we're going away so they show "offline" right away.
addEventListener("pagehide", () => relay?.send({ t: "host-down" }));

renderPlayers();
connect();
