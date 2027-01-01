// One trip: where you stand, who pays whom, what each person paid and every expense by day.
import { app } from "../ctx.js";
import { esc, refs, odometer } from "../ui.js";
import { icon } from "../icons.js";
import { catById, cash, relDay } from "../data.js";
import { tripOf, nameOf, mateName, tripDays, crew, faces, scene, flow, paise, claim, closeTrip, openSpend, openSettle, openTripEdit, openInvite, boss, answer } from "../trip.js";
import { face } from "../lend.js";
import { t } from "../i18n.js";

export function mount(el, params) {
  const id = params.get("id") || "";
  let built = false, look = -1, wait = 0, known = new Set(), open = false;
  const row = (T, c) => {
    const S = app.state.settings, cat = catById(S, c.category), fresh = built && !known.has(c.id), my = c.split[T.me];
    return `<li class="${fresh ? "fresh" : ""}"><button type="button" data-cost="${esc(c.id)}"><span class="ci sm ${c.pay ? "ok" : ""}"${c.pay ? "" : ` style="--c:${cat.color}"`}>${icon(c.pay ? "lend" : cat.icon)}</span>
      <span>${esc(c.pay ? t("tr.settled_row") : c.note || cat.name)}<small>${esc(c.pay ? `${nameOf(T, c.by)} → ${nameOf(T, c.to)}` : t(c.by === T.me ? "tr.by_you" : "tr.by", { n: nameOf(T, c.by) }))}</small></span>
      <b class="${c.pay ? "ok" : ""}">${cash(c.amount, T.cur)}${c.pay || !T.me ? "" : `<small>${my ? t("tr.share_v", { v: cash(my, T.cur) }) : t("tr.not_yours")}</small>`}</b></button></li>`;
  };
  const move = (T, m, i) => {
    const mine = m.from === T.me || m.to === T.me, col = m.to === T.me ? "ok" : m.from === T.me ? "bad" : "";
    const say = m.from === T.me ? t("tr.m_you", { n: nameOf(T, m.to) }) : m.to === T.me ? t("tr.m_to_you", { n: nameOf(T, m.from) }) : t("tr.m_other", { a: nameOf(T, m.from), b: nameOf(T, m.to) });
    return `<li>${face(mateName(T, m.from))}${flow(col)}${face(mateName(T, m.to))}<span>${esc(say)}<b class="${mine ? col : ""}">${cash(m.amount, T.cur)}</b></span>${T.unclaimed ? "" : `<button type="button" class="btn" data-move="${i}">${t("tr.settle")}</button>`}</li>`;
  };
  const each = (T) => {
    const paid = {}, used = {};
    for (const c of T.items) if (!c.pay) { paid[c.by] = (paid[c.by] || 0) + paise(c.amount); for (const [k, v] of Object.entries(c.split)) used[k] = (used[k] || 0) + paise(v); }
    const top = Math.max(1, ...Object.values(paid), ...Object.values(used)), bar = (v, c) => `<i class="${c}" style="--v:${((v || 0) / top).toFixed(3)}"></i>`;
    return `<p class="each-k"><span class="a"></span>${t("tr.k_paid")}<span class="b"></span>${t("tr.k_used")}</p><ul class="each">${T.people.map((p) => `<li>${face(p.name || "?")}<div><span>${esc(nameOf(T, p.id))}<small>${cash((paid[p.id] || 0) / 100, T.cur, { dec: 0 })} · ${cash((used[p.id] || 0) / 100, T.cur, { dec: 0 })}</small></span>${bar(paid[p.id], "a")}${bar(used[p.id], "b")}</div></li>`).join("")}</ul>`;
  };

  function update() {
    const T = tripOf(id);
    if (!T) { // a trip you have just joined needs a moment to arrive; one that disappears was deleted, here or elsewhere
      if (built) return app.go("lending");
      if (!wait) { el.innerHTML = `<div class="tr-wait"><span class="dots9 busy" aria-hidden="true">${Array.from({ length: 9 }, (_, i) => `<i style="--n:${(i % 3) + Math.floor(i / 3)}"></i>`).join("")}</span></div>`; wait = setTimeout(() => tripOf(id) || app.go("lending"), 10000); }
      return;
    }
    clearTimeout(wait);
    if (!built) {
      el.innerHTML = `<section class="tr-hero"><div class="tr-sc" data-x="sc"></div>
        <div class="tr-top"><a class="icon-btn" href="#/lending" aria-label="${esc(t("nav.friends"))}">${icon("chevL")}</a><button type="button" class="icon-btn" data-act="edit" aria-label="${esc(t("tr.edit"))}">${icon("edit")}</button></div>
        <div class="tr-ttl reveal"><div><h1 data-x="name"></h1><p data-x="meta"></p></div><div class="tr-ppl"><span data-x="faces"></span><button type="button" class="btn solid" data-act="invite">${icon("link")}${t("tr.invite")}</button></div></div></section>
        <div class="tr-grid"><div class="tr-l"><div data-x="claim"></div>
          <article class="card reveal" style="--i:2"><span class="ct" data-x="say"></span><b class="tr-fig odo" data-o="fig"></b><span class="track hi"><i data-x="bar"></i></span><p class="tr-sum"><span data-x="mine"></span><span data-x="total"></span></p><p class="none" data-x="cur" hidden></p></article>
          <article class="card reveal" style="--i:3" data-x="movesc"><span class="ct">${t("tr.moves")}</span><ul class="moves" data-x="moves"></ul></article>
          <article class="card reveal" style="--i:4" data-x="eachc"><button type="button" class="fold in" data-act="each" aria-expanded="false">${t("tr.each")}${icon("chevD")}</button><div data-x="each" hidden></div></article></div>
        <div class="tr-r"><button type="button" class="btn solid tr-add reveal" style="--i:2" data-act="add">${icon("plus")}${t("tr.add")}</button><div data-x="list" class="reveal" style="--i:3"></div></div></div>`;
      Object.assign(ref, refs(el));
    }
    const { o, x } = ref, b = T.my;
    if (look !== T.look) { look = T.look; x.sc.innerHTML = scene(look); }
    x.name.textContent = T.name; x.meta.textContent = [crew(T), tripDays(T)].filter(Boolean).join(" · "); x.faces.innerHTML = faces(T);
    el.querySelectorAll('[data-act="edit"],[data-act="invite"]').forEach((n) => (n.hidden = T.unclaimed));
    el.querySelector('[data-act="add"]').hidden = T.unclaimed || T.done;
    const asks = boss(T) ? T.asks.map((a) => `<article class="card tr-done">${face(a.name)}<p>${esc(a.name)}<br><small class="none">${t("tr.ask_s")}</small></p><button type="button" class="btn solid" data-yes="${esc(a.uid)}">${t("tr.let_in")}</button><button type="button" class="icon-btn" data-no="${esc(a.uid)}" aria-label="${esc(t("tr.decline", { n: a.name }))}">${icon("x")}</button></article>`).join("") : "";
    x.claim.innerHTML = asks + (T.unclaimed ? `<article class="card claim"><h2>${t("tr.claim_t")}</h2><p class="none">${t("tr.claim_b")}</p><div class="chips">${T.people.filter((p) => !p.uid).map((p) => `<button type="button" class="chip" data-claim="${esc(p.id)}">${icon("kid")}${esc(p.name)}</button>`).join("")}<button type="button" class="chip" data-claim="">${icon("plus")}${t("tr.claim_new")}</button></div></article>`
      : T.done ? `<article class="card tr-done">${icon("check", "ok")}<p>${t("tr.is_done")}</p>${boss(T) ? `<button type="button" class="btn" data-act="reopen">${t("tr.reopen")}</button>` : ""}</article>` : "");
    x.say.textContent = !T.items.length ? t("tr.none") : b === 0 ? t(T.moves.length ? "tr.you_even" : "tr.even") : t(b > 0 ? "ln.get" : "ln.owe");
    odometer(o.fig, cash(Math.abs(b), T.cur)); o.fig.classList.toggle("ok", b > 0); o.fig.classList.toggle("bad", b < 0);
    x.bar.style.transform = `scaleX(${T.total ? T.mine / T.total : 0})`;
    x.mine.textContent = `${t("tr.mine")} ${cash(T.mine, T.cur)}`; x.total.textContent = `${t("tr.total")} ${cash(T.total, T.cur)}`;
    const cur = app.state.settings.currency; x.cur.hidden = T.cur === cur; x.cur.textContent = t("tr.other_cur", { a: T.cur, b: cur });
    const mk = T.moves.map((m) => m.from + m.to + m.amount).join(); x.movesc.hidden = !T.moves.length;
    if (x.moves.dataset.k !== mk) { x.moves.dataset.k = mk; x.moves.innerHTML = T.moves.map((m, i) => move(T, m, i)).join(""); }
    x.eachc.hidden = T.people.length < 2 || !T.items.length; if (open) x.each.innerHTML = each(T);
    const days = Map.groupBy ? [...Map.groupBy(T.items, (c) => c.date)] : [...T.items.reduce((m, c) => m.set(c.date, [...(m.get(c.date) || []), c]), new Map())];
    x.list.innerHTML = days.map(([d, l]) => { const s = l.reduce((a, c) => a + (c.pay ? 0 : c.amount), 0); return `<section class="tr-day"><h2>${relDay(d)}<small>${s ? cash(s, T.cur) : ""}</small></h2><ul class="card flush people">${l.map((c) => row(T, c)).join("")}</ul></section>`; }).join("")
      || (T.unclaimed || T.done ? "" : `<article class="card empty"><p>${t("tr.first")}</p></article>`);
    known = new Set(T.items.map((c) => c.id)); built = true;
  }
  const ref = { o: {}, x: {} };
  el.addEventListener("click", (e) => {
    const T = tripOf(id); if (!T) return;
    const c = e.target.closest("[data-cost]"), m = e.target.closest("[data-move]"), who = e.target.closest("[data-claim]"), act = e.target.closest("[data-act]")?.dataset.act;
    const yes = e.target.closest("[data-yes]"), no = e.target.closest("[data-no]");
    if (yes || no) return answer(T, yes ? yes.dataset.yes : no.dataset.no, !!yes);
    if (who) return claim(T, who.dataset.claim);
    if (T.unclaimed) return;
    if (c) openSpend(id, c.dataset.cost);
    if (m) openSettle(id, T.moves[+m.dataset.move]);
    if (act === "add") openSpend(id);
    if (act === "edit") openTripEdit(id);
    if (act === "invite") openInvite(id);
    if (act === "reopen") closeTrip(T, false);
    if (act === "each") { open = !open; ref.x.each.hidden = !open; if (open) ref.x.each.innerHTML = each(T); const b = e.target.closest("button"); b.classList.toggle("on", open); b.setAttribute("aria-expanded", open); }
  });
  return { update, destroy() { clearTimeout(wait); }, add: () => { const T = tripOf(id); if (T && !T.unclaimed && !T.done) openSpend(id); else app.openLoan(); } };
}
