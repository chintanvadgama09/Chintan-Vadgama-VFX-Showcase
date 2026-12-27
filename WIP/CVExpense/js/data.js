// Pure data helpers: categories, money & date formatting, aggregates, spend rating, insights, sample data.
import { t, L } from "./i18n.js";

// ── currencies ────────────────────────────────────────────────
// [code, locale, name, rate-from-INR (only used to scale sample data)]
export const CURRENCIES = [
  ["INR", "en-IN", "Indian Rupee", 1],
  ["USD", "en-US", "US Dollar", 0.012],
  ["EUR", "en-IE", "Euro", 0.011],
  ["GBP", "en-GB", "British Pound", 0.0094],
  ["AED", "en-AE", "UAE Dirham", 0.044],
  ["CAD", "en-CA", "Canadian Dollar", 0.016],
  ["AUD", "en-AU", "Australian Dollar", 0.018],
  ["SGD", "en-SG", "Singapore Dollar", 0.016],
  ["JPY", "ja-JP", "Japanese Yen", 1.8],
];
const CUR = Object.fromEntries(CURRENCIES.map((c) => [c[0], { locale: c[1], name: c[2], rate: c[3] }]));

export function guessCurrency() {
  const tz = Intl.DateTimeFormat().resolvedOptions().timeZone || "";
  if (/Kolkata|Calcutta/.test(tz)) return "INR";
  const region = (navigator.language || "").split("-")[1] || "";
  const map = { IN: "INR", US: "USD", GB: "GBP", AE: "AED", CA: "CAD", AU: "AUD", SG: "SGD", JP: "JPY", DE: "EUR", FR: "EUR", ES: "EUR", IT: "EUR", NL: "EUR", IE: "EUR", PT: "EUR", BE: "EUR", AT: "EUR", FI: "EUR" };
  return map[region] || "USD";
}

export const DEFAULT_SETTINGS = { currency: guessCurrency(), monthlyBudget: 0, maxLimit: 0, catBudgets: {}, customCats: [] };

// ── categories ────────────────────────────────────────────────
// Used only to tint category icons; charts stay neutral + accent.
export const PALETTE = ["#f0874f", "#c9b79c", "#6fbf73", "#e07a5f", "#a48be8", "#3fb8af", "#d9a93a", "#6b9fe8", "#e2739b", "#9a9aa3"];

// Built-in names are looked up live so they follow the current language.
const mk = (type) => ([id, , icon, c]) => ({ id, get name() { return t("cat." + id); }, icon, color: PALETTE[c], type });
const EXPENSE = [
  ["food", "Food & Dining", "food", 0],
  ["groceries", "Groceries", "cart", 2],
  ["transport", "Transport", "car", 5],
  ["fuel", "Fuel", "fuel", 6],
  ["shopping", "Shopping", "bag", 3],
  ["bills", "Bills & Utilities", "receipt", 7],
  ["home", "Rent & Home", "home", 1],
  ["health", "Health", "pulse", 8],
  ["fun", "Entertainment", "play", 4],
  ["travel", "Travel", "plane", 0],
  ["education", "Education", "book", 6],
  ["subs", "Subscriptions", "repeat", 4],
  ["gifts", "Gifts", "gift", 8],
  ["care", "Personal Care", "spark", 2],
  ["other", "Other", "dots", 9],
].map(mk("expense"));
const INCOME = [
  ["salary", "Salary", "briefcase", 0],
  ["freelance", "Freelance", "laptop", 5],
  ["invest", "Investments", "trend", 2],
  ["refund", "Refunds", "refund", 1],
  ["gift_in", "Gifts received", "gift", 8],
  ["other_in", "Other income", "dots", 9],
].map(mk("income"));

export const catList = (S, type) => [
  ...(type === "income" ? INCOME : EXPENSE).filter((c) => c.id !== "other" && c.id !== "other_in"),
  ...((S && S.customCats) || []).filter((c) => c.type === type),
  ...(type === "income" ? INCOME : EXPENSE).filter((c) => c.id === "other" || c.id === "other_in"),
];
const BUILTIN = new Map([...EXPENSE, ...INCOME].map((c) => [c.id, c]));
export function catById(S, id) {
  return BUILTIN.get(id) || ((S && S.customCats) || []).find((c) => c.id === id) || { id, name: t("cat.uncat"), icon: "dots", color: PALETTE[9], type: "expense" };
}

export const METHODS = ["upi", "card", "cash", "bank"];
export const methodName = (id) => (METHODS.includes(id) ? t("m." + id) : "");

// ── money ─────────────────────────────────────────────────────
const fmts = new Map();
function F(cur, min, max, compact) {
  const key = `${cur}|${min}|${max}|${compact}`;
  if (!fmts.has(key)) {
    const loc = (CUR[cur] || CUR.USD).locale;
    fmts.set(key, new Intl.NumberFormat(loc, compact ? { notation: "compact", maximumFractionDigits: 1 } : { minimumFractionDigits: min, maximumFractionDigits: max }));
  }
  return fmts.get(key);
}
/** Number without currency symbol. Uses a real minus sign. */
export function num(v, cur, { compact = false, dec } = {}) {
  v = +v || 0;
  const a = Math.abs(v);
  const neg = v <= -0.005;
  let s;
  if (compact && a >= 10000) s = F(cur, 0, 1, true).format(a);
  else {
    const d = dec ?? (cur === "JPY" ? 0 : a < 1000 && Math.round(a * 100) % 100 !== 0 ? 2 : 0);
    s = F(cur, d, d).format(a);
  }
  return (neg ? "−" : "") + s;
}
const syms = new Map();
export function sym(cur) {
  if (!syms.has(cur)) {
    try {
      const p = new Intl.NumberFormat((CUR[cur] || CUR.USD).locale, { style: "currency", currency: cur }).formatToParts(0);
      syms.set(cur, (p.find((x) => x.type === "currency") || {}).value || cur);
    } catch { syms.set(cur, cur); }
  }
  return syms.get(cur);
}
export function money(v, cur, opts) {
  const s = num(v, cur, opts);
  return s[0] === "−" ? "−" + sym(cur) + s.slice(1) : sym(cur) + s;
}
/** Never rounded: for money that somebody actually has to hand over. */
export const cash = (v, cur) => money(v, cur, { dec: Math.round(v * 100) % 100 ? 2 : 0 });
export const pctStr = (r) => (r == null || !isFinite(r) ? "—" : `${r > 0 ? "+" : r < 0 ? "−" : ""}${Math.abs(r * 100).toFixed(1)}%`);
export const change = (a, b) => (b ? (a - b) / b : a ? null : 0);

// ── dates (all local, stored as YYYY-MM-DD) ───────────────────
/** Short month name for "YYYY-MM" (or "YYYY-MM-DD"), in the current language. */
export const monName = (m) => L().mon[+m.slice(5, 7) - 1];
const pad = (n) => String(n).padStart(2, "0");
export const toStr = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
export const parse = (s) => { const [y, m, d] = s.split("-").map(Number); return new Date(y, m - 1, d || 1); };
export const today = () => toStr(new Date());
export const addDays = (s, n) => { const d = parse(s); d.setDate(d.getDate() + n); return toStr(d); };
export const ym = (s) => s.slice(0, 7);
export const addMonths = (m, n) => { const [y, mo] = m.split("-").map(Number); const d = new Date(y, mo - 1 + n, 1); return `${d.getFullYear()}-${pad(d.getMonth() + 1)}`; };
export const daysIn = (m) => { const [y, mo] = m.split("-").map(Number); return new Date(y, mo, 0).getDate(); };
export const fmtDay = (s) => { const d = parse(s), l = L(); return `${l.dow[d.getDay()]} ${pad(d.getDate())} ${l.mon[d.getMonth()]}`; };
export const fmtMonth = (m) => `${monName(m)} ${m.slice(0, 4)}`;
// Long, locale-aware names. Digits stay Latin in every language.
const intl = (opts) => new Intl.DateTimeFormat((document.documentElement.lang || "en") + (document.documentElement.lang === "en" ? "-GB" : "-IN-u-nu-latn"), opts);
export const longMonth = (m) => intl({ month: "long", year: "numeric" }).format(parse(m + "-01"));
export const monthOnly = (m) => intl({ month: "long" }).format(parse(m + "-01"));
export const longDay = (s) => intl({ weekday: "short", day: "numeric", month: "short", year: "numeric" }).format(parse(s));
export function relDay(s) {
  const td = today();
  if (s === td) return t("rel.today");
  if (s === addDays(td, -1)) return t("rel.yesterday");
  return fmtDay(s);
}

export const sortTx = (a, b) => b.date.localeCompare(a.date) || (b.createdAt || 0) - (a.createdAt || 0);

// ── aggregates ────────────────────────────────────────────────
export function compute(txns, S) {
  const t = today(), m = ym(t), pm = addMonths(m, -1), dayN = +t.slice(8);
  const y = addDays(t, -1), d7 = addDays(t, -6), d14 = addDays(t, -13), d30 = addDays(t, -29);
  let monthOut = 0, monthIn = 0, prevOut = 0, prevOutToDate = 0, prevInToDate = 0, todayOut = 0, yOut = 0;
  let last7 = 0, prev7 = 0, last30 = 0, countMonth = 0, countPrev = 0, beforeToday = 0;
  const cat = {}, catN = {}, days = new Set();
  let biggest = null;
  for (const x of txns) {
    const a = +x.amount || 0, out = x.type === "expense", xm = ym(x.date);
    if (xm === m) {
      countMonth++; days.add(x.date);
      if (out) {
        monthOut += a; cat[x.category] = (cat[x.category] || 0) + a; catN[x.category] = (catN[x.category] || 0) + 1;
        if (x.date < t) beforeToday += a;
        if (!biggest || a > biggest.amount) biggest = x;
      } else monthIn += a;
    } else if (xm === pm) {
      countPrev++;
      if (out) { prevOut += a; if (+x.date.slice(8) <= dayN) prevOutToDate += a; }
      else if (+x.date.slice(8) <= dayN) prevInToDate += a;
    }
    if (!out) continue;
    if (x.date === t) todayOut += a;
    else if (x.date === y) yOut += a;
    if (x.date >= d7 && x.date <= t) last7 += a;
    else if (x.date >= d14 && x.date < d7) prev7 += a;
    if (x.date >= d30 && x.date <= t) last30 += a;
  }
  const budget = +S.monthlyBudget || 0, dim = daysIn(m), daysLeft = dim - dayN + 1;
  const allowance = budget > 0 ? Math.max(0, (budget - beforeToday) / daysLeft) : last30 / 30;
  const cats = Object.entries(cat).map(([id, v]) => ({ id, v, n: catN[id] })).sort((a, b) => b.v - a.v);
  const A = { t, m, pm, dayN, dim, daysLeft, monthOut, monthIn, net: monthIn - monthOut, prevOut, prevOutToDate, prevInToDate, todayOut, yOut, last7, prev7, last30, avg30: last30 / 30, countMonth, countPrev, daysLogged: days.size, budget, allowance, cats, biggest };
  A.rating = rating(txns, S, A);
  return A;
}

// ── spend rating (0–5, higher is better) ──────────────────────
// Projects month-end spend from the recent daily pace (one-off big days capped
// at 2.5× the typical day), then scores it against the budget and max limit:
//   ≤60% of budget → 5 · up to budget → 5..3 · budget..max → 3..1 · past max → 1..0
// Hard rules: already spent ≥ max → 0; already over budget → capped at 2.5.
export function rating(txns, S, A) {
  const B0 = +S.monthlyBudget || 0, M0 = +S.maxLimit || 0;
  if (!B0 && !M0) return null;
  const B = B0 || M0 * 0.8;
  const M = M0 > B ? M0 : B * 1.25;

  // daily expense totals over the last 30 days (or since the first entry, if newer)
  let first = A.t;
  for (const x of txns) if (x.type === "expense" && x.date < first) first = x.date;
  const span = Math.max(1, Math.min(30, Math.round((parse(A.t) - parse(first)) / 864e5) + 1));
  const from = addDays(A.t, -(span - 1)), per = new Map();
  for (const x of txns) if (x.type === "expense" && x.date >= from && x.date <= A.t) per.set(x.date, (per.get(x.date) || 0) + (+x.amount || 0));
  const vals = [...per.values()].sort((a, b) => a - b);
  const med = vals.length ? vals[vals.length >> 1] : 0;
  const cap = med * 2.5;
  const rate = vals.reduce((s, v) => s + Math.min(v, cap), 0) / span;

  const spent = A.monthOut;
  const proj = Math.max(spent, spent + rate * (A.daysLeft - 1));
  let s;
  if (spent >= M) s = 0;
  else {
    const r = proj / B;
    if (r <= 0.6) s = 5;
    else if (r <= 1) s = 5 - ((r - 0.6) / 0.4) * 2;
    else if (proj <= M) s = 3 - ((proj - B) / (M - B)) * 2;
    else s = Math.max(0, 1 - (proj - M) / (0.25 * M));
  }
  if (spent > B) s = Math.min(s, 2.5);
  const score = Math.round(Math.max(0, Math.min(5, s)) * 10) / 10;
  const level = score >= 4.5 ? 5 : score >= 3.5 ? 4 : score >= 2.5 ? 3 : score >= 1.5 ? 2 : 1;
  return { score, level, label: t("r.l" + level), proj, B, M, B0, M0, rate, spent };
}

export function series(txns, range) {
  const t = today();
  if (range === "7D" || range === "30D") {
    const n = range === "7D" ? 7 : 30, start = addDays(t, -(n - 1)), map = new Map();
    for (let i = 0; i < n; i++) map.set(addDays(start, i), 0);
    for (const x of txns) if (x.type === "expense" && map.has(x.date)) map.set(x.date, map.get(x.date) + (+x.amount || 0));
    return [...map].map(([d, v]) => ({ key: d, v, label: n === 7 ? L().dow2[parse(d).getDay()] : d.slice(8), title: fmtDay(d) }));
  }
  const n = range === "6M" ? 6 : 12, cur = ym(t), map = new Map();
  for (let i = n - 1; i >= 0; i--) map.set(addMonths(cur, -i), 0);
  for (const x of txns) { const k = ym(x.date); if (x.type === "expense" && map.has(k)) map.set(k, map.get(k) + (+x.amount || 0)); }
  return [...map].map(([k, v]) => ({ key: k, v, label: (n === 6 ? L().mon : L().mon1)[+k.slice(5) - 1], title: fmtMonth(k) }));
}

/** Spend in the period just before the one `series(range)` covers (0 when there is no history). */
export function prevTotal(txns, range) {
  const t = today();
  let from, to;
  if (range === "7D" || range === "30D") { const n = range === "7D" ? 7 : 30; from = addDays(t, -(2 * n - 1)); to = addDays(t, -n); }
  else { const n = range === "6M" ? 6 : 12; from = addMonths(ym(t), -(2 * n - 1)) + "-01"; to = addMonths(ym(t), -n) + "-31"; }
  return txns.reduce((s, x) => (x.type === "expense" && x.date >= from && x.date <= to ? s + (+x.amount || 0) : s), 0);
}

/** Running spend by day of month: this month up to today, and all of last month. */
export function pace(txns, A) {
  const cum = (m, n) => {
    const d = Array(n).fill(0);
    for (const x of txns) if (x.type === "expense" && ym(x.date) === m && +x.date.slice(8) <= n) d[+x.date.slice(8) - 1] += +x.amount || 0;
    let s = 0; return d.map((v) => (s += v));
  };
  return { cur: cum(A.m, A.dayN), prev: cum(A.pm, daysIn(A.pm)) };
}

/** `upTo` limits the stats to the first N days, for fair month-to-date comparisons. */
export function monthStats(txns, m, upTo = 31) {
  const dim = daysIn(m), perDay = Array(dim).fill(0), cats = {}, methods = {};
  let out = 0, inc = 0, n = 0;
  for (const x of txns) {
    if (ym(x.date) !== m || +x.date.slice(8) > upTo) continue;
    const a = +x.amount || 0; n++;
    if (x.type === "expense") {
      out += a; perDay[+x.date.slice(8) - 1] += a;
      cats[x.category] = (cats[x.category] || 0) + a;
      methods[x.method || "other"] = (methods[x.method || "other"] || 0) + a;
    } else inc += a;
  }
  const t = today(), cm = ym(t);
  const elapsed = m < cm ? dim : m === cm ? +t.slice(8) : 0;
  let maxDay = 0, maxIdx = -1, zero = 0;
  perDay.forEach((v, i) => { if (v > maxDay) { maxDay = v; maxIdx = i; } if (i < elapsed && v === 0) zero++; });
  // average spend per weekday (Sunday = 0) over the days that have happened
  const dowSum = Array(7).fill(0), dowN = Array(7).fill(0), d0 = parse(m + "-01").getDay();
  for (let i = 0; i < elapsed; i++) { dowSum[(d0 + i) % 7] += perDay[i]; dowN[(d0 + i) % 7]++; }
  const dow = dowSum.map((v, i) => (dowN[i] ? v / dowN[i] : 0));
  return { m, dim, perDay, cats: Object.entries(cats).map(([id, v]) => ({ id, v })).sort((a, b) => b.v - a.v), out, inc, n, elapsed, avg: elapsed ? out / elapsed : 0, maxDay, maxIdx, zero, dow, methods: Object.entries(methods).map(([id, v]) => ({ id, v })).sort((a, b) => b.v - a.v) };
}

// ── insights for the rotating tile ────────────────────────────
export function insights(A, txns, S) {
  const cur = S.currency, out = [];
  if (!txns.length) {
    return [
      { k: t("i.start_k"), t: t("i.start_t"), b: t("i.start_b") },
      { k: t("i.tip"), t: t("i.tip1_t"), b: t("i.tip1_b") },
      { k: t("i.tip"), t: t("i.tip2_t"), b: t("i.tip2_b") },
    ];
  }
  const R = A.rating;
  if (R && A.monthOut > 0) {
    out.push({ k: t("i.rate_k"), t: t("i.rate_t", { r: R.score.toFixed(1), l: R.label }), b: t("i.rate_b", { a: money(R.proj, cur, { compact: true }), b: money(R.B, cur, { compact: true }) }) });
  }
  if (A.cats[0] && A.monthOut) {
    const c = catById(S, A.cats[0].id), n = A.cats[0].n, v = money(A.cats[0].v, cur);
    out.push({ k: t("i.top_k"), t: t("i.top_t", { c: c.name, p: Math.round((A.cats[0].v / A.monthOut) * 100) }), b: n === 1 ? t("i.top_b1", { v }) : t("i.top_b", { v, n }) });
  }
  if (A.prevOutToDate > 0 && A.monthOut > 0) {
    const ch = change(A.monthOut, A.prevOutToDate), p = Math.abs(Math.round(ch * 100));
    out.push({ k: t("i.pace_k"), t: t(ch <= 0 ? "i.pace_less" : "i.pace_more", { p }), b: t("i.pace_b", { n: A.dayN, m: fmtMonth(A.pm) }) });
  }
  if (A.dayN >= 3 && A.monthOut > 0) {
    const proj = (A.monthOut / A.dayN) * A.dim;
    out.push({
      k: t("i.proj_k"),
      t: t("i.proj_t", { v: money(proj, cur, { compact: true }) }),
      b: A.budget ? (proj > A.budget ? t("i.proj_over", { v: money(proj - A.budget, cur) }) : t("i.proj_under", { v: money(A.budget - proj, cur) })) : t("i.proj_none"),
    });
  }
  const from = addDays(A.t, -89), dow = Array(7).fill(0);
  for (const x of txns) if (x.type === "expense" && x.date >= from && x.date <= A.t) dow[parse(x.date).getDay()] += +x.amount || 0;
  const best = dow.indexOf(Math.max(...dow));
  if (dow[best] > 0) out.push({ k: t("i.rhythm_k"), t: t("i.rhythm_t", { d: L().dowPl[best] }), b: t("i.rhythm_b", { v: money(dow[best] / 13, cur), d: L().dowOne[best] }) });
  if (A.biggest) {
    const c = catById(S, A.biggest.category), rd = relDay(A.biggest.date);
    out.push({ k: t("i.big_k"), t: t("i.big_t", { v: money(A.biggest.amount, cur), c: c.name }), b: `${A.biggest.note ? A.biggest.note + ", " : ""}${rd}.` });
  }
  if (!out.length) out.push({ k: t("i.quiet_k"), t: t("i.quiet_t"), b: t("i.quiet_b") });
  return out;
}

// ── sample data ───────────────────────────────────────────────
export function sampleData(cur) {
  const rate = (CUR[cur] || CUR.USD).rate, t = today(), out = [];
  let seed = 7;
  const rnd = () => ((seed = (seed * 16807) % 2147483647) - 1) / 2147483646;
  const pick = (a) => a[Math.floor(rnd() * a.length)];
  const amt = (a, b) => { const v = (a + rnd() * (b - a)) * rate; return v >= 50 ? Math.round(v) : Math.round(v * 100) / 100; };
  let n = 0;
  const add = (date, type, category, a, note, method) => out.push({ id: `s${Date.now().toString(36)}${(n++).toString(36)}`, type, category, amount: a, note, method, date, createdAt: parse(date).getTime() + n * 1000 });
  for (let i = 0; i < 120; i++) {
    const d = addDays(t, -i), dt = parse(d), dom = dt.getDate(), dow = dt.getDay();
    if (dom === 1) { add(d, "income", "salary", amt(85000, 85000), "Monthly salary", "bank"); add(d, "expense", "home", amt(22000, 22000), "Rent", "bank"); }
    if (dom === 5) add(d, "expense", "bills", amt(1400, 3200), "Electricity", "upi");
    if (dom === 8) add(d, "expense", "subs", amt(649, 649), "Streaming", "card");
    if (dom === 12) add(d, "expense", "subs", amt(119, 119), "Music", "card");
    if (dom === 15) add(d, "expense", "bills", amt(999, 999), "Internet", "upi");
    if (dom === 20 && rnd() < 0.6) add(d, "income", "freelance", amt(12000, 30000), "Client project", "bank");
    if (rnd() < 0.85) add(d, "expense", "food", amt(120, 650), pick(["Lunch", "Coffee", "Dinner out", "Food delivery", "Chai & snacks", "Breakfast"]), "upi");
    if (rnd() < 0.35) add(d, "expense", "transport", amt(60, 420), pick(["Cab", "Metro", "Auto", "Bus pass"]), "upi");
    if ((dow === 0 || dow === 6) && rnd() < 0.55) add(d, "expense", "fun", amt(300, 1500), pick(["Movie", "Bowling", "Concert", "Game night"]), "card");
    if (dow === 6) add(d, "expense", "groceries", amt(1200, 3500), "Weekly groceries", pick(["upi", "card"]));
    if (rnd() < 0.1) add(d, "expense", "shopping", amt(800, 4500), pick(["Shoes", "T-shirt", "Headphones", "Online order", "Books"]), "card");
    if (rnd() < 0.08) add(d, "expense", "fuel", amt(1500, 2500), "Petrol", "card");
    if (rnd() < 0.05) add(d, "expense", "health", amt(300, 1800), pick(["Pharmacy", "Doctor visit"]), "upi");
    if (rnd() < 0.06) add(d, "expense", "care", amt(200, 900), pick(["Haircut", "Skincare"]), "cash");
  }
  return { txns: out, budget: Math.round(60000 * rate) };
}
