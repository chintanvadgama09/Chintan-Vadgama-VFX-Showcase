// Firebase: Google sign-in + Firestore cloud store with offline persistence.
// Loaded only when js/config.js has real values.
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
  let people = [], txns = [], settings = {}, gotT = false, gotS = false, pending = false, fromCache = true, error = null;
  const subs = new Set();
  const status = () => (error ? "error" : pending ? "pending" : fromCache && !navigator.onLine ? "offline" : !navigator.onLine ? "offline" : "synced");
  const emit = () => { if (!gotT || !gotS) return; const s = { txns, settings, people, status: status() }; subs.forEach((f) => f(s)); };
  const onErr = (e) => { error = e; gotT = gotS = true; fail(e); emit(); };

  const u1 = F.onSnapshot(col, { includeMetadataChanges: true }, (s) => {
    txns = s.docs.map((d) => ({ ...d.data(), id: d.id }));
    pending = s.metadata.hasPendingWrites; fromCache = s.metadata.fromCache; gotT = true; emit();
  }, onErr);
  const u2 = F.onSnapshot(sref, (s) => { settings = s.exists() ? s.data() : {}; gotS = true; emit(); }, onErr);
  // lending lives next to the settings, one document per person; if it can't load, the rest still works
  const u3 = F.onSnapshot(F.query(mcol, F.where("kind", "==", "person")), (s) => { people = s.docs.map((d) => ({ ...d.data(), id: d.id.replace(/^person_/, "") })); emit(); }, fail);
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
    async clearAll() {
      for (const part of chunks(txns.map((t) => t.id), 400)) {
        const b = F.writeBatch(db);
        part.forEach((id) => b.delete(F.doc(col, id)));
        b.commit().catch(fail);
      }
    },
    destroy() { u1(); u2(); u3(); subs.clear(); window.removeEventListener("online", emit); window.removeEventListener("offline", emit); },
  };
}
