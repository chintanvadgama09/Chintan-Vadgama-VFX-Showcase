// Carries fast video inside an ordinary WebRTC video stream.
//
// Data channels slow to a crawl when a mobile network loses the odd packet. WebRTC's video
// transport doesn't: it resends, and measures how much the network can really take. So the PC
// streams a tiny dummy picture, and this worker packs our GPU-encoded frames in behind it.
// On the phone it takes them out again and lets the dummy picture carry on.
//
// Layout: dummy picture, then for each frame its bytes and u32 length, then u32 count.

const MAX_WAITING = 40;
let waiting = [];

onmessage = (e) => {
  waiting.push(new Uint8Array(e.data));
  if (waiting.length > MAX_WAITING) {       // the dummy stream isn't moving
    waiting = [];
    postMessage("stuck");
  }
};

async function pack(readable, writable) {
  const out = writable.getWriter();
  const reader = readable.getReader();
  for (;;) {
    const { value: frame, done } = await reader.read();
    if (done) return;
    const list = waiting;
    waiting = [];
    const dummy = new Uint8Array(frame.data);
    const box = new Uint8Array(list.reduce((n, d) => n + d.length + 4, dummy.length + 4));
    const view = new DataView(box.buffer);
    box.set(dummy);
    let at = dummy.length;
    for (const d of list) {
      box.set(d, at);
      at += d.length;
      view.setUint32(at, d.length);
      at += 4;
    }
    view.setUint32(at, list.length);
    frame.data = box.buffer;
    out.write(frame).catch(() => {});
  }
}

async function unpack(readable, writable) {
  const out = writable.getWriter();
  const reader = readable.getReader();
  for (;;) {
    const { value: frame, done } = await reader.read();
    if (done) return;
    const data = frame.data;
    const view = new DataView(data);
    let end = data.byteLength - 4;
    const parts = [];
    try {
      for (let n = view.getUint32(end); n > 0; n--) {
        const length = view.getUint32(end - 4);
        parts.unshift(data.slice(end - 4 - length, end - 4));
        end -= 4 + length;
      }
    } catch { continue; }
    for (const p of parts) postMessage(p, [p]);
    frame.data = data.slice(0, end);
    out.write(frame).catch(() => {});
  }
}

onrtctransform = ({ transformer: { readable, writable, options } }) => {
  (options.side === "pack" ? pack : unpack)(readable, writable).catch(() => {});
};
