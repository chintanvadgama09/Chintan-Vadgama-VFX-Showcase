/* The hidden Opening Academy: the door, the library, and four ways to study at the board.
     learn = a line move by move, everything explained    drill = the same line from memory
     play  = a game with the teacher, just the opening or to the end    free = move both sides and look around
   The lessons are in openings.js and openings2.js, the explaining is done by coach.js.
   app.js calls Academy(A) once. While somebody studies, S.mode is 'study' and S.study is T below. */
(function () {
  'use strict';
  const WORD = 'CV', KEY = 'chessArena.academy', WAIT = [0, 1, 3, 7, 16, 35]; // days until a line comes back, growing each time you know it
  const LEVELS = [['Easy', 'olive'], ['Medium', 'dash'], ['Strong', 'marlow'], ['Very strong', 'vera']];
  const TABS = [['start', 'Start here'], ['w', 'White'], ['e4', 'Black vs e4'], ['d4', 'Black vs d4'], ['trap', 'Traps']];
  const FIRST = ['basics', 'italian', 'b-e5', 'b-qgd', 'london', 'b-caro', 'alapin'];
  const YES = ['Exactly!', 'Yes!', 'Perfect.', 'That’s the one.', 'Lovely.', 'Good memory!', 'Spot on.'];

  window.Academy = function (A) {
    const { $, esc, I, S, prefs } = A, { Game, other, sqIdx, sqName } = Chess, O = Openings, K = Coach, PROF = Faces.PROF;
    let T = null;

    /* ================= WHAT YOU KNOW ================= */
    let D = { open: false, lines: {}, opt: { speak: false, ideas: true, scope: 'open', lv: 1, side: 'w', course: '' }, last: null };
    try { const o = JSON.parse(localStorage.getItem(KEY) || '{}'); D = { ...D, ...o, opt: { ...D.opt, ...(o.opt || {}) }, lines: o.lines || {} }; } catch (e) { /* storage blocked */ }
    const save = () => { try { localStorage.setItem(KEY, JSON.stringify(D)); } catch (e) { /* ignore */ } };
    const today = () => Math.floor((Date.now() - new Date().getTimezoneOffset() * 60000) / 864e5);
    const known = (id) => D.lines[id] || { l: 0, b: 0, d: 0, s: 0 };
    const count = (c) => (c.n || (c.n = (c.text.match(/^#/gm) || []).length)); // without reading the whole course
    const ids = (c) => Array.from({ length: count(c) }, (_, i) => `${c.id}/${i}`);
    const learned = (c) => ids(c).filter((id) => known(id).l).length;
    const lineOf = (id) => { const [c, n] = id.split('/'), k = O.get(c); return k && k.lines[+n]; };
    const due = () => O.COURSES.flatMap(ids).filter((id) => known(id).l && known(id).d <= today());
    function nextLine() { // where to go on: the line you were in, then the recommended courses, then the rest
      if (D.last && !known(D.last).l && lineOf(D.last)) return D.last;
      const order = [...FIRST.map((id) => O.COURSES.find((c) => c.id === id)), ...O.COURSES.filter((c) => !FIRST.includes(c.id)).sort((a, b) => a.lv - b.lv)];
      if (D.last) { const c = O.COURSES.find((x) => x.id === D.last.split('/')[0]), id = c && ids(c).find((x) => !known(x).l); if (id) return id; }
      for (const c of order) { const id = ids(c).find((x) => !known(x).l); if (id) return id; }
      return null;
    }

    /* ================= THE DOOR ================= */
    const secret = (t) => { if (String(t || '').trim().toUpperCase() !== WORD) return false; enter(); return true; };
    function enter() {
      if (D.open) { if (S.mode === 'study') home(); else A.leaveThen(() => home()); return; }
      D.open = true; save();
      A.closeModal();
      const d = document.createElement('div');
      d.className = 'door';
      d.innerHTML = `<i class="dl"></i><i class="dr"></i><div class="d-in">${Faces.svg(PROF, 'happy', 'full')}<b>You found me!</b></div><span class="d-lock">${I('lock')}</span>`;
      document.body.appendChild(d);
      Sound.init(); Sound.clunk();
      setTimeout(() => { d.classList.add('open'); Sound.creak(); setTimeout(() => { Sound.angel(); FX.confetti(); }, 350); }, 650);
      setTimeout(() => { A.leaveThen(() => home()); d.classList.add('out'); }, 2500);
      setTimeout(() => d.remove(), 2900);
    }
    function ask() {
      if (D.open) { enter(); return; }
      A.showModal(`<div class="ac-ask"><span class="d-lock">${I('lock')}</span><h2>There’s a door here</h2><p>It wants a password.</p>
        <form id="acForm"><input class="field code-input" id="acWord" maxlength="8" autocomplete="off" autocapitalize="characters" spellcheck="false" aria-label="Password"><div class="err" id="acErr"></div>
        <div class="row"><button type="button" class="btn" data-close>Leave it</button><button class="btn dark">Open</button></div></form></div>`, () => {
        setTimeout(() => $('acWord') && $('acWord').focus(), 60);
        $('acForm').onsubmit = (e) => { e.preventDefault(); if (secret($('acWord').value)) return; Sound.illegal(); $('acErr').textContent = 'The door doesn’t move.'; const b = $('acForm'); b.classList.remove('no'); void b.offsetWidth; b.classList.add('no'); $('acWord').select(); };
      }, { narrow: true });
    }
    // C and then V on the keyboard also opens it. C alone opens the chat, so that waits a moment to see what comes next.
    let cAt = 0, cT = 0;
    function key(e) {
      if (e.ctrlKey || e.metaKey || e.altKey) return false;
      const k = e.key.toLowerCase(), clear = $('modal').classList.contains('hidden');
      if (k === 'v' && Date.now() - cAt < 1500) { cAt = 0; clearTimeout(cT); e.preventDefault(); enter(); return true; }
      if (k === 'c') { cAt = Date.now(); clearTimeout(cT); e.preventDefault(); if (clear && S.mode !== 'study' && S.mode !== 'puzzle') cT = setTimeout(() => A.openChat(true), 420); return true; }
      if (S.mode === 'study' && clear && !S.reviewing) { if (k === 'h') { act('hint'); return true; } if (k === 'escape' && T.demo) { endDemo(); return true; } }
      return false;
    }
    /** hold the logo for a moment */
    function handle(el) {
      let t = 0, hit = false;
      el.addEventListener('pointerdown', () => { hit = false; t = setTimeout(() => { hit = true; ask(); }, 750); });
      ['pointerup', 'pointerleave', 'pointercancel'].forEach((n) => el.addEventListener(n, () => clearTimeout(t)));
      el.addEventListener('click', (e) => { if (hit) { hit = false; e.stopImmediatePropagation(); e.preventDefault(); } }, true);
      el.addEventListener('contextmenu', (e) => e.preventDefault());
    }

    /* ================= THE LIBRARY ================= */
    const stars = (n) => `<span class="ac-stars">${[1, 2, 3].map((i) => `<i class="${i <= n ? 'on' : ''}">${I('star')}</i>`).join('')}</span>`;
    const levels = (n) => `<span class="ac-lv" title="Level ${n} of 3">${[1, 2, 3].map((i) => `<i class="${i <= n ? 'on' : ''}"></i>`).join('')}</span>`;
    const miniOf = (c) => A.mini(O.after(c.key).fen(), c.side === 'b');
    const TINT = { start: 'butter', w: 'peach', e4: 'lilac', d4: 'sky', trap: 'mint' };
    let tab = 'start';
    function home(t) {
      if (!D.open) { ask(); return; }
      if (t) tab = t;
      const total = O.COURSES.reduce((s, c) => s + count(c), 0), done = O.COURSES.reduce((s, c) => s + learned(c), 0), d = due(), nx = nextLine(), L = nx && lineOf(nx);
      const card = (c) => { const n = learned(c), N = count(c); return `<button class="ac-card ${TINT[c.group]}" data-c="${c.id}">${miniOf(c)}<span class="ac-ct"><b>${c.name}</b><span>${c.tag}</span><span class="ac-meta">${levels(c.lv)}${c.style}</span></span><span class="ac-p"><span class="meter"><i style="width:${(n / N) * 100}%"></i></span>${n ? `${n} of ${N}` : `${N} lessons`}</span></button>`; };
      const by = (f) => O.COURSES.filter(f).map(card).join('');
      const list = (v) => (v === 'start' ? `<h3>First of all</h3><div class="ac-list">${by((c) => c.group === 'start')}</div><h3>Then one opening for White</h3><div class="ac-list">${by((c) => c.best && c.side === 'w')}</div><h3>And one answer for Black</h3><div class="ac-list">${by((c) => c.best && c.side === 'b')}</div>` : `<div class="ac-list">${by((c) => c.group === v)}</div>`);
      A.showModal(`
        <div class="ac-top"><span class="ac-face">${Faces.svg(PROF, 'happy')}</span><div><h2>Opening Academy</h2><p>${done ? `You know ${done} of ${total} lessons.` : `${total} lessons. Every move explained.`}</p></div><button class="m-close" data-close title="Close">${I('x')}</button></div>
        <div class="ac-go">
          ${L ? `<button class="ac-big" id="acNext"><small>${done || D.last ? 'Continue' : 'Start here'}</small><b>${L.title}</b><span>${L.course.name}</span>${I('play')}</button>` : `<button class="ac-big" id="acAll"><small>All lessons done</small><b>Test yourself</b><span>A random line from memory</span>${I('play')}</button>`}
          <button class="ac-do butter" id="acDue" ${d.length ? '' : 'disabled'}>${I('refresh')}<b>Repeat</b><span>${d.length ? `${d.length} waiting today` : done ? 'Nothing due today' : 'After your first lesson'}</span></button>
          <button class="ac-do mint" id="acPlay">${I('book')}<b>Play with me</b><span>I explain as we go</span></button>
          <button class="ac-do sky" id="acFree">${I('eye')}<b>Free board</b><span>Try anything</span></button>
        </div>
        <div class="seg ac-tabs" id="acTabs">${TABS.map(([v, l]) => `<button data-v="${v}" class="${v === tab ? 'on' : ''}">${l}</button>`).join('')}</div>
        <div id="acBody">${list(tab)}</div>
        <button class="linkish" id="acLock">${I('lock')}Lock the door and hide this again</button>`, () => {
        const go = (id, fn) => { if ($(id)) $(id).onclick = fn; };
        go('acNext', () => lesson(nx)); go('acAll', () => { const all = O.COURSES.flatMap(ids); drill([all[(Math.random() * all.length) | 0]]); });
        go('acDue', () => drill(d)); go('acPlay', () => setup()); go('acFree', () => free());
        $('acTabs').onclick = (e) => { const b = e.target.closest('button'); if (!b) return; Sound.select(); tab = b.dataset.v; $('acTabs').querySelectorAll('button').forEach((x) => x.classList.toggle('on', x === b)); $('acBody').innerHTML = list(tab); };
        $('acBody').onclick = (e) => { const b = e.target.closest('[data-c]'); if (b) course(b.dataset.c); };
        go('acLock', () => { D.open = false; save(); if (S.mode === 'study') A.clearGame(); A.toast('Hidden again. The password still works.', { timeout: 2600 }); A.openLobby(); });
        setTimeout(O.warm, 900);
      }, { cls: 'academy' });
    }

    function course(id) {
      const c = O.get(id), real = !['trap', 'start'].includes(c.group), bl = (list, ic) => `<ul>${list.map((t) => `<li>${I(ic)}<span>${t}</span></li>`).join('')}</ul>`;
      A.showModal(`
        <div class="ac-hero ${TINT[c.group]}">${miniOf(c)}<div><small>${{ start: 'For everybody', w: 'For White', e4: 'For Black against 1.e4', d4: 'For Black', trap: `For ${c.side === 'w' ? 'White' : 'Black'}` }[c.group]}</small><h2>${c.name}</h2><span class="ac-meta">${levels(c.lv)}${c.style}</span></div><button class="m-close" data-close title="Close">${I('x')}</button></div>
        <p class="ac-story">${c.story}</p>
        <div class="ac-plans"><div><b>What you want</b>${bl(c.plans, 'check')}</div><div><b>What they want</b>${bl(c.theirs, 'flag')}</div></div>
        <div class="ac-lines">${c.lines.map((L) => { const k = known(L.id), wait = k.d - today(); return `<div class="ac-line ${k.l ? 'got' : ''}"><i>${k.l ? I('check') : L.n + 1}</i><button data-l="${L.id}"><b>${L.title}</b><span>${L.sub}${k.l ? `. ${wait > 0 ? `Repeat in ${wait} day${wait > 1 ? 's' : ''}` : 'Repeat today'}` : ''}</span></button>${k.s ? stars(k.s) : ''}<button class="btn sm" data-d="${L.id}" title="From memory, without help">Practise</button><button class="btn sm dark" data-l="${L.id}">${k.l ? 'Again' : 'Learn'}</button></div>`; }).join('')}</div>
        <div class="m-foot"><button class="btn" id="acBack">${I('back')}All openings</button><button class="btn" id="acMix">${I('refresh')}Mixed practice</button>${real ? `<button class="btn accent" id="acPlay2">Play it${I('arrow')}</button>` : ''}</div>`, () => {
        $('acBack').onclick = () => home();
        $('acMix').onclick = () => drill(ids(c).sort(() => Math.random() - 0.5));
        if (real) $('acPlay2').onclick = () => setup(c.id);
        A.box().querySelector('.ac-lines').onclick = (e) => { const b = e.target.closest('[data-l], [data-d]'); if (!b) return; if (b.dataset.d) drill([b.dataset.d]); else lesson(b.dataset.l); };
      }, { cls: 'academy' });
    }

    function setup(cid) {
      const o = D.opt;
      if (cid !== undefined) o.course = cid || '';
      const c0 = o.course && O.COURSES.find((c) => c.id === o.course); if (c0) o.side = c0.side;
      const opts = (side) => `<option value="">Anything goes</option>${O.COURSES.filter((c) => c.side === side && c.group !== 'trap' && c.group !== 'start').map((c) => `<option value="${c.id}" ${c.id === o.course ? 'selected' : ''}>${c.name}</option>`).join('')}`;
      const seg = (id, list, on) => `<div class="seg" id="${id}">${list.map(([v, l]) => `<button data-v="${v}" class="${String(v) === String(on) ? 'on' : ''}">${l}</button>`).join('')}</div>`;
      A.showModal(`
        ${A.head('Play with the teacher', 'I tell you what each move does, what they threaten and what you could play. When you slip, you can take it back.')}
        <div class="stack">
          <div class="label">How far</div>${seg('suScope', [['open', 'Just the opening'], ['whole', 'The whole game']], o.scope)}
          <div class="label">You play</div>${seg('suSide', [['w', 'White'], ['b', 'Black']], o.side)}
          <div class="label">Opening</div><select class="field" id="suCourse">${opts(o.side)}</select>
          <div class="label">Once we leave the book, I play</div>${seg('suLv', LEVELS.map((l, i) => [i, l[0]]), o.lv)}
          <label class="toggle">Show me good moves before I play<input type="checkbox" id="suIdeas" ${o.ideas ? 'checked' : ''}></label>
        </div>
        <div class="m-foot"><button class="btn" id="suBack">${I('back')}Back</button><button class="btn accent" id="suGo">Start${I('arrow')}</button></div>`, () => {
        A.bindPicker('suScope', (v) => { o.scope = v; }); A.bindPicker('suLv', (v) => { o.lv = +v; });
        A.bindPicker('suSide', (v) => { o.side = v; o.course = ''; $('suCourse').innerHTML = opts(v); });
        $('suCourse').onchange = () => { o.course = $('suCourse').value; };
        $('suIdeas').onchange = () => { o.ideas = $('suIdeas').checked; };
        $('suBack').onclick = () => { save(); if (o.course) course(o.course); else home(); };
        $('suGo').onclick = () => { save(); play({ my: o.side, course: o.course, scope: o.scope }); };
      }, { cls: 'wide' });
    }

    /* ================= AT THE BOARD ================= */
    /** the game as it was after n half-moves */
    const at = (n) => { const g = new Game(S.game.startFen); for (let i = 0; i < n; i++) g.moveUci(S.game.history[i].uci); return g; };
    const no = (n, san) => `${(n >> 1) + 1}${n & 1 ? '…' : '.'}${san}`;
    const memo = new Map();
    function say(g, uci) { // what a move does, in words (remembered, because the card is drawn often)
      const k = g.fen() + uci + (T.my || '');
      if (!memo.has(k)) { if (memo.size > 400) memo.clear(); memo.set(k, K.explain(g, uci, T.my)); }
      return memo.get(k);
    }
    const doing = (g, uci) => { const e = say(g, uci); return e ? e.text : ''; };
    const low = (s) => s.charAt(0).toLowerCase() + s.slice(1);

    /** run something soon, unless the student has gone somewhere else by then */
    function later(fn, t) {
      const me = T, r = T.run, go = () => { if (S.study !== me || me.run !== r || S.mode !== 'study') return; if (S.view) { setTimeout(go, 300); return; } fn(); };
      setTimeout(go, t);
    }
    function begin(kind, o, moves) {
      A.leaveOnline(); A.clearChat(); A.closeModal(); hush();
      if (A.chatOpen()) A.openChat(false);
      S.mode = 'study'; S.tc = '';
      T = S.study = { kind, my: 'w', run: 0, phase: 'run', busy: false, texts: [], grades: [], wrong: null, demo: null, glow: null, ...o };
      S.names = { w: 'White', b: 'Black' }; if (T.my) { S.names[T.my] = A.myName(); S.names[other(T.my)] = PROF.name; }
      A.newGame({ flipped: T.my === 'b', morph: true }); A.untopple();
      if (moves && moves.length) { for (const u of moves) S.game.moveUci(u); A.syncPieces(null); A.renderMarks(); A.updateUI(); }
      K.forget();
    }
    function theirs(uci) { A.badge(-1); const rec = S.game.moveUci(uci); if (rec) A.afterMove(rec, { remote: true }); }
    /** app.js: a move has been made, it lands after `wait` */
    function moved(rec, wait) {
      T.busy = true; T.glow = null;
      later(() => { T.busy = false; ({ learn: lessonMoved, drill: lessonMoved, play: playMoved, free: freeMoved })[T.kind](rec); }, wait);
    }
    const canMove = (c) => T && T.phase === 'ask' && !T.busy && !T.demo && c === S.game.turn && (!T.my || c === T.my);
    function takeBack(n) { while (S.game.history.length > n) S.game.undo(); S.over = null; S.review = null; A.badge(-1); A.untopple(); A.syncPieces(null); A.renderMarks(); }

    /* ---------------- learn and drill: one line, move by move ---------------- */
    function start(id, kind, queue) {
      const L = lineOf(id); if (!L) return;
      D.last = kind === 'learn' ? id : D.last; save();
      begin(kind, { line: L, course: L.course, my: L.side, miss: 0, helps: 0, hint: 0, queue: queue || [], praise: null }, kind === 'learn' ? L.moves.slice(0, L.from).map((m) => m.uci) : []);
      later(step, L.from && kind === 'learn' ? 750 : 450);
      paint();
    }
    const lesson = (id) => start(id, 'learn');
    const drill = (list) => { if (list.length) start(list[0], 'drill', list.slice(1)); };
    function step() {
      const n = S.game.history.length, m = T.line.moves[n];
      if (!m) { finish(); return; }
      if (m.color !== T.my) { T.phase = 'run'; paint(); later(() => theirs(m.uci), T.kind === 'drill' ? 380 : 520); return; }
      T.phase = 'ask'; T.hint = 0;
      A.updateUI(); A.renderMarks(); paint();
      const t = n ? `They play ${T.line.moves[n - 1].san}. ${words(n - 1)} ` : '';
      talk(T.kind === 'learn' ? `${t}Your move: ${m.san}. ${words(n)}` : `${t}Your move?`);
    }
    /** why ply n was played */
    const words = (n) => { const m = T.line && T.line.moves[n]; return (m && m.uci === (S.game.history[n] || m).uci && m.text) || T.texts[n] || (S.game.history[n] ? doing(at(n), S.game.history[n].uci) : m ? doing(at(n), m.uci) : ''); };
    function lessonMoved(rec) {
      if (rec.color !== T.my) { step(); return; }
      const n = S.game.history.length - 1, m = T.line.moves[n];
      if (rec.uci !== m.uci) { missed(rec, n, m); return; }
      T.praise = T.wrong ? 'There it is.' : YES[(Math.random() * YES.length) | 0];
      T.wrong = null; T.phase = 'right';
      A.badge(rec.to, 'right'); Sound.blip(true); if (A.wide() && Math.random() < 0.5) A.bubble(other(T.my), T.praise);
      A.updateUI(); paint();
      later(step, 420);
    }
    /** a legal move, but not the one of this line: say why, then take it back */
    function missed(rec, n, m) {
      const g = at(n), alt = m.alts.find((a) => a.uci === rec.uci), twin = !alt && O.lookup(g).find((e) => e.uci === rec.uci && e.good && e.side === T.my);
      const w = T.wrong = { n, san: rec.san, line: alt ? alt.line : null, text: '', head: '', ok: !!(alt ? alt.good : twin) };
      T.phase = 'wrong'; T.miss++;
      if (w.ok) { T.miss--; w.head = `${rec.san} is good too`; w.text = `${(alt || twin).text || doing(g, rec.uci)} This lesson takes another road, so look for the other move.`; }
      else if (alt) { w.head = `${rec.san} is the typical mistake`; w.text = alt.text; }
      else {
        w.head = `Not ${rec.san}`; w.text = '';
        K.judge(g, rec.uci).then((j) => {
          if (!j || T.wrong !== w) return;
          if (j.loss < 5.5) { T.miss--; w.ok = true; w.head = `${rec.san} is playable`; w.text = `${doing(g, rec.uci)} But this line has something better in mind.`; } else w.text = why(g, rec.uci, j);
          w.line = [rec.uci, ...j.mine.line.slice(0, 4)];
          paint();
        });
      }
      A.badge(rec.to, w.ok ? 'good' : 'wrong'); if (!w.ok) Sound.illegal();
      A.updateUI(); paint(); if (w.text) talk(`${w.head}. ${w.text}`);
      later(() => { takeBack(n); T.phase = 'ask'; A.updateUI(); A.renderMarks(); paint(); }, 1050);
    }
    /** what is wrong with a move: what it does badly, and the answer it runs into */
    function why(g, uci, j) {
      const e = say(g, uci), t = j && K.trouble(g, uci, j.mine.line, T.my), a = e.cons[0] ? `It ${e.cons[0].t}.` : 'It misses something.';
      return `${a}${t ? ` They answer ${t.san}, which ${low(t.text)}` : ''}`;
    }
    function finish() {
      const k = D.lines[T.line.id] = { ...known(T.line.id) };
      T.phase = 'end'; T.wrong = null;
      if (T.kind === 'learn') { if (!k.l) { k.l = 1; k.b = 1; k.d = today() + 1; } } else {
        const slips = T.miss + T.helps; T.stars = slips === 0 ? 3 : slips <= 2 ? 2 : 1;
        k.l = 1; k.b = T.stars === 3 ? Math.min(5, k.b + 1) : T.stars === 2 ? Math.max(1, k.b) : 1; k.d = today() + WAIT[k.b]; k.s = Math.max(k.s, T.stars); T.back = WAIT[k.b];
      }
      save();
      A.updateUI(); A.renderMarks(); paint();
      const c = A.center(S.game.kingSq(T.my)); Sound.promote(); FX.pow(c.x, c.y, c.s, [FX.PAL.mint, FX.PAL.butter, FX.PAL.sky]); if (T.stars === 3) FX.confetti();
      talk(T.line.end.join(' '));
    }

    /* ---------------- play: a game with the teacher talking ---------------- */
    function play(o) {
      begin('play', { my: o.my, scope: o.scope, course: o.course ? O.get(o.course) : null, bot: Faces.bot(LEVELS[D.opt.lv][1]), ideas: D.opt.ideas, mine: null, last: null, look: null, threat: [], cp: 0, prev: null, told: false, from: (o.moves || []).length, again: o }, o.moves);
      later(turn, 700); paint();
    }
    const played = () => S.game.history.length - T.from > 6; // enough to be sorry about losing it
    const ownMoves = () => S.game.history.filter((h) => h.color === T.my).length;
    function turn() {
      if (S.over) return;
      const g = S.game;
      T.look = null; T.threat = []; T.slip = false;
      if (g.turn !== T.my) { T.phase = 'run'; A.updateUI(); paint(); answer(); return; }
      if (T.scope === 'open' && !T.told && (ownMoves() >= 14 || (ownMoves() >= 8 && !O.lookup(g).length && K.report(g, T.my, []).slice(0, 2).every((r) => r.ok)))) { T.told = true; T.phase = 'report'; A.updateUI(); A.renderMarks(); paint(); Sound.promote(); return; }
      T.phase = 'ask'; T.threat = K.threats(g, T.my);
      A.updateUI(); paint(); analyse();
      if (T.last) talk(`They play ${T.last.san}. ${T.last.text}`);
    }
    /** let the engine look for the best few moves while the student thinks */
    function analyse() {
      const me = T, g = S.game, p = T.base = K.look(g, 4, 1100), white = g.turn === 'w';
      p.then((l) => {
        if (S.study !== me || me.base !== p) return;
        me.look = l;
        if (l.top[0]) { me.cp = white ? l.top[0].score : -l.top[0].score; me.slip = me.kind === 'play' && me.prev !== null && !(me.last && me.last.bad) && Review.win(l.top[0].score) - Review.win(me.prev) > 12; }
        paint();
      });
    }
    function answer() {
      const g = S.game, all = O.lookup(g), mine = all.filter((e) => e.side === T.my && !e.trap), here = T.course ? mine.filter((e) => e.course === T.course) : mine;
      const list = here.length ? here : mine.length ? mine : all.filter((e) => e.good && !(e.trap && e.side === T.my));
      if (list.length) { // main moves often, side moves sometimes, mistakes now and then so that you learn to punish them
        const w = list.map((e) => (e.alt ? (e.good ? 0.7 : 0.45) : 2)); let r = Math.random() * w.reduce((a, b) => a + b, 0), i = 0;
        while (r > w[i] && i < list.length - 1) r -= w[i++];
        const e = list[i]; T.next = { text: e.side === T.my ? e.text : '', bad: !e.good, line: e.alt && e.side === T.my ? e.alt.line : null };
        later(() => theirs(e.uci), 650); return;
      }
      T.next = null;
      const me = T, t0 = Date.now(), run = T.run;
      K.reply(g, T.bot.lv).then((u) => { if (S.study === me && me.run === run && u) later(() => theirs(u), Math.max(0, 650 - (Date.now() - t0))); });
    }
    function playMoved(rec) {
      const n = S.game.history.length - 1, me = T;
      if (rec.color !== T.my) { const x = T.next || {}; T.last = { n, san: rec.san, text: x.text || doing(at(n), rec.uci), bad: x.bad, line: x.line }; T.texts[n] = T.last.text; turn(); return; }
      const g = at(n), es = O.lookup(g).filter((x) => x.uci === rec.uci && x.good && x.side === T.my), e = es.find((x) => x.course === T.course) || es[0], base = T.base;
      T.phase = 'judge'; T.wrong = null; A.updateUI(); paint();
      const done = (kind, text, more = {}) => {
        if (S.study !== me || S.game.history.length !== n + 1) return;
        T.grades[n] = kind; T.texts[n] = text; T.mine = { n, san: rec.san, kind, text, ...more };
        A.badge(rec.to, kind);
        if (kind === 'mistake' || kind === 'blunder') { T.phase = 'oops'; Sound.illegal(); A.updateUI(); paint(); talk(`${Review.KINDS[kind][1]}. ${text}`); return; }
        paint(); later(turn, kind === 'inaccuracy' ? 900 : 420);
      };
      Promise.resolve(base).then((b) => {
        if (S.study !== me) return;
        if (e) { const t = b && b.top.find((x) => x.uci === rec.uci); T.prev = t ? t.score : null; done('book', e.text || doing(g, rec.uci)); return; }
        K.judge(g, rec.uci, b).then((j) => {
          if (S.study !== me) return;
          if (!j) { T.prev = null; done('good', doing(g, rec.uci)); return; }
          T.prev = j.score;
          const better = j.best.uci !== rec.uci && { san: j.best.san, text: doing(g, j.best.uci), line: [j.best.uci, ...j.best.line.slice(0, 5)] };
          if (j.kind === 'best' || j.kind === 'good') done(j.kind, doing(g, rec.uci));
          else done(j.kind, why(g, rec.uci, j), { brief: why(g, rec.uci), better, line: [rec.uci, ...j.mine.line.slice(0, 5)] });
        });
      });
    }
    /** app.js: the game with the teacher is over */
    function over() { T.phase = 'over'; A.updateUI(); paint(); }

    /* ---------------- free: both sides, no rules but chess ---------------- */
    function free(moves) {
      begin('free', { my: null, phase: 'ask', look: null, cp: 0, last: null, base: null }, moves);
      T.phase = 'ask'; A.updateUI(); paint(); analyse();
    }
    function freeMoved(rec) { const n = S.game.history.length - 1; T.look = null; T.last = { n, san: rec.san, text: doing(at(n), rec.uci) }; A.updateUI(); paint(); analyse(); }

    /* ---------------- show a line on the board, without touching the game ---------------- */
    function demo(title, text, n, line, o = {}) {
      if (!line || !line.length || T.busy || T.phase === 'run' || T.phase === 'judge') return;
      hush(); A.badge(-1); A.clearSelection(true);
      T.glow = null; T.demo = { title, text, n, line, i: 0, e: null, ...o };
      S.view = { n, game: at(n), demo: true }; A.untopple();
      A.syncPieces(null); A.renderMarks(); A.updateUI(); paint();
      const x = T.demo; setTimeout(() => { if (T.demo === x && !x.i) demoStep(1); }, 420);
    }
    const upTo = (x, i) => { const g = at(x.n); for (let k = 0; k < i; k++) g.moveUci(x.line[k]); return g; };
    function demoStep(d) {
      const x = T.demo; if (!x) return;
      if (d > 0) {
        if (x.i >= x.line.length) return;
        const g = S.view.game, before = upTo(x, x.i);
        const rec = g.moveUci(x.line[x.i]); if (!rec) { x.line = x.line.slice(0, x.i); paint(); return; }
        x.i++; x.e = say(before, rec.uci); x.san = rec.san;
        S.view.n = x.n + x.i; A.show(rec);
      } else {
        if (!x.i) return;
        x.i--; const g = S.view.game = upTo(x, x.i), rec = x.i && g.history[g.history.length - 1];
        S.view.n = x.n + x.i; x.e = rec && say(upTo(x, x.i - 1), rec.uci); x.san = rec && rec.san; A.show(null);
      }
      paint();
    }
    function endDemo(then) {
      T.demo = null; S.view = null; hush();
      A.syncPieces(null); A.renderMarks(); A.updateUI(); paint();
      if (then) setTimeout(then, 320);
    }

    /* ================= DRAWING ON THE BOARD ================= */
    const squaresIn = (t) => [...new Set((String(t).match(/\b[a-h][1-8](?!\w)/g) || []))].map(sqIdx);
    const fact = (e) => { const f = e && e.facts.find((x) => x.ar.length || x.sq.length); return f ? { ar: f.ar.slice(0, 2).map((a) => [...a, 'idea']), sq: f.sq.slice(0, 3).map((s) => [s, 'idea']) } : null; };
    const uciSq = (u) => [sqIdx(u.slice(0, 2)), sqIdx(u.slice(2, 4))];
    /** arrows and frames that belong to what the card says: { ar: [[from, to, class]], sq: [[square, class]] } */
    function marks() {
      if (!T) return null;
      if (T.glow) return T.glow;
      if (T.demo) return fact(T.demo.e);
      if (S.view) { const n = S.view.n; return n ? fact(say(at(n - 1), S.game.history[n - 1].uci)) : null; }
      if (T.phase !== 'ask' || T.busy) return null;
      const n = S.game.history.length;
      if (T.line) {
        const m = T.line.moves[n], [a, b] = m ? uciSq(m.uci) : [];
        if (!m || S.game.turn !== T.my) return null;
        if (T.kind === 'learn' || T.hint > 1) return { ar: [[a, b, 'do']], sq: squaresIn(m.text).filter((s) => s !== a && s !== b).slice(0, 4).map((s) => [s, 'do']) };
        return T.hint ? { ar: [], sq: [[a, 'do']] } : null;
      }
      const t = T.threat && T.threat[0];
      return t ? { ar: t.ar.map((x) => [...x, 'threat']), sq: t.sq.map((s) => [s, 'threat']) } : null;
    }
    let glowT = 0;
    function glow(m, t) { clearTimeout(glowT); T.glow = m; A.renderMarks(); if (t) glowT = setTimeout(() => { if (T && T.glow === m) { T.glow = null; A.renderMarks(); } }, t); }
    /** a square or a move in the text has been touched */
    function token(t) {
      const g = S.view ? S.view.game : S.game;
      for (const c of [g.turn, other(g.turn)]) { const x = K.copy(g); x.turn = c; x.ep = c === g.turn ? x.ep : -1; if (!/^[a-h][1-8]$/.test(t)) { const r = O.playSan(x, t); if (r) { glow({ ar: [[r.from, r.to, 'idea']], sq: [] }, 2400); return; } } }
      const s = t.match(/[a-h][1-8]/g); if (s) glow({ ar: [], sq: [[sqIdx(s[s.length - 1]), 'idea']] }, 2400);
    }

    /* ================= READING ALOUD ================= */
    const synth = window.speechSynthesis, WORDS = { K: 'king', Q: 'queen', R: 'rook', B: 'bishop', N: 'knight' };
    const MOVE = /\b(?:O-O-O|O-O|(?:[KQRBN][a-h]?[1-8]?x?|[a-h]x)?[a-h][1-8](?:=[QRBN])?[+#]?)(?!\w)/g;
    const spoken = (t) => t.replace(/\d+[.…]+(?=[KQRBNa-hO])/g, '').replace(MOVE, (m) => (m === 'O-O-O' ? 'castles queenside' : m === 'O-O' ? 'castles' : m.replace(/^([KQRBN])/, (x) => WORDS[x] + ' ').replace('x', ' takes ').replace(/=([QRBN])/, (_, x) => ', makes a ' + WORDS[x]).replace('+', ', check').replace('#', ', checkmate').replace(/([a-h])([1-8])/g, '$1 $2')));
    function talk(t) { if (!D.opt.speak || !synth || !t) return; synth.cancel(); const u = new SpeechSynthesisUtterance(spoken(t)); u.lang = 'en-US'; u.rate = 1.02; synth.speak(u); }
    function hush() { if (synth) synth.cancel(); }

    /* ================= THE CARD BESIDE THE BOARD ================= */
    const rich = (t) => esc(t).replace(MOVE, (m) => `<b class="tk" data-t="${m}">${m}</b>`);
    const btn = (a, label, cls = '', ic = '', extra = '') => `<button class="btn ${cls}" data-act="${a}" ${extra}>${ic ? I(ic) : ''}${label}</button>`;
    const q = (kind) => `<i class="q q-${kind}">${kind === 'right' ? I('check') : Review.KINDS[kind][0]}</i>`;
    const sec = (cls, top, title, text, more = '') => `<section class="sc ${cls}">${top ? `<small>${top}</small>` : ''}${title ? `<h3>${title}</h3>` : ''}${text ? `<p>${rich(text)}</p>` : ''}${more}</section>`;
    const altRow = (a, act2, data, tag = '') => `<button class="alt" data-act="${act2}" ${data}><b>${a.san}</b><span>${tag}${esc(a.text)}</span>${I('play')}</button>`;
    const fold = (k, label, rows, open) => (rows ? `<details data-k="${k}" ${open ? 'open' : ''}><summary>${label}</summary>${rows}</details>` : '');
    /** other moves at ply n of the line: good ones and mistakes */
    function alts(n, mine) {
      const m = T.line.moves[n]; if (!m) return '';
      const rows = (good) => m.alts.map((a, i) => (a.good === good ? altRow(a, 'alt', `data-n="${n}" data-i="${i}"`) : '')).join(''), roomy = innerHeight > 760 && innerWidth > 1000;
      return fold('g' + n, mine ? 'Other good moves' : 'What else could they play?', rows(true), roomy) + fold('b' + n, mine ? 'Careful: a typical mistake' : 'What if they go wrong?', rows(false), roomy);
    }
    const wrongCard = () => { const w = T.wrong; return w ? sec(w.ok ? 'info' : 'warn', '', w.head, w.text || 'Let me see why…', w.line && T.phase === 'ask' ? `<button class="more-b" data-act="wline">${I('play')}Show me</button>` : '') : ''; };

    const CARD = {
      learn() {
        const L = T.line, n = S.game.history.length, m = L.moves[n], d = T.kind === 'drill';
        if (T.phase === 'end') return endCard();
        let h = '';
        if (!d && L.from && n >= L.from && n <= L.from + 1 && !T.wrong) h += `<div class="sy-note">${I('next')}You know the moves up to here. This is where it gets new.</div>`;
        h += wrongCard();
        const last = S.game.history[n - 1], theirsLast = last && last.color !== T.my;
        if (last && !theirsLast && T.phase !== 'wrong') h += sec('good', T.praise, no(n - 1, last.san), words(n - 1));
        if (d && theirsLast && n > 1 && !T.wrong) h += `<div class="sy-was best">${q('right')}<p><b>${no(n - 2, S.game.history[n - 2].san)}</b> ${rich(words(n - 2))}</p></div>`;
        if (theirsLast) h += sec('they', 'They play', no(n - 1, last.san), words(n - 1), T.phase === 'ask' && !d ? alts(n - 1, false) : '');
        if (T.phase === 'ask' && m) {
          if (!d) h += sec('you', 'Your move', no(n, m.san), words(n), alts(n, true));
          else {
            const e = say(S.game, m.uci), f = e && e.facts[0];
            h += T.hint > 1 ? sec('you', 'Your move', no(n, m.san), words(n)) : sec('you', 'Your move', 'What do you play?', T.hint ? `Use the marked piece. The right move ${f ? f.t : 'is a quiet one'}.` : n < 2 ? `${L.title}. ${L.sub}.` : '');
          }
        } else if (!last) h += sec('they wait', 'They think', '<span class="dots"></span>', '');
        return { k: `${n}${T.phase === 'ask' ? 'a' : 'r'}${T.wrong ? 'w' : ''}`, body: h, foot: d ? btn('hint', T.hint ? 'Show the move' : 'Give me a hint', '', 'bulb') : `${btn('restart', 'Start over', 'one', 'refresh')}${btn('do', 'Play it for me', 'dark', 'play', T.phase === 'ask' ? '' : 'disabled')}` };
      },
      drill() { return CARD.learn(); },
      play() {
        const n = S.game.history.length, g = S.game;
        if (T.phase === 'report' || T.phase === 'over') return reportCard();
        if (S.over) return { k: 'x' + n, body: sec('they wait', '', S.over.reason === 'checkmate' ? 'Checkmate!' : 'It’s over', ''), foot: '' };
        if (T.phase === 'oops') {
          const x = T.mine;
          return { k: 'o' + n, body: sec('warn', `${q(x.kind)}${Review.KINDS[x.kind][1]}`, no(x.n, x.san), x.text, `<button class="more-b" data-act="mline">${I('play')}See it on the board</button>`) + (x.better ? sec('good', 'Better was', no(x.n, x.better.san), x.better.text, `<button class="more-b" data-act="better">${I('play')}Show me the idea</button>`) : ''), foot: btn('takeback', 'Take it back', 'accent', 'undo') + btn('goon', 'Play on') };
        }
        let h = '';
        const x = T.mine, l = T.last;
        if (x && x.n >= n - 2) h += `<div class="sy-was ${x.kind}">${q(x.kind)}<p><b>${no(x.n, x.san)}</b> ${rich((x.n < n - 1 && x.brief) || x.text)}${x.kind === 'inaccuracy' && x.better ? ` <button class="lk" data-act="better">Better: ${x.better.san}</button>` : ''}</p></div>`;
        if (T.phase === 'judge') h += sec('they wait', 'Looking at your move', '<span class="dots"></span>', '');
        if (T.phase === 'run') h += sec('they wait', 'They think', '<span class="dots"></span>', '');
        if (T.phase === 'ask') {
          if (l && l.n === n - 1) h += sec('they', 'They play', no(l.n, l.san), l.text, l.bad || T.slip ? `<div class="sy-slip">${I('star')}<span>${l.bad ? 'That is a typical mistake.' : 'That was not their best.'} There is something in it for you.</span></div>` : '');
          else if (!n) h += sec('they', T.course ? T.course.name : 'Your first move', T.course ? 'Let’s play it' : 'Take the centre', T.course ? T.course.tag : 'A pawn to e4 or d4 is the classic start. c4 and Nf3 are good too.');
          for (const t of T.threat) h += sec(t.big ? 'warn' : 'info', '', '', t.t);
          if (g.inCheck()) h += sec('warn', '', 'You are in check', 'Move the king, block the line, or take the piece that gives check.');
          h += T.ideas ? ideas() : `<button class="btn" data-act="ideas">${I('bulb')}Show me good moves</button>`;
          const p = K.plan(g, T.my, T.my).filter((y) => !(T.threat.some((t) => t.big) && y.w < 60)).slice(0, 2);
          if (p.length && n > 3) h += `<div class="sy-plan"><small>What to aim for</small>${p.map((y) => `<div><b>${y.h}</b><p>${rich(y.t)}</p></div>`).join('')}</div>`;
        }
        return { k: `${n}${T.phase}`, body: h, foot: `${btn('takeback', 'Take back', '', 'undo', ownMoves() > (T.from ? Math.ceil(T.from / 2) : 0) && T.phase === 'ask' ? '' : 'disabled')}${btn('ideas', T.ideas ? 'Hide ideas' : 'Ideas', '', 'bulb')}${T.scope === 'open' && ownMoves() > 3 ? btn('report', 'Finish', '', 'flag') : ''}` };
      },
      free() {
        const n = S.game.history.length, st = S.game.status();
        let h = T.last && T.last.n === n - 1 ? sec('they', S.game.turn === 'w' ? 'Black plays' : 'White plays', no(n - 1, T.last.san), T.last.text) : n ? sec('they', 'After', no(n - 1, S.game.history[n - 1].san), words(n - 1)) : sec('they', 'Free board', 'Try anything', 'Move both sides. I tell you what each move does, what is known here and what a strong player would do.');
        h += st.over ? sec('good', '', st.reason === 'checkmate' ? 'Checkmate' : 'Draw', `The game would end here by ${st.reason}.`) : ideas();
        return { k: 'f' + n, body: h, foot: `${btn('undo', 'Undo', '', 'undo', n ? '' : 'disabled')}${btn('flip', 'Flip', '', 'flip')}${btn('clear', 'Reset', '', 'refresh', n ? '' : 'disabled')}` };
      },
    };

    /** good moves here: first what the book knows, then what the engine likes */
    function options() {
      const g = S.game, c = g.turn, out = [], seen = new Set(), fr = T.kind === 'free';
      const add = (o) => { if (!seen.has(o.uci)) { seen.add(o.uci); out.push(o); } };
      const book = O.lookup(g).filter((e) => (e.side === c || (fr && !e.trap && e.course.group !== 'start')) && e.good).sort((a, b) => (fr && (a.course.group === 'start') - (b.course.group === 'start')) || (b.course === T.course) - (a.course === T.course) || (b.side === c) - (a.side === c) || !!a.alt - !!b.alt);
      const l = T.last;
      if (l && l.bad && l.line && l.line[1] && l.n === S.game.history.length - 1) { const r = K.copy(g).moveUci(l.line[1]); if (r) add({ uci: r.uci, san: r.san, tag: 'Punish it', k: 'best', text: doing(g, r.uci), line: l.line.slice(1) }); }
      const here = T.course && book.some((e) => e.course === T.course);
      for (const e of book) add({ uci: e.uci, san: e.san, tag: fr || (here && e.course !== T.course) ? e.course.name : 'Book', k: 'book', text: (e.side === c && e.text) || doing(g, e.uci), line: e.alt ? e.alt.line : e.line.moves.slice(e.at, e.at + 7).map((m) => m.uci) });
      out.length = Math.min(out.length, fr ? 6 : 3);
      const top = T.look ? T.look.top : [];
      top.forEach((t, i) => { if (Review.win(top[0].score) - Review.win(t.score) < 7 && (!out.length || i < 2)) add({ uci: t.uci, san: t.san, tag: i ? 'Good' : 'Engine’s choice', k: i ? 'good' : 'best', text: doing(g, t.uci), line: [t.uci, ...t.line.slice(0, 6)] }); });
      return out.slice(0, fr ? 7 : 4);
    }
    function ideas() {
      const list = T.opts = options(), fr = T.kind === 'free';
      const bad = fr ? null : O.lookup(S.game).find((e) => e.side === S.game.turn && !e.good); T.bad = bad;
      return `<div class="sy-ideas"><small>${fr ? 'Moves worth knowing' : 'Good moves here'}</small>${list.map((o, i) => `<button class="alt" data-act="opt" data-i="${i}"><b>${o.san}</b><span><em class="${o.k}">${o.tag}</em>${esc(o.text)}</span>${I(fr ? 'arrow' : 'play')}</button>`).join('')}${T.look ? '' : '<div class="sy-wait"><div class="spinner"></div>Looking deeper</div>'}${bad ? `<button class="alt bad" data-act="bad"><b>${bad.san}</b><span><em class="mistake">Avoid</em>${esc(bad.text)}</span>${I('play')}</button>` : ''}</div>`;
    }

    function endCard() {
      const L = T.line, d = T.kind === 'drill', mate = S.game.status().reason === 'checkmate', nx = L.course.lines[L.n + 1], bl = L.end.map((t) => `<li>${I('bulb')}<p>${rich(t)}</p></li>`).join('');
      const top = d ? `<section class="sc good big">${stars(T.stars)}<h3>${['', 'Keep at it', 'Almost perfect', 'You know it by heart'][T.stars]}</h3><p>${T.miss ? `${T.miss} wrong move${T.miss > 1 ? 's' : ''}` : 'No wrong moves'}${T.helps ? `, ${T.helps} hint${T.helps > 1 ? 's' : ''}` : ''}. ${T.back === 1 ? 'I’ll ask you again tomorrow.' : `I’ll ask you again in ${T.back} days.`}</p></section>`
        : `<section class="sc good big"><small>Line complete</small><h3>${mate ? 'Checkmate!' : 'What to do now'}</h3></section>`;
      const more = d ? (T.queue.length ? btn('nextq', `Next line (${T.queue.length} left)`, 'accent', 'arrow') : btn('course', 'Done', 'accent', 'check')) : btn('practise', 'Now from memory', 'accent', 'refresh');
      return { k: 'end', body: `${top}<ul class="sy-end">${bl}</ul><div class="sy-next">${mate ? '' : btn('playon', 'Play on against me from here', '', 'play') + btn('explore', 'Explore this position', '', 'eye')}${d ? btn('again', 'Again', '', 'refresh') + btn('relearn', 'Go through it slowly', '', 'book') : (nx ? btn('nextl', `Next: ${nx.title}`, '', 'arrow') : '') + btn('course', 'Back to the course', '', 'back')}</div>`, foot: more };
    }
    function reportCard() {
      const o = S.over, rows = K.report(S.game, T.my, T.grades.filter(Boolean)), op = opening(), won = o && o.winner === T.my;
      const bad = T.grades.map((k, n) => ({ k, n })).filter((x) => x.k === 'blunder' || x.k === 'mistake').slice(0, 3);
      const top = o ? `<section class="sc ${won ? 'good' : o.winner ? 'info' : 'they'} big"><small>By ${o.reason}</small><h3>${won ? 'You won!' : o.winner ? 'You lost this one' : 'A draw'}</h3><p>${won ? 'Well played!' : 'Every game teaches something. Let’s see where it turned.'}</p></section>`
        : `<section class="sc good big sy-grade"><b>${K.mark(rows)}</b><div><small>Your opening</small><h3>${op || 'Your own way'}</h3><p>${K.balance(T.cp).t}.</p></div></section>`;
      const slips = bad.length ? `<div class="sy-plan"><small>Worth another look</small>${bad.map((x) => `<button class="alt" data-act="mv" data-n="${x.n + 1}"><b>${S.game.history[x.n].san}</b><span>${esc(T.texts[x.n] || '')}</span>${I('eye')}</button>`).join('')}</div>` : '';
      return { k: 'rep' + !!o, body: `${top}<ul class="sy-rep">${rows.map((r) => `<li class="${r.ok ? 'y' : r.ok === null ? 'm' : 'n'}">${I(r.ok ? 'check' : r.ok === null ? 'equal' : 'x')}<div><b>${r.t}</b>${r.tip ? `<p>${rich(r.tip)}</p>` : ''}</div></li>`).join('')}</ul>${slips}<div class="sy-next">${o && S.game.history.length > 5 ? btn('review', 'Review every move', '', 'star') : ''}${o ? '' : btn('playagain', 'Play again', '', 'refresh')}${btn('library', 'Back to the library', '', 'book')}</div>`, foot: o ? btn('playagain', 'Play again', 'accent', 'refresh') : btn('whole', 'Play on to the end', 'accent', 'arrow') };
    }
    function demoCard() {
      const x = T.demo, first = x.i <= 1;
      return { k: 'd' + x.title, body: sec(x.cls || 'info', '', x.title, x.text) + (x.i && !first ? sec('they', S.view.game.turn === T.my || (!T.my && S.view.game.turn === 'w') ? 'Then' : 'You', no(x.n + x.i - 1, x.san), x.e ? x.e.text : '') : '') + `<div class="sy-note">${I('eye')}Just a look ahead. Your ${T.line ? 'lesson' : 'game'} waits.</div>`,
        foot: `${btn('dback', '', 'one', 'prev', x.i ? '' : 'disabled')}<span class="sy-dots">${x.line.map((_, i) => `<i class="${i < x.i ? 'on' : ''}"></i>`).join('')}</span>${btn('dnext', '', 'one', 'next', x.i < x.line.length ? '' : 'disabled')}${x.go ? btn('dplay', `Play ${x.go}`, 'dark') : ''}${btn('dend', 'Back', x.go ? '' : 'accent')}` };
    }
    function pastCard() {
      const n = S.view.n, h = S.game.history[n - 1], k = T.grades[n - 1];
      return { k: 'p' + n, body: h ? sec(h.color === T.my ? 'you' : 'they', `${k ? q(k) : ''}${h.color === T.my ? 'You played' : T.my ? 'They played' : 'Played'}`, no(n - 1, h.san), words(n - 1), T.line ? alts(n - 1, h.color === T.my) : '') : sec('they', '', 'Start position', 'White moves first.'),
        foot: `${btn('vback', '', 'one', 'prev', n ? '' : 'disabled')}${btn('vnext', '', 'one', 'next')}${btn('vend', T.line ? 'Back to the lesson' : 'Back to the game', 'accent')}` };
    }
    const opening = () => { const o = Review.opening(S.game.history.map((h) => h.san)); return o ? o.name : ''; };
    function mood() {
      if (!T || S.reviewing) return 'calm';
      if (T.demo || T.phase === 'judge' || (T.kind === 'play' && T.phase === 'run')) return 'think';
      if (T.phase === 'wrong') return T.wrong && T.wrong.ok ? 'smug' : 'shock';
      if (T.phase === 'oops') return 'shock';
      if (T.phase === 'over') return S.over && S.over.winner && S.over.winner !== T.my ? 'smug' : 'happy';
      return ['right', 'end', 'report'].includes(T.phase) ? 'happy' : 'calm';
    }

    /** replace only what changed; keep the scroll position while the same card is showing */
    function put(el, html) { if (el._h === html) return false; el._h = html; el.innerHTML = html; return true; }
    function paint() {
      if (S.mode !== 'study' || S.study !== T || S.reviewing) return;
      const el = $('study');
      if (!el.firstChild) el.innerHTML = '<header class="sy-head"></header><div class="sy-bar"></div><div class="sy-moves"></div><div class="sy-body"></div><footer class="sy-foot"></footer>';
      const [hd, bar, mvs, body, foot] = el.children, n = S.game.history.length, c = T.demo ? demoCard() : S.view ? pastCard() : CARD[T.kind]();
      const title = T.line ? T.line.title : T.kind === 'free' ? 'Free board' : T.scope === 'open' ? 'Just the opening' : 'The whole game', sub = T.line ? `${T.course.name}${T.kind === 'drill' ? ', from memory' : ''}` : opening() || (T.course ? T.course.name : 'Any opening');
      put(hd, `${A.av(PROF, mood())}<div class="sy-ttl"><b>${title}</b><small>${sub}</small></div><button class="icon-btn" data-act="speak" title="${D.opt.speak ? 'Stop reading aloud' : 'Read everything aloud'}">${I(D.opt.speak ? 'sound' : 'mute')}</button><button class="icon-btn sy-3d" data-act="d3" title="Flat or 3D board (V)">${prefs.view === '3d' ? '2D' : '3D'}</button><button class="icon-btn" data-act="back" title="Back to the openings">${I('x')}</button>`);
      if (T.line) put(bar, `<span class="sy-prog"><i style="width:${(n / T.line.moves.length) * 100}%"></i></span><small>${Math.ceil(n / 2)}/${Math.ceil(T.line.moves.length / 2)}</small>`);
      else { const b = K.balance(T.cp); put(bar, `<span class="sy-bal"><i style="width:${b.w}%"></i></span><small>${b.t}</small>`); }
      const cur = S.view && !T.demo ? S.view.n : n;
      if (put(mvs, S.game.history.map((h, i) => `${i & 1 ? '' : `<small>${(i >> 1) + 1}.</small>`}<button data-act="mv" data-n="${i + 1}" class="${i + 1 === cur ? 'cur' : ''} ${T.grades[i] ? 'g-' + T.grades[i] : ''}">${h.san}</button>`).join(''))) { const x = mvs.querySelector('.cur'); if (x) mvs.scrollLeft = x.offsetLeft - mvs.clientWidth / 2; }
      const open = [...body.querySelectorAll('details')].map((d) => [d.dataset.k, d.open]), top = body.scrollTop, same = body._k === c.k;
      if (put(body, c.body)) {
        body._k = c.k;
        if (same) { open.forEach(([k, o]) => { const d = body.querySelector(`details[data-k="${k}"]`); if (d) d.open = o; }); body.scrollTop = top; } else { body.scrollTop = 0; body.classList.remove('in'); void body.offsetWidth; body.classList.add('in'); }
      }
      put(foot, c.foot);
    }

    /* ================= BUTTONS ================= */
    function act(a, d = {}) {
      if (!T || S.mode !== 'study') return;
      const n = S.game.history.length, L = T.line;
      switch (a) {
        case 'back': leave(); break;
        case 'speak': D.opt.speak = !D.opt.speak; save(); hush(); paint(); if (D.opt.speak) { if (!synth) A.toast('This browser cannot read aloud.'); else { const p = $('study').querySelector('.sy-body'); talk([...p.querySelectorAll('.sc h3, .sc p')].map((x) => x.textContent).join('. ')); } } break;
        case 'd3': A.set3D(prefs.view !== '3d').then(paint); paint(); break;
        case 'mv': if (T.demo) endDemo(); A.setView(+d.n); break;
        case 'alt': { const m = L.moves[+d.n], x = m.alts[+d.i], mine = m.color === T.my; if (S.view) { S.view = null; } demo(mine ? (x.good ? `Another way: ${x.san}` : `The mistake: ${x.san}`) : x.good ? `If they play ${x.san}` : `If they go wrong with ${x.san}`, x.text, +d.n, x.line, { cls: x.good ? 'info' : 'warn' }); break; }
        case 'wline': demo(T.wrong.head, T.wrong.text, T.wrong.n, T.wrong.line, { cls: T.wrong.ok ? 'info' : 'warn' }); break;
        case 'mline': demo(`Why ${T.mine.san} is a problem`, T.mine.text, T.mine.n, T.mine.line, { cls: 'warn' }); break;
        case 'better': demo(`Better: ${T.mine.better.san}`, T.mine.better.text, T.mine.n, T.mine.better.line, { cls: 'good' }); break;
        case 'opt': { const o = T.opts && T.opts[+d.i]; if (!o || T.phase !== 'ask') break; if (T.kind === 'free') doMove(o.uci); else demo(`${o.san}: where it leads`, o.text, n, o.line, { go: o.san, uci: o.uci }); break; }
        case 'bad': if (T.bad) demo(`Avoid ${T.bad.san}`, T.bad.text, n, T.bad.alt.line, { cls: 'warn' }); break;
        case 'do': if (T.phase === 'ask' && !T.busy) { T.wrong = null; doMove(L.moves[n].uci); } break;
        case 'hint':
          if (T.demo || S.view || T.busy || T.phase !== 'ask') break;
          if (T.kind === 'play') { T.ideas = true; paint(); break; }
          if (T.kind !== 'drill') break;
          if (T.hint >= 2) { doMove(L.moves[n].uci); break; }
          if (!T.hint) T.helps++;
          T.hint++; Sound.pop(); A.renderMarks(); paint(); break;
        case 'dnext': demoStep(1); break;
        case 'dback': demoStep(-1); break;
        case 'dend': endDemo(); break;
        case 'dplay': { const u = T.demo.uci; endDemo(() => doMove(u)); break; }
        case 'vback': A.setView(S.view.n - 1); break;
        case 'vnext': A.setView(S.view.n + 1); break;
        case 'vend': A.setView(Infinity); break;
        case 'restart': lesson(L.id); break;
        case 'relearn': lesson(L.id); break;
        case 'practise': case 'again': drill([L.id, ...(T.queue || [])]); break;
        case 'nextl': lesson(L.course.lines[L.n + 1].id); break;
        case 'nextq': drill(T.queue); break;
        case 'course': course(L.course.id); break;
        case 'library': home(); break;
        case 'playon': play({ my: T.my, scope: 'whole', course: L.course.id, moves: S.game.history.map((h) => h.uci) }); break;
        case 'explore': free(S.game.history.map((h) => h.uci)); break;
        case 'ideas': T.ideas = !T.ideas; D.opt.ideas = T.ideas; save(); paint(); break;
        case 'takeback':
          if (T.phase === 'oops') { const w = T.mine; takeBack(w.n); T.mine = null; T.grades.length = w.n; T.phase = 'ask'; T.threat = K.threats(S.game, T.my); A.updateUI(); A.renderMarks(); paint(); break; }
          if (T.phase !== 'ask') break;
          T.run++; takeBack(Math.max(T.from, n - 2)); T.grades.length = Math.min(T.grades.length, S.game.history.length); T.texts.length = Math.min(T.texts.length, S.game.history.length); T.mine = null; T.prev = null; T.last = lastOf(); turn(); break;
        case 'goon': A.badge(-1); turn(); break;
        case 'report': if (T.phase === 'ask') { T.told = true; T.phase = 'report'; A.updateUI(); A.renderMarks(); paint(); } break;
        case 'whole': T.scope = 'whole'; turn(); break;
        case 'playagain': play(T.again); break;
        case 'review': A.beginReview(); break;
        case 'undo': if (n) { T.run++; takeBack(n - 1); T.busy = false; T.look = null; T.last = null; A.updateUI(); paint(); analyse(); } break;
        case 'clear': free(); break;
        case 'flip': A.flip(true); break;
      }
    }
    const lastOf = () => { const n = S.game.history.length, h = S.game.history[n - 1]; return h && h.color !== T.my ? { n: n - 1, san: h.san, text: words(n - 1) } : null; };
    function doMove(uci) { if (T.busy || S.view) return; const rec = S.game.moveUci(uci); if (rec) A.afterMove(rec, {}); }
    /** out of the lesson, to where it came from */
    function leave() {
      hush();
      const c = T && T.course && T.course.id, go = () => (c ? course(c) : home());
      if (S.over || T.kind !== 'play') { go(); return; }
      if (played() && T.phase !== 'report') A.confirmBox('Stop this game?', 'A game with the teacher is not saved.', 'Stop', () => { T.run++; T.phase = 'report'; T.told = true; paint(); go(); }, 'Keep playing'); else go();
    }

    const el = $('study');
    el.addEventListener('click', (e) => {
      const t = e.target.closest('.tk'), b = e.target.closest('[data-act]');
      if (t) { e.preventDefault(); token(t.dataset.t); return; }
      if (b && !b.disabled) { Sound.select(); act(b.dataset.act, b.dataset); }
    });
    el.addEventListener('pointerover', (e) => { // with a mouse: point at a move to see it on the board
      if (e.pointerType !== 'mouse' || !T || T.demo || S.view) return;
      const b = e.target.closest('.alt'); if (!b) return;
      const a = b.dataset.act, o = a === 'opt' ? T.opts[+b.dataset.i] : a === 'alt' && +b.dataset.n === S.game.history.length ? T.line.moves[+b.dataset.n].alts[+b.dataset.i] : a === 'bad' ? T.bad : null;
      if (o) { const [x, y] = uciSq(o.uci); glow({ ar: [[x, y, a === 'bad' || o.good === false ? 'threat' : 'idea']], sq: [] }); b.addEventListener('pointerleave', () => { if (T && T.glow) { T.glow = null; A.renderMarks(); } }, { once: true }); }
    });

    return { key, handle, secret, enter, home, moved, canMove, marks, mood, over, step: demoStep, endDemo, leave, paint, hush, face: PROF, get open() { return D.open; }, get busyGame() { return !!T && S.study === T && T.kind === 'play' && !S.over && T.phase !== 'report' && played(); },
      summary() { const d = due().length, n = O.COURSES.reduce((s, c) => s + learned(c), 0); return d ? `${d} line${d > 1 ? 's' : ''} to repeat today` : n ? `You know ${n} lesson${n > 1 ? 's' : ''}` : 'Learn to open, step by step'; } };
  };
})();
