// Friends — trips on top, lending below: who owes you, whom you owe, due dates and settled people.
import { app } from "../ctx.js";
import { esc, refs, odometer } from "../ui.js";
import { icon } from "../icons.js";
import { money, relDay } from "../data.js";
import { lendTotals, loansOf, dueLabel, face, openLoan, openPerson, openSplit } from "../lend.js";
import { standing, faces, scene, openTripEdit, openJoin, waits, cancelWait } from "../trip.js";
import { t } from "../i18n.js";

export function mount(el) {
  let q = "", showDone = false;
  el.innerHTML = `
    <header class="page-head lend-head reveal" style="--i:0"><h1>${t("nav.friends")}</h1>
      <div class="btn-row"><button type="button" class="btn" data-act="join">${icon("link")}${t("tr.join")}</button><button type="button" class="btn solid" data-act="trip">${icon("plus")}${t("tr.new")}</button></div>
    </header>
    <section class="trips reveal" style="--i:1" data-x="trips"></section>
    <header class="page-head lend-head reveal" style="--i:2">
      <div><h2>${t("nav.lending")}</h2><p class="none" data-x="sub"></p></div>
      <div class="btn-row"><button type="button" class="btn" data-act="split">${icon("split")}${t("ln.split")}</button><button type="button" class="btn solid" data-act="add">${icon("plus")}${t("ln.add")}</button></div>
    </header>
    <section class="sums lend-sums reveal" style="--i:1">
      <div><span class="ct">${icon("down", "ok")}${t("ln.get")}</span><b class="odo" data-o="get"></b></div>
      <div><span class="ct">${icon("up", "bad")}${t("ln.owe")}</span><b class="odo" data-o="owe"></b></div>
      <div class="lend-bar" data-x="bar" aria-hidden="true"><i></i><i></i></div>
    </section>
    <div class="toolbar reveal" style="--i:2" data-x="tools" hidden><label class="search">${icon("search")}<input type="search" data-x="q" placeholder="${esc(t("ln.find"))}" aria-label="${esc(t("ln.find"))}"></label></div>
    <div data-x="list"></div>`;
  const { o, x } = refs(el);
  const c = () => app.state.settings.currency;

  const row = ({ p, b, late }, i) => {
    const due = dueLabel(p), last = loansOf(p)[0];
    return `<li class="reveal" style="--i:${Math.min(i, 8) + 3}"><button type="button" data-p="${esc(p.id)}">${face(p.name)}
      <span>${esc(p.name)}<small class="${late ? "late" : ""}">${late ? icon("bell") : ""}${esc(due || (last ? relDay(last.date) + (last.note ? " · " + last.note : "") : t("ln.no_entries")))}</small></span>
      <b class="${b > 0 ? "ok" : b < 0 ? "bad" : "dim"}">${b === 0 ? icon("check") : money(Math.abs(b), c())}<small>${t(b === 0 ? "ln.settled" : b > 0 ? "ln.get" : "ln.owe")}</small></b></button></li>`;
  };

  let first = true, sig = "";
  function trips() {
    const list = app.state.trips, s = JSON.stringify(list.map((T) => [T.id, T.name, T.look, T.my, T.done, T.shared, T.unclaimed, T.items.length, T.people.map((p) => p.name), T.asks.length]).concat([waits().map((w) => w.trip)]));
    if (s === sig) return; // the pictures keep moving while something else changes
    sig = s;
    const wait = waits().filter((w) => !list.some((T) => T.id === w.trip)).map((w) => `<article class="card tr-done tr-wait-row">${icon("lock")}<p>${esc(w.name || w.code)}<br><small class="none">${t("tr.waiting")}</small></p><button type="button" class="icon-btn" data-unask="${esc(w.trip)}" aria-label="${esc(t("tr.wait_x"))}">${icon("x")}</button></article>`).join("");
    x.trips.innerHTML = wait + (!list.length ? `<article class="card trip0"><div class="trip-sc">${scene(0)}</div><div><h2>${t("tr.empty_t")}</h2><p>${t("tr.empty_b")}</p><button type="button" class="btn solid" data-act="trip">${icon("plus")}${t("tr.new")}</button></div></article>`
      : list.map((T, i) => { const [say, cls] = standing(T); return `<a class="card trip ${T.done ? "off" : ""}" style="--i:${Math.min(i, 6)}" href="#/trip?id=${encodeURIComponent(T.id)}"><span class="trip-sc">${scene(T.look)}</span><span class="trip-m">${faces(T)}${T.shared ? icon("link") : ""}</span><b>${esc(T.name)}</b><small class="${cls}">${esc(say)}</small></a>`; }).join("")
        + `<button type="button" class="card trip-new" data-act="trip"><span>${icon("plus")}</span>${t("tr.new")}</button>`);
  }
  function render() {
    trips();
    const L = lendTotals(app.state.people), s = q.trim().toLowerCase();
    const hit = (r) => !s || r.p.name.toLowerCase().includes(s) || r.p.phone.includes(s);
    odometer(o.get, money(L.get, c())); odometer(o.owe, money(L.owe, c()));
    const [a, b] = x.bar.children, sum = L.get + L.owe;
    a.style.flexGrow = sum ? Math.max(.02, L.get / sum) : 1; b.style.flexGrow = sum ? Math.max(.02, L.owe / sum) : 1;
    x.bar.classList.toggle("off", !sum);
    x.sub.textContent = !L.list.length ? t("ln.sub") : !L.open.length ? t("ln.all_even") : L.open.length === 1 ? t("ln.open1") : t("ln.open", { n: L.open.length });
    x.tools.hidden = L.list.length < 6;
    const open = L.open.filter(hit), done = L.done.filter(hit);
    x.list.innerHTML = !L.list.length
      ? `<article class="card empty reveal" style="--i:3"><span class="empty-ic">${icon("lend")}</span><div><h2>${t("ln.empty_t")}</h2><p>${t("ln.empty_b")}</p></div><div class="btn-row"><button type="button" class="btn solid" data-act="add">${icon("plus")}${t("ln.add")}</button><button type="button" class="btn" data-act="split">${icon("split")}${t("ln.split")}</button></div></article>`
      : (open.length ? `<ul class="card flush people">${open.map(row).join("")}</ul>` : s && !done.length ? `<p class="none lend-none">${t("pal.none")}</p>` : "")
        + (done.length ? `<button type="button" class="fold ${showDone || s ? "on" : ""}" data-act="done" aria-expanded="${showDone || !!s}">${icon("chevD")}${t("ln.settled")} · ${done.length}</button>${showDone || s ? `<ul class="card flush people">${done.map(row).join("")}</ul>` : ""}` : "");
    if (!first) x.list.querySelectorAll(".reveal").forEach((n) => n.classList.remove("reveal"));
    first = false;
  }
  x.q.addEventListener("input", () => { q = x.q.value; render(); });
  el.addEventListener("click", (e) => {
    const p = e.target.closest("[data-p]"), act = e.target.closest("[data-act]")?.dataset.act;
    const w = e.target.closest("[data-unask]"); if (w) return cancelWait(w.dataset.unask);
    if (p) openPerson(p.dataset.p);
    if (act === "add") openLoan();
    if (act === "split") openSplit();
    if (act === "trip") openTripEdit();
    if (act === "join") openJoin();
    if (act === "done") { showDone = !showDone; render(); }
  });
  return { update: render };
}
