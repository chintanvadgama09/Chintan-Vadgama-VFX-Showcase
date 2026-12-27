// Firebase: Google sign-in + Firestore cloud store with offline persistence.
// Loaded only when js/config.js has real values.
import { rawTrip, raw, newCode, involved, mateName } from "./trip.js";
const V = "11.0.2";
const B = `https://www.gstatic.com/firebasejs/${V}/`;
let A, F, auth, db;

export async function init(config) {
  const [appM, authM, fsM] = await Promise.all([import(B + "firebase-app.js"), import(B + "firebase-auth.js"), import(B + "firebase-firestore.js")]);
  A = authM; F = fsM;
  const app = appM.initializeApp(config);
  auth = A.getAuth(app);
  try {
    // Persistent cache: the app works offline and syncs when you reconnect.
    db = F.initializeFirestore(app, { localCache: F.persistentLocalCache({ tabManager: F.persistentMultipleTabManager() }) });
  } catch {
    db = F.getFirestore(app);
  }
  A.getRedirectResult(auth).catch((e) => fail(e));
}

const fail = (e) => { console.error(e); window.dispatchEvent(new CustomEvent("cvx:error", { detail: e })); };

export const onAuth = (cb) => A.onAuthStateChanged(auth, cb);

export async function signIn() {
  const p = new A.GoogleAuthProvider();
  p.setCustomParameters({ prompt: "select_account" });
  try {
    await A.signInWithPopup(auth, p);
  } catch (e) {
    if (e.code === "auth/popup-blocked" || e.code === "auth/operation-not-supported-in-this-environment") return A.signInWithRedirect(auth, p);
    if (e.code === "auth/popup-closed-by-user" || e.code === "auth/cancelled-popup-request") return;
    throw e;
  }
}
export const signOut = () => A.signOut(auth);

// Firestore rejects `undefined`; this also strips the id field.
const clean = ({ id, ...o }) => JSON.parse(JSON.stringify(o));

export function cloudStore(uid) {
  const col = F.collection(db, "users", uid, "transactions");
  const sref = F.doc(db, "users", uid, "meta", "settings");
  const mcol = F.collection(db, "users", uid, "meta");
  const pref = (id) => F.doc(mcol, "person_" + id);
  let people = [], trips = [], joined = [], txns = [], settings = {}, gotT = false, gotS = false, pending = false, fromCache = true, error = null;
  const subs = new Set();
  const status = () => (error ? "error" : pending ? "pending" : fromCache && !navigator.onLine ? "offline" : !navigator.onLine ? "offline" : "synced");
  const emit = () => { if (!gotT || !gotS) return; const ids = new Set(joined.map((r) => r.id)), s = { txns, settings, people, trips: [...joined, ...trips.filter((r) => !ids.has(r.id))], status: status() }; subs.forEach((f) => f(s)); };
  const onErr = (e) => { error = e; gotT = gotS = true; fail(e); emit(); };

  const u1 = F.onSnapshot(col, { includeMetadataChanges: true }, (s) => {
    txns = s.docs.map((d) => ({ ...d.data(), id: d.id }));
    pending = s.metadata.hasPendingWrites; fromCache = s.metadata.fromCache; gotT = true; emit();
  }, onErr);
  const u2 = F.onSnapshot(sref, (s) => { settings = s.exists() ? s.data() : {}; gotS = true; emit(); }, onErr);
  // lending lives next to the settings, one document per person; if it can't load, the rest still works
  const u3 = F.onSnapshot(F.query(mcol, F.where("kind", "in", ["person", "trip"])), (s) => {
    const of = (k) => s.docs.filter((d) => d.id.startsWith(k + "_")).map((d) => ({ ...d.data(), id: d.id.slice(k.length + 1) }));
    people = of("person"); trips = of("trip"); emit();
  }, fail);
  // Trips other people are in too. They need their own rules in Firebase: until those are published this stays quiet and empty, and everything else works.
  const tcol = F.collection(db, "trips"), codes = F.collection(db, "trip_codes");
  const tref = (T) => (T.shared ? F.doc(tcol, T.id) : F.doc(mcol, "trip_" + T.id));
  const at = (k, id) => new F.FieldPath(k, id);
  const invitation = (T, by) => ({ trip: T.id, name: T.name, by });
  let u4 = null;
  const hear = () => { u4 ||= F.onSnapshot(F.query(tcol, F.where("uids", "array-contains", uid)), (s) => { joined = s.docs.map((d) => ({ ...d.data(), id: d.id, shared: true })); emit(); }, () => { u4 = null; if (joined.length) { joined = []; emit(); } }); };
  hear();
  const gone = (e) => { if (e.code !== "not-found") fail(e); }; // changed here, deleted on another device
  window.addEventListener("online", emit);
  window.addEventListener("offline", emit);

  const chunks = (arr, n) => Array.from({ length: Math.ceil(arr.length / n) }, (_, i) => arr.slice(i * n, i * n + n));

  return {
    kind: "cloud",
    subscribe(fn) { subs.add(fn); emit(); return () => subs.delete(fn); },
    newId: () => F.doc(col).id,
    add(t) { F.setDoc(F.doc(col, t.id), clean(t)).catch(fail); },
    update(id, patch) { F.updateDoc(F.doc(col, id), clean(patch)).catch(fail); },
    remove(id) { F.deleteDoc(F.doc(col, id)).catch(fail); },
    async bulkAdd(list) {
      for (const part of chunks(list, 400)) {
        const b = F.writeBatch(db);
        part.forEach((t) => b.set(F.doc(col, t.id || F.doc(col).id), clean(t)));
        b.commit().catch(fail); // don't await: resolves only once the server acks (never, while offline)
      }
    },
    saveSettings(patch) { F.setDoc(sref, JSON.parse(JSON.stringify(patch)), { merge: true }).catch(fail); },
    // lending: single-field writes, so two devices can add to the same person at once
    putPerson(p) { F.setDoc(pref(p.id), clean(p)).catch(fail); },
    patchPerson(id, patch) { F.updateDoc(pref(id), clean(patch)).catch(gone); },
    dropPerson(id) { F.deleteDoc(pref(id)).catch(fail); },
    putLoan(id, lid, e) { F.updateDoc(pref(id), new F.FieldPath("entries", lid), clean(e)).catch(gone); },
    dropLoan(id, lid) { F.updateDoc(pref(id), new F.FieldPath("entries", lid), F.deleteField()).catch(gone); },
    // trips: single fields again, so everybody can add at once
    putTrip(T) { F.setDoc(tref(T), clean(rawTrip(T))).catch(fail); },
    patchTrip(T, patch) { F.updateDoc(tref(T), clean(patch)).catch(gone); },
    dropTrip(T) {
      if (!T.shared) return void F.deleteDoc(tref(T)).catch(fail);
      // whoever started it can end it for everybody; anybody else only takes themselves out
      if (T.owner === uid) { const b = F.writeBatch(db); b.delete(tref(T)); if (T.code) b.delete(F.doc(codes, T.code)); b.commit().catch(gone); }
      else F.updateDoc(tref(T), "uids", F.arrayRemove(uid), ...(T.me ? [new F.FieldPath("people", T.me, "uid"), F.deleteField()] : [])).catch(gone);
    },
    putCost(T, c) { F.updateDoc(tref(T), at("items", c.id), clean(raw.cost(c))).catch(gone); },
    dropCost(T, id) { F.updateDoc(tref(T), at("items", id), F.deleteField()).catch(gone); },
    putMate(T, m) { F.updateDoc(tref(T), at("people", m.id), raw.mate(m)).catch(gone); },
    dropMate(T, m) {
      if (!(T.shared && m.uid && m.uid !== uid && T.owner === uid)) return void F.updateDoc(tref(T), at("people", m.id), F.deleteField()).catch(gone);
      // they know the old invitation, so it stops working too; whoever is part of an expense stays in the list, otherwise the sums would no longer work out
      const code = newCode(), b = F.writeBatch(db);
      b.update(tref(T), at("people", m.id), involved(T, m.id) ? raw.mate({ ...m, uid: "" }) : F.deleteField(), "uids", F.arrayRemove(m.uid), "code", code);
      if (T.code) b.delete(F.doc(codes, T.code));
      b.set(F.doc(codes, code), invitation(T, mateName(T, T.me)));
      b.commit().catch(gone);
    },
    // inviting and joining need a connection, so these wait and say how it went
    async share(T, name) {
      const code = newCode(), b = F.writeBatch(db);
      const S = { ...T, shared: true, owner: uid, code, uids: [uid], people: T.people.map((p) => (p.id === T.me ? { ...p, name, uid } : p)) };
      b.set(F.doc(tcol, T.id), clean(rawTrip(S))); b.set(F.doc(codes, code), invitation(T, name)); b.delete(F.doc(mcol, "trip_" + T.id));
      await b.commit(); hear();
    },
    async join(code) {
      const c = await F.getDocFromServer(F.doc(codes, code)), id = c.data()?.trip;
      if (!id) throw Object.assign(new Error(code), { code: "no-code" });
      if (!joined.some((r) => r.id === id)) await F.updateDoc(F.doc(tcol, id), { uids: F.arrayUnion(uid), via: code });
      hear();
      return id;
    },
    async clearAll() {
      for (const part of chunks(txns.map((t) => t.id), 400)) {
        const b = F.writeBatch(db);
        part.forEach((id) => b.delete(F.doc(col, id)));
        b.commit().catch(fail);
      }
    },
    destroy() { u1(); u2(); u3(); u4?.(); subs.clear(); window.removeEventListener("online", emit); window.removeEventListener("offline", emit); },
  };
}
