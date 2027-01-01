// Trips: people, what each of them paid, and who has to pay whom at the end.
// One record per trip, expenses in a map so several people can add at once:
// { id, kind: "trip", name, look, cur, done, createdAt, budget?, me | (owner, code, uids, admins?, ask?, paused?, asks?, log?, last?), people: { pid: { name, at, uid?, upi? } },
//   items: { eid: { kind: "spend", amount, note, date, by, createdAt, category, split: { pid: amount }, mode } | { kind: "pay", …, by, to } } }
// Your own trips live with your settings; from the first invitation on a trip lives where everybody in it can see it.
// A change to a shared trip always carries a line for its activity list (`log`, and `last` says which line is new): the rules
// use it to see who changes what. `u` on an expense is the account that added it. Roles, budget and UPI IDs are set in the app.
// The Android app (data/Trip.kt) reads and writes the same records, so both must do the sums in the same way.
import { app } from "./ctx.js";
import { $, $$, h, esc, openSheet, seg, toast, haptic, armed, isPhone } from "./ui.js";
import { icon } from "./icons.js";
import { CURRENCIES, catList, catById, cash, today, addDays, fmtDay } from "./data.js";
import { amtHtml, padHtml, amountPad } from "./pad.js";
import { guessCat, splitNote } from "./guess.js";
import { face, send, confetti } from "./lend.js";
import { t } from "./i18n.js";

const isDate = (s) => /^\d{4}-\d{2}-\d{2}$/.test(s || "") && !isNaN(Date.parse(s));
export const paise = (v) => Math.round(v * 100);
const obj = (v) => (v && typeof v === "object" && !Array.isArray(v) ? v : {});

function cleanCost(id, e) {
  const amount = +e?.amount, pay = e?.kind === "pay", by = String(e?.by || ""), to = String(e?.to || "");
  if (!id || !(amount > 0) || amount >= 1e12 || !isDate(e.date) || !by || (pay && (!to || to === by))) return null;
  const split = {};
  if (!pay) {
    for (const [k, v] of Object.entries(obj(e.split))) if (+v > 0) split[k] = +v;
    // the parts must add up to the whole, or the balances would not: whatever is off belongs to whoever paid
    const off = paise(amount) - Object.values(split).reduce((s, v) => s + paise(v), 0);
    if (off) { const mine = paise(split[by] || 0) + off; if (mine < 0) return null; if (mine) split[by] = mine / 100; else delete split[by]; }
  }
  return { id, pay, amount, note: String(e.note || "").slice(0, 80), category: String(e.category || "other"), date: e.date, by, to: pay ? to : "", split, even: e.mode !== "exact", at: +e.createdAt || 0, own: String(e.u || "") };
}
const rawCost = (c) => ({ kind: c.pay ? "pay" : "spend", amount: c.amount, note: c.note, date: c.date, by: c.by, createdAt: c.at, ...(c.pay ? { to: c.to } : { category: c.category, split: c.split, mode: c.even ? "even" : "exact" }), ...(c.own ? { u: c.own } : {}) });
const rawMate = (m) => ({ name: m.name, at: m.at, ...(m.uid ? { uid: m.uid } : {}), ...(m.upi ? { upi: m.upi } : {}) });
/** The stored form. `own`: a copy of its own (this device, a backup), otherwise as it lies in the shared place. */
export const rawTrip = (T, own = !T.shared) => ({
  id: T.id, kind: "trip", name: T.name, look: T.look, cur: T.cur, done: T.done, createdAt: T.createdAt,
  people: Object.fromEntries(T.people.map((m) => [m.id, rawMate(m)])), items: Object.fromEntries(T.items.map((c) => [c.id, rawCost(c)])),
  ...(T.budget > 0 ? { budget: T.budget } : {}),
  ...(own ? { me: T.me } : { owner: T.owner, code: T.code, uids: T.uids }),
});
export const raw = { cost: rawCost, mate: rawMate };

/** A stored record made safe and worked out. `uid`: your account when the trip is shared, so it knows which of the people is you. */
export function cleanTrip(r, uid = null) {
  const id = String(r?.id || ""), name = String(r?.name || "").trim().slice(0, 60);
  if (!id || !name) return null;
  const people = Object.entries(obj(r.people)).filter(([, p]) => p && typeof p === "object").map(([k, p]) => ({ id: k, name: String(p.name || "").trim().slice(0, 40), uid: String(p.uid || ""), at: +p.at || 0, upi: String(p.upi || "") }));
  const me = uid ? people.find((p) => p.uid === uid)?.id || "" : String(r.me || "");
  people.sort((a, b) => (a.id !== me) - (b.id !== me) || a.at - b.at);
  const items = Object.entries(obj(r.items)).map(([k, e]) => cleanCost(k, e)).filter(Boolean).sort((a, b) => b.date.localeCompare(a.date) || b.at - a.at);
  const T = { id, name, look: Math.min(5, Math.max(0, r.look | 0)), cur: /^[A-Z]{3}$/.test(r.cur || "") ? r.cur : "INR", shared: !!uid, owner: String(r.owner || ""), code: String(r.code || ""), uids: Array.isArray(r.uids) ? r.uids : [], people, items, me, done: r.done === true, createdAt: +r.createdAt || 0,
    acc: uid || "", admins: Array.isArray(r.admins) ? r.admins : [], ask: r.ask === true, paused: r.paused === true, budget: Math.max(0, +r.budget || 0),
    asks: Object.entries(obj(r.asks)).map(([k, a]) => ({ uid: k, name: String(a?.name || "?").slice(0, 40), at: +a?.at || 0 })).sort((a, b) => a.at - b.at),
    log: Object.entries(obj(r.log)).map(([k, l]) => ({ id: k, at: +l?.at || 0 })).sort((a, b) => b.at - a.at).map((l) => l.id) };
  return work(T);
}
/** May change everything about the trip: whoever started it, and the admins they chose. */
export const boss = (T) => !T.shared || T.owner === T.acc || T.admins.includes(T.acc);
/** The account that added it. Older entries don't say, so there it is whoever paid. */
const adder = (T, c) => c.own || T.people.find((p) => p.id === c.by)?.uid || "";
/** Your own, or anything if you are an admin. In a finished trip only payments still move. */
export const canChange = (T, c) => (!T.done || c.pay) && (boss(T) || adder(T, c) === T.acc);
const canRemove = (T, p) => p.id !== T.me && boss(T) && (p.uid ? T.shared && p.uid !== T.owner && (T.owner === T.acc || !T.admins.includes(p.uid)) : !involved(T, p.id));
function work(T) {
  const bal = Object.fromEntries(T.people.map((p) => [p.id, 0])), add = (k, v) => (bal[k] = (bal[k] || 0) + v);
  let total = 0, mine = 0;
  for (const c of T.items) {
    add(c.by, paise(c.amount));
    if (c.pay) add(c.to, -paise(c.amount));
    else { total += paise(c.amount); mine += paise(c.split[T.me] || 0); for (const [k, v] of Object.entries(c.split)) add(k, -paise(v)); }
  }
  const days = T.items.filter((c) => !c.pay).map((c) => c.date).sort();
  return Object.assign(T, { balance: bal, total: total / 100, mine: mine / 100, my: (bal[T.me] || 0) / 100, moves: settleMoves(bal, T.me), last: Math.max(T.createdAt, ...T.items.map((c) => c.at)), from: days[0] || "", to: days.at(-1) || "", unclaimed: T.shared && !T.me });
}
/** The fewest payments that settle everything, biggest first, your own on top. */
export function settleMoves(bal, me) {
  const side = (s) => Object.entries(bal).filter(([, v]) => v * s > 0).map(([id, v]) => ({ id, v: v * s })).sort((a, b) => b.v - a.v || (a.id < b.id ? -1 : 1));
  let get = side(1), owe = side(-1);
  const out = [];
  // two people who cancel each other out exactly are done with one payment
  for (const o of [...owe]) { const g = get.find((x) => x.v === o.v); if (g) { out.push({ from: o.id, to: g.id, amount: o.v / 100 }); get = get.filter((x) => x !== g); owe = owe.filter((x) => x !== o); } }
  const top = (l) => l.reduce((a, b) => (b.v > a.v ? b : a));
  while (get.length && owe.length) {
    const g = top(get), o = top(owe), v = Math.min(g.v, o.v);
    out.push({ from: o.id, to: g.id, amount: v / 100 }); g.v -= v; o.v -= v;
    get = get.filter((x) => x.v); owe = owe.filter((x) => x.v);
  }
  const mine = (m) => m.from === me || m.to === me;
  return out.sort((a, b) => mine(b) - mine(a) || b.amount - a.amount);
}
/** Equal parts to the paisa. What doesn't divide goes one paisa each to the first few, so the parts always add up. */
export function evenSplit(amount, ids, cur) {
  if (!ids.length) return {};
  const unit = cur === "JPY" ? 100 : 1, all = Math.floor(paise(amount) / unit), each = Math.floor(all / ids.length), rest = all - each * ids.length;
  return Object.fromEntries(ids.map((id, i) => [id, ((each + (i < rest ? 1 : 0)) * unit) / 100]).filter(([, v]) => v > 0));
}
export const live = (T) => !T.done && Date.now() - T.last < 21 * 864e5;
const settled = (T) => !T.moves.length;
export const involved = (T, id) => T.items.some((c) => c.by === id || c.to === id || id in c.split);
/** Your part of every expense, as entries for the charts. Trips in another currency stay out. */
export const shares = (T, cur) => (T.cur !== cur || !T.me ? [] : T.items.filter((c) => !c.pay && c.split[T.me] > 0).map((c) => ({ id: `trip:${T.id}:${c.id}`, type: "expense", amount: c.split[T.me], category: c.category, date: c.date, method: "", note: c.note, createdAt: c.at, trip: T.id, cost: c.id })));

const ABC = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
/** Nothing that looks like something else, and far too many to guess. */
export function newCode() {
  let s = "";
  while (s.length < 10) for (const b of crypto.getRandomValues(new Uint8Array(24))) if (b < 248 && s.length < 10) s += ABC[b % 31]; // 248 = 8 × 31, so every letter is equally likely
  return s;
}
/** A code or a whole invitation link, however it was typed or pasted. */
export function readCode(s) {
  const c = (/[?&#]trip=([0-9A-Za-z-]+)/.exec(s || "")?.[1] ?? String(s || "")).toUpperCase().replace(/[^A-Z0-9]/g, "");
  return c.length === 10 && [...c].every((x) => ABC.includes(x)) ? c : null;
}
export const showCode = (c) => (c.length === 10 ? c.slice(0, 5) + "-" + c.slice(5) : c);
export const SITE = "https://chintanart.in/WIP/CVExpense/";

export const tripOf = (id) => app.state.trips.find((T) => T.id === id);
export const nameOf = (T, id) => (id === T.me ? t("tr.you") : T.people.find((p) => p.id === id)?.name || "?");
export const mateName = (T, id) => T.people.find((p) => p.id === id)?.name || "?";
export const uid = () => app.state.user?.uid;
const isMe = (n) => ["Me", "मैं", "હું"].includes(n); // the stand-in name, in any of the three languages
const myName = () => (app.state.user?.displayName || "").trim().split(" ")[0].slice(0, 40) || t("ln.me");
/** Where you stand, in words and colour. */
export function standing(T) {
  if (T.asks?.length && boss(T)) return [t("tr.ask_n", { n: T.asks[0].name + (T.asks.length > 1 ? ` +${T.asks.length - 1}` : "") }), "acc"];
  if (T.unclaimed) return [t("tr.claim_hint"), "acc"];
  if (!T.items.length) return [t("tr.none"), "dim"];
  if (T.my > 0) return [`${t("ln.get")} ${cash(T.my, T.cur)}`, "ok"];
  if (T.my < 0) return [`${t("ln.owe")} ${cash(-T.my, T.cur)}`, "bad"];
  return [t(settled(T) ? "tr.even" : "tr.you_even"), "dim"];
}
export const tripDays = (T) => (!T.from ? "" : T.from === T.to ? fmtDay(T.from) : `${fmtDay(T.from)} – ${fmtDay(T.to)}`);
export const crew = (T) => t(T.people.length === 1 ? "tr.n_ppl1" : "tr.n_ppl", { n: T.people.length });
export const faces = (T, max = 5) => `<span class="faces">${T.people.slice(0, T.people.length > max ? max - 1 : max).map((p) => face(p.name || "?")).join("")}${T.people.length > max ? `<span class="face more">+${T.people.length - max + 1}</span>` : ""}</span>`;

// ── pictures ──────────────────────────────────────────────────
// Six small places in one hue each. The colours come from the theme (.sc in app.css), the moving parts stop after a while.
const wave = (y, a, w = 160) => { let d = `M-160 130V${y}`; for (let x = -160; x < 640; x += w) d += `q${w / 4} ${-a} ${w / 2} 0t${w / 2} 0`; return d + "V130z"; };
const SCENE = [
  () => `<circle class="k2" cx="232" cy="56" r="34"/><circle class="k9 rise-in" cx="232" cy="56" r="21"/><path class="k3 sway" d="${wave(74, 9)}"/><g class="sail"><path class="ft" d="M70 50l15 24H70zM60 77h32l-7 8H66z"/></g><path class="k5 sway b" d="${wave(90, 10, 200)}"/><path class="k7 sway c" d="${wave(106, 8)}"/>`,
  () => `<circle class="k9 rise-in" cx="244" cy="34" r="14"/><path class="k3 up" d="M-20 130V66L46 34l52 20 58-32 62 34 54-22 70 40v56z"/><path class="ft up" d="M156 22l24 13-9-1-7 7-8-5-9 5-10-5z" opacity=".85"/><path class="k5 up b" d="M-20 130V88l54-22 58 18 60-32 66 26 56-18 66 28v42z"/><path class="k7 up c" d="M-20 130v-26l60-16 70 14 74-18 72 16 84-14v44z"/>`,
  () => `<circle class="k9 rise-in" cx="66" cy="38" r="15"/>${[34, 52, 42, 70, 50, 84, 46, 62, 38, 56, 30].map((v, i) => { const H = v * 1.2, x = i * 32 - 16; return `<rect class="${i % 2 ? "k3" : "k5"} up" style="--i:${i}" x="${x}" y="${120 - H}" width="${i % 2 ? 33 : 28}" height="${H + 9}" rx="2"/>` + (i % 2 ? "" : Array.from({ length: Math.floor(H / 16) }, (_, r) => [0, 1].map((k) => ((i * 7 + r * 3 + k * 5) % 4 ? `<rect class="win" style="--i:${(i * 5 + r * 3 + k * 7) % 10}" x="${x + 6 + k * 12}" y="${120 - H + 8 + r * 16}" width="4.500" height="6"/>` : "")).join("")).join("")); }).join("")}`,
  () => `<circle class="k9 rise-in" cx="160" cy="54" r="23"/><path class="k3 up" d="M-20 130V76L46 46l52 20 58-32 62 34 54-22 70 40v44z"/><path class="k5 up b" d="M-20 130V94l54-22 58 18 60-30 66 24 56-18 66 28v36z"/><rect class="k5" y="82" width="320" height="50"/><path class="rd" d="M156 82h8l90 48H66z"/><path class="dash" d="M160 84V132"/>`,
  () => `<circle class="k9 rise-in" cx="250" cy="34" r="14"/><path class="k3 up" d="M-20 130V96q150-34 360 4v30z"/><g class="k5 up b"><path d="M50 72h3v28h-3zM80 78h2.500v22H80zM274 74h3v26h-3z"/><circle cx="51.500" cy="70" r="17"/><circle cx="81" cy="74" r="12"/><circle cx="275.500" cy="70" r="15"/></g><g class="up c"><path class="k9" d="M140 62h56v40h-56z"/><path class="ft" d="M132 64l36-30 36 30z"/><rect class="bgf" x="150" y="80" width="13" height="22" rx="2"/><rect class="win" style="--i:4" x="173" y="76" width="13" height="13" rx="2"/></g><g class="smoke"><circle cx="190" cy="32" r="4"/><circle cx="194" cy="22" r="5"/><circle cx="200" cy="11" r="6"/></g>`,
  () => [0, 1].map((r) => `<path class="str" d="M-10 ${18 + r * 24}q85 ${58 + r * 12} 170 0t0 0M160 ${18 + r * 24}q85 ${58 + r * 12} 170 0"/>` + Array.from({ length: 8 }, (_, i) => { const u = ((i % 4) + .5) / 4, x = (i < 4 ? -10 : 160) + u * 170, y = 18 + r * 24 + 2 * u * (1 - u) * (58 + r * 12) + 6; return `<circle class="bulb" style="--i:${i * 3 + r * 5};--c:var(--b${(i + r) % 4})" cx="${x.toFixed(1)}" cy="${y.toFixed(1)}" r="5"/>`; }).join("")).join("") + Array.from({ length: 12 }, (_, i) => `<rect class="conf" style="--i:${i};--c:var(--b${i % 4})" x="${(i * 121) % 320}" y="${70 + ((i * 37) % 44)}" width="5" height="3" rx="1"/>`).join(""),
];
export const SCENES = SCENE.length;
export const scene = (look, cls = "") => `<svg class="sc sc${look} ${cls}" viewBox="0 0 320 120" preserveAspectRatio="xMidYMax slice" aria-hidden="true">${(SCENE[look] || SCENE[0])()}</svg>`;
/** Coins travel from the one who pays to the one who gets it, then an arrow stays. */
export const flow = (cls = "") => `<span class="flow ${cls}" aria-hidden="true"><i></i><i></i><i></i><svg viewBox="0 0 8 12"><path d="M1.500 1.500L6 6l-4.500 4.500"/></svg></span>`;

// ── what you can do ───────────────────────────────────────────
/** The line for the activity list. Your own trips don't keep one. */
const act = (T, k, on = "", n = "", v = 0) => (!T.shared ? null : { key: app.store.newId(), line: { u: T.acc, a: (!T.me || isMe(mateName(T, T.me)) ? myName() : mateName(T, T.me)).slice(0, 40), at: Date.now(), k, id: on, ...(n ? { n: n.slice(0, 80) } : {}), ...(v ? { v } : {}) } });
const now = (T) => tripOf(T.id) || T; // an undo may come long after the screen it was offered on
const label = (T, c) => (c.pay ? `${mateName(T, c.by)} → ${mateName(T, c.to)}` : c.note || catById(app.state.settings, c.category).name);
/** Who added it never changes, and only an admin can put back something of somebody else. */
function putCost(T, c) {
  T = now(T);
  const old = T.items.find((x) => x.id === c.id), own = !T.shared ? c.own || "" : old ? old.own : boss(T) ? adder(T, c) || T.acc : T.acc;
  app.store.putCost(T, { ...c, own }, act(T, old ? "edit" : c.pay ? "pay" : "add", c.id, label(T, c), c.amount));
}
const dropCost = (T, c) => { T = now(T); app.store.dropCost(T, c.id, act(T, c.pay ? "unpay" : "del", c.id, label(T, c), c.amount)); };
/** Says why not, if not. */
function free(T, c, old) {
  if (old ? canChange(T, old) : !T.done || c.pay) return true;
  toast(t(T.done ? "tr.done_lock" : "tr.not_own"), { kind: "err", duration: 6000 });
  return false;
}
export function answer(T, who, yes) {
  T = now(T); const a = T.asks.find((x) => x.uid === who); if (!a || !boss(T)) return;
  app.store.answer(T, who, yes, act(T, yes ? "in" : "no", who, a.name)); haptic(18); if (yes) toast(t("tr.is_in", { n: a.name }));
}
/** Trips you asked to join. An entry goes away once you are in, or after two weeks without an answer. */
export const waits = () => (Array.isArray(app.state.settings.asks) ? app.state.settings.asks : []).filter((w) => w?.trip);
export function cancelWait(id) { app.store.unask?.(id, myName()); app.store.saveSettings({ asks: waits().filter((w) => w.trip !== id) }); }
const answered = new Set();
export function checkWaits() {
  const over = waits().filter((w) => (tripOf(w.trip) || Date.now() - w.at > 14 * 864e5) && !answered.has(w.trip)); if (!over.length) return;
  over.forEach((w) => answered.add(w.trip)); app.store.saveSettings({ asks: waits().filter((w) => !over.includes(w)) });
  const T = over.map((w) => tripOf(w.trip)).find(Boolean); if (T) toast(t("tr.you_in", { n: T.name }));
}
export function newTrip(name, look, others) {
  const now = Date.now(), S = app.state.settings;
  const people = [myName(), ...others].map((n, i) => ({ id: app.store.newId(), name: n.trim().slice(0, 40), uid: "", at: now + i }));
  const T = work({ id: app.store.newId(), name: name.trim().slice(0, 60), look, cur: S.currency, shared: false, owner: "", code: "", uids: [], people, items: [], me: people[0].id, done: false, createdAt: now });
  app.store.putTrip(T);
  return T;
}
export function addCost(T, c, { quiet = false } = {}) {
  T = now(T);
  const old = T.items.find((x) => x.id === c.id);
  if (!free(T, c, old)) return;
  putCost(T, c);
  const after = work({ ...T, items: [...T.items.filter((x) => x.id !== c.id), c] });
  if (c.pay && settled(after) && !settled(T)) confetti();
  const undo = () => (old ? putCost(T, old) : dropCost(T, c));
  if (quiet) return undo;
  const v = cash(c.amount, T.cur);
  toast(!c.pay ? `${T.name} · ${v}` : c.by === T.me ? t("tr.paid_to", { v, n: mateName(T, c.to) }) : t("tr.paid_by", { v, n: mateName(T, c.by), m: c.to === T.me ? t("tr.you_obj") : mateName(T, c.to) }), { action: t("c.undo"), onAction: undo });
  return undo;
}
export function removeCost(T, c) {
  T = now(T); if (!free(T, c, c)) return;
  dropCost(T, c);
  toast(t("l.deleted", { v: cash(c.amount, T.cur) }), { action: t("c.undo"), onAction: () => putCost(T, c) });
}
/** An entry of yours was for the whole group: from now on it is in the trip, paid by you, and only your share counts. */
export function moveToTrip(x, T) {
  T = now(T); if (T.done || !T.me) return;
  const c = { id: app.store.newId(), pay: false, amount: x.amount, note: x.note || "", category: x.category, date: x.date, by: T.me, to: "", split: evenSplit(x.amount, T.people.map((p) => p.id), T.cur), even: true, at: x.createdAt || Date.now() };
  putCost(T, c); app.store.remove(x.id);
  toast(t("tr.moved", { n: T.name, v: cash(c.split[T.me] || 0, T.cur) }), { action: t("c.undo"), duration: 6000, onAction: () => { dropCost(T, c); app.store.add(x); } });
}
export function closeTrip(T, done) {
  const go = (d) => { const N = now(T); app.store.patchTrip(N, { done: d }, act(N, d ? "done" : "open")); };
  if (!boss(now(T))) return toast(t("tr.only_admin"), { kind: "err" });
  go(done); if (done && settled(T) && T.items.length) confetti();
  toast(t(done ? "tr.closed" : "tr.reopened", { n: T.name }), { action: t("c.undo"), onAction: () => go(!done) });
}
/** Your own trip can come back; one that others are in is really gone (or left), which is why the button asks first. */
function removeTrip(T) {
  app.store.dropTrip(T, act(T, "leave", T.me || T.acc)); app.go("lending");
  if (T.shared) toast(t(T.owner === uid() ? "s.removed" : "tr.left", { n: T.name }));
  else toast(t("s.removed", { n: T.name }), { action: t("c.undo"), duration: 8000, onAction: () => app.store.putTrip(T) });
}
/** Brings over trips from this device or a backup. One that is here already keeps its own version and only gains what it lacks. */
export function mergeTrips(list) {
  let n = 0;
  for (const r of Array.isArray(list) ? list : []) {
    const T = cleanTrip(r); if (!T) continue;
    const here = tripOf(T.id);
    if (!here) { app.store.putTrip(T); n++; continue; }
    if (here.done) continue; // finished: nothing is added any more
    const fresh = T.items.filter((c) => !here.items.some((x) => x.id === c.id) && [c.by, c.to, ...Object.keys(c.split)].every((id) => !id || here.people.some((p) => p.id === id)));
    fresh.forEach((c) => putCost(here, c)); if (fresh.length) n++;
  }
  return n;
}
/** A finished-looking trip to play with. */
export function sampleTrip(cur) {
  const rate = CURRENCIES.find((c) => c[0] === cur)?.[3] ?? 1, now = Date.now(), all = ["m0", "m1", "m2", "m3"];
  const items = [[4, 0, 6400, "travel", "Hotel"], [4, 1, 1850, "food", "Beach dinner"], [3, 2, 1200, "transport", "Scooters", all.slice(1)], [3, 0, 960, "food", "Lunch"], [2, 3, 2400, "fun", "Boat ride"], [2, 1, 480, "food", "Ice cream"]].map(([d, by, a, category, note, ids = all], i) => {
    const amount = Math.max(1, Math.round(a * rate));
    return { id: "c" + i, pay: false, amount, note, category, date: addDays(today(), -d), by: "m" + by, to: "", split: evenSplit(amount, ids, cur), even: true, at: now - d * 864e5 + i };
  });
  return work({ id: app.store.newId(), name: "Goa", look: 0, cur, shared: false, owner: "", code: "", uids: [], people: [t("ln.me"), "Asha", "Ravi", "Zoya"].map((name, i) => ({ id: "m" + i, name, uid: "", at: now + i })), items, me: "m0", done: false, createdAt: now });
}
/** After joining: this is me. No id: I wasn't in the list yet. */
export function claim(T, id) {
  T = now(T); const m = T.people.find((p) => p.id === id), upi = app.state.settings.upi || "";
  const me = m ? { ...m, uid: uid(), upi: upi || m.upi } : { id: app.store.newId(), name: myName(), uid: uid(), at: Date.now(), upi };
  app.store.putMate(T, me, act(T, "claim", me.id, me.name)); haptic(18);
}

/** Runs something that needs the server and says plainly what went wrong. */
async function online(btn, run) {
  if (btn.classList.contains("busy")) return false;
  btn.classList.add("busy");
  let timer;
  try { await Promise.race([run(), new Promise((_, no) => (timer = setTimeout(() => no({ code: "unavailable" }), 20000)))]); return true; }
  catch (e) {
    console.error(e);
    toast(e.code === "no-code" ? t("tr.no_code") : e.code === "paused" ? t("tr.paused_msg") : e.code === "permission-denied" ? t("tr.no_rules") : e.code === "unavailable" ? t("auth.network") : t("err.sync", { e: e.code || e.message }), { kind: "err", duration: 8000 });
    return false;
  } finally { clearTimeout(timer); btn.classList.remove("busy"); }
}

// ── an expense ────────────────────────────────────────────────
const dateChips = (date) => {
  const y = addDays(today(), -1), quick = date === today() || date === y;
  return `<button type="button" class="chip" data-d="${today()}" aria-pressed="${date === today()}">${t("tx.today")}</button><button type="button" class="chip" data-d="${y}" aria-pressed="${date === y}">${t("tx.yesterday")}</button>
    <label class="chip chip-date" aria-pressed="${!quick}">${icon("calendar")}<span>${quick ? t("tx.pick") : fmtDay(date)}</span><input type="date" value="${date}" aria-label="${t("tx.pick")}"></label>`;
};
const chip = (on, attr, html, style = "") => `<button type="button" class="chip" ${attr} aria-pressed="${!!on}"${style}>${html}</button>`;
/** Opens `make(close)` as a sheet whose form saves on Enter. */
function formSheet(el, save, opts) {
  $("[data-close]", el).addEventListener("click", () => sheet.close());
  el.addEventListener("submit", (e) => { e.preventDefault(); save(); });
  el.addEventListener("keydown", (e) => { if (e.key === "Enter" && !e.defaultPrevented && !e.target.closest("button")) { e.preventDefault(); save(); } });
  const sheet = openSheet(el, opts);
  el.tabIndex = -1;
  setTimeout(() => { if (!isPhone()) el.focus({ preventScroll: true }); }, 80);
  return sheet;
}

export function openSpend(tid, cid = null) {
  const T = tripOf(tid); if (!T) return;
  const old = cid && T.items.find((c) => c.id === cid);
  if (old && !canChange(T, old)) return openSee(T, old);
  if (old?.pay) return openSettle(tid, old);
  const S = app.state.settings;
  let cat = old?.category || "food", chose = !!old, date = old?.date || today(), by = old?.by || T.me, even = old ? old.even : true;
  const who = new Set(old ? Object.keys(old.split) : T.people.map((p) => p.id)), parts = {};
  if (old && !old.even) for (const p of T.people) parts[p.id] = old.split[p.id] || 0;
  const el = h(`<form class="tx" data-t autocomplete="off" novalidate>
    <header class="tx-head sheet-drag"><h2>${esc(old ? t("tx.edit") : T.name)}</h2><button type="button" class="icon-btn" data-close aria-label="${t("c.close")}">${icon("x")}</button></header>
    ${amtHtml(T.cur)}
    <div class="tx-side">
      <input class="field" data-note maxlength="80" placeholder="${esc(t("tr.what_ph"))}" aria-label="${esc(t("tx.note"))}" value="${esc(old?.note || "")}" enterkeyhint="done">
      <p class="lab">${t("tx.category")}</p><div class="chips cats" data-cats></div>
      <p class="lab">${t("tr.paid_by_t")}</p><div class="chips" data-by></div>
      <div class="sp-h"><div data-mode></div><span class="none" data-say></span></div><div data-who></div>
      <p class="lab">${t("tx.when")}</p><div class="chips" data-dates></div>
    </div>
    ${padHtml()}
    <footer class="tx-foot">${old ? `<button type="button" class="btn danger" data-del>${icon("trash")}<span>${t("c.delete")}</span></button>` : ""}<button type="submit" class="btn solid btn-save"><span>${t(old ? "tx.save_ch" : "tx.save")}</span><kbd>Enter</kbd></button></footer></form>`);
  const q = (s) => $(s, el), note = q("[data-note]"), say = q("[data-say]"), box = q("[data-who]");
  const ids = () => T.people.map((p) => p.id).filter((id) => who.has(id));
  const left = () => paise(pad.value) - Object.values(parts).reduce((s, v) => s + paise(v), 0);
  const cats = () => (q("[data-cats]").innerHTML = catList(S, "expense").map((c) => `<button type="button" class="chip cat" style="--c:${c.color}" data-c="${esc(c.id)}" aria-pressed="${c.id === cat}">${icon(c.icon)}<span>${esc(c.name)}</span></button>`).join(""));
  const payer = () => (q("[data-by]").innerHTML = T.people.map((p) => chip(p.id === by, `data-p="${esc(p.id)}"`, esc(nameOf(T, p.id)))).join(""));
  const dates = () => (q("[data-dates]").innerHTML = dateChips(date));
  const sums = () => {
    const l = left(), off = even ? !who.size : l !== 0;
    say.textContent = even ? (who.size ? t("ln.each", { v: cash(Object.values(evenSplit(pad.value, ids(), T.cur))[0] || 0, T.cur) }) : t("tr.nobody")) : l ? t(l > 0 ? "tr.short" : "tr.over", { v: cash(Math.abs(l) / 100, T.cur) }) : t("tr.adds_up");
    say.classList.toggle("bad", off);
    $$("[data-rest]", box).forEach((b) => (b.hidden = even || !l || paise(parts[b.dataset.rest] || 0) + l < 0));
  };
  const people = () => {
    box.innerHTML = even ? `<div class="chips">${T.people.map((p) => chip(who.has(p.id), `data-w="${esc(p.id)}"`, esc(nameOf(T, p.id)))).join("")}</div>`
      : `<ul class="sp-l">${T.people.map((p) => `<li>${face(p.name || "?")}<span>${esc(nameOf(T, p.id))}</span><button type="button" class="chip" data-rest="${esc(p.id)}" hidden>${t("tr.rest")}</button><input class="field" type="number" inputmode="decimal" min="0" step="any" data-part="${esc(p.id)}" value="${parts[p.id] || ""}" placeholder="0" aria-label="${esc(nameOf(T, p.id))}"></li>`).join("")}</ul>`;
    sums();
  };
  const pad = amountPad(el, T.cur, old?.amount || 0, { onChange: () => queueMicrotask(sums) });
  cats(); payer(); dates();
  seg(q("[data-mode]"), [["even", t("tr.even_m")], ["exact", t("tr.exact_m")]], even ? "even" : "exact", (v) => {
    even = v === "even"; for (const k in parts) delete parts[k];
    if (!even) Object.assign(parts, evenSplit(pad.value, ids(), T.cur));
    people();
  });
  people();
  note.addEventListener("input", () => { const g = !chose && guessCat(note.value); if (g && g !== cat) { cat = g; cats(); $('[aria-pressed="true"]', q("[data-cats]"))?.scrollIntoView({ block: "nearest", inline: "center", behavior: "smooth" }); } });
  el.addEventListener("click", (e) => {
    const g = (a) => e.target.closest(`[data-${a}]`)?.dataset[a];
    if (g("c")) { cat = g("c"); chose = true; cats(); }
    else if (g("p")) { by = g("p"); payer(); }
    else if (g("w")) { who.has(g("w")) ? who.delete(g("w")) : who.add(g("w")); people(); }
    else if (g("d")) { date = g("d"); dates(); }
    else if (g("rest")) { parts[g("rest")] = (paise(parts[g("rest")] || 0) + left()) / 100; people(); }
    else { const i = e.target.closest(".chip-date")?.querySelector("input"); if (i) try { i.showPicker(); } catch {} return; }
    haptic();
  });
  el.addEventListener("input", (e) => { const id = e.target.dataset?.part; if (id) { parts[id] = Math.max(0, +e.target.value || 0); sums(); } });
  el.addEventListener("change", (e) => { if (e.target.type === "date" && e.target.value) { date = e.target.value; dates(); } });
  function save() {
    const two = even && !(pad.value > 0) && splitNote(note.value); // "chai 20"
    if (two) note.value = two[0];
    const amount = two ? two[1] : pad.value;
    if (!(amount > 0)) return pad.nudge();
    const split = even ? evenSplit(amount, ids(), T.cur) : Object.fromEntries(Object.entries(parts).filter(([, v]) => paise(v) > 0).map(([k, v]) => [k, paise(v) / 100]));
    if (!Object.keys(split).length || (!even && left())) { say.classList.remove("shake"); void say.offsetWidth; say.classList.add("shake"); return haptic(20); }
    addCost(tripOf(tid) || T, { id: old?.id || app.store.newId(), pay: false, amount, note: note.value.trim(), category: cat, date, by, to: "", split, even, at: old?.at || Date.now() });
    haptic(18); sheet.close();
  }
  if (old) armed(q("[data-del]"), t("tx.confirm"), () => { removeCost(tripOf(tid) || T, old); sheet.close(); });
  const sheet = formSheet(el, save, { label: t("tr.add"), width: 840 });
}

/** An expense of somebody else, to look at. */
function openSee(T, c) {
  const who = adder(T, c), name = who && who !== T.acc && T.people.find((p) => p.uid === who)?.name;
  const el = h(`<div class="tr-ed">
    <header class="tx-head sheet-drag"><h2>${esc(c.pay ? t("tr.settled_row") : c.note || catById(app.state.settings, c.category).name)}</h2><button type="button" class="icon-btn" data-close aria-label="${t("c.close")}">${icon("x")}</button></header>
    <b class="tr-fig">${cash(c.amount, T.cur)}</b>
    <p class="lab">${esc(c.pay ? `${nameOf(T, c.by)} → ${nameOf(T, c.to)}` : t(c.by === T.me ? "tr.by_you" : "tr.by", { n: nameOf(T, c.by) }))} · ${fmtDay(c.date)}</p>
    ${c.pay ? "" : `<ul class="sp-l">${T.people.filter((p) => c.split[p.id] > 0).map((p) => `<li>${face(p.name || "?")}<span>${esc(nameOf(T, p.id))}</span><b>${cash(c.split[p.id], T.cur)}</b></li>`).join("")}</ul>`}
    <p class="none">${esc(T.done && !c.pay ? t("tr.done_lock") : name ? t("tr.who_can", { n: name }) : t("tr.not_own"))}</p></div>`);
  const sheet = openSheet(el, { label: t("tr.trips"), width: 440 });
  $("[data-close]", el).addEventListener("click", () => sheet.close());
}

// ── settling up ───────────────────────────────────────────────
export function openSettle(tid, m) {
  const T = tripOf(tid); if (!T) return;
  const old = m.id ? m : null, from = old ? old.by : m.from, to = m.to;
  if (old && !canChange(T, old)) return openSee(T, old);
  const el = h(`<form class="tx one" data-t autocomplete="off" novalidate>
    <header class="tx-head sheet-drag"><h2>${t("tr.settle_t")}</h2><button type="button" class="icon-btn" data-close aria-label="${t("c.close")}">${icon("x")}</button></header>
    <div class="st-ppl"><div>${face(mateName(T, from), "lg")}<b>${esc(nameOf(T, from))}</b></div>${flow("ok")}<div>${face(mateName(T, to), "lg")}<b>${esc(nameOf(T, to))}</b></div></div>
    ${amtHtml(T.cur)}<p class="none st-b">${t("tr.settle_b")}</p>${padHtml()}
    <footer class="tx-foot">${old ? `<button type="button" class="btn danger" data-del>${icon("trash")}<span>${t("c.delete")}</span></button>` : ""}<button type="submit" class="btn solid btn-save">${icon("check")}<span>${t(old ? "tx.save_ch" : "tr.mark_paid")}</span></button></footer></form>`);
  const pad = amountPad(el, T.cur, m.amount);
  if (old) armed($("[data-del]", el), t("tx.confirm"), () => { removeCost(tripOf(tid) || T, old); sheet.close(); });
  const sheet = formSheet(el, () => {
    if (!(pad.value > 0)) return pad.nudge();
    addCost(tripOf(tid) || T, { id: old?.id || app.store.newId(), pay: true, amount: pad.value, note: old?.note || "", category: "", date: old?.date || today(), by: from, to, split: {}, even: true, at: old?.at || Date.now() });
    haptic(18); sheet.close();
  }, { label: t("tr.settle_t"), width: 440 });
}

// ── making and changing a trip ────────────────────────────────
export function openTripEdit(tid = null) {
  let T = tid && tripOf(tid), look = T?.look ?? 0;
  const may = !T || boss(T), off = may ? "" : "hidden"; // members only change their own name, or leave
  const list = [];
  const known = () => { const seen = new Set(); return [...app.state.trips.flatMap((x) => x.people.filter((p) => p.id !== x.me)), ...app.state.people].map((p) => p.name).filter((n) => n && !has(n) && !seen.has(n.toLowerCase()) && seen.add(n.toLowerCase())); };
  const has = (n) => list.concat(T ? T.people.map((p) => p.name) : []).some((x) => x.toLowerCase() === n.trim().toLowerCase());
  const el = h(`<form class="tr-ed" autocomplete="off" novalidate>
    <header class="tx-head sheet-drag"><h2>${may ? t(T ? "tr.edit" : "tr.new") : esc(T.name)}</h2><button type="button" class="icon-btn" data-close aria-label="${t("c.close")}">${icon("x")}</button></header>
    ${may ? "" : `<p class="none">${t("tr.only_admin_s")}</p>`}
    <input class="field" ${off} data-name maxlength="60" placeholder="${esc(t("tr.name_ph"))}" aria-label="${esc(t("tr.name_ph"))}" value="${esc(T?.name || "")}" ${T ? "" : "autofocus"}>
    <div class="looks" ${off}>${Array.from({ length: SCENES }, (_, i) => `<button type="button" data-look="${i}" aria-pressed="${i === look}" aria-label="${esc(t("tr.look", { n: i + 1 }))}">${scene(i)}</button>`).join("")}</div>
    <p class="lab">${t(T ? "tr.people" : "tr.who_t")}</p>
    <div class="who-f" ${off}><input class="field" data-who maxlength="40" placeholder="${esc(t("ln.name_ph"))}" aria-label="${esc(t("ln.name_ph"))}" enterkeyhint="done"><button type="button" class="btn" data-add aria-label="${esc(t("c.add"))}">${icon("plus")}</button></div>
    <div data-ppl></div>
    ${T && may && !T.unclaimed ? `<button type="button" class="btn" data-done>${icon(T.done ? "repeat" : "check")}${t(T.done ? "tr.reopen" : "tr.finish")}</button>` : ""}
    <footer class="tx-foot">${T ? `<button type="button" class="btn danger" data-del>${icon("trash")}<span>${t(T.shared && T.owner !== uid() ? "tr.leave" : "c.delete")}</span></button>` : ""}<button type="submit" class="btn solid btn-save" ${off}><span>${t(T ? "tx.save_ch" : "tr.create")}</span></button></footer></form>`);
  const q = (s) => $(s, el), name = q("[data-name]"), inp = q("[data-who]"), box = q("[data-ppl]");
  let naming = null;
  const draw = () => {
    if (T) T = tripOf(tid) || T;
    const s = inp.value.trim().toLowerCase();
    if (!T) { box.innerHTML = `<div class="chips"><span class="chip" aria-pressed="true">${t("tr.you")}</span>${list.map((n, i) => chip(true, `data-out="${i}"`, esc(n))).join("")}${known().filter((n) => !s || n.toLowerCase().includes(s)).slice(0, 8).map((n) => chip(false, `data-in="${esc(n)}"`, esc(n))).join("")}</div>`; return; }
    if (naming) return;
    const role = (p) => (!T.shared ? "" : p.uid && p.uid === T.owner ? t("tr.r_owner") : p.uid && T.admins.includes(p.uid) ? t("tr.r_admin") : p.uid && p.id !== T.me ? t("tr.joined") : "");
    box.innerHTML = `<ul class="sp-l">${T.people.map((p) => { const gone = canRemove(T, p); return `<li>${face(p.name || "?")}<span><button type="button" data-ren="${esc(p.id)}" ${boss(T) || p.id === T.me ? "" : "disabled"}>${esc(p.id === T.me && !isMe(p.name) ? `${t("tr.you")} · ${p.name}` : nameOf(T, p.id))}</button>${role(p) ? `<small class="ok">${role(p)}</small>` : ""}</span>${gone ? `<button type="button" class="icon-btn sm" data-rm="${esc(p.id)}" aria-label="${esc(t("s.remove", { n: p.name }))}">${icon("x")}</button>` : ""}</li>`; }).join("")}</ul>`;
  };
  const putMate = (m, k) => { const N = now(T); app.store.putMate(N, m, act(N, k, m.id, m.name)); };
  const add = (n) => { n = n.trim().slice(0, 40); if (!n || !may || has(n)) return; if (T) putMate({ id: app.store.newId(), name: n, uid: "", at: Date.now() }, "p_add"); else list.push(n); haptic(); };
  const typed = () => { inp.value.split(",").forEach(add); inp.value = ""; draw(); };
  draw();
  inp.addEventListener("input", () => (inp.value.endsWith(",") ? typed() : T || draw()));
  inp.addEventListener("keydown", (e) => { if (e.key === "Enter" && inp.value.trim()) { e.preventDefault(); typed(); } });
  q("[data-add]").addEventListener("click", () => { typed(); inp.focus(); });
  el.addEventListener("click", (e) => {
    const g = (a) => e.target.closest(`[data-${a}]`)?.dataset[a];
    if (g("look")) { look = +g("look"); $$("[data-look]", el).forEach((b) => b.setAttribute("aria-pressed", +b.dataset.look === look)); const b = e.target.closest("[data-look]"); b.innerHTML = scene(look); haptic(); }
    if (g("in")) { add(g("in")); inp.value = ""; draw(); }
    if (g("out")) { list.splice(+g("out"), 1); draw(); haptic(); }
    if (g("rm")) {
      const m = T.people.find((p) => p.id === g("rm")), joined = T.shared && m.uid;
      app.store.dropMate(now(T), m, act(now(T), "out", m.id, m.name));
      toast(t("s.removed", { n: m.name }), joined ? {} : { action: t("c.undo"), onAction: () => putMate(m, "p_add") });
    }
    if (g("ren")) {
      const m = T.people.find((p) => p.id === g("ren")), b = e.target.closest("[data-ren]");
      const f = h(`<input class="field" maxlength="40" value="${esc(m.name)}" aria-label="${esc(t("ln.name_ph"))}">`);
      naming = m.id; b.replaceWith(f); f.focus(); f.select();
      const end = () => { if (!naming) return; naming = null; const n = f.value.trim(); if (n && n !== m.name) putMate({ ...(now(T).people.find((p) => p.id === m.id) || m), name: n.slice(0, 40) }, "p_name"); draw(); };
      f.addEventListener("blur", end); f.addEventListener("keydown", (x) => { if (x.key === "Enter") { x.preventDefault(); x.stopPropagation(); end(); } });
    }
  });
  q("[data-done]")?.addEventListener("click", () => { closeTrip(T, !T.done); sheet.close(); });
  if (T) armed(q("[data-del]"), t(!T.shared ? "tx.confirm" : T.owner !== uid() ? "tr.leave_q" : "tr.end_q"), () => { sheet.close(); removeTrip(tripOf(tid) || T); });
  const refresh = () => (tid && !tripOf(tid) ? sheet.close() : draw());
  if (T) addEventListener("cvx:people", refresh);
  function save() {
    typed();
    if (!name.value.trim()) { name.focus(); name.classList.remove("shake"); void name.offsetWidth; name.classList.add("shake"); return; }
    sheet.close(); haptic(18);
    if (!T) return app.go("trip?id=" + newTrip(name.value, look, list).id);
    if (may && (name.value.trim() !== T.name || look !== T.look)) app.store.patchTrip(now(T), { name: name.value.trim(), look }, act(T, "name", "", name.value.trim()));
  }
  const sheet = openSheet(el, { label: t(T ? "tr.edit" : "tr.new"), width: 480, onClose: () => removeEventListener("cvx:people", refresh) });
  q("[data-close]").addEventListener("click", () => sheet.close());
  el.addEventListener("submit", (e) => { e.preventDefault(); save(); });
}

// ── bringing friends in ───────────────────────────────────────
export function openInvite(tid) {
  const el = h(`<div class="inv"></div>`);
  const draw = () => {
    const T = tripOf(tid); if (!T) return sheet?.close();
    const cloud = app.state.mode === "cloud", n = Math.min(8, T.people.length);
    el.innerHTML = `<header class="tx-head sheet-drag"><h2>${t("tr.invite_t")}</h2><button type="button" class="icon-btn" data-close aria-label="${t("c.close")}">${icon("x")}</button></header>
      <div class="ring"><span class="ring-c">${scene(T.look)}</span>${T.people.slice(0, 8).map((p, i) => { const g = (i / n + .75) * 2 * Math.PI; return `<span class="ring-f" style="--x:${(Math.cos(g) * 78).toFixed(1)}px;--y:${(Math.sin(g) * 52).toFixed(1)}px;--i:${i}">${face(p.name || "?")}</span>`; }).join("")}</div>
      <p>${t(!cloud ? "tr.need_acc" : T.shared && T.paused ? "tr.paused_b" : T.shared ? "tr.invite_on" : "tr.invite_b")}</p>
      ${T.shared && !T.paused ? `<button type="button" class="code" data-copy aria-label="${esc(t("tr.copy"))} ${showCode(T.code)}">${[...showCode(T.code)].map((c, i) => `<span style="--i:${i}">${c}</span>`).join("")}</button><p class="none">${t(T.ask ? "tr.code_ask" : "tr.code_b")}</p>` : ""}
      <footer class="tx-foot"><button type="button" class="btn solid btn-save" data-go ${T.shared && T.paused ? "hidden" : ""}>${icon(!cloud ? "login" : T.shared ? "share" : "link")}<span>${t(!cloud ? "s.sign_in" : T.shared ? "tr.send" : "tr.make")}</span></button></footer>`;
  };
  el.addEventListener("click", async (e) => {
    const T = tripOf(tid); if (!T) return;
    if (e.target.closest("[data-close]")) return sheet.close();
    if (e.target.closest("[data-copy]")) { try { await navigator.clipboard.writeText(showCode(T.code)); toast(t("tr.copied")); } catch {} return; }
    const b = e.target.closest("[data-go]"); if (!b) return;
    if (app.state.mode !== "cloud") { sheet.close(); return app.signIn(); }
    if (T.shared) return send(t("tr.msg", { n: T.name, l: `${SITE}?trip=${T.code}`, c: showCode(T.code) }));
    const mine = mateName(T, T.me);
    const name = mine && !isMe(mine) ? mine : myName(), line = { key: app.store.newId(), line: { u: uid(), a: name, at: Date.now(), k: "start", id: "", n: T.name } };
    if (await online(b, () => app.store.share(T, name, app.state.settings.upi || "", line))) haptic(18);
  });
  let sheet = null;
  draw();
  addEventListener("cvx:people", draw);
  sheet = openSheet(el, { label: t("tr.invite_t"), width: 460, onClose: () => removeEventListener("cvx:people", draw) });
}

/** Also the landing place of an invitation link, which offers the Android app where there may be one. */
export function openJoin(code = "") {
  const cloud = app.state.mode === "cloud", android = /Android/.test(navigator.userAgent);
  const el = h(`<form class="inv" autocomplete="off" novalidate>
    <header class="tx-head sheet-drag"><h2>${t(code ? "tr.invited" : "tr.join_t")}</h2><button type="button" class="icon-btn" data-close aria-label="${t("c.close")}">${icon("x")}</button></header>
    <div class="inv-sc">${scene(3)}</div>
    <p>${t(cloud ? (code ? "tr.invited_b" : "tr.join_b") : "tr.need_acc")}</p>
    <input class="field" data-code maxlength="200" placeholder="ABCDE-12345" aria-label="${esc(t("tr.code"))}" value="${esc(code ? showCode(code) : "")}" ${code ? "" : "autofocus"}>
    <footer class="tx-foot"><button type="submit" class="btn solid btn-save">${cloud ? "" : icon("login")}<span>${t(cloud ? "tr.join_go" : "s.sign_in")}</span></button></footer>
    ${code && android ? `<a class="btn" href="cvexpense://join/${code}">${icon("phone")}${t("tr.open_app")}</a>` : ""}</form>`);
  const inp = $("[data-code]", el), sheet = openSheet(el, { label: t("tr.join_t"), width: 440 });
  $("[data-close]", el).addEventListener("click", () => { app.pendingJoin(null); sheet.close(); });
  el.addEventListener("submit", async (e) => {
    e.preventDefault();
    const c = readCode(inp.value);
    if (!c && (cloud || inp.value.trim())) { inp.classList.remove("shake"); void inp.offsetWidth; inp.classList.add("shake"); return; }
    if (!cloud) { app.pendingJoin(c); sheet.close(); return app.signIn(); }
    let j;
    if (!(await online($(".btn-save", el), async () => (j = await app.store.join(c, myName()))))) return;
    app.pendingJoin(null); haptic(18); sheet.close();
    if (!j.asked) return app.go("trip?id=" + j.id);
    answered.delete(j.id); app.store.saveSettings({ asks: [...waits().filter((w) => w.trip !== j.id), { trip: j.id, name: j.name, code: c, at: Date.now() }] });
    toast(t("tr.asked"), { duration: 8000 }); app.go("lending");
  });
}
