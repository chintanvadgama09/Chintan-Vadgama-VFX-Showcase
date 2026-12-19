// Charts: bars with a gliding value marker, cumulative line chart with crosshair, dial, sparkline.
// Colour rule everywhere: neutral greys carry the data, the accent carries the one thing to look at.
import { $, $$, esc } from "./ui.js";

/** Round axis: returns a tidy max and evenly spaced ticks (0 … max). */
export function axis(v, n = 4) {
  if (!(v > 0)) return { max: 1, ticks: [0] };
  const raw = v / n, p = 10 ** Math.floor(Math.log10(raw));
  const step = [1, 2, 2.5, 5, 10].map((k) => k * p).find((s) => s >= raw - 1e-9);
  const count = Math.ceil(v / step - 1e-9);
  return { max: step * count, ticks: Array.from({ length: count + 1 }, (_, i) => i * step) };
}

const gridHTML = (ax, fmt) => ax.ticks.map((v) => `<span style="bottom:${(v / ax.max) * 100}%"><em>${esc(fmt(v))}</em></span>`).join("");

// ── bars ──────────────────────────────────────────────────────
export function barChart(el, { fmt = String, fmtAxis = fmt, onPick, label = "", ticks = 4 } = {}) {
  el.classList.add("bc");
  el.tabIndex = 0;
  el.setAttribute("role", "group");
  el.setAttribute("aria-label", label);
  el.innerHTML = `<div class="bc-plot"><div class="bc-grid" aria-hidden="true"></div><div class="bc-cols"></div>
    <div class="bc-mark"><i class="bc-line"></i><i class="bc-dot"></i><span class="bc-pill" aria-live="polite"><b></b><small></small></span></div></div><div class="bc-x" aria-hidden="true"></div>`;
  const cols = $(".bc-cols", el), grid = $(".bc-grid", el), mark = $(".bc-mark", el), pill = $(".bc-pill", el), xs = $(".bc-x", el);
  let data = [], sig = "", def = -1, hover = -1, ax = axis(0);
  const H = (v) => (v > 0 ? Math.min(100, Math.max((v / ax.max) * 100, 1.2)) : 0);
  function focus(i) {
    [...cols.children].forEach((b, j) => b.classList.toggle("on", j === i));
    [...xs.children].forEach((b, j) => b.classList.toggle("on", j === i));
    mark.classList.toggle("off", !data[i]);
    mark.classList.toggle("cut", !!data[i] && data[i].v > ax.max);
    if (!data[i]) return;
    pill.firstChild.textContent = fmt(data[i].v);
    pill.lastChild.textContent = data[i].title;
    const x = ((i + 0.5) / data.length) * 100;
    mark.style.setProperty("--x", x + "%");
    mark.style.setProperty("--y", H(data[i].v) + "%");
    mark.style.setProperty("--tx", x < 12 ? "-10%" : x > 88 ? "-90%" : "-50%");
  }
  function set(d) {
    const s = d.map((x) => x.key).join();
    // One payment (rent, a flight) can dwarf everything else. When the top bar is over 2.5× the
    // next one, scale to the rest and draw that bar broken; its marker still shows the real value.
    const vs = d.map((x) => x.v).sort((a, b) => b - a), broken = vs.length > 6 && vs[1] > 0 && vs[0] > vs[1] * 2.5;
    ax = axis(broken ? vs[1] * 1.3 : vs[0] || 0, ticks);
    grid.innerHTML = gridHTML(ax, fmtAxis);
    if (s !== sig) {
      const gap = d.length > 12 ? 12 : 45, every = d.length > 12 ? 5 : 1;
      cols.innerHTML = d.map((_, i) => `<div class="bc-c" style="--d:${i * gap}ms"><i></i></div>`).join("");
      xs.innerHTML = d.map((x, i) => `<span>${(d.length - 1 - i) % every === 0 ? esc(x.label) : ""}</span>`).join("");
      el.dataset.n = d.length;
      hover = -1;
      void cols.offsetWidth; // commit height 0 so the bars grow in
    }
    data = d; sig = s;
    [...cols.children].forEach((b, i) => { b.firstChild.style.height = H(d[i].v) + "%"; b.classList.toggle("cut", d[i].v > ax.max); });
    let mv = 0; def = -1;
    d.forEach((x, i) => { if (x.v >= mv && x.v > 0) { mv = x.v; def = i; } });
    focus(hover >= 0 ? hover : def);
  }
  const at = (e) => { const r = cols.getBoundingClientRect(); return Math.max(0, Math.min(data.length - 1, Math.floor(((e.clientX - r.left) / r.width) * data.length))); };
  cols.addEventListener("pointermove", (e) => { const i = at(e); if (i !== hover) focus((hover = i)); });
  cols.addEventListener("pointerleave", () => { hover = -1; focus(def); });
  cols.addEventListener("click", (e) => onPick && data.length && onPick(data[at(e)]));
  el.addEventListener("keydown", (e) => {
    if (e.key === "ArrowLeft" || e.key === "ArrowRight") { e.preventDefault(); hover = Math.max(0, Math.min(data.length - 1, (hover < 0 ? def : hover) + (e.key === "ArrowLeft" ? -1 : 1))); focus(hover); }
    else if (e.key === "Enter" && onPick && data[hover]) onPick(data[hover]);
  });
  el.addEventListener("blur", () => { hover = -1; focus(def); });
  return { set };
}

// ── line chart ────────────────────────────────────────────────
// Monotone cubic, so cumulative lines never dip below themselves.
function path(pts) {
  const n = pts.length;
  if (!n) return "";
  if (n === 1) return `M${pts[0][0]} ${pts[0][1]}`;
  const m = [], d = [];
  for (let i = 0; i < n - 1; i++) d[i] = (pts[i + 1][1] - pts[i][1]) / (pts[i + 1][0] - pts[i][0]);
  m[0] = d[0]; m[n - 1] = d[n - 2];
  for (let i = 1; i < n - 1; i++) m[i] = d[i - 1] * d[i] <= 0 ? 0 : (2 * d[i - 1] * d[i]) / (d[i - 1] + d[i]);
  let s = `M${pts[0][0].toFixed(1)} ${pts[0][1].toFixed(1)}`;
  for (let i = 0; i < n - 1; i++) {
    const h = (pts[i + 1][0] - pts[i][0]) / 3;
    s += `C${(pts[i][0] + h).toFixed(1)} ${(pts[i][1] + m[i] * h).toFixed(1)} ${(pts[i + 1][0] - h).toFixed(1)} ${(pts[i + 1][1] - m[i + 1] * h).toFixed(1)} ${pts[i + 1][0].toFixed(1)} ${pts[i + 1][1].toFixed(1)}`;
  }
  return s;
}

/**
 * set({ n, main: {label, vals}, ref: {label, vals}, proj: {label, v}, target: {label, v}, title(i), tick(i) })
 * main = accent line with glow, ref = grey line, proj = dashed run to the last x, target = dashed level.
 */
let uid = 0;
export function lineChart(el, { fmt = String, fmtAxis = fmt, label = "" } = {}) {
  const id = "lc" + ++uid;
  el.classList.add("lc");
  el.tabIndex = 0;
  el.setAttribute("role", "group");
  el.setAttribute("aria-label", label);
  el.innerHTML = `<div class="lc-plot"><div class="bc-grid" aria-hidden="true"></div><svg aria-hidden="true"></svg><div class="lc-cross"><i></i></div><div class="lc-tip" aria-live="polite"></div></div><div class="lc-x" aria-hidden="true"></div>`;
  const plot = $(".lc-plot", el), svg = $("svg", el), grid = $(".bc-grid", el), cross = $(".lc-cross", el), tip = $(".lc-tip", el), xs = $(".lc-x", el);
  let D = null, hover = -1, ax = axis(0), drawn = false;
  const X = (i) => (D.n > 1 ? i / (D.n - 1) : 0.5);
  function draw() {
    const w = plot.clientWidth, h = plot.clientHeight;
    if (!D || !w || !h) return;
    const P = (vals) => vals.map((v, i) => [X(i) * w, h - (v / ax.max) * h]);
    const main = P(D.main.vals), last = main.at(-1);
    const mp = path(main);
    svg.setAttribute("viewBox", `0 0 ${w} ${h}`);
    svg.innerHTML = `<defs><linearGradient id="${id}" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="var(--accent)" stop-opacity=".34"/><stop offset="1" stop-color="var(--accent)" stop-opacity="0"/></linearGradient></defs>
      ${D.target ? `<path class="lc-target" d="M0 ${h - (D.target.v / ax.max) * h}H${w}"/>` : ""}
      ${D.ref ? `<path class="lc-ref" d="${path(P(D.ref.vals))}"/>` : ""}
      ${D.proj && last ? `<path class="lc-proj" d="M${last[0]} ${last[1]}L${w} ${h - (D.proj.v / ax.max) * h}"/>` : ""}
      ${main.length > 1 ? `<path class="lc-area" fill="url(#${id})" d="${mp}L${last[0]} ${h}L0 ${h}Z"/><path class="lc-main" d="${mp}"/>` : ""}
      ${last ? `<circle class="lc-halo" cx="${last[0]}" cy="${last[1]}" r="9"/><circle class="lc-end" cx="${last[0]}" cy="${last[1]}" r="4.5"/>` : ""}`;
    if (!drawn) { drawn = true; svg.classList.add("draw"); }
    if (hover >= 0) focus(hover);
  }
  function focus(i) {
    hover = i;
    const on = i >= 0 && D;
    el.classList.toggle("hov", !!on);
    $$("span", xs).forEach((s) => s.classList.remove("on"));
    if (!on) return;
    const v = D.main.vals[i], r = D.ref?.vals[i], x = X(i) * 100;
    cross.style.left = x + "%";
    const top = v ?? r;
    cross.firstChild.style.bottom = top == null ? "0" : (top / ax.max) * 100 + "%";
    cross.firstChild.hidden = top == null;
    cross.firstChild.classList.toggle("ref", v == null);
    const row = (c, l, val) => `<p><i class="${c}"></i><span>${esc(l)}</span><b>${esc(fmt(val))}</b></p>`;
    tip.innerHTML = `<h6>${esc(D.title(i))}</h6>${v != null ? row("k-main", D.main.label, v) : ""}${r != null ? row("k-ref", D.ref.label, r) : ""}`;
    tip.classList.toggle("flip", x > 60);
    tip.style.left = x + "%";
  }
  function set(d) {
    D = d;
    const peak = Math.max(0, ...d.main.vals, ...(d.ref ? d.ref.vals : []), d.target?.v || 0, d.proj?.v || 0);
    ax = axis(peak, 4);
    grid.innerHTML = gridHTML(ax, fmtAxis) + (d.target ? `<span class="tgt" style="bottom:${(d.target.v / ax.max) * 100}%"><b>${esc(d.target.label)}</b></span>` : "");
    xs.innerHTML = Array.from({ length: d.n }, (_, i) => { const l = d.tick(i); return l ? `<span style="left:${X(i) * 100}%">${esc(l)}</span>` : ""; }).join("");
    draw();
  }
  const at = (e) => { const r = plot.getBoundingClientRect(); return Math.max(0, Math.min(D.n - 1, Math.round(((e.clientX - r.left) / r.width) * (D.n - 1)))); };
  plot.addEventListener("pointermove", (e) => D && focus(at(e)));
  plot.addEventListener("pointerleave", () => focus(-1));
  el.addEventListener("keydown", (e) => { if (D && (e.key === "ArrowLeft" || e.key === "ArrowRight")) { e.preventDefault(); focus(Math.max(0, Math.min(D.n - 1, (hover < 0 ? D.main.vals.length - 1 : hover) + (e.key === "ArrowLeft" ? -1 : 1)))); } });
  el.addEventListener("blur", () => focus(-1));
  new ResizeObserver(draw).observe(plot);
  return { set };
}

// ── dial: full ring with a knob at the end of the value ───────
export function dial(el) {
  el.classList.add("dial");
  el.insertAdjacentHTML("afterbegin", `<svg viewBox="0 0 200 200" aria-hidden="true"><circle class="dl-t" cx="100" cy="100" r="86"/><circle class="dl-v" cx="100" cy="100" r="86" pathLength="100"/><g class="dl-k"><circle cx="100" cy="14" r="5"/></g></svg>`);
  const v = $(".dl-v", el), k = $(".dl-k", el);
  return {
    set(p) {
      p = Math.max(0, Math.min(1, p || 0));
      el.classList.toggle("zero", p === 0);
      requestAnimationFrame(() => { v.style.strokeDashoffset = 100 - p * 100; k.style.transform = `rotate(${p * 360}deg)`; });
    },
  };
}

/** Tiny bar sparkline; the last bar is "now". */
export function spark(el, vals) {
  const max = Math.max(...vals.map((v) => Math.abs(v)), 0) || 1;
  if (el.children.length !== vals.length) { el.className = "spark"; el.setAttribute("aria-hidden", "true"); el.innerHTML = vals.map((_, i) => `<i style="--d:${i * 22}ms"></i>`).join(""); void el.offsetWidth; }
  vals.forEach((v, i) => { const b = el.children[i]; b.style.height = Math.max(8, (Math.abs(v) / max) * 100) + "%"; b.classList.toggle("nil", !v); });
}
