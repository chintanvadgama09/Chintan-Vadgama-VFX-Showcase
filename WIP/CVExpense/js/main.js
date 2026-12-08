// App shell: boot, auth, session, routing, chrome (ticker, nav), shortcuts.
import { app } from "./ctx.js";
import { firebaseConfig, isConfigured } from "./config.js";
import { localStore, readLocal, clearLocal } from "./store.js";
import { DEFAULT_SETTINGS, compute, money, num, pctStr, change, monName, sampleData } from "./data.js";
import { t, getLang, setLang, applyStatic } from "./i18n.js";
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
applyStatic();

const ROUTES = {
  "": { v: Dashboard, i: "overview", get t() { return t("nav.overview"); } },
  ledger: { v: Ledger, i: "ledger", get t() { return t("nav.ledger"); } },
  insights: { v: Analytics, i: "insights", get t() { return t("nav.insights"); } },
  budgets: { v: Budgets, i: "budgets", get t() { return t("nav.budgets"); } },
  settings: { v: Settings, i: "settings", get t() { return t("nav.settings"); } },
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
  buildNav();
  bindActions();
  initSpotlight();
  if (isConfigured()) {
    try {
      app.fb = await import("./firebase.js");
      await app.fb.init(firebaseConfig);
    } catch (e) {
      console.error(e); app.fb = null;
      authNote(t("auth.fb_fail"));
    }
  } else {
    authNote(t("auth.not_conf"));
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
    const langChanged = snap.settings.lang && snap.settings.lang !== getLang();
    if (langChanged) setLang(snap.settings.lang);
    app.A = compute(app.state.txns, app.state.settings);
    if (langChanged && shown) return app.relang();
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
  toast(t("toast.found", { n: local.txns.length }), {
    action: t("toast.move"), duration: 12000,
    onAction: async () => { await app.store.bulkAdd(local.txns); clearLocal(); toast(t("toast.moved", { n: local.txns.length })); },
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
  scramble($(".auth-h"), t("auth.h"), 900);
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
  if (c === "auth/unauthorized-domain") return t("auth.unauth", { host: location.hostname });
  if (c === "auth/configuration-not-found" || c === "auth/operation-not-allowed") return t("auth.not_enabled");
  if (c === "auth/network-request-failed") return t("auth.network");
  return t("auth.failed", { code: c ? ` (${c})` : "" });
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
// Nav markup depends on the language, so it can be rebuilt; the click handler is bound once.
function buildNav() {
  $("#rail-nav").innerHTML = ORDER.slice(0, 4).map((k) => `<a href="#/${k}" class="nav-a" data-route="${k}" data-tip="${esc(ROUTES[k].t)}" aria-label="${esc(ROUTES[k].t)}">${icon(ROUTES[k].i)}</a>`).join("") + `<span class="nav-ind" aria-hidden="true"></span>`;
  $("#rail-foot").innerHTML = `<a href="#/settings" class="nav-a" data-route="settings" data-tip="${esc(ROUTES.settings.t)}" aria-label="${esc(ROUTES.settings.t)}">${icon("settings")}</a>`;
  $("#tabbar").innerHTML = ["", "ledger", "+", "insights", "budgets"].map((k) => k === "+"
    ? `<button type="button" class="tab-add" data-action="add" aria-label="${esc(t("app.add_entry"))}">${icon("plus")}</button>`
    : `<a href="#/${k}" class="tab" data-route="${k}">${icon(ROUTES[k].i)}<span>${esc(ROUTES[k].t)}</span></a>`).join("");
  $$(".logo-dots").forEach((n) => (n.innerHTML = dots9()));
}
function bindActions() {
  document.addEventListener("click", (e) => {
    const a = e.target.closest("[data-action]");
    if (!a) return;
    if (a.dataset.action === "add") app.openTxn(null, { type: "expense" });
    if (a.dataset.action === "palette") openPalette();
  });
}

function renderChrome() {
  const A = app.A, c = app.state.settings.currency, tk = $("#ticker"), mon = monName(A.m);
  const d7 = change(A.last7, A.prev7);
  const items = [
    ["out", t("tk.spent", { m: mon }), money(A.monthOut, c)],
    ["in", t("tk.income", { m: mon }), money(A.monthIn, c)],
    "|",
    ["d7", t("tk.d7"), d7 == null ? t("tk.new") : pctStr(d7), d7 > 0 ? "up" : d7 < 0 ? "down" : ""],
    ["avg", t("tk.avg"), money(A.avg30, c)],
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
  const label = ["local", "synced", "pending", "offline", "error"].includes(s) ? t("sync." + s) : s;
  sy.dataset.s = s; sy.lastChild.textContent = label; sy.title = t(s === "local" ? "sync.t_local" : "sync.t_cloud");

  const u = app.state.user;
  const nm = u ? (u.displayName || u.email || "You").split(" ")[0] : t("who.guest");
  $$(".who").forEach((w) => (w.innerHTML = `<span class="who-t"><b>${esc(nm.toUpperCase())}</b><small>${u ? "#" + u.uid.slice(-4).toUpperCase() : esc(t("who.local"))}</small></span><span class="avatar">${u && u.photoURL ? `<img src="${esc(u.photoURL)}" alt="" referrerpolicy="no-referrer">` : esc(nm[0].toUpperCase())}</span>`));
}

// ── router ────────────────────────────────────────────────────
function route(instant = false) {
  if (!shown) return;
  if (instant instanceof Event) instant = false;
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
  if (currentKey === null || reduced() || instant) swap();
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
  toast(t("toast.sample", { n: txns.length }));
};

// Re-render everything in the current language (called after setLang).
app.relang = () => {
  applyStatic();
  buildNav();
  if (!shown) return;
  app.A = compute(app.state.txns, app.state.settings);
  const tk = $("#ticker"); tk.innerHTML = ""; delete tk.dataset.built;
  renderChrome();
  currentKey = null; // re-mount the current view without the leave fade
  route(true);
};
app.setLang = (l) => {
  if (l === getLang()) return;
  setLang(l);
  app.relang();
  if (app.store && app.state.settings.lang !== l) app.store.saveSettings({ lang: l });
};

window.addEventListener("cvx:error", (e) => {
  const d = e.detail || {};
  const msg = d.code === "permission-denied" ? t("err.denied") : t("err.sync", { e: d.code || d.message || "unknown error" });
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
