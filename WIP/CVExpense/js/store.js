// Device-only store (used for "Try on this device" and before Firebase is configured).
// Same interface as the cloud store in firebase.js.
const KEY = "cvx:local:v1";

export const newLocalId = () => Date.now().toString(36) + Math.random().toString(36).slice(2, 8);

export function readLocal() {
  try {
    const d = JSON.parse(localStorage.getItem(KEY) || "null");
    if (d && Array.isArray(d.txns)) return { txns: d.txns, settings: d.settings || {} };
  } catch {}
  return { txns: [], settings: {} };
}
export const clearLocal = () => { try { localStorage.removeItem(KEY); } catch {} };

export function localStore() {
  let data = readLocal();
  const subs = new Set();
  const snap = () => ({ txns: data.txns, settings: data.settings, status: "local" });
  const emit = () => subs.forEach((f) => f(snap()));
  const save = () => {
    try { localStorage.setItem(KEY, JSON.stringify(data)); }
    catch (e) { window.dispatchEvent(new CustomEvent("cvx:error", { detail: e })); }
    emit();
  };
  const onStorage = (e) => { if (e.key === KEY) { data = readLocal(); emit(); } }; // sync across tabs
  window.addEventListener("storage", onStorage);

  return {
    kind: "local",
    subscribe(fn) { subs.add(fn); queueMicrotask(() => fn(snap())); return () => subs.delete(fn); },
    newId: newLocalId,
    add(t) { data.txns = [t, ...data.txns.filter((x) => x.id !== t.id)]; save(); },
    update(id, patch) { data.txns = data.txns.map((x) => (x.id === id ? { ...x, ...patch } : x)); save(); },
    remove(id) { data.txns = data.txns.filter((x) => x.id !== id); save(); },
    bulkAdd(list) { const ids = new Set(list.map((x) => x.id)); data.txns = [...list, ...data.txns.filter((x) => !ids.has(x.id))]; save(); return Promise.resolve(); },
    saveSettings(patch) { data.settings = { ...data.settings, ...patch }; save(); },
    clearAll() { data.txns = []; save(); return Promise.resolve(); },
    destroy() { subs.clear(); window.removeEventListener("storage", onStorage); },
  };
}
