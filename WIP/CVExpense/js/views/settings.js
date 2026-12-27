// Settings — account, appearance, preferences (language, currency), custom categories, data import/export.
import { app } from "../ctx.js";
import { $, $$, esc, refs, seg, toast, armed, download } from "../ui.js";
import { icon, ICON_NAMES } from "../icons.js";
import { CURRENCIES, PALETTE, catList, sortTx, catById, methodName, today } from "../data.js";
import { isConfigured } from "../config.js";
import { newLocalId } from "../store.js";
import { ACCENTS, SIZES, DENSITIES, getAccent, applyAccent, getScale, applyScale, getDensity, applyDensity } from "../appearance.js";
import { mergePeople } from "../lend.js";
import { mergeTrips, rawTrip } from "../trip.js";
import { t, LANGS, getLang } from "../i18n.js";

export function exportCSV() {
  const S = app.state.settings;
  const q = (s) => `"${String(s ?? "").replace(/"/g, '""')}"`;
  const rows = [...app.state.txns].sort(sortTx).map((k) => [k.date, k.type, q(catById(S, k.category).name), k.amount, methodName(k.method), q(k.note)].join(","));
  download(`expenses-${today()}.csv`, ["date,type,category,amount,method,note", ...rows].join("\n"), "text/csv");
}
export function exportJSON() {
  download(`expense-backup-${today()}.json`, JSON.stringify({ app: "cv-expense", v: 1, exportedAt: new Date().toISOString(), settings: app.state.settings, txns: app.state.own, people: app.state.people, trips: app.state.trips.map((T) => rawTrip(T, true)) }, null, 1), "application/json");
}

/** Brings over budgets, limits, repeats and categories from a backup or another place. Only fills what is still empty here: nothing already set is replaced. */
export function fillSettings(from) {
  const now = app.state.settings, old = from || {}, fill = {};
  for (const k of ["customCats", "recurring"]) {
    const ids = new Set((now[k] || []).map((c) => c.id)), add = (Array.isArray(old[k]) ? old[k] : []).filter((c) => c && c.id && !ids.has(c.id));
    if (add.length) fill[k] = [...(now[k] || []), ...add];
  }
  const limits = Object.entries(old.catBudgets || {}).filter(([k, v]) => +v > 0 && !(+(now.catBudgets || {})[k] > 0));
  if (limits.length) fill.catBudgets = { ...now.catBudgets, ...Object.fromEntries(limits.map(([k, v]) => [k, +v])) };
  for (const k of ["monthlyBudget", "maxLimit"]) if (!(+now[k] > 0) && +old[k] > 0) fill[k] = +old[k];
  if (!app.state.own.length && !app.state.people.length && CURRENCIES.some(([c]) => c === old.currency)) fill.currency = old.currency;
  if (Object.keys(fill).length) app.store.saveSettings(fill);
}

export function mount(el) {
  const row = (label, sub, ctl) => `<div class="set-row"><span>${label}<small>${sub}</small></span>${ctl}</div>`;
  el.innerHTML = `
    <h1 class="sr">${t("nav.settings")}</h1>
    <section class="set-grid"><div class="set-col">
      <article class="card set-acc reveal" style="--i:1" data-x="acc"></article>
      <article class="card set-appear reveal" style="--i:2">
        <header class="ch"><h2 class="ct">${t("s.appearance")}</h2></header>
        <div class="ap-prev" aria-hidden="true">
          <div class="ap-tile"><small>${t("d.k_today")}</small><b>1,240</b><span class="track hi"><i style="transform:scaleX(.62)"></i></span></div>
          <div class="ap-bars"><i style="--h:.45"></i><i style="--h:.7"></i><i class="on" style="--h:1"></i><i style="--h:.6"></i><i style="--h:.55"></i></div>
          <div class="ap-ring"><svg viewBox="0 0 40 40"><circle cx="20" cy="20" r="16"/><circle cx="20" cy="20" r="16" pathLength="100"/></svg></div>
        </div>
        ${row(t("s.accent"), t("s.synced"), `<div class="swatches" data-x="sw">${ACCENTS.map(([c, n]) => `<button type="button" class="sw-btn" style="--c:${c}" data-acc="${c}" aria-label="${n}" data-tip="${n}"></button>`).join("")}<label class="sw-btn sw-custom" data-tip="${esc(t("s.custom_col"))}">${icon("plus")}<input type="color" data-x="accCustom" aria-label="${esc(t("s.custom_col"))}"></label></div>`)}
        ${row(t("s.text"), t("sync.local"), `<div data-x="fs"></div>`)}
        ${row(t("s.spacing"), t("sync.local"), `<div data-x="dens"></div>`)}
        ${row(t("s.theme"), t("sync.local"), `<div data-x="theme"></div>`)}
      </article>
      <article class="card reveal" style="--i:3">
        <header class="ch"><h2 class="ct">${t("s.prefs")}</h2></header>
        ${row(t("s.lang"), t("s.synced"), `<div data-x="lang" class="seg-lang"></div>`)}
        ${row(t("s.currency"), t("s.cur_sub"), `<select class="select" data-x="cur">${CURRENCIES.map(([c, , n]) => `<option value="${c}">${c} — ${n}</option>`).join("")}</select>`)}
        ${row(t("s.shortcuts"), t("s.kbd_sub"), `<span class="kbd-list"><span><kbd>N</kbd> ${t("s.k_exp")}</span><span><kbd>I</kbd> ${t("s.k_inc")}</span><span><kbd>L</kbd> ${t("ln.add")}</span><span><kbd>Ctrl K</kbd> ${t("s.k_cmd")}</span><span><kbd>/</kbd> ${t("s.k_search")}</span><span><kbd>1–6</kbd> ${t("s.k_pages")}</span></span>`)}
      </article>
      </div><div class="set-col">
      <article class="card set-cats reveal" style="--i:2">
        <header class="ch"><h2 class="ct">${t("s.cats")}</h2></header>
        <ul class="cc-list" data-x="cc"></ul>
        <form class="cc-form" data-x="ccf" autocomplete="off">
          <div class="cc-top"><input class="field" name="name" maxlength="24" placeholder="${esc(t("s.cat_ph"))}" required aria-label="${esc(t("s.cat_name"))}"><div data-x="cctype"></div></div>
          <div class="cc-icons" data-x="icons">${ICON_NAMES.map((n, i) => `<button type="button" class="icon-btn" data-icon="${n}" aria-pressed="${i === 0}" aria-label="${n}">${icon(n)}</button>`).join("")}</div>
          <div class="cc-colors" data-x="colors">${PALETTE.map((c, i) => `<button type="button" style="--c:${c}" data-color="${c}" aria-pressed="${i === 0}" aria-label="${esc(t("s.colour", { n: i + 1 }))}"></button>`).join("")}</div>
          <button class="btn solid" type="submit">${icon("plus")}${t("s.add_cat")}</button>
        </form>
      </article>
      <article class="card reveal" style="--i:5">
        <header class="ch"><h2 class="ct">${t("s.data")}</h2></header>
        ${row(t("s.csv"), t("s.csv_sub"), `<button type="button" class="btn" data-x="csv">${icon("download")}CSV</button>`)}
        ${row(t("s.backup"), t("s.backup_sub"), `<button type="button" class="btn" data-x="json">${icon("download")}${t("s.backup_btn")}</button>`)}
        ${row(t("s.restore"), t("s.restore_sub"), `<label class="btn">${icon("upload")}${t("s.import")}<input type="file" accept="application/json,.json" data-x="file" hidden></label>`)}
        ${row(t("s.sample"), t("s.sample_sub"), `<button type="button" class="btn" data-x="sample">${t("s.load")}</button>`)}
        ${row(t("s.wipe"), t("s.wipe_sub"), `<button type="button" class="btn danger" data-x="wipe">${icon("trash")}<span>${t("s.wipe_btn")}</span></button>`)}
      </article>
      <a class="card coffee reveal" style="--i:6" href="https://buymeacoffee.com/chintanvadgama" target="_blank" rel="noopener">
        <svg viewBox="0 0 58 66" width="58" height="66" aria-hidden="true"><path class="st" d="M10 24q4-3 0-6t0-6"/><path class="st" d="M20 24q4-3 0-6t0-6"/><path class="st" d="M30 24q4-3 0-6t0-6"/><path class="hd" d="M38 36h3a8 8 0 0 1 0 16h-3"/><rect class="cup" y="28" width="38" height="32" rx="9"/><clipPath id="cupc"><rect y="28" width="38" height="32" rx="9"/></clipPath><rect class="fil" y="33" width="38" height="27" clip-path="url(#cupc)"/></svg>
        <span><b>${t("cof.t")}</b><small>${t("cof.b")}</small></span>${icon("arrow")}
      </a>
    </div></section>`;

  const { x } = refs(el);
  let ccType = "expense", ccIcon = ICON_NAMES[0], ccColor = PALETTE[0];

  // language: switch instantly, then sync to the account
  seg(x.lang, LANGS, getLang(), (v) => setTimeout(() => app.setLang(v), 260));

  x.cur.addEventListener("change", () => app.store.saveSettings({ currency: x.cur.value }));
  const themeSeg = seg(x.theme, [["dark", t("s.dark")], ["light", t("s.light")]], document.documentElement.dataset.theme || "dark", (v) => {
    const b = $('[data-v="' + v + '"]', x.theme).getBoundingClientRect();
    app.setTheme(v, [b.left + b.width / 2, b.top + b.height / 2]);
  });
  seg(x.cctype, [["expense", t("tx.expense")], ["income", t("tx.income")]], ccType, (v) => (ccType = v));

  // appearance
  const markAccent = (hex) => {
    let preset = false;
    $$("[data-acc]", x.sw).forEach((b) => { const on = b.dataset.acc === hex; preset ||= on; b.setAttribute("aria-pressed", on); });
    const custom = $(".sw-custom", x.sw);
    custom.setAttribute("aria-pressed", !preset);
    custom.style.setProperty("--c", preset ? "transparent" : hex);
    x.accCustom.value = hex;
  };
  const setAccent = (hex, save) => { hex = applyAccent(hex); markAccent(hex); if (save && hex !== app.state.settings.accent) app.store.saveSettings({ accent: hex }); };
  x.sw.addEventListener("click", (e) => { const b = e.target.closest("[data-acc]"); if (b) setAccent(b.dataset.acc, true); });
  x.accCustom.addEventListener("input", () => setAccent(x.accCustom.value, false));
  x.accCustom.addEventListener("change", () => setAccent(x.accCustom.value, true));
  markAccent(getAccent());
  seg(x.fs, SIZES, getScale(), (v) => applyScale(v));
  seg(x.dens, DENSITIES.map(([v, l]) => [v, t(v === "compact" ? "s.compact" : "s.airy") || l]), getDensity(), (v) => applyDensity(v));
  x.icons.addEventListener("click", (e) => { const b = e.target.closest("[data-icon]"); if (!b) return; ccIcon = b.dataset.icon; $$("[data-icon]", x.icons).forEach((n) => n.setAttribute("aria-pressed", n === b)); });
  x.colors.addEventListener("click", (e) => { const b = e.target.closest("[data-color]"); if (!b) return; ccColor = b.dataset.color; $$("[data-color]", x.colors).forEach((n) => n.setAttribute("aria-pressed", n === b)); });
  x.ccf.addEventListener("submit", (e) => {
    e.preventDefault();
    const name = x.ccf.elements.name.value.trim();
    if (!name) return;
    const list = [...(app.state.settings.customCats || []), { id: "c_" + newLocalId(), name, icon: ccIcon, color: ccColor, type: ccType }];
    app.store.saveSettings({ customCats: list });
    x.ccf.reset();
    toast(t("s.cat_added", { n: name }));
  });
  x.cc.addEventListener("click", (e) => {
    const b = e.target.closest("[data-rm]");
    if (!b) return;
    const S = app.state.settings, c = (S.customCats || []).find((k) => k.id === b.dataset.rm);
    if (!c) return;
    const used = app.state.own.filter((k) => k.category === c.id).length;
    app.store.saveSettings({ customCats: (S.customCats || []).filter((k) => k.id !== c.id) });
    toast(t("s.removed", { n: c.name }) + (used ? t("s.uncat", { n: used }) : ""), { action: t("c.undo"), onAction: () => app.store.saveSettings({ customCats: [...(app.state.settings.customCats || []), c] }) });
  });

  x.csv.addEventListener("click", exportCSV);
  x.json.addEventListener("click", exportJSON);
  x.sample.addEventListener("click", () => app.loadSample());
  x.file.addEventListener("change", async () => {
    const f = x.file.files[0];
    x.file.value = "";
    if (!f) return;
    try {
      const d = JSON.parse(await f.text());
      const have = new Set(app.state.own.map((k) => k.id));
      const list = (d.txns || []).filter((k) => k && k.id && !have.has(k.id) && (k.type === "expense" || k.type === "income") && +k.amount > 0 && /^\d{4}-\d{2}-\d{2}$/.test(k.date))
        .map((k) => ({ id: String(k.id), type: k.type, amount: +k.amount, category: String(k.category || "other"), date: k.date, method: k.method || "", note: String(k.note || "").slice(0, 80), createdAt: +k.createdAt || Date.now() }));
      fillSettings(d.settings);
      if (list.length) await app.store.bulkAdd(list);
      const n = list.length + mergePeople(d.people, app.state.people) + mergeTrips(d.trips);
      toast(n ? t("s.imported", { n }) : t("s.nothing"));
    } catch (err) {
      toast(t("s.bad"), { kind: "err" });
    }
  });
  armed(x.wipe, t("s.wipe_confirm"), async () => {
    const n = app.state.own.length;
    await app.store.clearAll();
    toast(t("s.deleted", { n }));
  });

  function update() {
    const S = app.state.settings, u = app.state.user, cloud = app.state.mode === "cloud";
    if (document.activeElement !== x.cur) x.cur.value = S.currency;
    if (document.activeElement !== x.accCustom) markAccent(getAccent());
    themeSeg.set(document.documentElement.dataset.theme || "dark");
    const name = u ? u.displayName || u.email : t("who.guest");
    x.acc.innerHTML = `
      <header class="ch"><h2 class="ct">${t("s.account")}</h2><span class="badge ${cloud ? "on" : ""}">${icon(cloud ? "cloud" : "device")}${t(cloud ? "s.cloud" : "s.device_only")}</span></header>
      <div class="acc-row">
        <span class="avatar lg">${u && u.photoURL ? `<img src="${esc(u.photoURL)}" alt="" referrerpolicy="no-referrer">` : esc((name || "G")[0].toUpperCase())}</span>
        <span class="acc-name"><b>${esc(name)}</b><small>${cloud ? esc(u.email || "") : t("s.local_only")}</small></span>
      </div>
      <p class="acc-meta">${t("s.n_entries", { n: app.state.own.length })} · ${cloud ? t("s.synced_g") : isConfigured() ? t("s.sign_hint") : t("s.not_conf")}</p>
      <div class="btn-row">
        ${cloud ? `<button type="button" class="btn" data-out>${icon("logout")}${t("s.sign_out")}</button>`
          : `${isConfigured() ? `<button type="button" class="btn solid" data-in>${icon("login")}${t("s.sign_in")}</button>` : ""}<button type="button" class="btn" data-out>${icon("logout")}${t("s.exit")}</button>`}
      </div>`;
    $("[data-in]", x.acc)?.addEventListener("click", () => app.signIn());
    $("[data-out]", x.acc)?.addEventListener("click", () => app.signOut());
    const cc = (S.customCats || []);
    x.cc.innerHTML = cc.length ? cc.map((c) => `<li style="--c:${c.color}"><span class="ci sm">${icon(c.icon)}</span><span>${esc(c.name)}<small>${t(c.type === "income" ? "tx.income" : "tx.expense")}</small></span><button type="button" class="icon-btn sm" data-rm="${c.id}" aria-label="${esc(t("s.remove", { n: c.name }))}">${icon("x")}</button></li>`).join("")
      : `<li class="none">${t("s.no_custom", { n: catList(S, "expense").length })}</li>`;
  }
  return { update };
}
