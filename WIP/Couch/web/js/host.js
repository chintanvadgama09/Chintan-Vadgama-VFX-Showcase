import { $, toast, wsUrl, paintRange, segmented, PKT } from "./common.js";

// ---------------------------------------------------------------------------
// Settings
// ---------------------------------------------------------------------------

const DEFAULTS = { res: 1080, fps: 60, bitrate: 15, codec: "auto", audio: true, smooth: true, linkKind: "lan" };
const settings = { ...DEFAULTS, ...JSON.parse(localStorage.getItem("couch.host") || "{}") };
const save = () => localStorage.setItem("couch.host", JSON.stringify(settings));

// What a phone can ask for. The host settings are always the ceiling.
const CLIENT_QUALITY = {
  auto: {},
  high: { h: 1080, fps: 60, mbps: 20 },
  medium: { h: 720, fps: 60, mbps: 8 },
  low: { h: 540, fps: 30, mbps: 3 },
};

// ---------------------------------------------------------------------------
// State
// ---------------------------------------------------------------------------

let info = null;
let ws = null;
let replaced = false;
let videoTrack = null;
let audioTrack = null;
let videoStream = null;
let audioStream = null;
const peers = new Map(); // conn id -> peer

// ---------------------------------------------------------------------------
// Server connection
// ---------------------------------------------------------------------------

function connect() {
  ws = new WebSocket(wsUrl("/ws/host"));
  ws.binaryType = "arraybuffer";
  ws.onmessage = (e) => onServer(JSON.parse(e.data));
  ws.onclose = () => {
    for (const p of peers.values()) closePeer(p);
    peers.clear();
    renderPlayers();
    if (!replaced) {
      setDriver(false, "Couch server is not running. Start server.py.");
      setTimeout(connect, 1500);
    }
  };
}

function send(msg) {
  if (ws?.readyState === WebSocket.OPEN) ws.send(JSON.stringify(msg));
}

function signal(id, data) {
  send({ type: "signal", to: id, data });
}

async function onServer(m) {
  switch (m.type) {
    case "hello":
      info = m;
      $("#pcName").textContent = m.hostName;
      document.title = `Couch — ${m.hostName}`;
      setDriver(m.driver.ok, m.driver.message);
      renderLinks();
      break;
    case "replaced":
      replaced = true;
      toast("Couch was opened in another tab. This one is now inactive.", 6000);
      break;
    case "peer-join": {
      for (const p of peers.values()) if (p.slot === m.slot) dropPeer(p.id);
      const p = { ...m, quality: "auto", session: 0, pc: null, stats: null };
      peers.set(m.id, p);
      renderPlayers();
      if (videoTrack) startPeer(p);
      else signal(p.id, { type: "status", state: "waiting" });
      break;
    }
    case "peer-leave":
      dropPeer(m.id);
      break;
    case "signal":
      onPeerSignal(peers.get(m.from), m.data);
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
// Links + QR
// ---------------------------------------------------------------------------

const LINK_NOTES = {
  lan: "Works for phones on the same Wi-Fi as this PC.",
  v6: "Works over mobile data if your router allows incoming IPv6 on port {port}.",
  public: "Works anywhere once port {port} is forwarded to this PC on your router.",
};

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
  if (!link) {
    $("#linkText").textContent = "No network found. Connect this PC to Wi-Fi or Ethernet.";
    $("#qr").removeAttribute("src");
    $("#linkNote").textContent = "";
    return;
  }
  $("#linkText").textContent = link.url.replace(/^https?:\/\//, "");
  $("#linkText").title = link.url;
  $("#qr").src = `/qr.svg?u=${encodeURIComponent(link.url)}`;
  $("#linkNote").textContent = (LINK_NOTES[link.kind] || "").replace("{port}", info.port);
}

$("#copyBtn").onclick = async () => {
  const link = info?.links.find((l) => l.kind === settings.linkKind);
  if (!link) return;
  try {
    await navigator.clipboard.writeText(link.url);
    toast("Link copied");
  } catch {
    toast(link.url, 5000);
  }
};

$("#rotateBtn").onclick = () => {
  send({ type: "rotate" });
  toast("New link ready. The old one no longer works for new players.");
};

// ---------------------------------------------------------------------------
// Capture
// ---------------------------------------------------------------------------

function videoConstraints() {
  const v = { frameRate: { ideal: settings.fps, max: settings.fps } };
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
  // Separate streams on purpose: no lip-sync, so video is never held back to wait for audio.
  videoStream = new MediaStream([videoTrack]);
  audioStream = audioTrack ? new MediaStream([audioTrack]) : null;

  $("#previewVideo").srcObject = videoStream;
  $("#previewEmpty").hidden = true;
  $("#previewBar").hidden = false;
  if (settings.audio && !audioTrack) toast("No audio in this share. Pick Entire screen and turn on system audio.", 5000);
  updateLive();

  for (const p of peers.values()) startPeer(p);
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
    if (notify) signal(p.id, { type: "status", state: "waiting" });
  }
  updateLive();
  renderPlayers();
}

$("#startBtn").onclick = startCapture;
$("#switchBtn").onclick = startCapture;
$("#stopBtn").onclick = () => stopCapture(true);

function updateLive() {
  const live = !!videoTrack;
  $("#liveDot").className = "dot " + (live ? "live" : "");
  if (!live) {
    $("#liveText").textContent = "Not sharing";
    return;
  }
  const s = videoTrack.getSettings();
  const label = `${s.width}×${s.height} at ${Math.round(s.frameRate || settings.fps)} fps`;
  $("#liveText").textContent = `Live, ${s.height}p`;
  $("#previewMeta").textContent = label + (audioTrack ? ", with audio" : ", no audio");
}

async function applyCaptureSettings() {
  if (!videoTrack) return;
  try {
    await videoTrack.applyConstraints(videoConstraints());
  } catch (err) {
    console.warn("applyConstraints", err);
  }
  updateLive();
  for (const p of peers.values()) applySender(p);
}

// ---------------------------------------------------------------------------
// Peers
// ---------------------------------------------------------------------------

function codecPreferences() {
  const caps = RTCRtpSender.getCapabilities?.("video")?.codecs || [];
  const want = settings.codec === "auto" ? ["video/H264", "video/VP8", "video/VP9", "video/AV1"] : [settings.codec];
  const first = want.flatMap((mime) => caps.filter((c) => c.mimeType.toLowerCase() === mime.toLowerCase()));
  return [...first, ...caps.filter((c) => !first.includes(c))];
}

/** Chrome hides LAN addresses behind random .local names. The server knows this PC's
 *  real addresses, so offer those too. Phones that can't resolve .local still connect. */
function expandCandidate(c) {
  const parts = c.candidate.split(" ");
  if (parts.length < 8 || !parts[4]?.endsWith(".local") || !info?.lanIps?.length) return [c];
  return [
    ...info.lanIps.map((ip) => {
      const p = [...parts];
      p[4] = ip;
      return { ...c, candidate: p.join(" ") };
    }),
    c,
  ];
}

/** Start video high instead of ramping up from ~300 kbps, and send stereo game audio. */
function mungeAnswer(sdp) {
  const startKbps = Math.round(Math.min(settings.bitrate * 1000 * 0.6, 10000));
  const lines = sdp.split("\r\n");
  const out = [];
  let media = "";
  const fmtpSeen = new Set();
  const videoPts = new Map(); // pt -> index of rtpmap line in out
  for (const line of lines) {
    if (line.startsWith("m=")) media = line.slice(2).split(" ")[0];
    let l = line;
    const rtp = /^a=rtpmap:(\d+) ([\w-]+)\//.exec(line);
    if (rtp && media === "video" && !/^(rtx|red|ulpfec|flexfec-03)$/i.test(rtp[2])) videoPts.set(rtp[1], out.length);
    const fmtp = /^a=fmtp:(\d+) (.*)$/.exec(line);
    if (fmtp && media === "video" && videoPts.has(fmtp[1])) {
      fmtpSeen.add(fmtp[1]);
      l += `;x-google-start-bitrate=${startKbps};x-google-min-bitrate=800`;
    }
    if (fmtp && media === "audio" && /useinbandfec/.test(fmtp[2]) && !/stereo=1/.test(fmtp[2])) {
      l += ";stereo=1;sprop-stereo=1;maxaveragebitrate=160000";
    }
    out.push(l);
  }
  // Codecs without an fmtp line (VP8) get one after their rtpmap.
  const missing = [...videoPts.entries()].filter(([pt]) => !fmtpSeen.has(pt)).sort((a, b) => b[1] - a[1]);
  for (const [pt, idx] of missing) {
    out.splice(idx + 1, 0, `a=fmtp:${pt} x-google-start-bitrate=${startKbps};x-google-min-bitrate=800`);
  }
  return out.join("\r\n");
}

async function startPeer(p) {
  closePeer(p);
  if (!videoTrack) return;
  const session = ++p.session;
  const pc = new RTCPeerConnection({ iceServers: info?.iceServers || [], bundlePolicy: "max-bundle" });
  p.pc = pc;
  p.remoteReady = false;
  p.pending = [];
  p.prev = null;

  // Input: unordered, no retransmits. A late button press is worse than a dropped one;
  // the phone resends its full state every 33 ms anyway.
  p.input = pc.createDataChannel("input", { ordered: false, maxRetransmits: 0 });
  p.input.binaryType = "arraybuffer";
  p.input.onmessage = (e) => {
    const b = new Uint8Array(e.data);
    if (b[0] === PKT.STATE) {
      if (ws?.readyState !== WebSocket.OPEN) return;
      const out = new Uint8Array(b.length + 1);
      out[0] = p.slot;
      out.set(b, 1);
      ws.send(out);
    } else if (b[0] === PKT.PING) {
      b[0] = PKT.PONG;
      if (p.input.readyState === "open") p.input.send(b);
    }
  };

  p.ctrl = pc.createDataChannel("ctrl");
  p.ctrl.onopen = () => p.ctrl.send(JSON.stringify({ type: "player", slot: p.slot, hostName: info?.hostName }));
  p.ctrl.onmessage = (e) => {
    const m = JSON.parse(e.data);
    if (m.type === "quality" && CLIENT_QUALITY[m.value]) {
      p.quality = m.value;
      applySender(p);
    } else if (m.type === "latency") {
      p.inputMs = m.ms;
    }
  };

  const vt = pc.addTransceiver(videoTrack, { direction: "sendonly", streams: [videoStream] });
  try { vt.setCodecPreferences(codecPreferences()); } catch (err) { console.warn("codec prefs", err); }
  p.videoSender = vt.sender;
  if (audioTrack) pc.addTransceiver(audioTrack, { direction: "sendonly", streams: [audioStream] });

  pc.onicecandidate = (e) => {
    if (!e.candidate || !e.candidate.candidate) return;
    for (const c of expandCandidate(e.candidate.toJSON())) signal(p.id, { type: "candidate", candidate: c, session });
  };
  pc.onconnectionstatechange = () => {
    p.state = pc.connectionState;
    renderPlayers();
    if (pc.connectionState === "failed" && p.pc === pc) {
      setTimeout(() => { if (p.pc === pc && peers.has(p.id)) startPeer(p); }, 800);
    }
  };

  const offer = await pc.createOffer();
  await pc.setLocalDescription(offer);
  signal(p.id, { type: "offer", sdp: pc.localDescription.sdp, session });
  p.state = "connecting";
  renderPlayers();
}

async function onPeerSignal(p, d) {
  if (!p || !d) return;
  if (d.type === "restart") {
    if (videoTrack) startPeer(p);
    return;
  }
  if (!p.pc || d.session !== p.session) return;
  if (d.type === "answer") {
    await p.pc.setRemoteDescription({ type: "answer", sdp: mungeAnswer(d.sdp) });
    p.remoteReady = true;
    for (const c of p.pending.splice(0)) p.pc.addIceCandidate(c).catch(() => {});
    applySender(p);
  } else if (d.type === "candidate") {
    if (p.remoteReady) p.pc.addIceCandidate(d.candidate).catch(() => {});
    else p.pending.push(d.candidate);
  }
}

async function applySender(p) {
  const sender = p.videoSender;
  if (!sender || !videoTrack) return;
  const params = sender.getParameters();
  if (!params.encodings?.length) return;
  const trackH = videoTrack.getSettings().height || 1080;
  const q = CLIENT_QUALITY[p.quality] || {};
  const targetH = Math.min(trackH, q.h || trackH);
  const enc = params.encodings[0];
  enc.scaleResolutionDownBy = Math.max(1, trackH / targetH);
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
  if (p.pc) {
    p.pc.onconnectionstatechange = null;
    p.pc.close();
  }
  p.pc = p.input = p.ctrl = p.videoSender = null;
  p.state = null;
  p.stats = null;
}

function dropPeer(id) {
  const p = peers.get(id);
  if (!p) return;
  closePeer(p);
  peers.delete(id);
  renderPlayers();
}

// ---------------------------------------------------------------------------
// Stats
// ---------------------------------------------------------------------------

async function pollStats() {
  for (const p of peers.values()) {
    if (!p.pc || p.pc.connectionState !== "connected") continue;
    const all = await p.pc.getStats().catch(() => null);
    if (!all) continue;
    let out = null;
    all.forEach((s) => {
      if (s.type === "outbound-rtp" && s.kind === "video" && (!out || s.bytesSent > out.bytesSent)) out = s;
    });
    let pair = null;
    all.forEach((s) => {
      if (s.type === "transport" && s.selectedCandidatePairId) pair = all.get(s.selectedCandidatePairId);
    });
    if (!pair) all.forEach((s) => { if (s.type === "candidate-pair" && s.nominated && s.state === "succeeded") pair = s; });
    const local = pair && all.get(pair.localCandidateId);
    const remote = pair && all.get(pair.remoteCandidateId);
    let route = "Direct";
    if (local?.candidateType === "relay" || remote?.candidateType === "relay") route = "Relay";
    else if (local?.candidateType === "srflx" || remote?.candidateType === "srflx") route = "Internet";
    else route = "Same network";

    const st = { route };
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
      const codec = out.codecId && all.get(out.codecId);
      st.codec = codec?.mimeType?.split("/")[1];
    }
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
  const max = info?.maxPlayers || 4;
  $("#playerCount").textContent = `${bySlot.size} of ${max}`;
  list.innerHTML = "";
  for (let i = 1; i <= max; i++) {
    const p = bySlot.get(i);
    const li = document.createElement("li");
    li.className = "slot " + (p ? "on" : "empty");
    li.dataset.slot = i;
    if (!p) {
      li.innerHTML = `<span class="slot-num">${i}</span><span class="slot-main">Open</span><span></span>`;
      list.appendChild(li);
      continue;
    }
    const bits = [];
    if (!videoTrack) bits.push(`<span>Waiting for you to share</span>`);
    else if (p.state !== "connected") bits.push(`<span>${p.state === "failed" ? "Reconnecting" : "Connecting"}</span>`);
    else if (p.stats) {
      const s = p.stats;
      bits.push(`<span>${s.route}</span>`);
      if (s.rtt != null) bits.push(`<span>${s.rtt} ms</span>`);
      if (s.h) bits.push(`<span>${s.h}p${s.fps || ""}</span>`);
      if (s.mbps != null) bits.push(`<span>${s.mbps.toFixed(1)} Mbps</span>`);
      if (s.codec) bits.push(`<span class="${s.hw ? "hw" : ""}" title="${s.hw ? "Encoded on the GPU" : "Encoded on the CPU"}">${s.codec}${s.hw ? " on GPU" : ""}</span>`);
      if (s.limit) bits.push(`<span class="limited">Limited by ${s.limit}</span>`);
    }
    if (p.quality !== "auto") bits.push(`<span>Asked for ${p.quality}</span>`);
    li.innerHTML = `
      <span class="slot-num">${i}</span>
      <div class="slot-main">
        <div class="slot-name"></div>
        <div class="slot-stats">${bits.join("")}</div>
      </div>
      <button class="icon-btn" aria-label="Remove player" title="Remove player">${KICK_ICON}</button>`;
    li.querySelector(".slot-name").textContent = p.name + (p.device ? `, ${p.device}` : "");
    li.querySelector("button").onclick = () => send({ type: "kick", id: p.id });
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
bitrate.onchange = () => { settings.bitrate = +bitrate.value; save(); for (const p of peers.values()) applySender(p); };

const codec = $("#codec");
const supported = (RTCRtpSender.getCapabilities?.("video")?.codecs || []).map((c) => c.mimeType.toLowerCase());
for (const opt of codec.options) {
  if (opt.value !== "auto" && !supported.includes(opt.value.toLowerCase())) opt.disabled = true;
}
codec.value = settings.codec;
codec.onchange = () => {
  settings.codec = codec.value;
  save();
  for (const p of peers.values()) if (p.pc) startPeer(p);
};

const audio = $("#audio");
audio.checked = settings.audio;
audio.onchange = () => { settings.audio = audio.checked; save(); };

const smooth = $("#smooth");
smooth.checked = settings.smooth;
smooth.onchange = () => { settings.smooth = smooth.checked; save(); for (const p of peers.values()) applySender(p); };

renderPlayers();
connect();
