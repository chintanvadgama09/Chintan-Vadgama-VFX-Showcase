// App shell: boot, auth, session, routing, chrome (sidebar, top bar), shortcuts.
import { app } from "./ctx.js";
import { firebaseConfig, isConfigured } from "./config.js";
import { localStore, readLocal, clearLocal } from "./store.js";
import { DEFAULT_SETTINGS, compute, money, sampleData, catById, longDay, today } from "./data.js";
import { t, getLang, setLang, applyStatic } from "./i18n.js";
import { $, $$, esc, odometer, toast, initSpotlight, initTips, reduced } from "./ui.js";
import { icon, dots9 } from "./icons.js";
import { openTxn } from "./txn-sheet.js";
import { openPalette } from "./palette.js";
import * as Dashboard from "./views/dashboard.js";
import * as Ledger from "./views/ledger.js";
import * as Analytics from "./views/analytics.js";
import * as Lending from "./views/lending.js";
import * as Budgets from "./views/budgets.js";
import * as Settings from "./views/settings.js";
import * as TripPage from "./views/trip.js";
import { cleanPerson, mergePeople, openLoan } from "./lend.js";
import { cleanTrip, shares, mergeTrips, sampleTrip, readCode, openJoin, openSpend, removeCost, tripOf, checkWaits } from "./trip.js";
import { initAppearance, applyAccent } from "./appearance.js";

initAppearance();
applyStatic();

const ROUTES = {
  "": { v: Dashboard, i: "overview", get t() { return t("nav.overview"); } },
  ledger: { v: Ledger, i: "ledger", get t() { return t("nav.ledger"); } },
  lending: { v: Lending, i: "people", get t() { return t("nav.friends"); } },
  insights: { v: Analytics, i: "insights", get t() { return t("nav.insights"); } },
  budgets: { v: Budgets, i: "budgets", get t() { return t("nav.budgets"); } },
  settings: { v: Settings, i: "settings", get t() { return t("nav.settings"); } },
  trip: { v: TripPage, i: "people", under: "lending", get t() { return t("nav.friends"); } },
};
const ORDER = ["", "ledger", "lending", "insights", "budgets", "settings"];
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

// An invitation: ./?trip=CODE. Remembered through the sign-in, whichever way that goes.
app.pendingJoin = (c) => LS.set("cvx:join", c);
(() => {
  const c = readCode(new URLSearchParams(location.search).get("trip") || "");
  if (!c) return;
  app.pendingJoin(c);
  history.replaceState(null, "", location.pathname + (location.hash || "#/"));
})();
const pendingCode = () => readCode(LS.get("cvx:join") || "");

// ── theme ─────────────────────────────────────────────────────
function applyTheme(t) {
  document.documentElement.dataset.theme = t;
  $('meta[name="theme-color"]').content = t === "light" ? "#f6f6f7" : "#111113";
  LS.set("cvx:theme", t);
  $(".tb-theme").innerHTML = icon(t === "light" ? "moon" : "sun");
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
  initTips();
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
}

function startSession(store, user) {
  endSession();
  app.store = store;
  app.state.user = user;
  app.state.mode = store.kind;
  unsub = store.subscribe((snap) => {
    app.state.own = snap.txns;
    app.state.trips = (snap.trips || []).map((r) => cleanTrip(r, r.shared ? user?.uid : null)).filter(Boolean).sort((a, b) => a.done - b.done || b.last - a.last);
    app.state.people = (snap.people || []).map(cleanPerson).filter(Boolean);
    app.state.settings = { ...DEFAULT_SETTINGS, ...snap.settings };
    // your share of what a group spent counts like any other entry; what you paid for the others does not
    app.state.txns = snap.txns.concat(...app.state.trips.map((T) => shares(T, app.state.settings.currency)));
    app.state.status = snap.status;
    if (snap.settings.accent) applyAccent(snap.settings.accent);
    const langChanged = snap.settings.lang && snap.settings.lang !== getLang();
    if (langChanged) setLang(snap.settings.lang);
    app.A = compute(app.state.txns, app.state.settings);
    if (langChanged && shown) return app.relang();
    renderChrome();
    if (!shown) { shown = true; showApp(); route(); openPendingAdd(); if (pendingCode()) setTimeout(() => document.querySelector(".sheet-wrap") || openJoin(pendingCode()), 500); }
    else { current?.update?.(); dispatchEvent(new Event("cvx:people")); }
    if (store.kind === "cloud") checkWaits();
    if (store.kind === "cloud" && !offeredImport) offerImport();
  });
}

function offerImport() {
  offeredImport = true;
  const local = readLocal();
  const n = local.txns.length + local.people.length + local.trips.length;
  if (!n) return;
  toast(t("toast.found", { n }), {
    action: t("toast.move"), duration: 12000,
    onAction: async () => { Settings.fillSettings(local.settings); await app.store.bulkAdd(local.txns); mergePeople(local.people, app.state.people); mergeTrips(local.trips); clearLocal(); toast(t("toast.moved", { n })); },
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
  const code = pendingCode();
  if (code) {
    authNote(t("tr.auth"));
    if (/Android/.test(navigator.userAgent) && !$("#btn-app")) $("#btn-local").insertAdjacentHTML("beforebegin", `<a id="btn-app" class="btn lg" href="cvexpense://join/${code}">${esc(t("tr.open_app"))}</a>`);
  }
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
  const link = (k) => `<a href="#/${k}" class="nav-a" data-route="${k}" data-side="right" data-label="${esc(ROUTES[k].t)}" aria-label="${esc(ROUTES[k].t)}">${icon(ROUTES[k].i)}<span>${esc(ROUTES[k].t)}</span><kbd>${ORDER.indexOf(k) + 1}</kbd></a>`;
  $("#side-nav").innerHTML = `<span class="nav-ind" aria-hidden="true"></span>` + ORDER.slice(0, 5).map(link).join("");
  $("#side-foot").innerHTML = link("settings");
  $(".side-search").innerHTML = `${icon("search")}<span>${esc(t("app.search"))}</span><kbd>Ctrl K</kbd>`;
  $(".side-tog").innerHTML = icon("panel");
  $(".tb-search").innerHTML = icon("search");
  $("#tabbar").innerHTML = ["", "ledger", "+", "lending", "insights"].map((k) => k === "+"
    ? `<button type="button" class="tab-add" data-action="add" aria-label="${esc(t("app.add_entry"))}">${icon("plus")}</button>`
    : `<a href="#/${k}" class="tab" data-route="${k}">${icon(ROUTES[k].i)}<span>${esc(ROUTES[k].t)}</span></a>`).join("");
  $$(".logo-dots").forEach((n) => (n.innerHTML = dots9()));
  applySide();
}
function bindActions() {
  document.addEventListener("click", (e) => {
    const a = e.target.closest("[data-action]");
    if (!a) return;
    const act = a.dataset.action;
    if (act === "add") !a.dataset.type && current?.add ? current.add() : currentKey === "lending" && !a.dataset.type ? app.openLoan() : app.openTxn(null, { type: a.dataset.type || "expense" });
    if (act === "palette") openPalette();
    if (act === "side") { LS.set("cvx:side", $("#app").classList.contains("slim") ? "open" : "slim"); applySide(); }
    if (act === "theme") { const r = a.getBoundingClientRect(); app.setTheme(document.documentElement.dataset.theme === "light" ? "dark" : "light", [r.left + r.width / 2, r.top + r.height / 2]); }
  });
}

// Sidebar: full or icons only. Narrow windows start slim unless the user opened it.
const narrow = matchMedia("(max-width: 1180px)");
function applySide() {
  const pref = LS.get("cvx:side"), slim = pref ? pref === "slim" : narrow.matches;
  $("#app").classList.toggle("slim", slim);
  // labels are hidden when slim, so they move into tooltips
  $$(".side [data-label]").forEach((n) => (slim ? (n.dataset.tip = n.dataset.label) : delete n.dataset.tip));
}
narrow.addEventListener("change", applySide);

function renderChrome() {
  const A = app.A, S = app.state.settings, c = S.currency;

  const s = app.state.status, sy = $("#sync");
  const label = ["local", "synced", "pending", "offline", "error"].includes(s) ? t("sync." + s) : s;
  sy.dataset.s = s; sy.lastChild.textContent = label; sy.dataset.tip = t(s === "local" ? "sync.t_local" : "sync.t_cloud");

  $("#page-meta").textContent = t("s.n_entries", { n: app.state.own.length });
  $("#tb-date").innerHTML = `${icon("calendar")}<span>${esc(longDay(A.t))}</span>`;
  $("#tb-date").href = "#/ledger?d=" + today();

  // top categories
  $("#side-cats").innerHTML = `<p class="side-l">${esc(t("app.top"))}</p>` + (A.cats.length ? A.cats.slice(0, 4).map((k) => {
    const m = catById(S, k.id);
    return `<a href="#/ledger?c=${encodeURIComponent(k.id)}"><span style="--c:${m.color}">${icon(m.icon)}</span><span>${esc(m.name)}</span><b>${money(k.v, c, { compact: k.v >= 1e5 })}</b></a>`;
  }).join("") : `<p class="side-none">${esc(t("app.none"))}</p>`);

  // month budget
  const sb = $("#side-bud"), p = A.budget ? A.monthOut / A.budget : 0, left = A.budget - A.monthOut;
  if (!sb.dataset.built) {
    sb.innerHTML = `<span class="sb-h"><span></span><small></small></span><b class="odo"></b><span class="sb-m"><i></i></span>`;
    sb.dataset.built = 1;
  }
  $(".sb-h span", sb).textContent = t(A.budget && left < 0 ? "app.bud_over" : "app.bud_left");
  $(".sb-h small", sb).textContent = A.budget ? Math.round(p * 100) + "%" : "";
  odometer($("b", sb), A.budget ? money(Math.abs(left), c, { dec: 0 }) : "—");
  $(".sb-m i", sb).style.transform = `scaleX(${Math.min(1, p)})`;
  sb.dataset.st = p > 1 ? "over" : p > 0.85 ? "warn" : "";

  const u = app.state.user;
  const nm = u ? u.displayName || u.email || "You" : t("who.guest");
  $$(".who").forEach((w) => (w.innerHTML = `<span class="avatar">${u && u.photoURL ? `<img src="${esc(u.photoURL)}" alt="" referrerpolicy="no-referrer">` : esc(nm[0].toUpperCase())}</span><span class="who-t"><b>${esc(nm)}</b><small>${esc(u ? u.email || "" : t("who.local"))}</small></span>`));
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
  const nav = ROUTES[key].under ?? key;
  $$("[data-route]").forEach((a) => { const on = a.dataset.route === nav; a.classList.toggle("on", on); on ? a.setAttribute("aria-current", "page") : a.removeAttribute("aria-current"); });
  moveIndicator(nav);
  $("#page-name").textContent = ROUTES[key].t;
  $("#page-ico").innerHTML = icon(ROUTES[key].i);
  document.title = `${ROUTES[key].t} — CV Expense`;
  if (currentKey === null || reduced() || instant) swap();
  else { view.classList.add("leaving"); setTimeout(swap, 140); }
}
let indKey = null;
function moveIndicator(key = indKey) {
  indKey = key;
  const ind = $(".nav-ind"), a = $(`#side-nav [data-route="${key}"]`);
  if (!ind) return;
  if (!a) { ind.style.opacity = 0; return; }
  ind.style.opacity = 1;
  ind.style.transform = `translateY(${a.offsetTop}px)`;
}
window.addEventListener("hashchange", route);
matchMedia("(max-width: 760px)").addEventListener("change", () => requestAnimationFrame(() => moveIndicator()));

// ── actions exposed to views ──────────────────────────────────
app.openTxn = (t, preset) => { if (!document.querySelector(".sheet-wrap")) t?.trip ? openSpend(t.trip, t.cost) : openTxn(t, preset); }; // a share opens the whole expense on its trip
app.removeTxn = (x) => {
  if (x.trip) { const T = tripOf(x.trip), c = T?.items.find((k) => k.id === x.cost); return c && removeCost(T, c); }
  app.store.remove(x.id);
  toast(t("l.deleted", { v: money(x.amount, app.state.settings.currency) }), { action: t("c.undo"), onAction: () => app.store.add(x) });
};
app.openLoan = (o) => { if (!document.querySelector(".sheet-wrap")) openLoan(o); };
app.loadSample = async () => {
  const { txns, budget } = sampleData(app.state.settings.currency);
  await app.store.bulkAdd(txns);
  if (!app.state.trips.length) app.store.putTrip(sampleTrip(app.state.settings.currency));
  if (!+app.state.settings.monthlyBudget) app.store.saveSettings({ monthlyBudget: budget });
  toast(t("toast.sample", { n: txns.length }));
};

// Re-render everything in the current language (called after setLang).
app.relang = () => {
  applyStatic();
  buildNav();
  if (!shown) return;
  app.A = compute(app.state.txns, app.state.settings);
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

window.addEventListener("cvx:denied", () => toast(t("tr.denied"), { kind: "err", duration: 8000 }));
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
  else if (k === "l") { e.preventDefault(); app.openLoan(); }
  else if (/^[1-6]$/.test(k)) app.go(ORDER[+k - 1]);
});

// ── service worker (offline + installable PWA) ────────────────
if ("serviceWorker" in navigator && !/^(localhost|127\.0\.0\.1)$/.test(location.hostname)) {
  addEventListener("load", () => navigator.serviceWorker.register("./sw.js").catch(() => {}));
}

boot();
