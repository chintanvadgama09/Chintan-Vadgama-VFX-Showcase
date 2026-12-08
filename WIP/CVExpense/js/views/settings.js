// Settings — account, preferences, custom categories, data import/export.
import { app } from "../ctx.js";
import { $, $$, h, esc, refs, scramble, seg, toast, armed, download } from "../ui.js";
import { icon, ICON_NAMES } from "../icons.js";
import { CURRENCIES, PALETTE, catList, sortTx, catById, methodName, today } from "../data.js";
import { isConfigured } from "../config.js";
import { newLocalId } from "../store.js";
import { ACCENTS, SIZES, DENSITIES, getAccent, applyAccent, getScale, applyScale, getDensity, applyDensity } from "../appearance.js";

export function exportCSV() {
  const S = app.state.settings;
  const q = (s) => `"${String(s ?? "").replace(/"/g, '""')}"`;
  const rows = [...app.state.txns].sort(sortTx).map((t) => [t.date, t.type, q(catById(S, t.category).name), t.amount, methodName(t.method), q(t.note)].join(","));
  download(`expenses-${today()}.csv`, ["date,type,category,amount,method,note", ...rows].join("\n"), "text/csv");
}
export function exportJSON() {
  download(`expense-backup-${today()}.json`, JSON.stringify({ app: "cv-expense", v: 1, exportedAt: new Date().toISOString(), settings: app.state.settings, txns: app.state.txns }, null, 1), "application/json");
}

export function mount(el) {
  el.innerHTML = `
    <header class="page-head reveal" style="--i:0"><h1 class="page-title" data-x="title">Settings</h1></header>
    <section class="set-grid">
      <article class="card set-acc reveal" style="--i:1" data-x="acc"></article>
      <article class="card set-appear reveal" style="--i:2">
        <p class="k">Appearance</p>
        <div class="ap-prev" aria-hidden="true">
          <div class="ap-tile"><small>Today's spend</small><b>1,240</b></div>
          <div class="ap-bars"><i style="--h:.45"></i><i style="--h:.7"></i><i class="on" style="--h:1"></i><i style="--h:.6"></i><i style="--h:.55"></i></div>
          <div class="ap-ring"><svg viewBox="0 0 40 40"><circle cx="20" cy="20" r="16"/><circle cx="20" cy="20" r="16" pathLength="100"/></svg></div>
        </div>
        <div class="set-row"><span>Accent colour<small>Synced to your account</small></span>
          <div class="swatches" data-x="sw">${ACCENTS.map(([c, n]) => `<button type="button" class="sw-btn" style="--c:${c}" data-acc="${c}" aria-label="${n}" title="${n}"></button>`).join("")}<label class="sw-btn sw-custom" title="Custom colour">${icon("plus")}<input type="color" data-x="accCustom" aria-label="Custom accent colour"></label></div></div>
        <div class="set-row"><span>Text size<small>This device</small></span><div data-x="fs"></div></div>
        <div class="set-row"><span>Spacing<small>This device</small></span><div data-x="dens"></div></div>
        <div class="set-row"><span>Theme<small>This device</small></span><div data-x="theme"></div></div>
      </article>
      <article class="card reveal" style="--i:3">
        <p class="k">Preferences</p>
        <div class="set-row"><span>Currency<small>Used for every amount</small></span>
          <select class="select" data-x="cur">${CURRENCIES.map(([c, , n]) => `<option value="${c}">${c} — ${n}</option>`).join("")}</select></div>
        <div class="set-row"><span>Shortcuts<small>Keyboard, on desktop</small></span>
          <span class="kbd-list"><span><kbd>N</kbd> expense</span><span><kbd>I</kbd> income</span><span><kbd>Ctrl K</kbd> command</span><span><kbd>/</kbd> search</span><span><kbd>1–5</kbd> pages</span></span></div>
      </article>
      <article class="card set-cats reveal" style="--i:4">
        <p class="k"><span>Your categories</span><span class="k-dim">custom</span></p>
        <ul class="cc-list" data-x="cc"></ul>
        <form class="cc-form" data-x="ccf" autocomplete="off">
          <div class="cc-top"><input class="field" name="name" maxlength="24" placeholder="New category name" required aria-label="Category name"><div data-x="cctype"></div></div>
          <div class="cc-icons" data-x="icons">${ICON_NAMES.map((n, i) => `<button type="button" class="icon-btn" data-icon="${n}" aria-pressed="${i === 0}" aria-label="${n}">${icon(n)}</button>`).join("")}</div>
          <div class="cc-colors" data-x="colors">${PALETTE.map((c, i) => `<button type="button" style="--c:${c}" data-color="${c}" aria-pressed="${i === 0}" aria-label="Colour ${i + 1}"></button>`).join("")}</div>
          <button class="btn solid" type="submit">${icon("plus")}Add category</button>
        </form>
      </article>
      <article class="card reveal" style="--i:5">
        <p class="k">Data</p>
        <div class="set-row"><span>Export spreadsheet<small>CSV — opens in Excel / Sheets</small></span><button type="button" class="btn" data-x="csv">${icon("download")}CSV</button></div>
        <div class="set-row"><span>Full backup<small>JSON, includes settings</small></span><button type="button" class="btn" data-x="json">${icon("download")}Backup</button></div>
        <div class="set-row"><span>Restore backup<small>Merges entries from a JSON backup</small></span><label class="btn">${icon("upload")}Import<input type="file" accept="application/json,.json" data-x="file" hidden></label></div>
        <div class="set-row"><span>Sample data<small>~4 months of realistic entries</small></span><button type="button" class="btn" data-x="sample">Load</button></div>
        <div class="set-row"><span>Delete all entries<small>Cannot be undone</small></span><button type="button" class="btn danger" data-x="wipe">${icon("trash")}<span>Delete all</span></button></div>
      </article>
    </section>`;

  const { x } = refs(el);
  scramble(x.title, "Settings");
  let ccType = "expense", ccIcon = ICON_NAMES[0], ccColor = PALETTE[0];

  x.cur.addEventListener("change", () => app.store.saveSettings({ currency: x.cur.value }));
  const themeSeg = seg(x.theme, [["dark", "Dark"], ["light", "Light"]], document.documentElement.dataset.theme || "dark", (v) => {
    const b = $('[data-v="' + v + '"]', x.theme).getBoundingClientRect();
    app.setTheme(v, [b.left + b.width / 2, b.top + b.height / 2]);
  });
  seg(x.cctype, [["expense", "Out"], ["income", "In"]], ccType, (v) => (ccType = v));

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
  seg(x.dens, DENSITIES, getDensity(), (v) => applyDensity(v));
  x.icons.addEventListener("click", (e) => { const b = e.target.closest("[data-icon]"); if (!b) return; ccIcon = b.dataset.icon; $$("[data-icon]", x.icons).forEach((n) => n.setAttribute("aria-pressed", n === b)); });
  x.colors.addEventListener("click", (e) => { const b = e.target.closest("[data-color]"); if (!b) return; ccColor = b.dataset.color; $$("[data-color]", x.colors).forEach((n) => n.setAttribute("aria-pressed", n === b)); });
  x.ccf.addEventListener("submit", (e) => {
    e.preventDefault();
    const name = x.ccf.elements.name.value.trim();
    if (!name) return;
    const list = [...(app.state.settings.customCats || []), { id: "c_" + newLocalId(), name, icon: ccIcon, color: ccColor, type: ccType }];
    app.store.saveSettings({ customCats: list });
    x.ccf.reset();
    toast(`Category “${name}” added`);
  });
  x.cc.addEventListener("click", (e) => {
    const b = e.target.closest("[data-rm]");
    if (!b) return;
    const S = app.state.settings, c = (S.customCats || []).find((k) => k.id === b.dataset.rm);
    if (!c) return;
    const used = app.state.txns.filter((t) => t.category === c.id).length;
    app.store.saveSettings({ customCats: (S.customCats || []).filter((k) => k.id !== c.id) });
    toast(`Removed “${c.name}”${used ? ` · ${used} entries now uncategorised` : ""}`, { action: "Undo", onAction: () => app.store.saveSettings({ customCats: [...(app.state.settings.customCats || []), c] }) });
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
      const have = new Set(app.state.txns.map((t) => t.id));
      const list = (d.txns || []).filter((t) => t && t.id && !have.has(t.id) && (t.type === "expense" || t.type === "income") && +t.amount > 0 && /^\d{4}-\d{2}-\d{2}$/.test(t.date))
        .map((t) => ({ id: String(t.id), type: t.type, amount: +t.amount, category: String(t.category || "other"), date: t.date, method: t.method || "", note: String(t.note || "").slice(0, 80), createdAt: +t.createdAt || Date.now() }));
      if (d.settings && d.settings.customCats) {
        const ids = new Set((app.state.settings.customCats || []).map((c) => c.id));
        const add = d.settings.customCats.filter((c) => c && c.id && !ids.has(c.id));
        if (add.length) app.store.saveSettings({ customCats: [...(app.state.settings.customCats || []), ...add] });
      }
      if (list.length) await app.store.bulkAdd(list);
      toast(list.length ? `Imported ${list.length} entries` : "Nothing new to import");
    } catch (err) {
      toast("That file isn't a valid backup", { kind: "err" });
    }
  });
  armed(x.wipe, "Tap again to delete everything", async () => {
    const n = app.state.txns.length;
    await app.store.clearAll();
    toast(`Deleted ${n} entries`);
  });

  function update() {
    const S = app.state.settings, u = app.state.user, cloud = app.state.mode === "cloud";
    if (document.activeElement !== x.cur) x.cur.value = S.currency;
    if (document.activeElement !== x.accCustom) markAccent(getAccent());
    themeSeg.set(document.documentElement.dataset.theme || "dark");
    const name = u ? u.displayName || u.email : "Guest";
    x.acc.innerHTML = `
      <p class="k"><span>Account</span><span class="badge ${cloud ? "on" : ""}">${icon(cloud ? "cloud" : "device")}${cloud ? "Cloud sync" : "This device only"}</span></p>
      <div class="acc-row">
        <span class="avatar lg">${u && u.photoURL ? `<img src="${esc(u.photoURL)}" alt="" referrerpolicy="no-referrer">` : esc((name || "G")[0].toUpperCase())}</span>
        <span class="acc-name"><b>${esc(name)}</b><small>${cloud ? esc(u.email || "") : "Entries are stored in this browser only."}</small></span>
      </div>
      <p class="acc-meta">${app.state.txns.length} entries · ${cloud ? "synced to your Google account across devices" : isConfigured() ? "sign in to back up and sync" : "cloud sync not configured yet — see README.md"}</p>
      <div class="btn-row">
        ${cloud ? `<button type="button" class="btn" data-out>${icon("logout")}Sign out</button>`
          : `${isConfigured() ? `<button type="button" class="btn solid" data-in>${icon("login")}Sign in with Google</button>` : ""}<button type="button" class="btn" data-out>${icon("logout")}Exit</button>`}
      </div>`;
    $("[data-in]", x.acc)?.addEventListener("click", () => app.signIn());
    $("[data-out]", x.acc)?.addEventListener("click", () => app.signOut());
    const cc = (S.customCats || []);
    x.cc.innerHTML = cc.length ? cc.map((c) => `<li style="--c:${c.color}"><span class="ci sm">${icon(c.icon)}</span><span>${esc(c.name)}<small>${c.type === "income" ? "income" : "expense"}</small></span><button type="button" class="icon-btn sm" data-rm="${c.id}" aria-label="Remove ${esc(c.name)}">${icon("x")}</button></li>`).join("")
      : `<li class="ml-empty">No custom categories yet. ${catList(S, "expense").length} built-in ones are ready to use.</li>`;
  }
  return { update };
}
