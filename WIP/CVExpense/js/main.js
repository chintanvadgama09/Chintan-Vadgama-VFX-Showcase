// App shell: boot, auth, session, routing, chrome (ticker, nav), shortcuts.
import { app } from "./ctx.js";
import { firebaseConfig, isConfigured } from "./config.js";
import { localStore, readLocal, clearLocal } from "./store.js";
import { DEFAULT_SETTINGS, compute, money, num, pctStr, change, MON, sampleData } from "./data.js";
import { $, $$, h, esc, odometer, scramble, toast, initSpotlight, reduced } from "./ui.js";
import { icon, dots9 } from "./icons.js";
import { openTxn } from "./txn-sheet.js";
import { openPalette } from "./palette.js";
import * as Dashboard from "./views/dashboard.js";
import * as Ledger from "./views/ledger.js";
import * as Analytics from "./views/analytics.js";
import * as Budgets from "./views/budgets.js";
import * as Settings from "./views/settings.js";
import { initAppearance, applyAccent } from "./appearance.js";

initAppearance();

const ROUTES = {
  "": { v: Dashboard, t: "Overview", i: "overview" },
  ledger: { v: Ledger, t: "Ledger", i: "ledger" },
  insights: { v: Analytics, t: "Analytics", i: "insights" },
  budgets: { v: Budgets, t: "Budgets", i: "budgets" },
  settings: { v: Settings, t: "Settings", i: "settings" },
};
const ORDER = ["", "ledger", "insights", "budgets", "settings"];
const LS = { get: (k) => { try { return localStorage.getItem(k); } catch { return null; } }, set: (k, v) => { try { v == null ? localStorage.removeItem(k) : localStorage.setItem(k, v); } catch {} } };

let current = null, currentKey = null, unsub = null, shown = false, offeredImport = false;

// Deep link from a home-screen shortcut: ./?add=expense or ./?add=income
// Kept until the session is ready (so it survives the sign-in screen), then stripped from the URL.
let pendingAdd = (() => {
  const v = new URLSearchParams(location.search).get("add");
  return v === "expense" || v === "income" ? v : null;
})();
function openPendingAdd() {
  if (!pendingAdd) return;
  const type = pendingAdd;
  pendingAdd = null;
  history.replaceState(null, "", location.pathname + (location.hash || "#/"));
  setTimeout(() => app.openTxn(null, { type }), 250);
}

// ── theme ─────────────────────────────────────────────────────
function applyTheme(t) {
  document.documentElement.dataset.theme = t;
  $('meta[name="theme-color"]').content = t === "light" ? "#ecebe6" : "#101012";
  LS.set("cvx:theme", t);
}
app.setTheme = (t, origin) => {
  if (!document.startViewTransition || reduced()) return applyTheme(t), current?.update?.();
  const [x, y] = origin || [innerWidth - 40, 26];
  const r = Math.hypot(Math.max(x, innerWidth - x), Math.max(y, innerHeight - y));
  const vt = document.startViewTransition(() => { applyTheme(t); current?.update?.(); });
  vt.ready.then(() => document.documentElement.animate(
    { clipPath: [`circle(0px at ${x}px ${y}px)`, `circle(${r}px at ${x}px ${y}px)`] },
    { duration: 700, easing: "cubic-bezier(.65,0,.35,1)", pseudoElement: "::view-transition-new(root)" },
  )).catch(() => {});
};
applyTheme(LS.get("cvx:theme") || "dark");

// ── boot ──────────────────────────────────────────────────────
async function boot() {
  buildChrome();
  initSpotlight();
  if (isConfigured()) {
    try {
      app.fb = await import("./firebase.js");
      await app.fb.init(firebaseConfig);
    } catch (e) {
      console.error(e); app.fb = null;
      authNote("Couldn't reach Firebase — check your connection or config. You can still use this device.");
    }
  } else {
    authNote("Cloud sync isn't configured yet. Add your Firebase keys to js/config.js (see README.md) to enable Google sign-in.");
  }
  if (app.fb) {
    app.fb.onAuth((user) => {
      if (user) { LS.set("cvx:mode", null); startSession(app.fb.cloudStore(user.uid), user); }
      else if (LS.get("cvx:mode") === "local") startSession(localStore(), null);
      else showAuth();
    });
  } else if (LS.get("cvx:mode") === "local") startSession(localStore(), null);
  else showAuth();
}

function endSession() {
  unsub?.(); unsub = null;
  app.store?.destroy?.(); app.store = null;
  current?.destroy?.(); current = null; currentKey = null;
  shown = false; offeredImport = false;
  $("#ticker").innerHTML = ""; delete $("#ticker").dataset.built;
}

function startSession(store, user) {
  endSession();
  app.store = store;
  app.state.user = user;
  app.state.mode = store.kind;
  unsub = store.subscribe((snap) => {
    app.state.txns = snap.txns;
    app.state.settings = { ...DEFAULT_SETTINGS, ...snap.settings };
    app.state.status = snap.status;
    if (snap.settings.accent) applyAccent(snap.settings.accent);
    app.A = compute(app.state.txns, app.state.settings);
    renderChrome();
    if (!shown) { shown = true; showApp(); route(); openPendingAdd(); }
    else current?.update?.();
    if (store.kind === "cloud" && !offeredImport) offerImport();
  });
}

function offerImport() {
  offeredImport = true;
  const local = readLocal();
  if (!local.txns.length) return;
  toast(`Found ${local.txns.length} entries saved on this device. Move them to your account?`, {
    action: "Move", duration: 12000,
    onAction: async () => { await app.store.bulkAdd(local.txns); clearLocal(); toast(`Moved ${local.txns.length} entries to the cloud`); },
  });
}

// ── auth screen ───────────────────────────────────────────────
let authTimer = 0;
function showAuth() {
  endSession();
  $("#app").hidden = true;
  const a = $("#auth");
  a.hidden = false;
  doneBoot();
  $("#btn-google").disabled = !app.fb;
  scramble($(".auth-h"), $(".auth-h").dataset.t, 900);
  const odo = $("#auth-odo"), vals = [1592.4, 12840, 642.75, 38210, 7.89, 24519];
  let i = 0;
  const tick = () => odometer(odo, new Intl.NumberFormat("en-US", { maximumFractionDigits: 2, minimumFractionDigits: 2 }).format(vals[i++ % vals.length]));
  clearInterval(authTimer); tick(); authTimer = setInterval(tick, 2600);
}
function authNote(msg) { $("#auth-note").textContent = msg; }

$("#btn-google").addEventListener("click", async (e) => {
  const b = e.currentTarget;
  b.classList.add("busy");
  try { await app.fb.signIn(); }
  catch (err) { authNote(friendlyAuth(err)); toast(friendlyAuth(err), { kind: "err" }); }
  finally { b.classList.remove("busy"); }
});
$("#btn-local").addEventListener("click", () => { LS.set("cvx:mode", "local"); startSession(localStore(), null); });

function friendlyAuth(e) {
  const c = e && e.code;
  if (c === "auth/unauthorized-domain") return `This domain (${location.hostname}) isn't authorised in Firebase → Authentication → Settings → Authorised domains.`;
  if (c === "auth/configuration-not-found" || c === "auth/operation-not-allowed") return "Google sign-in isn't enabled in Firebase → Authentication → Sign-in method.";
  if (c === "auth/network-request-failed") return "Network error — check your connection.";
  return "Sign-in failed" + (c ? ` (${c})` : "") + ".";
}

app.signIn = async () => { try { await app.fb.signIn(); } catch (e) { toast(friendlyAuth(e), { kind: "err" }); } };
app.signOut = async () => {
  if (app.state.mode === "cloud") await app.fb.signOut(); // onAuth → showAuth
  else { LS.set("cvx:mode", null); showAuth(); }
};

function showApp() {
  clearInterval(authTimer);
  $("#auth").hidden = true;
  $("#app").hidden = false;
  doneBoot();
}
function doneBoot() { const b = $("#boot"); if (!b) return; b.id = ""; b.classList.add("done"); setTimeout(() => b.remove(), 500); }

// ── chrome ────────────────────────────────────────────────────
function buildChrome() {
  $("#rail-nav").innerHTML = ORDER.slice(0, 4).map((k) => `<a href="#/${k}" class="nav-a" data-route="${k}" data-tip="${ROUTES[k].t}" aria-label="${ROUTES[k].t}">${icon(ROUTES[k].i)}</a>`).join("") + `<span class="nav-ind" aria-hidden="true"></span>`;
  $("#rail-foot").innerHTML = `<a href="#/settings" class="nav-a" data-route="settings" data-tip="Settings" aria-label="Settings">${icon("settings")}</a>`;
  $("#tabbar").innerHTML = ["", "ledger", "+", "insights", "budgets"].map((k) => k === "+"
    ? `<button type="button" class="tab-add" data-action="add" aria-label="Add entry">${icon("plus")}</button>`
    : `<a href="#/${k}" class="tab" data-route="${k}">${icon(ROUTES[k].i)}<span>${ROUTES[k].t}</span></a>`).join("");
  $$(".logo-dots").forEach((n) => (n.innerHTML = dots9()));
  document.addEventListener("click", (e) => {
    const a = e.target.closest("[data-action]");
    if (!a) return;
    if (a.dataset.action === "add") app.openTxn(null, { type: "expense" });
    if (a.dataset.action === "palette") openPalette();
  });
}

function renderChrome() {
  const A = app.A, c = app.state.settings.currency, tk = $("#ticker"), mon = MON[+A.m.slice(5) - 1];
  const d7 = change(A.last7, A.prev7);
  const items = [
    ["out", `Spent · ${mon}`, money(A.monthOut, c)],
    ["in", `Income · ${mon}`, money(A.monthIn, c)],
    "|",
    ["d7", "7D change", d7 == null ? "new" : pctStr(d7), d7 > 0 ? "up" : d7 < 0 ? "down" : ""],
    ["avg", "Daily avg", money(A.avg30, c)],
  ];
  if (!tk.dataset.built) {
    tk.innerHTML = items.map((it) => (it === "|" ? `<span class="tk-sep"></span>` : `<span class="tk"><small>${it[1]}</small><b class="odo" data-tk="${it[0]}"></b></span>`)).join("");
    tk.dataset.built = 1;
  }
  items.forEach((it, i) => {
    if (it === "|") return;
    const b = $(`[data-tk="${it[0]}"]`, tk);
    b.previousElementSibling.textContent = it[1];
    b.className = "odo " + (it[3] || "");
    odometer(b, it[2], { delay: i * 40 });
  });

  const s = app.state.status, sy = $("#sync");
  const label = { local: "This device", synced: "Synced", pending: "Syncing", offline: "Offline", error: "Sync error" }[s] || s;
  sy.dataset.s = s; sy.lastChild.textContent = label; sy.title = s === "local" ? "Stored in this browser only" : "Cloud sync status";

  const u = app.state.user;
  const nm = u ? (u.displayName || u.email || "You").split(" ")[0] : "Guest";
  $$(".who").forEach((w) => (w.innerHTML = `<span class="who-t"><b>${esc(nm.toUpperCase())}</b><small>${u ? "#" + u.uid.slice(-4).toUpperCase() : "LOCAL"}</small></span><span class="avatar">${u && u.photoURL ? `<img src="${esc(u.photoURL)}" alt="" referrerpolicy="no-referrer">` : esc(nm[0].toUpperCase())}</span>`));
}

// ── router ────────────────────────────────────────────────────
function route() {
  if (!shown) return;
  const [path, qs] = location.hash.replace(/^#\/?/, "").split("?");
  const key = path in ROUTES ? path : "";
  const params = new URLSearchParams(qs || "");
  const view = $("#view");
  const swap = () => {
    current?.destroy?.();
    view.innerHTML = "";
    view.dataset.route = key || "overview";
    view.classList.remove("leaving");
    current = ROUTES[key].v.mount(view, params);
    currentKey = key;
    current.update();
    window.scrollTo(0, 0);
  };
  $$("[data-route]").forEach((a) => { const on = a.dataset.route === key; a.classList.toggle("on", on); on ? a.setAttribute("aria-current", "page") : a.removeAttribute("aria-current"); });
  moveIndicator(key);
  scramble($("#page-name"), ROUTES[key].t.toUpperCase());
  document.title = `${ROUTES[key].t} — CV Expense`;
  if (currentKey === null || reduced()) swap();
  else { view.classList.add("leaving"); setTimeout(swap, 140); }
}
function moveIndicator(key) {
  const ind = $(".nav-ind"), a = $(`#rail-nav [data-route="${key}"]`);
  if (!ind) return;
  if (!a) { ind.style.opacity = 0; return; }
  ind.style.opacity = 1;
  ind.style.transform = `translateY(${a.offsetTop + a.offsetHeight / 2 - 10}px)`;
}
window.addEventListener("hashchange", route);

// ── actions exposed to views ──────────────────────────────────
app.openTxn = (t, preset) => { if (!document.querySelector(".sheet-wrap")) openTxn(t, preset); };
app.loadSample = async () => {
  const { txns, budget } = sampleData(app.state.settings.currency);
  await app.store.bulkAdd(txns);
  if (!+app.state.settings.monthlyBudget) app.store.saveSettings({ monthlyBudget: budget });
  toast(`Loaded ${txns.length} sample entries`);
};

window.addEventListener("cvx:error", (e) => {
  const d = e.detail || {};
  const msg = d.code === "permission-denied" ? "Firestore denied access — publish firestore.rules (see README)." : `Sync problem: ${d.code || d.message || "unknown error"}`;
  toast(msg, { kind: "err", duration: 7000 });
});

// ── keyboard shortcuts ────────────────────────────────────────
document.addEventListener("keydown", (e) => {
  if (!shown) return;
  if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "k") { e.preventDefault(); openPalette(); return; }
  if (e.ctrlKey || e.metaKey || e.altKey || e.target.closest("input,textarea,select,[contenteditable]") || document.querySelector(".sheet-wrap")) return;
  const k = e.key.toLowerCase();
  if (k === "n") { e.preventDefault(); app.openTxn(null, { type: "expense" }); }
  else if (k === "i") { e.preventDefault(); app.openTxn(null, { type: "income" }); }
  else if (/^[1-5]$/.test(k)) app.go(ORDER[+k - 1]);
});

// ── service worker (offline + installable PWA) ────────────────
if ("serviceWorker" in navigator && !/^(localhost|127\.0\.0\.1)$/.test(location.hostname)) {
  addEventListener("load", () => navigator.serviceWorker.register("./sw.js").catch(() => {}));
}

boot();
