// Device-only store (used for "Try on this device" and before Firebase is configured).
// Same interface as the cloud store in firebase.js.
import { rawTrip, raw } from "./trip.js";
const KEY = "cvx:local:v1";

export const newLocalId = () => Date.now().toString(36) + Math.random().toString(36).slice(2, 8);

export function readLocal() {
  try {
    const d = JSON.parse(localStorage.getItem(KEY) || "null");
    if (d && Array.isArray(d.txns)) return { txns: d.txns, settings: d.settings || {}, people: Array.isArray(d.people) ? d.people : [], trips: Array.isArray(d.trips) ? d.trips : [] };
  } catch {}
  return { txns: [], settings: {}, people: [], trips: [] };
}
export const clearLocal = () => { try { localStorage.removeItem(KEY); } catch {} };

export function localStore() {
  let data = readLocal();
  const subs = new Set();
  const snap = () => ({ txns: data.txns, settings: data.settings, people: data.people, trips: data.trips, status: "local" });
  const trip = (T, f) => { data.trips = data.trips.map((x) => (x.id === T.id ? { ...x, ...f(x) } : x)); save(); };
  const without = (o, k) => { const { [k]: _, ...rest } = o || {}; return rest; };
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
    // lending: one record per person (see lend.js)
    putPerson(p) { data.people = [p, ...data.people.filter((x) => x.id !== p.id)]; save(); },
    patchPerson(id, patch) { data.people = data.people.map((x) => (x.id === id ? { ...x, ...patch } : x)); save(); },
    dropPerson(id) { data.people = data.people.filter((x) => x.id !== id); save(); },
    putLoan(id, lid, e) { data.people = data.people.map((x) => (x.id === id ? { ...x, entries: { ...x.entries, [lid]: e } } : x)); save(); },
    dropLoan(id, lid) { data.people = data.people.map((x) => { if (x.id !== id) return x; const { [lid]: _, ...entries } = x.entries || {}; return { ...x, entries }; }); save(); },
    // trips (see trip.js); sharing them needs an account, so share and join exist only in the cloud store
    putTrip(T) { data.trips = [...data.trips.filter((x) => x.id !== T.id), rawTrip(T, true)]; save(); },
    patchTrip(T, patch) { trip(T, () => patch); },
    dropTrip(T) { data.trips = data.trips.filter((x) => x.id !== T.id); save(); },
    putCost(T, c) { trip(T, (x) => ({ items: { ...x.items, [c.id]: raw.cost(c) } })); },
    dropCost(T, id) { trip(T, (x) => ({ items: without(x.items, id) })); },
    putMate(T, m) { trip(T, (x) => ({ people: { ...x.people, [m.id]: raw.mate(m) } })); },
    dropMate(T, m) { trip(T, (x) => ({ people: without(x.people, m.id) })); },
    clearAll() { data.txns = []; save(); return Promise.resolve(); },
    destroy() { subs.clear(); window.removeEventListener("storage", onStorage); },
  };
}
