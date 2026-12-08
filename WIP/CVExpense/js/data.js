// Pure data helpers: categories, money & date formatting, aggregates, insights, sample data.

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

export const DEFAULT_SETTINGS = { currency: guessCurrency(), monthlyBudget: 0, catBudgets: {}, customCats: [] };

// ── categories ────────────────────────────────────────────────
export const PALETTE = ["#5a6e96", "#b8b7aa", "#7f9274", "#a2715b", "#86718f", "#5f8a87", "#a8925a", "#6c7787", "#9b6c76", "#8a8a84"];

const mk = (type) => ([id, name, icon, c]) => ({ id, name, icon, color: PALETTE[c], type });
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
  return BUILTIN.get(id) || ((S && S.customCats) || []).find((c) => c.id === id) || { id, name: "Uncategorised", icon: "dots", color: PALETTE[9], type: "expense" };
}

export const METHODS = [
  ["upi", "UPI"],
  ["card", "Card"],
  ["cash", "Cash"],
  ["bank", "Bank"],
];
export const methodName = (id) => (METHODS.find((m) => m[0] === id) || [, ""])[1];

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
export const pctStr = (r) => (r == null || !isFinite(r) ? "—" : `${r > 0 ? "+" : r < 0 ? "−" : ""}${Math.abs(r * 100).toFixed(1)}%`);
export const change = (a, b) => (b ? (a - b) / b : a ? null : 0);

// ── dates (all local, stored as YYYY-MM-DD) ───────────────────
export const MON = ["JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"];
export const DOW = ["SUN", "MON", "TUE", "WED", "THU", "FRI", "SAT"];
const DOWL = ["SUNDAYS", "MONDAYS", "TUESDAYS", "WEDNESDAYS", "THURSDAYS", "FRIDAYS", "SATURDAYS"];
const pad = (n) => String(n).padStart(2, "0");
export const toStr = (d) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
export const parse = (s) => { const [y, m, d] = s.split("-").map(Number); return new Date(y, m - 1, d || 1); };
export const today = () => toStr(new Date());
export const addDays = (s, n) => { const d = parse(s); d.setDate(d.getDate() + n); return toStr(d); };
export const ym = (s) => s.slice(0, 7);
export const addMonths = (m, n) => { const [y, mo] = m.split("-").map(Number); const d = new Date(y, mo - 1 + n, 1); return `${d.getFullYear()}-${pad(d.getMonth() + 1)}`; };
export const daysIn = (m) => { const [y, mo] = m.split("-").map(Number); return new Date(y, mo, 0).getDate(); };
export const fmtDay = (s) => { const d = parse(s); return `${DOW[d.getDay()]} ${pad(d.getDate())} ${MON[d.getMonth()]}`; };
export const fmtMonth = (m) => `${MON[+m.slice(5, 7) - 1]} ${m.slice(0, 4)}`;
export function relDay(s) {
  const t = today();
  if (s === t) return "TODAY";
  if (s === addDays(t, -1)) return "YESTERDAY";
  return fmtDay(s);
}

export const sortTx = (a, b) => b.date.localeCompare(a.date) || (b.createdAt || 0) - (a.createdAt || 0);

// ── aggregates ────────────────────────────────────────────────
export function compute(txns, S) {
  const t = today(), m = ym(t), pm = addMonths(m, -1), dayN = +t.slice(8);
  const y = addDays(t, -1), d7 = addDays(t, -6), d14 = addDays(t, -13), d30 = addDays(t, -29);
  let monthOut = 0, monthIn = 0, prevOut = 0, prevOutToDate = 0, todayOut = 0, yOut = 0;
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
  return { t, m, pm, dayN, dim, daysLeft, monthOut, monthIn, net: monthIn - monthOut, prevOut, prevOutToDate, todayOut, yOut, last7, prev7, last30, avg30: last30 / 30, countMonth, countPrev, daysLogged: days.size, budget, allowance, cats, biggest };
}

export function series(txns, range) {
  const t = today();
  if (range === "7D" || range === "30D") {
    const n = range === "7D" ? 7 : 30, start = addDays(t, -(n - 1)), map = new Map();
    for (let i = 0; i < n; i++) map.set(addDays(start, i), 0);
    for (const x of txns) if (x.type === "expense" && map.has(x.date)) map.set(x.date, map.get(x.date) + (+x.amount || 0));
    return [...map].map(([d, v]) => ({ key: d, v, label: n === 7 ? DOW[parse(d).getDay()].slice(0, 2) : d.slice(8), title: fmtDay(d) }));
  }
  const n = range === "6M" ? 6 : 12, cur = ym(t), map = new Map();
  for (let i = n - 1; i >= 0; i--) map.set(addMonths(cur, -i), 0);
  for (const x of txns) { const k = ym(x.date); if (x.type === "expense" && map.has(k)) map.set(k, map.get(k) + (+x.amount || 0)); }
  return [...map].map(([k, v]) => ({ key: k, v, label: MON[+k.slice(5) - 1].slice(0, n === 6 ? 3 : 1), title: fmtMonth(k) }));
}

export function monthStats(txns, m) {
  const dim = daysIn(m), perDay = Array(dim).fill(0), cats = {}, methods = {};
  let out = 0, inc = 0, n = 0;
  for (const x of txns) {
    if (ym(x.date) !== m) continue;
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
  const topMethod = Object.entries(methods).sort((a, b) => b[1] - a[1])[0];
  return { m, dim, perDay, cats: Object.entries(cats).map(([id, v]) => ({ id, v })).sort((a, b) => b.v - a.v), out, inc, n, elapsed, avg: elapsed ? out / elapsed : 0, maxDay, maxIdx, zero, topMethod: topMethod ? topMethod[0] : null };
}

// ── insights for the rotating tile ────────────────────────────
export function insights(A, txns, S) {
  const cur = S.currency, out = [];
  if (!txns.length) {
    return [
      { k: "GET STARTED", t: "Log your first expense", b: "Tap + or press N anywhere. Every entry is saved to your account instantly." },
      { k: "TIP", t: "Set a monthly budget", b: "Budgets unlock a daily safe-to-spend number right on the overview." },
      { k: "TIP", t: "Type maths on the keypad", b: "Split a bill? Enter 1200−400 and the keypad does the rest." },
    ];
  }
  if (A.cats[0] && A.monthOut) {
    const c = catById(S, A.cats[0].id);
    out.push({ k: "TOP CATEGORY", t: `${c.name} is ${Math.round((A.cats[0].v / A.monthOut) * 100)}% of this month`, b: `${money(A.cats[0].v, cur)} across ${A.cats[0].n} ${A.cats[0].n === 1 ? "entry" : "entries"} so far.` });
  }
  if (A.prevOutToDate > 0 && A.monthOut > 0) {
    const ch = change(A.monthOut, A.prevOutToDate), p = Math.abs(Math.round(ch * 100));
    out.push({ k: "PACE", t: ch <= 0 ? `${p}% less than last month` : `${p}% more than last month`, b: `Compared with the first ${A.dayN} days of ${fmtMonth(A.pm)}.` });
  }
  if (A.dayN >= 3 && A.monthOut > 0) {
    const proj = (A.monthOut / A.dayN) * A.dim;
    out.push({
      k: "PROJECTION",
      t: `On pace for ${money(proj, cur, { compact: true })}`,
      b: A.budget ? (proj > A.budget ? `That's ${money(proj - A.budget, cur)} over your budget. Ease off a little.` : `${money(A.budget - proj, cur)} under budget if you keep this rhythm.`) : "Set a monthly budget to see how this compares.",
    });
  }
  const from = addDays(A.t, -89), dow = Array(7).fill(0);
  for (const x of txns) if (x.type === "expense" && x.date >= from && x.date <= A.t) dow[parse(x.date).getDay()] += +x.amount || 0;
  const best = dow.indexOf(Math.max(...dow));
  if (dow[best] > 0) out.push({ k: "RHYTHM", t: `${DOWL[best]} cost you the most`, b: `About ${money(dow[best] / 13, cur)} per ${DOWL[best].slice(0, -1).toLowerCase()} over the last 90 days.` });
  if (A.biggest) {
    const c = catById(S, A.biggest.category);
    out.push({ k: "BIGGEST SPEND", t: `${money(A.biggest.amount, cur)} on ${c.name}`, b: `${A.biggest.note ? A.biggest.note + " — " : ""}${relDay(A.biggest.date).toLowerCase()}.` });
  }
  if (!out.length) out.push({ k: "THIS MONTH", t: "A quiet month so far", b: "No spending logged yet this month." });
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
