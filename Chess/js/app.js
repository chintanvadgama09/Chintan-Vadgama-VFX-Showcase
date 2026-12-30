/* Chess Arena — UI, input, animation orchestration, AI opponent and online protocol. */
(function () {
  'use strict';
  const { Game, other, VALUE } = Chess;
  const FILES = 'abcdefgh';
  const $ = (id) => document.getElementById(id);
  const esc = (s) => String(s == null ? '' : s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
  const I = (n, c) => Icons.get(n, c);
  const V3 = window.View3D;
  const COLOR_NAME = { w: 'White', b: 'Black' };
  const EMOJIS = Reactions.LIST;
  const BOARDS = [['classic', '#EBD9BC', '#B88A62'], ['sage', '#E7ECDD', '#86A077'], ['slate', '#E3E6EB', '#8592A5'], ['clay', '#F4E0D2', '#CF8064'], ['mono', '#E6E1D8', '#55504A'],
    ['sky', '#E2EDF7', '#739CC7'], ['rose', '#FBE6EA', '#DB8CA0'], ['grape', '#EBE4F7', '#8E79C4'], ['mint', '#E4F4EA', '#5FAF8B'], ['night', '#8C97AD', '#3E4860']];
  const SETS = [['classic', 'Classic'], ['flat', 'Flat'], ['candy', 'Candy'], ['royal', 'Royal'], ['forest', 'Forest']]; // colours are in style.css
  const faceOf = (c) => (S.mode === 'ai' ? (c === S.ai.color ? Faces.bot(S.ai.bot) : myFace()) : S.mode === 'online' ? (c === S.my ? myFace() : Faces.parse(S.oppAv) || (c === 'w' ? Faces.WHITE : Faces.BLACK))
    : S.mode === 'study' && S.study.my ? (c === S.study.my ? myFace() : Faces.PROF) : S.mode === 'puzzle' ? (c === S.puzzle.my ? myFace() : Faces.bot('marlow')) : (S.replay && (c === S.replay.my ? myFace() : S.replay[c])) || (c === 'w' ? Faces.WHITE : Faces.BLACK));
  const myFace = () => Faces.parse(prefs.av) || Faces.parse(Faces.DEFAULT);

  const els = {
    wrap: $('boardWrap'), board: $('board'), squares: $('squares'), pieces: $('pieces'), promo: $('promo'), emoji: $('emojiLayer'),
    cardTop: $('cardTop'), cardBottom: $('cardBottom'), status: $('statusText'), sub: $('statusSub'), chip: $('modeChip'),
    moves: $('moveList'), moveCount: $('moveCount'), reactions: $('reactions'), conn: $('conn'), connText: $('connText'),
    modal: $('modal'), modalBox: $('modalBox'), toasts: $('toasts'),
    cast: $('cast'), badge: $('badge'), arrows: $('arrows'),
    side: $('side'), chat: $('chat'), chatLog: $('chatLog'), chatIn: $('chatIn'), more: $('more'),
  };

  /* ---------------- preferences ---------------- */
  const DEFAULT_PREFS = { name: '', mode: 'light', board: 'classic', sound: true, autoFlip: false, coords: true, hints: true, reduceFx: false, speed: 1, bot: 'olive', av: Faces.DEFAULT, set: 'classic', buzz: true, premove: true, evalBar: true, guard: true, aiSide: 'w', hl: 10, time: '',
    view: '2d', finish: 'toy', faces: true, gags: true, cine: true, banter: true, rx: ['👍', '😂', '🔥', '😮', '❤️', '🍅'] };
  let prefs = { ...DEFAULT_PREFS };
  try {
    const old = JSON.parse(localStorage.getItem('chessArena.prefs2') || '{}');
    if (!old.bot && old.aiLevel) old.bot = ['pip', 'olive', 'dash', 'vera', 'rex'][old.aiLevel - 1]; // it used to be levels 1 to 5
    delete old.aiLevel;
    prefs = { ...DEFAULT_PREFS, ...old };
  } catch (e) { /* storage blocked */ }
  let UI = null; // the pop-up screens, see screens.js
  let AC = null; // the hidden academy, see academy.js
  if (!BOARDS.some((b) => b[0] === prefs.board)) prefs.board = 'classic';
  const savePrefs = () => { try { localStorage.setItem('chessArena.prefs2', JSON.stringify(prefs)); } catch (e) { /* ignore */ } };
  function applyPrefs() {
    const root = document.documentElement;
    root.dataset.mode = prefs.mode;
    root.dataset.board = prefs.board;
    root.dataset.set = prefs.set;
    root.style.setProperty('--speed', prefs.speed);
    root.style.setProperty('--hl-a', (Math.max(0, Math.min(60, +prefs.hl || 0)) / 100).toFixed(2));
    document.body.classList.toggle('no-coords', !prefs.coords);
    document.body.classList.toggle('reduce-fx', prefs.reduceFx);
    Sound.on = prefs.sound;
    $('btnSound').innerHTML = I(prefs.sound ? 'sound' : 'mute');
    $('btnMode').innerHTML = I(prefs.mode === 'dark' ? 'sun' : 'moon');
    const meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.content = prefs.mode === 'dark' ? '#121110' : '#F2EEE6';
    config3D();
  }
  /* 3D only changes how this screen looks, so the other player never needs to know */
  function config3D() {
    V3.config({ speed: prefs.speed, finish: prefs.finish, faces: prefs.faces, gags: prefs.gags, cine: prefs.cine, reduced: prefs.reduceFx, coords: prefs.coords,
      hl: Math.max(0, Math.min(60, +prefs.hl || 0)) / 100, dark: prefs.mode === 'dark', clock: !!S.clock });
  }
  const myName = () => (prefs.name || '').trim() || 'Player';

  /* ---------------- state ---------------- */
  const S = {
    game: new Game(),
    mode: 'local',          // 'local' | 'ai' | 'online' | 'puzzle' | 'study'
    my: 'w',                // my colour when online
    ai: { color: 'b', bot: 'olive' },
    threats: false,         // marking your pieces that are under attack
    warned: null,           // a mistake you just made, while you decide whether to take it back
    thinking: false, searchId: 0, hinting: false,
    isHost: false,
    flipped: false,
    sel: -1, legal: [],
    over: null,
    promoting: false,
    link: null, room: null, code: null, linkKind: null,
    connected: false, started: false,
    names: { w: 'White', b: 'Black' }, oppName: 'Opponent',
    hostColorPref: 'w',
    rematchAsked: false,
    renderedMoves: 0,
    view: null,             // looking back: { n: plies shown, game }
    tc: '', clock: null,    // time control such as '5+0', and the running clock
    guestId: null, rejoin: 0, oppAv: null,
    counted: false, review: null, reviewing: false, replay: null, // the engine's verdict on a finished game, and whether you are stepping through it
    puzzle: null, rush: null,
    study: null,            // a lesson or a game with the teacher, owned by academy.js
    pre: null, arrows: [], rings: [], // a move planned ahead, and what you drew on the board with the right button
  };
  /** the position on screen: the live game, or an older one while looking back */
  const shown = () => (S.view ? S.view.game : S.game);
  const ms = (t) => t * prefs.speed;
  const humanColor = () => (S.mode === 'online' ? S.my : S.mode === 'ai' ? other(S.ai.color) : S.mode === 'puzzle' ? S.puzzle.my : S.mode === 'study' ? S.study.my : null);

  /* ================= AI ENGINE (web worker with fallback) ================= */
  let worker = null, workerFailed = false, reqId = 0;
  const pending = new Map();
  function getWorker() {
    if (worker || workerFailed) return worker;
    try {
      const src = '(' + ChessEngineModule.toString() + ')(self);' +
        'self.onmessage=function(e){var r=null;try{r=self.ChessAI.think(e.data.input);}catch(err){}self.postMessage({id:e.data.id,res:r});};';
      worker = new Worker(URL.createObjectURL(new Blob([src], { type: 'application/javascript' })));
      worker.onmessage = (e) => { const cb = pending.get(e.data.id); pending.delete(e.data.id); if (cb) cb(e.data.res); };
      worker.onerror = () => {
        workerFailed = true; worker = null;
        const jobs = [...pending.entries()]; pending.clear();
        jobs.forEach(([, j]) => j.retry());
      };
    } catch (e) { workerFailed = true; worker = null; }
    return worker;
  }
  function runEngine(input, cb) {
    const w = getWorker();
    if (w) {
      const id = ++reqId;
      const job = (res) => cb(res);
      job.retry = () => setTimeout(() => cb(ChessAI.think(input)), 20);
      pending.set(id, job);
      w.postMessage({ id, input });
    } else setTimeout(() => cb(ChessAI.think(input)), 30);
  }
  const aiBudget = () => (S.clock ? Math.max(60, S.clock.left[S.game.turn] / 25 + S.clock.inc / 2) : 1e9);
  /** what the engine needs to know about a position. Earlier positions go along so that it does not repeat them by accident */
  const engineInput = (lv, g = S.game) => ({ maxTime: aiBudget(), board: g.board.slice(), turn: g.turn, castle: { ...g.castle }, ep: g.ep, lv,
    past: g.half ? g.stack.slice(-g.half).map((p) => ({ board: p.board, turn: p.turn, castle: p.castle, ep: p.ep })) : [], last: g.history.length > 1 ? g.history[g.history.length - 2].to : undefined });

  function maybeAI(delay) {
    if (S.mode !== 'ai' || S.over || S.game.turn !== S.ai.color) return;
    S.thinking = true;
    updateUI();
    const id = ++S.searchId, t0 = Date.now();
    setTimeout(() => {
      if (id !== S.searchId) return;
      const bot = Faces.bot(S.ai.bot), book = Bots.open(bot.id, S.game), pace = bot.pace[0] + Math.random() * (bot.pace[1] - bot.pace[0]) * (book ? 0.4 : 1);
      const ready = (res) => {
        if (id !== S.searchId || S.mode !== 'ai' || S.over) return;
        const wait = Math.max(0, Math.min(pace, aiBudget()) - (Date.now() - t0 - (delay || 0)));
        setTimeout(() => {
          if (id !== S.searchId) return;
          S.thinking = false;
          const rec = res && S.game.move(res.from, res.to, res.promo);
          if (rec) { pressClock(rec.color); afterMove(rec, { remote: true }); } else updateUI();
        }, wait);
      };
      if (book) ready(book); else runEngine(engineInput(bot.lv), ready);
    }, delay || 0);
  }

  /* ---------------- the engine looking on: the bar beside the board, and a word before a big mistake ---------------- */
  const seenEval = new Map(); // position -> its score, so that nothing is worked out twice
  /** -> { score (for White), move } or null */
  function scoreOf(g) {
    const key = g.fen(), had = seenEval.get(key); if (had) return had;
    const st = g.status(), p = st.over ? Promise.resolve({ score: st.winner ? (st.winner === 'w' ? ChessAI.MATE : -ChessAI.MATE) : 0, move: null })
      : Coach.look(g, 1, 320).then((l) => { if (l.top.length) return { score: l.top[0].score * (g.turn === 'w' ? 1 : -1), move: l.top[0].uci }; seenEval.delete(key); return null; });
    seenEval.set(key, p); if (seenEval.size > 300) seenEval.delete(seenEval.keys().next().value);
    return p;
  }
  let barKey = '';
  function updateBar() {
    // never while playing somebody online: that would be cheating
    const el = $('evalBar'), on = prefs.evalBar && S.mode !== 'puzzle' && (S.mode !== 'study' || S.reviewing) && (S.mode !== 'online' || !!S.over);
    el.classList.toggle('hidden', !on); document.body.classList.toggle('has-bar', on);
    if (!on) { barKey = ''; return; }
    el.classList.toggle('flip', S.flipped);
    const g = shown(), n = g.history.length, R = S.reviewing && S.review && S.review.R, key = g.fen() + (R ? 'r' : '');
    if (key === barKey) return; barKey = key;
    const put = (cp) => { const w = Review.isMate(cp) ? (cp > 0 ? 100 : 0) : Math.max(4, Math.min(96, Review.win(cp))); el.style.setProperty('--w', w + '%'); el.classList.toggle('black', cp < 0); el.lastChild.textContent = Review.cpText(Math.abs(cp)).replace(/^\+/, ''); };
    if (R) put(R.ev[n]); else scoreOf(g).then((e) => { if (barKey !== key) return; if (e) put(e.score); else barKey = ''; });
  }
  let closeWarn = null;
  function dropWarn() { S.warned = null; if (closeWarn) { const f = closeWarn; closeWarn = null; f(); } }
  /** You have moved against the computer. If that was a big mistake, say so before it answers. */
  async function guard(rec, delay) {
    if (!prefs.guard) { maybeAI(delay); return; }
    const g = S.game, id = ++S.searchId, t0 = Date.now(), before = posAt(g.history.length - 1);
    S.thinking = true; updateUI();
    const [was, now] = await Promise.all([scoreOf(before), scoreOf(posAt(g.history.length))]);
    if (id !== S.searchId || S.game !== g || S.over || S.mode !== 'ai') return;
    const left = Math.max(0, delay - (Date.now() - t0)), s = rec.color === 'w' ? 1 : -1, a = was ? was.score * s : 0, b = now ? now.score * s : 0;
    if (!was || !now || was.move === rec.uci || a - b < 170 || b > 350 || Review.win(a) - Review.win(b) < 13) { maybeAI(left); return; }
    setTimeout(() => {
      if (id !== S.searchId || S.game !== g || S.over) return;
      const lost = Coach._.loose(g.board, rec.color)[0], text = Review.isMate(b) ? 'That move lets them force checkmate.' : lost && lost.gain > 0.9 ? `That move can lose your ${Coach.NAME[g.board[lost.sq][1]]} on ${Chess.sqName(lost.sq)}.` : 'That move gives a lot away.';
      const on = () => { if (S.warned !== w) return; dropWarn(); renderMarks(); maybeAI(150); }, w = { move: now.move };
      S.thinking = false; S.warned = w; Sound.notify(); renderMarks(); updateUI(true);
      closeWarn = toast(text, { timeout: 0, actions: [{ label: 'Take it back', cls: 'primary', fn: () => { if (S.warned === w) undo(); } }, { label: 'Play on', fn: on }] });
      if (S.clock) setTimeout(on, 6000); // the computer's clock is running
    }, left);
  }

  function hint() {
    if (S.mode === 'puzzle') { if (S.puzzle.state === 'play') puzzleHint(); else nextPuzzle(); return; }
    if (S.over || S.view || S.mode === 'online' || S.thinking || S.hinting || S.promoting) return;
    if (S.mode === 'ai' && S.game.turn === S.ai.color) return;
    S.hinting = true;
    $('btnHint').disabled = true;
    const ply = S.game.history.length;
    runEngine(engineInput({ depth: 6, time: 1500, noise: 0 }), (res) => {
      S.hinting = false;
      updateUI();
      if (!res || S.view || S.game.history.length !== ply) return;
      clearHint();
      sqEls[res.from].classList.add('hint');
      sqEls[res.to].classList.add('hint');
      if (V3.on) V3.hint(res.from, res.to);
      Sound.pop();
      hintTimer = setTimeout(clearHint, 3000);
      banter('hint', 0.35);
    });
  }
  let hintTimer = 0;
  function clearHint() { clearTimeout(hintTimer); sqEls.forEach((s) => s.classList.remove('hint')); if (V3.on) V3.hint(); }

  /* ================= BOARD RENDERING ================= */
  const sqEls = [];
  let pieces = []; // {el, code, sq}

  function disp(i) {
    let r = i >> 3, c = i & 7;
    if (S.flipped) { r = 7 - r; c = 7 - c; }
    return { r, c };
  }

  function buildSquares(intro) {
    els.squares.innerHTML = '';
    for (let i = 0; i < 64; i++) {
      const d = document.createElement('div');
      d.className = 'sq' + (((i >> 3) + (i & 7)) % 2 ? ' dk' : '');
      sqEls[i] = d;
      els.squares.appendChild(d);
    }
    layoutSquares();
    if (intro) {
      for (let i = 0; i < 64; i++) {
        const { r, c } = disp(i);
        sqEls[i].style.animationDelay = ms((r + c) * 20) + 'ms';
        sqEls[i].classList.add('intro');
      }
      setTimeout(() => sqEls.forEach((s) => { s.classList.remove('intro'); s.style.animationDelay = ''; }), ms(1100));
    }
  }

  function layoutSquares() {
    for (let i = 0; i < 64; i++) {
      const { r, c } = disp(i), el = sqEls[i];
      el.style.left = c * 12.5 + '%';
      el.style.top = r * 12.5 + '%';
      el.querySelectorAll('.coord').forEach((n) => n.remove());
      if (c === 0) el.insertAdjacentHTML('beforeend', `<span class="coord rank">${8 - (i >> 3)}</span>`);
      if (r === 7) el.insertAdjacentHTML('beforeend', `<span class="coord file">${FILES[i & 7]}</span>`);
    }
  }

  function placeEl(p, instant) {
    stopAnim(p);
    const { r, c } = disp(p.sq);
    if (instant) p.el.style.transition = 'none';
    p.el.style.transform = `translate(${c * 100}%, ${r * 100}%)`;
    if (instant) { void p.el.offsetWidth; p.el.style.transition = ''; }
  }

  /* ================= ANIMATION ENGINE =================
     Moves are animated frame by frame so we can add real directional motion blur:
     .piece (position) > .mb (rotated to the move direction, stretched + blurred along it)
     > .rot (counter-rotated so the piece stays upright) > svg.pc                        */
  const easeInOut = (t) => (t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2);
  const easeOut = (t) => 1 - Math.pow(1 - t, 3);
  function tween(dur, frame, done, alive) {
    const t0 = performance.now();
    const step = (now) => {
      if (alive && !alive()) return;
      const t = Math.min(1, (now - t0) / Math.max(1, dur));
      frame(t);
      if (t < 1) requestAnimationFrame(step); else if (done) done();
    };
    requestAnimationFrame(step);
  }

  // pool of SVG blur filters (one per simultaneously moving piece)
  const blurPool = [];
  (function makeBlurPool() {
    const defs = $('fxDefs'), NS = 'http://www.w3.org/2000/svg';
    for (let i = 0; i < 6; i++) {
      const f = document.createElementNS(NS, 'filter');
      f.setAttribute('id', 'mb' + i);
      f.setAttribute('x', '-60%'); f.setAttribute('y', '-20%'); f.setAttribute('width', '220%'); f.setAttribute('height', '140%');
      f.setAttribute('color-interpolation-filters', 'sRGB');
      const g = document.createElementNS(NS, 'feGaussianBlur');
      g.setAttribute('stdDeviation', '0 0');
      f.appendChild(g); defs.appendChild(f);
      blurPool.push({ id: 'mb' + i, node: g });
    }
  })();
  let blurNext = 0;
  const takeBlur = () => blurPool[blurNext++ % blurPool.length];

  function moveDur(dist, dragged, slowmo) {
    const base = dragged ? 120 : Math.min(470, 180 + dist * 46);
    return base * prefs.speed * (slowmo ? 2.6 : 1);
  }

  function stopAnim(p) {
    p.animId = (p.animId || 0) + 1;
    const mb = p.el.querySelector('.mb'), rot = p.el.querySelector('.rot');
    if (mb) { mb.style.filter = ''; mb.style.transform = ''; }
    if (rot) rot.style.transform = '';
    p.el.classList.remove('moving');
  }

  function spawnGhost(code, c, r) {
    const g = document.createElement('div');
    g.className = 'piece ghost';
    g.innerHTML = Pieces.svg(code);
    g.style.transform = `translate(${c * 100}%, ${r * 100}%)`;
    els.pieces.insertBefore(g, els.pieces.firstChild);
    setTimeout(() => g.remove(), ms(300));
  }

  /** Animate piece p from display coords a to b. opts: dragged, slowmo, arc, delay, onLand */
  function animateMove(p, a, b, opts = {}) {
    stopAnim(p);
    const id = p.animId, el = p.el, mb = el.querySelector('.mb'), rot = el.querySelector('.rot'), pc = () => el.querySelector('.pc');
    const dc = b.c - a.c, dr = b.r - a.r, dist = Math.hypot(dc, dr);
    if (dist < 0.02) { placeEl(p, true); if (opts.onLand) opts.onLand(); return; }
    const dur = moveDur(dist, opts.dragged, opts.slowmo);
    const arc = opts.arc ? Math.min(0.75, 0.3 + dist * 0.12) : 0;
    const deg = Math.atan2(dr, dc) * 180 / Math.PI;
    const fx = !prefs.reduceFx;
    const blur = fx ? takeBlur() : null;
    const sqPx = els.board.clientWidth / 8;
    el.style.transition = 'none';
    el.style.transform = `translate(${a.c * 100}%, ${a.r * 100}%)`;
    el.classList.add('moving');
    if (blur) { blur.node.setAttribute('stdDeviation', '0 0'); mb.style.filter = `url(#${blur.id})`; }
    rot.style.transform = `rotate(${-deg}deg)`;
    const ghostsAt = fx && !opts.dragged && dist > 1.3 ? [0.28, 0.46, 0.64] : [];
    let lc = a.c, lr = a.r, lastT = performance.now();
    const alive = () => p.animId === id;
    const go = () => tween(dur, (t) => {
      const e = opts.dragged ? easeOut(t) : easeInOut(t);
      const c = a.c + dc * e, r = a.r + dr * e;
      const hop = arc ? Math.sin(Math.PI * e) * arc : 0;
      el.style.transform = `translate(${c * 100}%, ${(r - hop) * 100}%)`;
      // velocity in px per 16ms frame → blur + stretch
      const now = performance.now(), dt = Math.max(1, now - lastT);
      const v = (Math.hypot(c - lc, r - lr) * sqPx) * (16.7 / dt);
      lc = c; lr = r; lastT = now;
      const stretch = fx ? Math.min(0.24, v * 0.011) : 0;
      const grow = 1 + hop * 0.32;
      mb.style.transform = `rotate(${deg}deg) scale(${(1 + stretch) * grow}, ${(1 - stretch * 0.5) * grow})`;
      if (blur) blur.node.setAttribute('stdDeviation', `${Math.min(16, v * 0.6).toFixed(2)} 0`);
      while (ghostsAt.length && t >= ghostsAt[0]) { ghostsAt.shift(); spawnGhost(p.code, c, r - hop); }
    }, () => {
      stopAnim(p);
      placeEl(p, true);
      const s = pc();
      if (s && !opts.dragged) { s.classList.remove('land'); void s.offsetWidth; s.classList.add('land'); s.addEventListener('animationend', () => s.classList.remove('land'), { once: true }); }
      if (opts.onLand) opts.onLand();
    }, alive);
    if (opts.delay) setTimeout(() => { if (alive()) go(); }, opts.delay); else go();
  }

  /** Captured piece gets knocked off its square (with a short hit-stop flash first). */
  function knockOut(p, dirC, dirR, delay) {
    stopAnim(p);
    const el = p.el, start = disp(p.sq);
    const len = Math.hypot(dirC, dirR) || 1;
    dirC /= len; dirR /= len;
    setTimeout(() => {
      const s = el.querySelector('.pc');
      el.style.transition = 'none';
      el.style.zIndex = 7;
      if (s) s.style.filter = 'brightness(2.4)';
      setTimeout(() => {
        if (s) s.style.filter = '';
        const spin = (Math.random() < 0.5 ? -1 : 1) * (240 + Math.random() * 220);
        tween(ms(560), (t) => {
          const e = easeOut(t);
          const c = start.c + dirC * 1.5 * e, r = start.r + dirR * 1.5 * e - Math.sin(Math.PI * Math.min(1, t * 1.3)) * 0.7 + t * t * 0.9;
          el.style.transform = `translate(${c * 100}%, ${r * 100}%)`;
          if (s) s.style.transform = `rotate(${spin * e}deg) scale(${1 - 0.55 * e})`;
          el.style.opacity = String(1 - t * t);
        }, () => el.remove());
      }, prefs.reduceFx ? 0 : 70); // hit-stop
    }, delay);
  }

  function ripple(sq) {
    if (prefs.reduceFx) return;
    const d = document.createElement('div');
    d.className = 'ripple';
    sqEls[sq].appendChild(d);
    setTimeout(() => d.remove(), ms(550));
  }

  function makePiece(code, sq, cls, delay) {
    const el = document.createElement('div');
    el.className = 'piece' + (cls ? ' ' + cls : '');
    el.innerHTML = `<div class="mb"><div class="rot">${Pieces.svg(code)}</div></div>`;
    if (delay) el.style.animationDelay = delay + 'ms';
    el.addEventListener('animationend', (e) => {
      if (['dropIn', 'popIn', 'promote'].includes(e.animationName)) { el.classList.remove('drop-in', 'pop-in', 'promote'); el.style.animationDelay = ''; }
    });
    const p = { el, code, sq };
    placeEl(p, true);
    els.pieces.appendChild(el);
    return p;
  }

  const pieceAt = (sq) => pieces.find((p) => p.sq === sq);

  /** Bring piece elements in line with the game board, animating the difference. */
  function syncPieces(hint, opts = {}) {
    const board = shown().board;
    if (V3.on) { // 3D does the acting; the flat pieces underneath just keep up
      if (hint && !opts.instant) V3.play(hint, { board, captured: takenList(), flipped: S.flipped, dragged: opts.dragged, ply: shown().history.length });
      else V3.sync(board, takenList(), { flipped: S.flipped, instant: opts.instant, intro: opts.intro });
      opts = { instant: true };
      hint = null;
    }
    const land = opts.land || 0;
    const taken = new Set(), next = [];
    let rest = [];
    for (const p of pieces) {
      if (board[p.sq] === p.code && !taken.has(p.sq)) { taken.add(p.sq); next.push(p); } else rest.push(p);
    }
    const moved = [];
    if (hint && hint.promo) {
      const pw = rest.find((p) => p.sq === hint.from && p.code === hint.piece);
      if (pw && !taken.has(hint.to)) {
        rest = rest.filter((x) => x !== pw);
        pw.prev = pw.sq; pw.sq = hint.to; pw.code = board[hint.to]; pw.morph = true;
        taken.add(hint.to); moved.push(pw); next.push(pw);
      }
    }
    const need = [];
    for (let i = 0; i < 64; i++) {
      if (!board[i] || taken.has(i)) continue;
      let best = null, bd = 1e9;
      for (const p of rest) {
        if (p.code !== board[i]) continue;
        const d = Math.hypot((p.sq >> 3) - (i >> 3), (p.sq & 7) - (i & 7));
        if (d < bd) { bd = d; best = p; }
      }
      if (best) { rest = rest.filter((x) => x !== best); best.prev = best.sq; best.sq = i; taken.add(i); moved.push(best); next.push(best); }
      else need.push(i);
    }
    for (const p of rest) {
      if (hint && p.sq === hint.captureSq) {
        const f = disp(hint.from), t = disp(hint.to);
        knockOut(p, t.c - f.c, t.r - f.r, land);
      } else {
        p.el.classList.add('fade');
        setTimeout(() => p.el.remove(), 280);
      }
    }
    for (const p of moved) {
      p.el.classList.remove('dragging', 'lift', 'hover-lift');
      if (opts.instant) placeEl(p, true);
      else {
        const main = hint && p.prev === hint.from;
        const dragged = opts.dragged && main;
        const start = dragged && p.dragFrac ? p.dragFrac : disp(p.prev);
        const castleRook = hint && hint.castle && p.code[1] === 'r';
        animateMove(p, start, disp(p.sq), {
          dragged,
          slowmo: main && opts.slowmo,
          arc: (p.code[1] === 'n' && !dragged) || castleRook,
          delay: castleRook ? ms(60) : 0,
        });
      }
      p.dragFrac = null;
      if (p.morph) {
        p.morph = false;
        const code = p.code;
        setTimeout(() => { const r = p.el.querySelector('.rot'); if (r) r.innerHTML = Pieces.svg(code); p.el.classList.add('promote'); }, opts.instant ? 0 : land);
      }
    }
    for (const i of need) {
      let delay = 0;
      if (opts.intro) { const { r, c } = disp(i); delay = ms(240 + (r < 4 ? r : 7 - r) * 100 + c * 26); }
      next.push(makePiece(board[i], i, opts.intro ? 'drop-in' : opts.instant ? '' : 'pop-in', delay));
    }
    pieces = next;
  }

  const takenList = () => shown().history.filter((h) => h.captured).map((h) => h.captured);

  function rebuildBoard(intro) {
    pieces.forEach((p) => p.el.remove());
    pieces = [];
    buildSquares(intro);
    if (V3.on) config3D();
    syncPieces(null, { intro, instant: !intro });
    renderMarks();
  }

  function center(sq) {
    const r = sqEls[sq].getBoundingClientRect();
    return { x: r.left + r.width / 2, y: r.top + r.height / 2, s: r.width };
  }

  function renderMarks() {
    const g = shown(), last = g.history[g.history.length - 1];
    const checkSq = g.inCheck() ? g.kingSq(g.turn) : -1;
    sqEls.forEach((el, i) => {
      el.classList.toggle('last', !!last && (i === last.from || i === last.to));
      el.classList.toggle('sel', i === S.sel);
      el.classList.toggle('check', i === checkSq);
      el.classList.toggle('pre', !!S.pre && !S.view && (i === S.pre.from || i === S.pre.to));
      const m = el.querySelector('.mark');
      if (m) m.remove();
    });
    if (S.sel >= 0 && prefs.hints) {
      const o = disp(S.sel);
      for (const mv of S.legal) {
        const t = disp(mv.to);
        const d = Math.hypot(t.r - o.r, t.c - o.c) * 16;
        sqEls[mv.to].insertAdjacentHTML('beforeend', `<div class="mark ${mv.captured ? 'ring' : 'dot'}" style="--d:${d}ms"></div>`);
      }
    }
    if (V3.on) V3.marks({ last: last || null, check: checkSq, sel: S.sel, legal: S.sel >= 0 && prefs.hints ? S.legal : [] });
    drawOver();
  }

  /* ---------------- on top of the pieces: arrows, rings and the verdict on a move ---------------- */
  function drawOver() {
    const at = (sq) => { const { r, c } = disp(sq); return [c + 0.5, r + 0.5]; };
    const arrow = (from, to, cls) => {
      const a = at(from), b = at(to), dx = b[0] - a[0], dy = b[1] - a[1], knight = Math.abs(dx * dy) === 2;
      const m = knight ? (Math.abs(dx) > Math.abs(dy) ? [b[0], a[1]] : [a[0], b[1]]) : a; // a knight's arrow has a corner
      const ux = b[0] - m[0], uy = b[1] - m[1], d = Math.hypot(ux, uy) || 1, u = ux / d, v = uy / d, e = [b[0] - u * 0.36, b[1] - v * 0.36];
      const s = [m, b][knight ? 0 : 1], sd = Math.hypot(s[0] - a[0], s[1] - a[1]) || 1, st = [a[0] + ((s[0] - a[0]) / sd) * 0.3, a[1] + ((s[1] - a[1]) / sd) * 0.3];
      return `<g class="${cls}"><path d="M${st} ${knight ? `L${m} ` : ''}L${e}"/><polygon points="${b[0] - u * 0.04},${b[1] - v * 0.04} ${e[0] - v * 0.24},${e[1] + u * 0.24} ${e[0] + v * 0.24},${e[1] - u * 0.24}"/></g>`;
    };
    let h = '', mark = null;
    if (S.reviewing && S.review && S.review.R) {
      const n = S.view ? S.view.n : S.game.history.length, R = S.review.R, b = n && R.best[n - 1], k = n && R.kind[n - 1];
      const show = b && !['book', 'brilliant', 'great', 'best'].includes(k);
      if (show) h += arrow(b.from, b.to, 'best');
      if (V3.on) V3.hint(...(show ? [b.from, b.to] : []));
      if (n) mark = [S.game.history[n - 1].to, k];
    }
    const T = threatMarks();
    if (T) h += T.map((x) => { const [a, b] = at(x.sq); return `<rect class="threat" x="${a - 0.44}" y="${b - 0.44}" width=".88" height=".88" rx=".16"/>`; }).join('') + T.map((x) => arrow(x.by, x.sq, 'threat')).join('');
    if (S.warned && !S.view) h += arrow(Chess.sqIdx(S.warned.move.slice(0, 2)), Chess.sqIdx(S.warned.move.slice(2, 4)), 'threat');
    if (V3.on && (S.mode !== 'study' || S.reviewing)) V3.study(T ? T.flatMap((x) => [[x.sq, 'threat'], [x.by, 'threat']]) : S.warned && !S.view ? [S.warned.move.slice(0, 2), S.warned.move.slice(2, 4)].map((x) => [Chess.sqIdx(x), 'threat']) : []);
    const M = S.mode === 'study' && !S.reviewing ? AC.marks() : null;
    if (V3.on && S.mode === 'study' && !S.reviewing) V3.study(M ? [...M.sq, ...M.ar.flatMap(([a, b, c]) => [[a, c], [b, c]])] : []);
    else if (M) h += M.sq.map(([sq, cls]) => { const [x, y] = at(sq); return `<rect class="${cls}" x="${x - 0.44}" y="${y - 0.44}" width=".88" height=".88" rx=".16"/>`; }).join('') + M.ar.map(([a, b, cls]) => arrow(a, b, cls)).join('');
    if (!V3.on) { h += S.rings.map((sq) => `<circle cx="${at(sq)[0]}" cy="${at(sq)[1]}" r=".44"/>`).join('') + S.arrows.map(([a, b]) => arrow(a, b, 'mine')).join(''); }
    els.arrows.innerHTML = V3.on ? '' : h;
    if (S.mode !== 'puzzle' && (S.mode !== 'study' || S.reviewing)) badge(mark ? mark[0] : -1, mark && mark[1]);
  }
  const canThreat = () => S.mode !== 'puzzle' && S.mode !== 'study' && (S.mode !== 'online' || !!S.over);
  /** your pieces that can be won right now, and by what: [{ sq, by }], or null when that is switched off */
  function threatMarks() {
    if (!S.threats || !canThreat()) return null;
    const g = shown(), c = humanColor() || g.turn, b = g.board;
    return Coach._.loose(b, c).map((x) => ({ sq: x.sq, by: Coach._.hitters(b, x.sq, other(c)).sort((p, q) => VALUE[b[p][1]] - VALUE[b[q][1]])[0] }));
  }
  function toggleThreats() {
    if (!canThreat()) return;
    S.threats = !S.threats; Sound.select(); renderMarks(); updateUI();
    if (S.threats && !threatMarks().length) toast('None of your pieces can be won right now. This stays on until you tap it again.', { timeout: 3000 });
  }
  /** a round stamp on the corner of a square */
  function badge(sq, kind) {
    const b = els.badge, key = sq < 0 || V3.on || !kind ? '' : sq + kind + S.flipped;
    if (b.dataset.k === key) return;
    b.dataset.k = key; b.className = 'stamp hidden';
    if (!key) return;
    const { r, c } = disp(sq);
    b.style.left = Math.min(94.5, (c + 1) * 12.5) + '%'; b.style.top = Math.max(5.5, r * 12.5) + '%';
    b.innerHTML = kind === 'right' ? I('check') : kind === 'wrong' ? I('x') : Review.KINDS[kind][0];
    void b.offsetWidth; b.className = 'stamp q q-' + kind;
  }

  /* ---------------- planning a move while the other side thinks ---------------- */
  function canPre(color) {
    if (!prefs.premove || S.over || S.view || S.promoting || color !== humanColor() || S.game.turn === color) return false;
    return S.mode === 'ai' || (S.mode === 'online' && S.connected && S.started);
  }
  const canGrab = (color) => canMove(color) || canPre(color);
  /** everywhere this piece could ever go from here, whatever is in the way now */
  function preTargets(sq) {
    const b = S.game.board, code = b[sq], g = new Game('8/8/8/8/8/8/8/8 w - - 0 1');
    g.board[sq] = code; g.turn = code[0];
    const to = new Set(g.pseudo(sq).map((m) => m.to)), c = sq & 7;
    if (code[1] === 'p') { const r = (sq >> 3) + (code[0] === 'w' ? -1 : 1); [c - 1, c + 1].forEach((f) => { if (f >= 0 && f < 8 && r >= 0 && r < 8) to.add(r * 8 + f); }); }
    if (code[1] === 'k') { const w = code[0] === 'w', k = S.game.castle; if (k[w ? 'K' : 'k']) to.add(sq + 2); if (k[w ? 'Q' : 'q']) to.add(sq - 2); }
    return [...to].map((t) => ({ from: sq, to: t, captured: b[t] && b[t][0] !== code[0] ? b[t] : null }));
  }
  function plan(from, to) {
    S.pre = { from, to, code: S.game.board[from] };
    clearSelection(true);
    const pc = pieceAt(from); if (pc) placeEl(pc);
    Sound.select(); buzz(8); renderMarks(); updateStatus();
    if (V3.on) { V3.putBack(from); V3.hint(from, to); }
  }
  function unplan() { if (!S.pre) return false; S.pre = null; if (V3.on) V3.hint(); renderMarks(); updateStatus(); return true; }
  /** the other side has moved: play what you planned, if it is still possible */
  function firePlan(wait) {
    const p = S.pre; if (!p || S.over || S.game.turn !== humanColor()) return;
    setTimeout(() => {
      if (S.pre !== p) return;
      S.pre = null;
      if (S.game.board[p.from] === p.code && canMove(p.code[0]) && S.game.find(p.from, p.to)) tryMove(p.from, p.to, { promo: 'q' });
      else { Sound.illegal(); if (V3.on) V3.hint(); renderMarks(); updateStatus(); }
    }, wait);
  }

  /* ================= FLIP ================= */
  function flip(animate = true) {
    S.flipped = !S.flipped;
    layoutSquares();
    pieces.forEach((p) => placeEl(p, true));
    renderMarks();
    if (V3.on) V3.flip(S.flipped);
    else if (animate && els.wrap.animate && !prefs.reduceFx) {
      els.wrap.animate([
        { transform: 'rotate(-180deg) scale(1)' },
        { transform: 'rotate(-90deg) scale(.88)' },
        { transform: 'rotate(0deg) scale(1)' },
      ], { duration: ms(600), easing: 'cubic-bezier(.65,0,.25,1)' });
    }
    updateCards();
    updateBar();
  }

  /* ================= SELECTION & INPUT ================= */
  function canMove(color) {
    if (S.over || S.promoting || S.view) return false;
    if (S.mode === 'local') return color === S.game.turn;
    if (S.mode === 'puzzle') return color === S.puzzle.my && color === S.game.turn && S.puzzle.state === 'play' && !S.puzzle.busy;
    if (S.mode === 'ai') return !S.thinking && color === S.game.turn && color !== S.ai.color;
    if (S.mode === 'study') return AC.canMove(color);
    return S.connected && S.started && color === S.my && S.game.turn === S.my;
  }

  function select(sq) {
    clearSelection(true);
    S.sel = sq;
    S.legal = canMove(S.game.board[sq][0]) ? S.game.legal(sq) : preTargets(sq);
    const p = pieceAt(sq);
    if (p) p.el.classList.add('lift');
    Sound.select();
    renderMarks();
  }
  function clearSelection(silent) {
    if (S.sel >= 0) { const p = pieceAt(S.sel); if (p) p.el.classList.remove('lift'); }
    S.sel = -1; S.legal = [];
    if (!silent) renderMarks();
  }

  function sqFromPoint(x, y) {
    if (V3.on) return V3.pick(x, y, S.legal.map((m) => m.to), S.sel >= 0 && !drag ? S.game.turn : null);
    const r = els.board.getBoundingClientRect();
    let c = Math.floor(((x - r.left) / r.width) * 8), rr = Math.floor(((y - r.top) / r.height) * 8);
    if (c < 0 || c > 7 || rr < 0 || rr > 7) return -1;
    if (S.flipped) { c = 7 - c; rr = 7 - rr; }
    return rr * 8 + c;
  }

  let drag = null, hoverSq = -1, rightFrom = -1;
  els.board.addEventListener('contextmenu', (e) => e.preventDefault());
  els.board.addEventListener('pointerup', (e) => { // right button: draw an arrow, or a ring when you stay on one square
    if (e.button !== 2 || rightFrom < 0 || V3.on) return;
    const a = rightFrom, b = sqFromPoint(e.clientX, e.clientY); rightFrom = -1;
    if (b < 0) return;
    if (a === b) S.rings = S.rings.includes(a) ? S.rings.filter((x) => x !== a) : [...S.rings, a];
    else { const i = S.arrows.findIndex((x) => x[0] === a && x[1] === b); if (i < 0) S.arrows.push([a, b]); else S.arrows.splice(i, 1); }
    drawOver();
  });
  function setHover(sq) {
    if (hoverSq === sq) return;
    if (hoverSq >= 0) sqEls[hoverSq].classList.remove('hover');
    hoverSq = sq;
    if (sq >= 0) sqEls[sq].classList.add('hover');
  }

  els.board.addEventListener('pointerdown', (e) => {
    if (S.promoting || e.target.closest('#promo')) return;
    if (V3.on && V3.pointerDown(e)) { endDrag(e, true); return; } // second finger or right button: move the camera
    if (e.button === 2) { rightFrom = sqFromPoint(e.clientX, e.clientY); return; }
    if (e.button > 0) return;
    Sound.init();
    if (S.arrows.length || S.rings.length) { S.arrows = []; S.rings = []; drawOver(); }
    if (S.reviewing) { // tap the right half for the next move, the left half to go back
      const b = els.board.getBoundingClientRect(), step = () => { autoPlay(false); stepView(e.clientX > b.left + b.width / 2 ? 1 : -1); };
      if (V3.on) V3.orbitStart(e, step); else step();
      return;
    }
    if (S.view && S.view.demo) { // the teacher is showing a line: right half for the next move, left half to go back
      const b = els.board.getBoundingClientRect(), step = () => AC.step(e.clientX > b.left + b.width / 2 ? 1 : -1);
      if (V3.on) V3.orbitStart(e, step); else step();
      return;
    }
    if (S.view) { // touching the board returns to the live game
      if (V3.on) V3.orbitStart(e, () => setView(Infinity)); else setView(Infinity);
      return;
    }
    const sq = sqFromPoint(e.clientX, e.clientY);
    if (sq < 0) { if (V3.on) V3.orbitStart(e, () => clearSelection()); return; }
    if (S.sel >= 0 && S.legal.some((m) => m.to === sq)) { tryMove(S.sel, sq); return; }
    if (unplan()) return;
    const p = S.game.board[sq];
    if (p && canGrab(p[0])) {
      const again = S.sel === sq;
      if (!again) select(sq);
      const pc = pieceAt(sq);
      if (pc) {
        drag = { sq, pc, x0: e.clientX, y0: e.clientY, active: false, again };
        try { els.board.setPointerCapture(e.pointerId); } catch (err) { /* ignore */ }
      }
    } else if (V3.on) V3.orbitStart(e, () => tapNothing(p)); // dragging from here turns the camera
    else tapNothing(p);
  });
  function tapNothing(p) {
    const me = humanColor();
    if (p && me && !S.over) {
      if (S.mode === 'online' && S.started && !S.connected) nudge('Your opponent is away. You can move once they are back');
      else if (S.mode === 'ai' && S.thinking) nudge(`${S.names[S.ai.color]} is thinking`);
      else if (p[0] === me && S.game.turn !== me && (S.mode !== 'online' || S.started)) nudge('Wait for your opponent’s move');
      else if (p[0] !== me && (S.mode !== 'online' || S.started)) nudge(`You play ${COLOR_NAME[me]}`);
    }
    clearSelection();
  }

  let hoverPiece = null;
  function setHoverPiece(p) {
    if (hoverPiece === p) return;
    if (hoverPiece) hoverPiece.el.classList.remove('hover-lift');
    hoverPiece = p;
    if (p) p.el.classList.add('hover-lift');
    els.board.style.cursor = p ? 'grab' : '';
  }

  els.board.addEventListener('pointermove', (e) => {
    if (!drag) {
      if (e.pointerType !== 'mouse') return;
      if (V3.on && e.buttons) return; // turning the camera
      const sq = sqFromPoint(e.clientX, e.clientY), code = sq >= 0 ? S.game.board[sq] : null;
      if (V3.on) { const own = code && canGrab(code[0]) && sq !== S.sel; V3.hover(own ? sq : -1); els.board.style.cursor = own ? 'grab' : ''; return; }
      setHoverPiece(code && canGrab(code[0]) && sq !== S.sel ? pieceAt(sq) || null : null);
      return;
    }
    if (!drag.active && Math.hypot(e.clientX - drag.x0, e.clientY - drag.y0) < 5) return;
    if (!drag.active) { stopAnim(drag.pc); setHoverPiece(null); drag.lx = e.clientX; drag.tilt = 0; }
    drag.active = true;
    els.board.style.cursor = 'grabbing';
    if (V3.on) {
      V3.drag(drag.sq, e.clientX, e.clientY);
      const t3 = sqFromPoint(e.clientX, e.clientY);
      V3.target(S.legal.some((m) => m.to === t3) ? t3 : -1);
      return;
    }
    const r = els.board.getBoundingClientRect(), size = r.width / 8;
    const c = (e.clientX - r.left) / size - 0.5, rr = (e.clientY - r.top) / size - 0.5;
    drag.pc.el.classList.add('dragging');
    drag.pc.el.style.transform = `translate(${c * 100}%, ${rr * 100}%)`;
    drag.pc.dragFrac = { c, r: rr }; // display coordinates
    // swing like a piece held from the top
    if (!prefs.reduceFx) {
      const vx = e.clientX - drag.lx; drag.lx = e.clientX;
      drag.tilt = Math.max(-22, Math.min(22, drag.tilt * 0.55 + vx * 1.3));
      const mb = drag.pc.el.querySelector('.mb');
      mb.style.transform = `rotate(${drag.tilt.toFixed(1)}deg)`;
      clearTimeout(drag.tt);
      drag.tt = setTimeout(() => { if (drag) { drag.tilt = 0; mb.style.transform = 'rotate(0deg)'; } }, 70);
    }
    const t = sqFromPoint(e.clientX, e.clientY);
    setHover(S.legal.some((m) => m.to === t) ? t : -1);
  });
  els.board.addEventListener('pointerleave', () => { if (!drag) setHoverPiece(null); if (V3.on) V3.hover(-1); });

  const d3Target = (e, cancel) => (cancel ? -1 : sqFromPoint(e.clientX, e.clientY));
  function endDrag(e, cancel) {
    if (!drag) return;
    const t0 = V3.on && d3Target(e, cancel);
    const d = drag; drag = null;
    clearTimeout(d.tt);
    if (V3.on) {
      els.board.style.cursor = '';
      V3.target(-1);
      if (d.active && t0 >= 0 && t0 !== d.sq && S.legal.some((m) => m.to === t0)) tryMove(d.sq, t0, { dragged: true });
      else if (d.active) V3.putBack(d.sq);
      else if (d.again) clearSelection();
      return;
    }
    els.board.style.cursor = '';
    setHover(-1);
    if (d.active) {
      d.pc.el.classList.remove('dragging');
      const t = cancel ? -1 : sqFromPoint(e.clientX, e.clientY);
      if (t >= 0 && t !== d.sq && S.legal.some((m) => m.to === t)) tryMove(d.sq, t, { dragged: true });
      else { placeEl(d.pc); if (t >= 0 && t !== d.sq) Sound.illegal(); }
    } else if (d.again) clearSelection();
  }
  els.board.addEventListener('pointerup', (e) => { if (e.button !== 2) endDrag(e, false); });
  els.board.addEventListener('pointercancel', (e) => endDrag(e, true));

  let nudgeT = 0;
  function nudge(msg) { const now = Date.now(); if (now - nudgeT < 1500) return; nudgeT = now; toast(msg, { timeout: 1600 }); }

  /* ================= MOVES ================= */
  function tryMove(from, to, opts = {}) {
    const code = S.game.board[from];
    if (code && canPre(code[0])) { plan(from, to); return; }
    const m = S.game.find(from, to);
    if (!m) return;
    if (m.promo && !opts.promo) { askPromotion(from, to, m.piece[0], opts); return; }
    const rec = S.game.move(from, to, opts.promo);
    if (!rec) return;
    pressClock(rec.color);
    if (S.mode === 'online') send({ t: 'move', uci: rec.uci, n: S.game.history.length, left: S.clock ? Math.round(S.clock.left[rec.color]) : undefined });
    afterMove(rec, opts);
  }

  function askPromotion(from, to, color, opts) {
    S.promoting = true;
    S.promoFrom = from;
    if (V3.on) V3.hold(from, to);
    const pc = pieceAt(from);
    if (pc) {
      pc.el.classList.remove('dragging');
      stopAnim(pc);
      const { r, c } = disp(to);
      pc.el.style.transform = `translate(${c * 100}%, ${r * 100}%)`;
      pc.dragFrac = { c, r };
    }
    els.promo.innerHTML = '<div class="choices">' + ['q', 'r', 'b', 'n'].map((t) =>
      `<button data-t="${t}" title="${Pieces.NAMES[t]}">${Pieces.svg(color + t)}</button>`).join('') + '</div>';
    els.promo.classList.remove('hidden');
    Sound.pop();
    els.promo.onclick = (e) => {
      const b = e.target.closest('button');
      els.promo.classList.add('hidden');
      S.promoting = false;
      if (b) tryMove(from, to, Object.assign({}, opts, { promo: b.dataset.t, dragged: true }));
      else if (pc) { if (V3.on) V3.putBack(from); placeEl(pc); clearSelection(); }
    };
  }

  function cancelPromotion() {
    if (!S.promoting) return;
    S.promoting = false;
    els.promo.classList.add('hidden');
    if (V3.on) V3.putBack(S.promoFrom);
    pieces.forEach((p) => { p.dragFrac = null; placeEl(p, true); });
  }

  function afterMove(rec, opts = {}) {
    const held = opts.remote && !S.view ? (drag ? drag.sq : S.sel) : -1; // a piece you picked up while the other side was thinking
    clearSelection(true);
    clearHint();
    S.arrows = []; S.rings = [];
    const st = S.mode === 'puzzle' || (S.mode === 'study' && S.study.kind !== 'play') ? { over: false } : S.game.status();
    const mate = st.over && st.reason === 'checkmate';
    chat.talk = null;
    if (S.mode === 'ai' && !st.over) banterMove(rec);
    if (S.view) {
      if (!st.over) { // you are looking back: leave your view alone and just report the move
        S.pre = null;
        updateUI(true);
        Sound.move();
        toast(`${esc(S.names[rec.color])} played ${esc(rec.san)}`, { timeout: 6000, actions: [{ label: 'Back to game', cls: 'primary', fn: () => setView(Infinity) }] });
        return;
      }
      S.view = null;
      syncPieces(null, { instant: true });
    }
    if (V3.on) {
      syncPieces(rec, { dragged: opts.dragged });
      renderMarks();
      updateUI(true);
      if (!st.over) { regrab(held); firePlan(140); }
      if (st.over) endGame(st);
      else if (S.mode === 'puzzle') { if (!opts.show) puzzleStep(rec, V3.estimate(rec)); }
      else if (S.mode === 'study') AC.moved(rec, V3.estimate(rec));
      else if (S.mode === 'ai') (rec.color === S.ai.color ? maybeAI : (d) => guard(rec, d))(Math.min(V3.estimate(rec), S.clock ? Math.max(300, S.clock.left[S.game.turn] / 40) : 1e9));
      else if (S.mode === 'local' && prefs.autoFlip) V3.idle().then(() => setTimeout(() => { if (!S.over && (S.flipped ? 'b' : 'w') !== S.game.turn) flip(true); }, ms(250)));
      return;
    }
    const da = disp(rec.from), db = disp(rec.to);
    const land = moveDur(opts.dragged ? 0.3 : Math.hypot(db.c - da.c, db.r - da.r), opts.dragged, mate);
    const a = center(rec.from), b = center(rec.to);
    if (!opts.dragged) FX.trail(a.x, a.y, b.x, b.y, b.s, land);
    if (mate && !prefs.reduceFx && els.wrap.animate) {
      els.wrap.animate([{ transform: 'scale(1)' }, { transform: 'scale(1.025)' }], { duration: land, easing: 'ease-in', fill: 'forwards' });
    }
    syncPieces(rec, { dragged: opts.dragged, land, slowmo: mate });
    renderMarks();
    updateUI(true);

    if (!st.over) { regrab(held); firePlan(Math.min(land, 160)); }
    setTimeout(() => {
      buzz(rec.check ? [14, 50, 22] : rec.captured ? 20 : 9);
      ripple(rec.to);
      if (mate && els.wrap.animate) {
        els.wrap.getAnimations().forEach((x) => x.cancel());
        els.wrap.animate([{ transform: 'scale(1.035)' }, { transform: 'scale(.985)' }, { transform: 'scale(1)' }], { duration: 420, easing: 'cubic-bezier(.3,1.5,.5,1)' });
      }
      if (rec.check) {
        const kp = pieceAt(S.game.kingSq(S.game.turn));
        const s = kp && kp.el.querySelector('.pc');
        if (s && !mate) { s.classList.remove('wiggle'); void s.offsetWidth; s.classList.add('wiggle'); s.addEventListener('animationend', () => s.classList.remove('wiggle'), { once: true }); }
      }
      if (rec.captured) {
        const c = center(rec.captureSq);
        FX.capture(c.x, c.y, c.s, rec.captured[0]);
        Sound.capture();
        shake(false);
      } else if (rec.castle) {
        Sound.castle();
        FX.castle(b.x, b.y, b.s);
      } else {
        Sound.move();
        FX.land(b.x, b.y, b.s);
      }
      if (rec.promo) { FX.promote(b.x, b.y, b.s); Sound.promote(); }
      if (rec.check) {
        const k = center(S.game.kingSq(S.game.turn));
        setTimeout(() => { FX.check(k.x, k.y, k.s); Sound.check(); }, 90);
      }
    }, land);

    if (st.over) { endGame(st, land + 250); return; }
    if (S.mode === 'puzzle') { if (!opts.show) puzzleStep(rec, land + 60); }
    else if (S.mode === 'study') AC.moved(rec, land + 60);
    else if (S.mode === 'ai') { if (rec.color === S.ai.color) maybeAI(land + 200); else guard(rec, land + 200); }
    else if (S.mode === 'local' && prefs.autoFlip) {
      const bottom = S.flipped ? 'b' : 'w';
      if (bottom !== S.game.turn) setTimeout(() => { if (!S.over && (S.flipped ? 'b' : 'w') !== S.game.turn) flip(true); }, ms(650));
    }
  }

  /** keep hold of a piece picked up before it was your turn */
  function regrab(sq) {
    if (sq < 0) return;
    const p = S.game.board[sq];
    if (!p || !canMove(p[0])) { drag = null; return; }
    S.sel = sq; S.legal = S.game.legal(sq);
    const el = pieceAt(sq); if (el && !drag) el.el.classList.add('lift');
    renderMarks();
  }
  /** a short vibration on phones that can do it */
  function buzz(p) { if (prefs.buzz && navigator.vibrate && compact.matches) { try { navigator.vibrate(p); } catch (e) { /* ignore */ } } }

  function shake(big) {
    if (prefs.reduceFx) return;
    const c = big ? 'bigshake' : 'shake';
    els.wrap.classList.remove('shake', 'bigshake');
    void els.wrap.offsetWidth;
    els.wrap.classList.add(c);
    setTimeout(() => els.wrap.classList.remove(c), 650);
  }

  function canUndo() {
    if (S.promoting || !S.game.history.length) return false;
    if (S.mode === 'local') return true;
    if (S.mode === 'ai') return S.game.history.some((h) => h.color !== S.ai.color);
    return false;
  }

  /* ---------------- look back (only on this screen, the game is not touched) ---------------- */
  /** the game as it was after n half moves */
  function posAt(n) { const g = new Game(S.game.startFen), h = S.game.history; for (let i = 0; i < n; i++) g.moveUci(h[i].uci); return g; }
  function setView(n) {
    if (S.view && S.view.demo) { if (Math.abs(n - S.view.n) === 1) AC.step(n - S.view.n); else AC.endDemo(); return; }
    if (S.mode === 'study') badge(-1);
    const h = S.game.history, from = S.view ? S.view.n : h.length;
    n = Math.max(0, Math.min(h.length, n));
    if (S.promoting || n === from) return;
    clearSelection(true);
    clearHint();
    setHoverPiece(null);
    S.pre = null; S.arrows = []; S.rings = [];
    if (n === h.length) S.view = null;
    else S.view = { n, game: posAt(n) };
    untopple();
    slideTo(n === from + 1 ? h[from] : null); // one step forward plays like the real move
    if (!S.view && S.over && S.over.winner) {
      const k = pieceAt(S.game.kingSq(other(S.over.winner)));
      if (k) k.el.classList.add('toppled');
      if (V3.on) V3.lay(S.game.kingSq(other(S.over.winner)));
    }
    if (!V3.on) Sound.move();
    renderMarks();
    updateUI();
  }
  const untopple = () => pieces.forEach((p) => p.el.classList.remove('toppled', 'victor'));
  function slideTo(rec) {
    let land = 0;
    if (rec) { const a = disp(rec.from), b = disp(rec.to); land = moveDur(Math.hypot(b.c - a.c, b.r - a.r)); }
    syncPieces(rec, { land });
  }
  const stepView = (d) => setView((S.view ? S.view.n : S.game.history.length) + d);

  /* ================= CLOCK ================= */
  const TIMES = ['', '1+0', '3+0', '3+2', '5+0', '10+0', '15+10', '30+0'];
  function parseTc(tc) {
    const m = /^(\d{1,3})\+(\d{1,2})$/.exec(String(tc || ''));
    return m && +m[1] >= 1 && +m[1] <= 180 ? { base: m[1] * 60000, inc: m[2] * 1000 } : null;
  }
  const tcText = (tc) => { const p = parseTc(tc); return p ? `${p.base / 60000} min${p.inc ? ` +${p.inc / 1000}s` : ''}` : ''; };
  function makeClock(tc, left) {
    const p = parseTc(tc);
    if (!p) return null;
    const t = (c) => { const v = left ? +left[c] : p.base; return Number.isFinite(v) ? Math.max(0, Math.min(864e5, v)) : p.base; };
    const l = { w: t('w'), b: t('b') };
    return { tc, base: p.base, inc: p.inc, left: l, mark: { ...l }, log: [], run: null, at: 0, warned: {} };
  }
  function settleClock() {
    const c = S.clock;
    if (c && c.run) { const now = Date.now(); c.left[c.run] -= now - c.at; c.at = now; }
  }
  /** decide whose clock should be ticking right now (called from updateUI) */
  function syncClock() {
    const c = S.clock;
    if (!c) return;
    settleClock();
    // each side's first move is free, and online both players have to be connected
    const go = !S.over && S.game.history.length >= 2 && (S.mode !== 'online' || (S.connected && S.started));
    c.run = go ? S.game.turn : null;
    c.at = Date.now();
  }
  /** `color` just moved. Online, the mover's own device says how much time it has left. */
  function pressClock(color, reported) {
    const c = S.clock;
    if (!c) return;
    settleClock();
    if (Number.isFinite(reported)) c.left[color] = Math.max(0, Math.min(864e5, reported));
    else if (c.run === color) c.left[color] = Math.max(0, c.left[color]) + c.inc;
    c.run = null;
    c.log[S.game.history.length - 1] = c.mark;
    c.mark = { ...c.left };
  }
  const clockState = () => { if (!S.clock) return null; settleClock(); return { tc: S.clock.tc, left: { w: Math.round(S.clock.left.w), b: Math.round(S.clock.left.b) } }; };
  function fmtClock(t) {
    t = Math.max(0, t);
    if (t < 20000) return (Math.floor(t / 100) / 10).toFixed(1);
    const s = Math.ceil(t / 1000);
    return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`;
  }
  function paintClocks() {
    const c = S.clock;
    if (!c) return;
    document.querySelectorAll('.clock').forEach((el) => {
      const k = el.dataset.c, text = fmtClock(c.left[k]);
      if (el.textContent !== text) el.textContent = text;
      el.classList.toggle('run', c.run === k);
      el.classList.toggle('low', c.left[k] < 20000);
    });
  }
  function flagFall(loser) {
    if (S.over) return;
    if (S.clock) { settleClock(); S.clock.left[loser] = 0; }
    const w = other(loser);
    const canMate = S.game.board.some((p) => p && p[0] === w && p[1] !== 'k'); // a bare king cannot win on time
    endGame(canMate ? { over: true, winner: w, result: w === 'w' ? '1-0' : '0-1', reason: 'timeout' }
      : { over: true, winner: null, result: '1/2-1/2', reason: 'timeout against a bare king' });
  }
  setInterval(() => {
    const c = S.clock;
    if (!c || !c.run || S.over) return;
    settleClock();
    const k = c.run, me = humanColor();
    paintClocks();
    if (c.left[k] < 10000 && !c.warned[k] && (!me || me === k)) { c.warned[k] = true; Sound.notify(); }
    // Each device calls its own flag. Only step in for the opponent if theirs has gone silent.
    if (c.left[k] <= (S.mode === 'online' && k !== S.my ? -20000 : 0)) {
      if (S.mode === 'online') send({ t: 'flag', c: k });
      flagFall(k);
    }
  }, 100);

  function undo() {
    if (!canUndo()) return;
    dropWarn();
    S.view = null;
    if (S.mode === 'ai') {
      S.searchId++; S.thinking = false;
      S.game.undo();
      while (S.game.history.length && S.game.turn === S.ai.color) S.game.undo();
    } else S.game.undo();
    if (S.clock) { // give back the time as it was at the start of that turn
      const c = S.clock, n = S.game.history.length;
      if (c.log[n]) { c.left = { ...c.log[n] }; c.mark = { ...c.log[n] }; c.log.length = n; }
      c.run = null; c.warned = {};
    }
    S.over = null; S.review = null; S.reviewing = false; S.pre = null;
    pieces.forEach((p) => p.el.classList.remove('toppled', 'victor'));
    clearSelection(true);
    clearHint();
    syncPieces(null);
    renderMarks();
    updateUI(true);
    Sound.move();
    if (S.mode === 'ai') { banter('undo', 0.6); maybeAI(400); }
  }

  /* ================= GAME LIFECYCLE ================= */
  function newGame(opts = {}) {
    dropWarn();
    S.searchId++; S.thinking = false;
    S.game = new Game(opts.fen);
    S.over = null; S.review = null; S.reviewing = false; S.replay = null; S.pre = null; S.arrows = []; S.rings = []; S.fresh = null;
    S.counted = false;
    if (S.mode !== 'puzzle') { S.puzzle = null; S.rush = null; }
    if (S.mode !== 'study') S.study = null;
    autoPlay(false); badge(-1);
    S.view = null;
    S.clock = makeClock(S.tc);
    S.rematchAsked = false;
    S.renderedMoves = 0;
    clearSelection(true);
    FX.clear();
    if (opts.flipped !== undefined) S.flipped = opts.flipped;
    if (opts.morph) { layoutSquares(); pieces.forEach((p) => placeEl(p, true)); syncPieces(null); renderMarks(); Sound.whoosh(0.22); } // from one puzzle to the next: the pieces slide over
    else rebuildBoard(!opts.quiet);
    updateUI(true);
    stayAwake();
    if (!opts.morph && !opts.quiet) setTimeout(() => Sound.start(), ms(250));
    if (S.mode === 'ai') maybeAI(ms(1300));
  }

  function startLocal() {
    leaveOnline();
    clearChat();
    S.mode = 'local';
    S.tc = prefs.time;
    S.names = { w: 'White', b: 'Black' };
    newGame({ flipped: false });
    closeModal();
  }

  /** fen: start from this position instead (Play from here). Such a game does not count for your stats */
  function startAI(id, side, fen) {
    leaveOnline();
    const again = S.mode === 'ai'; // a rematch keeps the conversation
    if (!again) clearChat();
    S.mode = 'ai';
    S.tc = prefs.time;
    let me = side === 'r' ? (Math.random() < 0.5 ? 'w' : 'b') : side;
    const bot = Faces.bot(id);
    S.ai = { color: other(me), bot: bot.id };
    S.names = { w: 'White', b: 'Black' };
    S.names[me] = myName();
    S.names[S.ai.color] = bot.name;
    newGame({ flipped: me === 'b', fen });
    S.counted = !!fen;
    closeModal();
    toast(`You play ${COLOR_NAME[me]} against ${bot.name} (${bot.rating})${fen ? '. This one is just for practice' : ''}`, { timeout: fen ? 3200 : 2200 });
    if (!again) setTimeout(() => banter('start', 1), 2600);
  }

  function endGame(res, delay = 0) {
    if (S.over) return;
    dropWarn();
    settleClock();
    S.over = res;
    S.searchId++; S.thinking = false;
    S.pre = null;
    cancelPromotion();
    if (S.view) { S.view = null; syncPieces(null, { instant: true }); }
    S.fresh = S.counted || S.mode === 'study' ? [] : Me.game({ mode: S.mode, my: humanColor(), bot: S.mode === 'ai' ? S.ai.bot : null, winner: res.winner, reason: res.reason, result: res.result, names: { ...S.names }, oppAv: S.oppAv, history: S.game.history, startFen: S.game.startFen, board: S.game.board, tc: S.tc });
    S.counted = true; // taking a move back and finishing again does not count twice
    if (S.game.history.length >= 6) runReview();
    clearSelection();
    updateUI(true);
    const party = () => {
      if (S.mode === 'ai') banter(!res.winner ? 'draw' : res.winner === S.ai.color ? 'win' : 'lose', 1);
      if (!res.winner) { FX.confetti([FX.PAL.mint, FX.PAL.sky, FX.PAL.cream, FX.PAL.ink]); Sound.draw(); return; }
      const me = humanColor();
      if (!me || res.winner === me) { FX.confetti(); FX.pops(); Sound.win(); } else Sound.lose();
    };
    if (V3.on) { // the closing scene plays first, then the result
      V3.finale(res).then(() => {
        if (S.over !== res) return;
        party();
        setTimeout(() => { if (S.over === res) showGameOver(res); }, 1500);
      });
      return;
    }
    setTimeout(() => {
      if (S.over !== res) return;
      if (res.winner) {
        const loser = other(res.winner);
        const kSq = S.game.kingSq(loser), kp = pieceAt(kSq), wk = pieceAt(S.game.kingSq(res.winner));
        if (kp) kp.el.classList.add('toppled');
        if (wk) wk.el.classList.add('victor');
        const c = center(kSq);
        if (res.reason === 'checkmate') { FX.explosion(c.x, c.y, c.s, loser); shake(true); }
      }
      party();
      setTimeout(() => { if (S.over === res) showGameOver(res); }, res.winner ? 1300 : 650);
    }, delay);
  }

  function showGameOver(res) { if (S.mode === 'study') { AC.over(); return; } UI.gameOver(res, S.fresh || []); S.fresh = null; }

  /* ================= GAME REVIEW ================= */
  /** Let the engine look over the finished game in the background. The end screen fills in as it goes. */
  function runReview() {
    const g = S.game, V = { state: 'run', p: 0, R: null, at: Me.lastAt(), my: humanColor() };
    S.review = V;
    Review.analyse(g.startFen, g.history.map((h) => h.uci), { alive: () => S.review === V, progress: (p) => { V.p = p; UI.progress(); } }).then((R) => {
      if (S.review !== V) return;
      V.state = 'done'; V.R = R;
      UI.progress(R && S.mode !== 'study' ? Me.reviewed(R, V.my, V.at) : []);
      if (S.reviewing) { updateUI(); renderMarks(); }
    });
  }
  function beginReview() {
    if (!S.over || !S.game.history.length) return;
    if (!S.review) runReview();
    closeModal();
    if (chat.open) openChat(false);
    S.reviewing = true;
    if (S.view && !S.view.n) { updateUI(); renderMarks(); } else setView(0);
  }
  function endReview() {
    autoPlay(false);
    if (!S.reviewing) return;
    S.reviewing = false;
    if (S.mode === 'study') badge(-1);
    if (S.view) setView(Infinity); else { updateUI(); renderMarks(); }
  }
  let autoT = 0;
  function autoPlay(on) {
    clearInterval(autoT); autoT = 0;
    if (on) { if (S.promoting || !S.game.history.length) return; if (!S.view) setView(0); autoT = setInterval(() => { if (!S.view) autoPlay(false); else if (document.hidden) return; else stepView(1); }, Math.max(1100, ms(1300))); }
    document.querySelectorAll('[data-auto]').forEach((b) => { b.innerHTML = I(autoT ? 'pause' : 'play'); });
  }
  /** put an old game from your profile back on the board, finished, and review it */
  function loadGame(rec) {
    leaveOnline(); clearChat();
    S.mode = 'local'; S.tc = rec.tc || '';
    newGame({ flipped: rec.my === 'b', quiet: true });
    S.clock = null;
    for (const u of rec.moves.split(' ')) if (!S.game.moveUci(u)) break;
    S.names = { w: String(rec.names.w), b: String(rec.names.b) };
    const opp = rec.mode === 'ai' ? Faces.bot(rec.bot) : Faces.parse(rec.av);
    S.replay = { my: rec.my }; if (rec.my && opp) S.replay[other(rec.my)] = opp;
    S.over = { over: true, winner: rec.winner || null, result: rec.result, reason: rec.reason };
    runReview(); S.review.at = rec.at; S.review.my = rec.my;
    S.reviewing = true; S.view = { n: 0, game: new Game() };
    closeModal(); syncPieces(null, { instant: true }); renderMarks(); updateUI(true);
  }

  /* ================= PUZZLES ================= */
  /* S.puzzle: which one, the moves that solve it, how far you are. The other side's replies are played by itself. */
  function startPuzzle(p, kind) {
    if (S.mode === 'online') leaveOnline();
    if (kind !== 'rush') S.rush = null;
    const first = S.mode !== 'puzzle';
    if (first) clearChat();
    if (chat.open) openChat(false);
    S.mode = 'puzzle'; S.tc = '';
    S.puzzle = { p, kind, my: p.my, sol: p.m.split(' '), step: 0, miss: 0, hints: 0, state: 'play', busy: false };
    S.names = { w: 'Marlow', b: 'Marlow' }; S.names[p.my] = myName();
    newGame({ fen: p.f, flipped: p.my === 'b', morph: !first });
    closeModal();
  }
  function startRush() {
    const list = Puzzles.rush();
    S.rush = { until: Date.now() + 180000, score: 0, miss: 0, list };
    startPuzzle(list.shift(), 'rush');
  }
  function endRush() {
    const r = S.rush; if (!r) return;
    S.rush = null;
    S.puzzle.state = 'over'; S.puzzle.kind = 'path';
    updateUI();
    if (r.score) { FX.confetti(); Sound.win(); } else Sound.lose();
    UI.rushOver(r.score, Me.rush(r.score));
  }
  function nextPuzzle() {
    if (S.rush) { const p = S.rush.list.shift(); if (p) startPuzzle(p, 'rush'); else endRush(); return; }
    startPuzzle(Puzzles.next(Me.data.pz.done, S.puzzle.p.id), 'path');
  }
  setInterval(() => { if (S.rush) { if (Date.now() >= S.rush.until) endRush(); else updateStatus(); } }, 250);
  /** your move in a puzzle has landed: right or wrong? */
  function puzzleStep(rec, wait) {
    const z = S.puzzle;
    if (!z || z.state !== 'play' || rec.color !== z.my) return;
    const same = () => S.puzzle === z, mate = S.game.status().reason === 'checkmate', right = mate || rec.uci === z.sol[z.step];
    z.busy = true;
    setTimeout(() => {
      if (!same()) return;
      badge(rec.to, right ? 'right' : 'wrong');
      if (!right) {
        z.miss++; Sound.illegal(); buzz([30, 40, 30]); shake(false);
        if (S.rush) { S.rush.miss++; updateUI(true); setTimeout(() => { if (same()) { if (S.rush && S.rush.miss >= 3) endRush(); else nextPuzzle(); } }, 900); return; }
        z.state = 'wrong'; updateUI(true);
        setTimeout(() => { if (!same()) return; z.state = 'play'; z.busy = false; S.game.undo(); badge(-1); syncPieces(null); renderMarks(); updateUI(true); }, 900);
        return;
      }
      z.step++;
      if (mate || z.step >= z.sol.length) { solvedPuzzle(); return; }
      Sound.blip(true);
      setTimeout(() => { if (same()) reply(); }, 420);
    }, wait);
  }
  function reply() {
    const z = S.puzzle, r = S.game.moveUci(z.sol[z.step++]);
    badge(-1); z.busy = false;
    if (r) afterMove(r, { remote: true });
  }
  function solvedPuzzle() {
    const z = S.puzzle, c = center(S.game.kingSq(z.my)), clean = !z.shown;
    z.state = z.shown ? 'shown' : 'done';
    if (S.rush) S.rush.score++;
    Sound.promote(); buzz(25);
    if (clean) { FX.pow(c.x, c.y, c.s, [FX.PAL.mint, FX.PAL.butter, FX.PAL.sky]); if (z.kind === 'daily') FX.confetti(); }
    const got = clean ? Me.solved(z.p.id, z.kind) : [];
    got.forEach((b) => toast(`New badge: <b>${b[1]}</b>`, { timeout: 3500 }));
    updateUI(true);
    if (S.rush) setTimeout(() => { if (S.puzzle === z) nextPuzzle(); }, 650);
  }
  function puzzleHint() {
    const z = S.puzzle; if (z.state !== 'play' || z.busy) return;
    const u = z.sol[z.step], a = Chess.sqIdx(u.slice(0, 2)), b = Chess.sqIdx(u.slice(2, 4));
    z.hints++;
    clearHint();
    sqEls[a].classList.add('hint'); if (z.hints > 1) sqEls[b].classList.add('hint');
    if (V3.on) V3.hint(a, z.hints > 1 ? b : a);
    Sound.pop(); hintTimer = setTimeout(clearHint, 2600);
  }
  /** play the rest of the answer */
  function showSolution() {
    const z = S.puzzle; if (z.state !== 'play' || z.busy) return;
    z.shown = z.busy = true; updateUI();
    const go = () => {
      if (S.puzzle !== z) return;
      const r = S.game.moveUci(z.sol[z.step++]); if (!r) return;
      afterMove(r, { remote: true, show: true });
      if (z.step < z.sol.length) setTimeout(go, V3.on ? V3.estimate(r) + 500 : ms(900)); else setTimeout(() => { if (S.puzzle === z) { z.state = 'shown'; updateUI(true); } }, ms(700));
    };
    go();
  }

  function resign() {
    if (S.over) return;
    const loser = humanColor() || S.game.turn;
    const text = S.mode === 'local' ? `${COLOR_NAME[loser]} resigns and ${COLOR_NAME[other(loser)]} wins.` : 'Your opponent wins this game.';
    confirmBox('Resign this game?', text, 'Resign', () => {
      if (S.mode === 'online') send({ t: 'resign' });
      const w = other(loser);
      endGame({ over: true, winner: w, result: w === 'w' ? '1-0' : '0-1', reason: 'resignation' });
    });
  }

  function offerDraw() {
    if (S.over) return;
    if (S.mode === 'local') {
      confirmBox('Agree to a draw?', 'Both players agree to end the game as a draw.', 'Draw', () =>
        endGame({ over: true, winner: null, result: '1/2-1/2', reason: 'agreement' }));
      return;
    }
    if (S.mode !== 'online' || !S.connected) return;
    send({ t: 'draw?' });
    toast('Draw offered', { timeout: 2200 });
  }

  function newGameButton(fromGameOver) {
    if (S.mode === 'study') { endReview(); AC.leave(); return; }
    if (S.mode === 'puzzle') { if (S.rush) endRush(); else if (S.puzzle.state === 'play') showSolution(); else nextPuzzle(); return; }
    if (S.mode === 'online') {
      if (!S.connected) { toast('Your opponent is not connected'); return; }
      if (!S.over && S.game.history.length && !fromGameOver) confirmBox('Start a new game?', 'This asks your opponent for a fresh game. Colours swap.', 'Ask', askRematch);
      else askRematch();
      return;
    }
    const restart = () => {
      if (S.mode === 'ai' && fromGameOver) startAI(S.ai.bot, other(S.ai.color));
      else if (S.mode === 'ai') openAISetup();
      else newGame({ flipped: false });
    };
    if (!S.over && S.game.history.length > 1 && !fromGameOver) confirmBox('Start a new game?', 'The current game will be lost.', 'New game', restart);
    else restart();
  }

  /* ================= UI ================= */
  function updateUI(flash) {
    syncClock();
    saveRoom(); saveSolo();
    if (inProgress() || S.mode === 'study') armBack();
    updateCards();
    updateStatus(flash);
    updateMoves();
    updateBar();
    const m = S.mode, z = S.puzzle, pz = m === 'puzzle', st = m === 'study', solved = pz && ['done', 'shown', 'over'].includes(z.state);
    document.body.classList.toggle('puzzling', pz || st); document.body.classList.toggle('reviewing', S.reviewing); document.body.classList.toggle('studying', st && !S.reviewing);
    $('btnUndo').classList.toggle('hidden', m === 'online' || pz || st || !!S.replay || S.reviewing);
    $('btnReview').classList.toggle('hidden', pz || !S.over || S.reviewing || S.game.history.length < 6);
    $('btnUndo').disabled = !canUndo();
    const plies = S.game.history.length, at = S.view ? S.view.n : plies;
    $('btnLook').classList.toggle('hidden', m !== 'online' && !(noList.matches && (m === 'ai' || m === 'local'))); // the only way back where there is no move list
    $('btnLook').disabled = $('btnPrev').disabled = $('btnFirst').disabled = !at;
    $('btnNext').disabled = $('btnLast').disabled = !S.view;
    $('btnThreat').classList.toggle('hidden', !canThreat());
    $('btnThreat').classList.toggle('on', S.threats);
    const back = S.view || S.reviewing;
    document.querySelectorAll('[data-live]').forEach((b) => { b.textContent = S.reviewing ? 'Done' : 'Back to game'; });
    document.querySelectorAll('[data-auto]').forEach((b) => { b.disabled = !plies; });
    $('reviewBar').querySelector('[data-auto]').classList.toggle('hidden', !S.reviewing);
    const canTry = back && (m !== 'online' || !!S.over) && !(pz && !solved) && !st && !shown().status().over;
    document.querySelectorAll('[data-try]').forEach((b) => b.classList.toggle('hidden', !canTry));
    if (S.view) showMove(); // that button takes some room from the list
    $('btnLive').classList.toggle('hidden', !back);
    $('reviewBar').classList.toggle('hidden', !back);
    els.wrap.classList.toggle('viewing', !!S.view && !S.reviewing);
    if (back) $('reviewText').textContent = at ? `${Math.ceil(at / 2)}${at % 2 ? '.' : '…'} ${shown().history[at - 1].san}` : 'Start position';
    $('btnHint').classList.toggle('hidden', m === 'online' || !!S.over);
    $('btnHint').classList.toggle('go', solved);
    part($('btnHint'), 'span', solved ? 'n' : 'h', solved ? 'Next' : 'Hint');
    $('btnHint').disabled = pz ? !!S.rush || (!solved && (z.busy || z.state !== 'play')) : !!S.over || !!S.view || S.thinking || S.hinting || (m === 'ai' && S.game.turn === S.ai.color);
    $('btnDraw').classList.toggle('hidden', m === 'ai' || pz || st || !!S.replay);
    $('btnResign').classList.toggle('hidden', pz || !!S.over);
    $('btnDraw').disabled = !!S.over || (m === 'online' && !S.connected);
    $('btnResign').disabled = !!S.over || (m === 'online' && !S.started);
    const next = pz ? (S.rush ? 'End the rush' : solved ? 'Next puzzle' : 'Show the answer') : st ? 'Back to the academy' : '';
    const icon = st ? 'back' : !pz ? (m === 'online' ? 'refresh' : 'plus') : S.rush ? 'x' : solved ? 'arrow' : 'eye';
    ['btnNew', 'btnNew2'].forEach((id) => part($(id), '.ib', icon, I(icon)));
    $('btnNew').querySelector('span').textContent = next || (m === 'online' ? 'Rematch / new game' : 'New game');
    $('btnNew2').querySelector('span').textContent = next || (m === 'online' ? 'Rematch' : 'New game');
    paintChat();
    if (st) AC.paint();
  }

  function capturedBy(color) {
    return S.game.history.filter((h) => h.color === color && h.captured).map((h) => h.captured)
      .sort((x, y) => VALUE[y[1]] - VALUE[x[1]]);
  }

  /** how the character next to the board feels about the game */
  function moodOf(c) {
    if (S.mode === 'study' && c !== S.study.my && S.study.my) return AC.mood();
    if (S.over) return !S.over.winner ? 'calm' : S.over.winner === c ? 'happy' : 'sad';
    if (S.mode === 'puzzle') { const st = S.puzzle.state; return c === S.puzzle.my ? (st === 'done' ? 'happy' : st === 'wrong' ? 'sad' : 'calm') : st === 'done' ? 'shock' : st === 'wrong' ? 'smug' : 'think'; }
    if (S.mode === 'ai' && c === S.ai.color && S.thinking) return 'think';
    const h = S.game.history, l = h[h.length - 1], big = l && l.captured && VALUE[l.captured[1]] >= 3;
    if (S.game.turn === c && S.game.inCheck()) return 'shock';
    if (big) return l.color === c ? 'happy' : 'angry';
    const m = S.game.material(), adv = m[c] - m[other(c)];
    return adv >= 5 ? 'smug' : adv <= -5 ? 'sad' : 'calm';
  }
  /** change only what is different, so running animations are not restarted */
  function part(el, sel, key, html) { const n = el.querySelector(sel); if (n.dataset.k !== key) { n.dataset.k = key; n.innerHTML = typeof html === 'function' ? html() : html; } return n; }

  function paintCard(el, color) {
    const me = humanColor(), isAI = S.mode === 'ai' && color === S.ai.color, ch = faceOf(color), mood = moodOf(color), z = S.puzzle;
    if (!el.firstChild) el.innerHTML = '<div class="avatar"><span></span><i></i></div><div class="pinfo"><div class="pname"></div><div class="captured"></div></div><div class="turn"></div><div class="clock hidden"></div>';
    let meta = '';
    if (S.mode === 'ai') meta = isAI ? `(${ch.rating})` : 'You';
    if (S.mode === 'online') meta = color === S.my ? 'You' : 'Opponent';
    if (S.mode === 'puzzle') meta = color === z.my ? 'You' : 'Keeper of the puzzles';
    if (S.mode === 'study' && me) meta = color === me ? 'You' : 'Your teacher';
    const caps = S.mode === 'puzzle' ? [] : capturedBy(color), mat = S.game.material(), adv = S.mode === 'puzzle' ? 0 : mat[color] - mat[other(color)];
    const active = !S.over && S.game.turn === color && (S.mode !== 'online' || S.started) && !(S.mode === 'puzzle' && z.state !== 'play');
    let pill = COLOR_NAME[color];
    if (active) pill = isAI && S.thinking ? 'Thinking<span class="dots"></span>' : (me && color === me ? 'Your move' : (S.mode === 'online' && color !== me ? 'Their move' : 'To move'));
    part(el, '.avatar > span', Faces.code(ch) + (ch.id || '') + mood, () => Faces.svg(ch, mood));
    el.firstChild.style.background = Faces.pastel(ch); el.firstChild.querySelector('i').className = color;
    part(el, '.pname', S.names[color] + meta, `<span>${esc(S.names[color])}</span>${meta ? `<small>${meta}</small>` : ''}`);
    part(el, '.captured', caps.join() + adv, caps.map((c) => Pieces.svg(c)).join('') + (adv > 0 ? `<span class="adv">+${adv}</span>` : ''));
    part(el, '.turn', pill, pill);
    const clock = el.querySelector('.clock');
    clock.classList.toggle('hidden', !S.clock); clock.dataset.c = color;
    el.classList.toggle('active', active);
  }

  function updateCards() {
    const bottom = S.flipped ? 'b' : 'w';
    paintCard(els.cardTop, other(bottom));
    paintCard(els.cardBottom, bottom);
    paintClocks();
    updateCast();
  }

  /* On wide screens whoever you are playing stands next to the board. */
  const wide = window.matchMedia('(min-width: 1440px) and (min-height: 561px), (min-width: 1240px) and (min-height: 561px) and (max-height: 780px)');
  const castColor = () => (S.mode === 'local' && !S.replay ? S.game.turn : other(humanColor() || (S.replay && S.replay.my) || 'w'));
  function updateCast() {
    if (!wide.matches) return;
    const el = els.cast, c = castColor(), study = S.mode === 'study', ch = study ? AC.face : faceOf(c), mood = study ? AC.mood() : moodOf(c), name = study ? ch.name : S.names[c], op = S.mode !== 'puzzle' && S.game.startFen === Chess.START && Review.opening(S.game.history.map((h) => h.san));
    if (!el.firstChild) el.innerHTML = '<div class="cast-card"><div class="cast-say"></div><div class="cast-face"></div><div class="cast-txt"></div></div><div class="card cast-note"></div>';
    el.firstChild.style.background = Faces.pastel(ch);
    const r = S.mode === 'ai' && Me.data.bots[S.ai.bot];
    const sub = S.mode === 'ai' || study ? ch.tag : S.mode === 'puzzle' ? 'Guards the puzzles and hopes you miss one.' : S.mode === 'online' ? (S.connected ? 'Your opponent' : 'Away for now') : S.over ? 'Good game.' : 'It’s your turn.';
    part(el, '.cast-face', Faces.code(ch) + (ch.id || '') + mood, () => Faces.svg(ch, mood, 'full'));
    part(el, '.cast-txt', name + sub + (r ? r.w + '-' + r.l : ''), `<b>${esc(name)}${S.mode === 'ai' ? ` <small>${ch.rating}</small>` : ''}</b><span>${sub}</span>${r ? `<em>You ${r.w}, ${esc(S.names[c])} ${r.l}</em>` : ''}`);
    const z = Me.data.pz, note = S.mode === 'puzzle' ? ['Solved so far', `${z.done.length} of ${Puzzles.ALL.length}`] : ['Opening', op ? op.name : S.game.history.length ? 'Off the map' : 'Make a move'];
    part(el, '.cast-note', note.join(), `<small>${note[0]}</small><b>${note[1]}</b>`);
  }
  wide.addEventListener('change', updateCast);
  // the characters look at your pointer
  let lookT = 0;
  window.addEventListener('pointermove', (e) => {
    if (lookT || e.pointerType !== 'mouse' || prefs.reduceFx) return;
    lookT = requestAnimationFrame(() => {
      lookT = 0;
      document.querySelectorAll('.cast-face, .pick .p-face, .h-ai .line-up > span, .m-face, .r-face').forEach((f) => {
        const b = f.getBoundingClientRect(); if (!b.width) return;
        const dx = e.clientX - b.left - b.width / 2, dy = e.clientY - b.top - b.height * 0.4, d = Math.hypot(dx, dy) || 1, k = Math.min(1, d / 160) * 1.7;
        f.style.setProperty('--px', ((dx / d) * k).toFixed(2) + 'px'); f.style.setProperty('--py', ((dy / d) * k).toFixed(2) + 'px');
      });
    });
  });

  function updateStatus(flash) {
    let text, sub, check = false, html = false, tone = '';
    const turn = S.game.turn, me = humanColor(), z = S.puzzle;
    const chip = (cls, t) => { els.chip.className = 'eyebrow ' + cls; els.chip.textContent = t; };
    if (S.mode === 'ai') chip('ai', `Against ${S.names[S.ai.color]}`);
    else if (S.mode === 'online') chip('online', S.linkKind === 'manual' ? 'Online · direct link' : `Online · room ${S.code || ''}`);
    else if (S.mode === 'puzzle') chip('pz', z.kind === 'daily' ? 'Daily puzzle' : S.rush ? 'Rush' : `Puzzle ${z.p.n0} of ${Puzzles.ALL.length}`);
    else chip('local', S.replay ? 'Replay' : S.mode === 'study' ? 'Academy' : 'Pass & play');
    if (S.reviewing) chip('ai', 'Game review');

    const op = () => { const o = S.game.startFen === Chess.START && S.game.history.length > 1 && Review.opening(S.game.history.map((h) => h.san)); return o && !wide.matches ? ` ${o.name}.` : ''; };
    if (S.reviewing) {
      const R = S.review && S.review.R, n = S.view ? S.view.n : S.game.history.length, rec = S.game.history[n - 1];
      if (!R) { text = 'Looking over every move'; sub = 'This takes a few seconds.'; }
      else if (!n) { text = R.opening ? R.opening.name : 'Game review'; sub = `Accuracy: White ${R.acc.w === null ? '–' : R.acc.w + '%'}, Black ${R.acc.b === null ? '–' : R.acc.b + '%'}. Step through with the arrows.`; }
      else { const k = R.kind[n - 1], b = R.best[n - 1]; text = `${rec.san}: ${Review.KINDS[k][1].toLowerCase()}`; tone = k; sub = `${b && !['book', 'brilliant', 'great', 'best'].includes(k) ? `Better was ${b.san}. ` : ''}${Review.isMate(R.ev[n]) ? (S.view ? 'Forced mate' : 'Checkmate') : `Score ${Review.cpText(R.ev[n])}`}.`; }
    } else if (S.view) {
      text = 'Looking back';
      sub = S.mode === 'online' ? 'Only you see this. The game is still going.' : 'Tap the board to return to the game.';
      if (S.mode === 'online' && S.over) sub = 'Only you see this.';
    } else if (S.mode === 'puzzle') {
      const left = S.rush ? Math.max(0, S.rush.until - Date.now()) : 0;
      text = { done: 'Solved!', shown: 'That was the answer', wrong: 'Not that one', over: 'Time’s up' }[z.state] || (z.step ? 'Good. Keep going' : z.p.mate ? `Mate in ${z.p.n}` : 'Find the winning move');
      if (z.state === 'done') tone = 'best'; if (z.state === 'wrong') tone = 'blunder';
      sub = S.rush ? `${fmtClock(left)} left. Solved ${S.rush.score}, mistakes ${S.rush.miss} of 3.` : z.state === 'done' ? (z.miss || z.hints ? 'Took a few looks, but you got there.' : 'First try!') : z.state === 'wrong' ? 'Look again: checks and captures first.' : `${COLOR_NAME[z.my]} to play.`;
    } else if (S.over) {
      if (S.over.winner) text = me ? (S.over.winner === me ? 'You won' : 'You lost') : `${COLOR_NAME[S.over.winner]} wins`;
      else text = 'Draw';
      sub = `By ${S.over.reason}.`;
    } else {
      check = S.game.inCheck();
      const away = S.mode === 'online' && S.started && !S.connected;
      if (S.mode === 'online' && !S.started) text = 'Waiting for opponent';
      else if (away) { text = S.isHost ? 'Opponent is away' : 'Reconnecting'; check = false; }
      else if (S.mode === 'ai' && S.thinking) { text = 'Thinking<span class="dots"></span>'; html = true; }
      else if (me) text = turn === me ? (check ? 'Check! Your move' : 'Your move') : (check ? 'Check!' : 'Their move');
      else text = (check ? 'Check! ' : '') + `${COLOR_NAME[turn]} to move`;
      if (S.warned) { text = 'Are you sure?'; check = false; sub = `The red ${V3.on ? 'squares show' : 'arrow shows'} the answer to that move.`; }
      else if (S.pre) sub = 'Next move planned. Tap the board to cancel it.';
      else if (S.mode === 'ai') sub = `You play ${COLOR_NAME[me]}.${op()}`;
      else if (away) sub = (S.code ? (S.isHost ? `They can rejoin with code ${S.code}.` : 'Your game is saved.') : 'The direct link dropped.') + (S.clock ? ' Clocks are paused.' : '');
      else if (S.mode === 'online') sub = `You are ${COLOR_NAME[S.my]}.${op()}`;
      else sub = op().trim() || 'Two players on this device.';
    }
    if (els.status.dataset.t !== text) {
      els.status.dataset.t = text;
      if (html) els.status.innerHTML = text; else els.status.textContent = text;
      if (flash || S.reviewing) { els.status.classList.remove('pop'); void els.status.offsetWidth; els.status.classList.add('pop'); }
    }
    els.status.dataset.tone = tone;
    els.status.classList.toggle('check', check && !S.over);
    if (els.sub.textContent !== sub) els.sub.textContent = sub;
  }

  function updateMoves() {
    const h = S.game.history, R = S.reviewing && S.review && S.review.R, at = S.view ? S.view.n : h.length;
    const g = $('graph');
    g.classList.toggle('hidden', !S.reviewing);
    if (S.reviewing) g.innerHTML = R ? Review.graph(R, at) : '<div class="g-wait"><div class="spinner"></div></div>';
    els.moveCount.textContent = h.length ? `${Math.ceil(h.length / 2)}` : '';
    if (!h.length) { els.moves.innerHTML = `<div class="empty">${S.mode === 'puzzle' ? 'Your answer shows up here.' : `No moves yet. ${COLOR_NAME[S.game.turn]} starts.`}</div>`; S.renderedMoves = 0; return; }
    const off = / b /.test(S.game.startFen) ? 1 : 0; // a puzzle can start with Black
    let html = '';
    for (let i = 0; i < h.length + off; i += 2) {
      html += `<div class="move-row"><div class="num">${i / 2 + 1}</div>`;
      for (const j of [i - off, i + 1 - off]) {
        if (j < 0) { html += '<div class="mv">…</div>'; continue; }
        if (j >= h.length) { html += '<div></div>'; continue; }
        const cls = ['mv'], k = R && R.kind[j];
        if (j === at - 1) cls.push('cur');
        if (j >= S.renderedMoves) cls.push('new');
        html += `<div class="${cls.join(' ')}" data-n="${j + 1}">${esc(h[j].san)}${k && !['good', 'book'].includes(k) ? `<i class="q q-${k}">${Review.KINDS[k][0]}</i>` : ''}</div>`;
      }
      html += '</div>';
    }
    const keep = els.moves.scrollTop;
    els.moves.innerHTML = html;
    S.renderedMoves = h.length;
    if (!S.view) { els.moves.scrollTop = els.moves.scrollHeight; els.moves.scrollLeft = els.moves.scrollWidth; return; }
    els.moves.scrollTop = keep;
    showMove();
  }
  /** scrolls the list to the move you are looking at */
  function showMove() {
    const cur = els.moves.querySelector('.cur');
    if (!cur) { els.moves.scrollTop = els.moves.scrollLeft = 0; return; }
    if (els.side.classList.contains('strip')) { els.moves.scrollLeft = cur.offsetLeft - els.moves.clientWidth / 2; return; }
    const a = cur.getBoundingClientRect(), b = els.moves.getBoundingClientRect();
    if (a.top < b.top) els.moves.scrollTop -= b.top - a.top + 6;
    else if (a.bottom > b.bottom) els.moves.scrollTop += a.bottom - b.bottom + 10;
  }

  /* ---------------- toasts & modals ---------------- */
  function toast(msg, { actions = [], timeout = 3200 } = {}) {
    const t = document.createElement('div');
    t.className = 'toast' + (actions.length ? '' : ' plain');
    t.innerHTML = `<span>${msg}</span>`;
    let done = false;
    const close = () => { if (done) return; done = true; t.classList.add('out'); setTimeout(() => t.remove(), 260); };
    actions.forEach((a) => {
      const b = document.createElement('button');
      b.className = a.cls || '';
      b.textContent = a.label;
      b.onclick = () => { close(); a.fn(); };
      t.appendChild(b);
    });
    els.toasts.appendChild(t);
    if (timeout) setTimeout(close, timeout);
    return close;
  }

  let modalLocked = false, modalOnClose = null, modalAbort = new AbortController();
  function showModal(html, onMount, opts = {}) {
    if (modalOnClose) { const f = modalOnClose; modalOnClose = null; f(); }
    modalAbort.abort(); modalAbort = new AbortController();
    els.modalBox.className = 'modal' + (opts.narrow ? ' narrow' : '') + (opts.cls ? ' ' + opts.cls : '');
    els.modalBox.innerHTML = `${opts.locked ? '' : '<i class="grab"></i>'}${html}`;
    els.modalBox.scrollTop = 0;
    els.modal.classList.remove('hidden');
    els.modalBox.style.animation = 'none'; void els.modalBox.offsetWidth; els.modalBox.style.animation = '';
    modalLocked = !!opts.locked;
    modalOnClose = opts.onClose || null;
    els.modalBox.querySelectorAll('[data-close]').forEach((b) => { b.onclick = closeModal; });
    if (onMount) onMount();
  }
  function closeModal() {
    els.modal.classList.add('hidden');
    els.modalBox.innerHTML = '';
    if (modalOnClose) { const f = modalOnClose; modalOnClose = null; f(); }
  }
  els.modal.addEventListener('pointerdown', (e) => {
    if (e.target === els.modal && !modalLocked) { closeModal(); return; }
    if (!e.target.classList.contains('grab')) return;
    // on phones a pop-up is a sheet: pull it down to close it
    const y0 = e.clientY, box = els.modalBox; let d = 0;
    const move = (m) => { d = Math.max(0, m.clientY - y0); box.style.transform = `translateY(${d}px)`; };
    const up = () => { window.removeEventListener('pointermove', move); window.removeEventListener('pointerup', up); window.removeEventListener('pointercancel', up); box.style.transform = ''; if (d > 90) closeModal(); };
    window.addEventListener('pointermove', move); window.addEventListener('pointerup', up); window.addEventListener('pointercancel', up);
  });

  const head = (title, text, close = true) =>
    `<div class="m-head"><div><h2>${title}</h2>${text ? `<p>${text}</p>` : ''}</div>${close ? `<button class="m-close" data-close title="Close">${I('x')}</button>` : ''}</div>`;

  /* ---------------- leaving a game ---------------- */
  function inProgress() {
    if (S.over || S.mode === 'puzzle') return false;
    if (S.mode === 'study') return AC.busyGame;
    return S.mode === 'online' ? S.started : !!S.room || S.game.history.length > 0;
  }
  /** Back to an empty table, so the game you left no longer counts as being in progress. */
  function clearGame() {
    clearChat(); dropWarn();
    S.searchId++; S.thinking = false;
    cancelPromotion();
    if (AC) AC.hush();
    S.study = null; badge(-1);
    S.mode = 'local'; S.names = { w: 'White', b: 'Black' };
    S.review = null; S.reviewing = false; S.replay = null; S.puzzle = null; S.rush = null; S.pre = null; autoPlay(false);
    S.game = new Game(); S.over = null; S.view = null; S.tc = ''; S.clock = null;
    S.sel = -1; S.legal = []; S.renderedMoves = 0; S.flipped = false;
    rebuildBoard(false);
    updateUI();
  }
  /** Run fn, asking first if that would end or disconnect a game. */
  function leaveThen(go) {
    const fn = () => { if (S.mode === 'online') leaveOnline(); else clearGame(); go(); };
    if (S.mode === 'online' && (S.connected || inProgress())) {
      confirmBox('Leave the online game?', S.over || !S.code ? 'You will disconnect from your opponent.'
        : 'You will disconnect from your opponent. You can come back with “Rejoin” in the menu.', 'Leave', fn, 'Stay');
    } else if (inProgress() && S.mode === 'study') confirmBox('Leave this game?', 'A game with the teacher is not saved.', 'Leave', fn, 'Stay');
    else if (inProgress()) confirmBox('Leave this game?', 'It is saved. You can continue it from the menu until you start another one.', 'Leave', fn, 'Stay');
    else go();
  }
  // The phone's back button must not throw you out of a game: keep one history entry to catch it.
  let backArmed = !!(history.state && history.state.chessArena);
  function armBack() {
    if (backArmed) return;
    try { history.pushState({ chessArena: 1 }, ''); backArmed = true; } catch (e) { /* ignore */ }
  }
  window.addEventListener('popstate', () => {
    if (!backArmed) return;
    backArmed = false;
    if (S.mode === 'study' && !inProgress()) { // out of a lesson step by step: line shown, course page, home
      armBack();
      if (S.reviewing) endReview(); else if (S.view && S.view.demo) AC.endDemo();
      else if (els.modal.classList.contains('hidden')) AC.leave(); else { clearGame(); openLobby(); }
      return;
    }
    if (!inProgress()) { history.back(); return; }
    armBack();
    if (chat.open && compact.matches) { openChat(false); return; }
    if (!modalLocked && !els.modal.classList.contains('hidden')) { closeModal(); return; }
    if (modalLocked && !els.modal.classList.contains('hidden')) return;
    leaveThen(openLobby);
  });

  function confirmBox(title, text, okLabel, fn, noLabel = 'Cancel') {
    showModal(`${head(title, text, false)}<div class="row"><button class="btn" id="cNo">${noLabel}</button><button class="btn dark" id="cYes">${okLabel}</button></div>`, () => {
      $('cNo').onclick = closeModal;
      $('cYes').onclick = () => { closeModal(); fn(); };
    }, { narrow: true });
  }

  function copyText(text, label) {
    const ok = () => toast(`${label || 'Copied'}`, { timeout: 1400 });
    if (navigator.clipboard && window.isSecureContext) navigator.clipboard.writeText(text).then(ok, () => fallbackCopy(text, ok));
    else fallbackCopy(text, ok);
  }
  function fallbackCopy(text, ok) {
    const ta = document.createElement('textarea');
    ta.value = text; ta.style.position = 'fixed'; ta.style.opacity = '0';
    document.body.appendChild(ta); ta.select();
    try { document.execCommand('copy'); ok(); } catch (e) { toast('Copy failed. Select and copy it manually.'); }
    ta.remove();
  }

  /* ================= MENUS ================= */
  function nameField() {
    return `<div class="label">Your name</div><input id="nameIn" class="field" maxlength="16" placeholder="What should we call you?" value="${esc(prefs.name)}" autocomplete="off">`;
  }
  function bindName() {
    const n = $('nameIn');
    if (n) n.oninput = () => { prefs.name = n.value.trim().slice(0, 16); savePrefs(); };
  }

  function openLobby() { UI.home(); }

  function sidesPicker(id, value) {
    const opt = (v, label, art) => `<button class="side-opt ${value === v ? 'on' : ''}" data-v="${v}">${art}<span>${label}</span></button>`;
    const both = `<div class="duo">${Pieces.svg('wk')}${Pieces.svg('bk')}</div>`;
    return `<div class="sides" id="${id}">${opt('w', 'White', Pieces.svg('wk'))}${opt('r', 'Random', both)}${opt('b', 'Black', Pieces.svg('bk'))}</div>`;
  }
  function bindPicker(id, onPick) {
    const el = $(id);
    el.onclick = (e) => {
      const b = e.target.closest('button'); if (!b) return;
      el.querySelectorAll('button').forEach((x) => x.classList.toggle('on', x === b));
      Sound.select();
      onPick(b.dataset.v);
    };
  }

  function timePicker(id) {
    if (!TIMES.includes(prefs.time)) prefs.time = '';
    return `<div class="label">Timer (each player)</div><div class="times" id="${id}">${TIMES.map((t) => {
      const p = parseTc(t);
      return `<button class="${t === prefs.time ? 'on' : ''}" data-v="${t}">${p ? `${p.base / 60000} min${p.inc ? `<small>+${p.inc / 1000}s</small>` : ''}` : 'Off'}</button>`;
    }).join('')}</div>`;
  }
  const bindTime = (id) => bindPicker(id, (v) => { prefs.time = v; savePrefs(); });

  function openLocalSetup() {
    showModal(`
      ${head('Pass &amp; play', 'Two players, one screen.')}
      <div class="stack">
        ${timePicker('loTime')}
        <div class="row" style="margin-top:6px"><button class="btn" id="loBack">${I('back')}Back</button><button class="btn accent" id="loGo">Start game${I('arrow')}</button></div>
      </div>`, () => {
      bindTime('loTime');
      $('loBack').onclick = openLobby;
      $('loGo').onclick = startLocal;
    }, { narrow: true });
  }

  function openAISetup() { UI.pickBot(); }

  async function openHost() {
    leaveOnline();
    let cancelled = false;
    showModal(`
      ${head('Host a game', 'Your friend joins with a code. It works on the same Wi-Fi or from anywhere on the internet.', false)}
      <div class="stack">
        <div class="label">You play</div>
        ${sidesPicker('hostSide', S.hostColorPref)}
        ${timePicker('hostTime')}
        <div id="hostBody"><div class="waiting"><div class="spinner"></div>Creating a room</div></div>
        <button class="btn" id="hCancel">Cancel</button>
      </div>`, () => {
      bindPicker('hostSide', (v) => { S.hostColorPref = v; });
      bindTime('hostTime');
      $('hCancel').onclick = () => { cancelled = true; leaveOnline(); openLobby(); };
    }, { locked: true });
    try {
      const room = await Net.host(onHostLink, (msg) => toast(msg));
      if (cancelled) { room.destroy(); return; }
      S.room = room; S.code = room.code; S.isHost = true; S.linkKind = 'room';
      setConn('wait', `Room ${room.code}`);
      const link = location.href.split(/[?#]/)[0] + '?join=' + room.code;
      const body = $('hostBody');
      if (!body) return;
      body.innerHTML = `
        <div class="stack">
          <div class="room-code">${room.code}</div>
          <div class="row">
            <button class="btn" id="hCopyCode">${I('copy')}Copy code</button>
            <button class="btn dark" id="hCopyLink">${I('share')}${navigator.share ? 'Share link' : 'Copy link'}</button>
          </div>
          <div class="steps">
            <div class="step"><span>Your friend opens this page on their phone or computer.</span></div>
            <div class="step"><span>They tap <b>Join</b> and type <b>${room.code}</b>, or just open your link.</span></div>
          </div>
          <div class="waiting"><div class="spinner"></div>Waiting for your opponent</div>
        </div>`;
      $('hCopyCode').onclick = () => copyText(room.code, 'Code copied');
      $('hCopyLink').onclick = () => {
        if (navigator.share) navigator.share({ title: 'Chess Arena', text: `Play chess with me! Room code: ${room.code}`, url: link }).catch(() => {});
        else copyText(link, 'Link copied');
      };
    } catch (err) {
      if (cancelled) return;
      const body = $('hostBody');
      if (body) body.innerHTML = `<div class="stack"><div class="err">${esc(err.message)}</div><button class="btn" id="hManual">${I('offline')}Try offline pairing</button></div>`;
      const hm = $('hManual'); if (hm) hm.onclick = () => openManual();
    }
  }

  async function openJoin(code, auto) {
    showModal(`
      ${head('Join a game', 'Type the 5-letter code shown on your friend’s screen.')}
      <div class="stack">
        ${nameField()}
        <div class="label">Room code</div>
        <input id="codeIn" class="field code-input" maxlength="5" placeholder="•••••" value="${esc(Net.cleanCode(code))}" autocomplete="off" spellcheck="false">
        <div id="joinMsg"></div>
        <div class="row"><button class="btn" id="jBack">${I('back')}Back</button><button class="btn accent" id="jGo">Join${I('arrow')}</button></div>
      </div>`, () => {
      bindName();
      const inp = $('codeIn');
      inp.oninput = () => { inp.value = Net.cleanCode(inp.value).slice(0, 5); };
      inp.onkeydown = (e) => { if (e.key === 'Enter') go(); };
      $('jBack').onclick = openLobby;
      $('jGo').onclick = go;
      if (!auto) setTimeout(() => inp.focus(), 60);
    });
    let busy = false;
    async function go() {
      const c = Net.cleanCode($('codeIn').value);
      if (busy) return;
      if (c.length < 5) { $('joinMsg').innerHTML = '<div class="err">Enter all 5 characters.</div>'; return; }
      busy = true;
      $('jGo').disabled = true;
      $('joinMsg').innerHTML = '<div class="waiting"><div class="spinner"></div>Connecting</div>';
      leaveOnline();
      try {
        const link = await Net.join(c);
        S.code = c; S.isHost = false; S.linkKind = 'room';
        attachLink(link);
        sayHello();
        if ($('joinMsg')) $('joinMsg').innerHTML = '<div class="waiting"><div class="spinner"></div>Connected. Starting the game</div>';
      } catch (err) {
        busy = false;
        if ($('jGo')) $('jGo').disabled = false;
        if ($('joinMsg')) $('joinMsg').innerHTML = `<div class="err">${esc(err.message)}</div>`;
      }
    }
    if (auto && Net.cleanCode(code).length === 5) go();
  }

  function openManual() {
    leaveOnline();
    let session = null;
    const cleanup = () => { if (session && !S.link) session.cancel(); };
    showModal(`
      ${head('Offline pairing', 'No internet needed, as long as both devices are on the same network. You swap two codes, sent any way you like.', false)}
      <div class="stack">
        <div class="seg" id="mSeg"><button data-m="host" class="on">I’m hosting</button><button data-m="join">I’m joining</button></div>
        <div id="mBody"></div>
        <button class="btn" id="mBack2">${I('back')}Back</button>
      </div>`, () => {
      $('mBack2').onclick = () => { cleanup(); openLobby(); };
      $('mSeg').onclick = (e) => {
        const b = e.target.closest('button'); if (!b) return;
        $('mSeg').querySelectorAll('button').forEach((x) => x.classList.toggle('on', x === b));
        cleanup(); session = null;
        if (b.dataset.m === 'host') hostView(); else joinView();
      };
      hostView();
    }, { locked: true, onClose: cleanup });

    async function hostView() {
      const body = $('mBody');
      body.innerHTML = `<div class="stack"><div class="label">You play</div>${sidesPicker('mSide', S.hostColorPref)}${timePicker('mTime')}<div class="waiting" id="mWait"><div class="spinner"></div>Preparing your code</div></div>`;
      bindPicker('mSide', (v) => { S.hostColorPref = v; });
      bindTime('mTime');
      try {
        const s = await Net.manualHost();
        if ($('mBody') !== body) { s.cancel(); return; }
        session = s;
        $('mWait').remove();
        body.firstElementChild.insertAdjacentHTML('beforeend', `
          <div class="label">1. Send this code to your friend</div>
          <textarea class="field" readonly>${s.code}</textarea>
          <button class="btn" id="copyOffer">${I('copy')}Copy my code</button>
          <div class="label">2. Paste their reply code</div>
          <textarea class="field" id="answerIn" placeholder="Paste the reply code here"></textarea>
          <button class="btn accent" id="doConnect">Connect${I('arrow')}</button>
          <div id="mMsg"></div>`);
        $('copyOffer').onclick = () => copyText(s.code, 'Code copied');
        $('doConnect').onclick = async () => {
          try {
            await s.accept($('answerIn').value);
            $('mMsg').innerHTML = '<div class="waiting"><div class="spinner"></div>Connecting</div>';
          } catch (e) { $('mMsg').innerHTML = `<div class="err">${esc(e.message || 'That code is not valid.')}</div>`; }
        };
        s.linkReady.then((link) => {
          if (session !== s) return;
          S.isHost = true; S.linkKind = 'manual'; S.code = null;
          modalOnClose = null;
          onHostLink(link);
        });
      } catch (e) { body.innerHTML = `<div class="err">${esc(e.message || 'WebRTC is not available in this browser.')}</div>`; }
    }

    function joinView() {
      const body = $('mBody');
      body.innerHTML = `<div class="stack">
        <div class="label">1. Paste your friend’s code</div>
        <textarea class="field" id="offerIn" placeholder="Paste the host’s code here"></textarea>
        <button class="btn accent" id="mkAnswer">Create reply code</button>
        <div id="mMsg" class="stack"></div></div>`;
      $('mkAnswer').onclick = async () => {
        $('mMsg').innerHTML = '<div class="waiting"><div class="spinner"></div>Working</div>';
        try {
          const s = await Net.manualJoin($('offerIn').value);
          session = s;
          $('mMsg').innerHTML = `
            <div class="label">2. Send this reply back to the host</div>
            <textarea class="field" readonly>${s.code}</textarea>
            <button class="btn" id="copyAns">${I('copy')}Copy reply code</button>
            <div class="waiting"><div class="spinner"></div>Waiting for the host to connect</div>`;
          $('copyAns').onclick = () => copyText(s.code, 'Reply copied');
          s.linkReady.then((link) => {
            if (session !== s) return;
            S.isHost = false; S.linkKind = 'manual'; S.code = null;
            modalOnClose = null;
            attachLink(link);
            send({ t: 'hello', name: myName(), av: prefs.av, v: 1 });
          });
        } catch (e) { $('mMsg').innerHTML = `<div class="err">${esc(e.message || 'That code is not valid.')}</div>`; }
      };
    }
  }

  function openSettings() { UI.settings(); }

  /* ================= ONLINE PROTOCOL ================= */
  function setConn(state, text) {
    if (!state) { els.conn.classList.add('hidden'); return; }
    els.conn.classList.remove('hidden', 'ok', 'bad');
    if (state === 'ok') els.conn.classList.add('ok');
    if (state === 'bad') els.conn.classList.add('bad');
    els.connText.textContent = text;
  }

  function send(msg) { if (S.link && !S.link._closed) S.link.send(msg); }

  /* A game in a room is saved on this device after every change, so either player can come back
     after a refresh, a crash or leaving by mistake. sessionStorage = this tab was in the game (resume
     by itself); localStorage = offer "Rejoin" in the menu. */
  const ROOM_KEY = 'chessArena.room', ROOM_MAX_AGE = 6 * 3600e3;
  function saveRoom() {
    if (S.mode !== 'online' || !S.started || !S.code) return;
    try {
      if (S.over) {
        sessionStorage.removeItem(ROOM_KEY);
        const r = readRoom('localStorage', deviceKey(S.isHost));
        if (r && r.code === S.code) localStorage.removeItem(deviceKey(S.isHost));
        return;
      }
      const rec = JSON.stringify({ code: S.code, host: S.isHost, my: S.my, opp: S.names[other(S.my)], guestId: S.guestId,
        av: S.oppAv, moves: S.game.history.map((h) => h.uci), clock: clockState(), chat: chat.log.slice(-40), at: Date.now() });
      sessionStorage.setItem(ROOM_KEY, rec);
      localStorage.setItem(deviceKey(S.isHost), rec);
      sessionStorage.setItem(ROOM_KEY + '.role', S.isHost ? 'host' : 'guest');
    } catch (e) { /* storage blocked */ }
  }
  // host and guest may be two windows of the same browser, so each role has its own record
  const deviceKey = (host) => ROOM_KEY + (host ? '.host' : '.guest');
  /** the game to offer under "Rejoin": the one this tab was in, otherwise the latest */
  function savedRoom() {
    const all = [true, false].map((h) => readRoom('localStorage', deviceKey(h))).filter(Boolean).sort((a, b) => b.at - a.at);
    let role = null;
    try { role = sessionStorage.getItem(ROOM_KEY + '.role'); } catch (e) { /* ignore */ }
    return all.find((r) => role === (r.host ? 'host' : 'guest')) || all[0] || null;
  }
  function readRoom(store, key = ROOM_KEY) {
    try {
      const r = JSON.parse(window[store].getItem(key) || 'null');
      return r && /^[A-Z0-9]{5}$/.test(r.code) && Array.isArray(r.moves) && Date.now() - r.at < ROOM_MAX_AGE ? r : null;
    } catch (e) { return null; }
  }

  /** Put a saved room game back on the board and reconnect. */
  function resumeRoom(rec) {
    leaveOnline();
    closeModal();
    S.searchId++; S.thinking = false;
    S.sel = -1; S.legal = []; S.view = null; S.over = null; S.rematchAsked = false; S.renderedMoves = 0;
    S.mode = 'online'; S.started = true; S.linkKind = 'room';
    S.code = rec.code; S.isHost = !!rec.host; S.guestId = rec.guestId || null;
    S.my = rec.my === 'b' ? 'b' : 'w';
    S.oppName = String(rec.opp || 'Opponent').slice(0, 16); S.oppAv = rec.av || null;
    S.review = null; S.reviewing = false; S.replay = null; S.puzzle = null; S.rush = null; S.pre = null;
    S.names = { w: 'White', b: 'Black' };
    S.names[S.my] = myName();
    S.names[other(S.my)] = S.oppName;
    S.game = new Game();
    for (const u of rec.moves) if (!S.game.moveUci(String(u))) break;
    S.tc = rec.clock ? rec.clock.tc : '';
    S.clock = rec.clock ? makeClock(rec.clock.tc, rec.clock.left) : null;
    S.flipped = S.my === 'b';
    chat.log = (Array.isArray(rec.chat) ? rec.chat : []).filter((m) => m && (m.from === 'me' || m.from === 'opp') && typeof m.text === 'string').map((m) => ({ from: m.from, text: m.text.slice(0, 200) }));
    renderChat();
    FX.clear();
    rebuildBoard(false);
    updateUI();
    if (S.isHost) reopenRoom(); else reconnect();
  }

  async function reopenRoom() {
    const code = S.code, run = ++S.rejoin;
    setConn('wait', 'Reopening room');
    try {
      const room = await Net.host(onHostLink, (msg) => toast(msg), code);
      if (S.rejoin !== run) { room.destroy(); return; }
      S.room = room;
      if (!S.connected) setConn('wait', `Room ${code} · waiting`);
      updateUI();
    } catch (e) {
      if (S.rejoin !== run) return;
      setConn('bad', 'Disconnected');
      toast(esc(e.message), { timeout: 0, actions: [{ label: 'Retry', cls: 'primary', fn: () => { if (S.rejoin === run) reopenRoom(); } }] });
    }
  }

  const sayHello = () => send({ t: 'hello', name: myName(), av: prefs.av, v: 1, cid: Net.clientId,
    moves: S.mode === 'online' && S.started ? S.game.history.map((h) => h.uci) : undefined });

  function leaveOnline() {
    saveRoom();
    try { sessionStorage.removeItem(ROOM_KEY); } catch (e) { /* ignore */ }
    S.rejoin++;
    if (S.link) { const l = S.link; S.link = null; l.onclose = null; l.close(); }
    if (S.room) { S.room.destroy(); S.room = null; }
    S.connected = false; S.started = false; S.code = null; S.linkKind = null;
    setConn(null);
    S.isHost = false; S.guestId = null;
    if (S.mode === 'online') clearGame();
  }

  function attachLink(link) {
    S.link = link;
    S.connected = true;
    link.onmessage = onMessage;
    link.onclose = () => {
      link.onmessage = null;
      if (S.link !== link) return;
      if (S.clock) { // we cannot tell when exactly they dropped, so their turn starts over when they return
        settleClock();
        const k = other(S.my);
        if (S.clock.run === k) S.clock.left[k] = S.clock.mark[k];
        S.clock.run = null;
      }
      S.connected = false;
      Sound.notify();
      if (S.isHost && S.room) {
        setConn('bad', `Room ${S.code} · opponent left`);
        toast('Opponent disconnected. They can rejoin with the same code.', { timeout: 5000 });
      } else if (!S.isHost && S.code) {
        toast('Connection lost. Reconnecting by itself.', { timeout: 3000 });
        reconnect();
      } else {
        setConn('bad', 'Disconnected');
        toast('Connection lost', { timeout: 5000 });
      }
      updateUI();
    };
  }

  /** Keep trying to get back into the room, for up to 10 minutes. */
  async function reconnect() {
    const code = S.code, run = ++S.rejoin, until = Date.now() + (S.over ? 30e3 : 600e3);
    setConn('wait', 'Reconnecting');
    while (Date.now() < until) {
      try {
        const link = await Net.join(code);
        if (S.rejoin !== run) { link.close(); return; } // left while we were reconnecting
        attachLink(link);
        sayHello();
        return;
      } catch (e) { /* try again */ }
      if (S.rejoin !== run) return;
      setConn('wait', 'Opponent away · retrying');
      await new Promise((r) => setTimeout(r, 2500));
      if (S.rejoin !== run) return;
    }
    setConn('bad', 'Disconnected');
    toast('Could not get back into the room.', { timeout: 0, actions: [{ label: 'Retry', cls: 'primary', fn: () => { if (S.rejoin === run) reconnect(); } }] });
  }

  function onHostLink(link, hello) {
    const cid = hello && hello.cid;
    const admit = () => {
      const old = S.link;
      if (old && !old._closed) { // replaced by a newer connection
        old.onclose = null; old.onmessage = null;
        old.send({ t: 'moved' });
        setTimeout(() => old.close(), 400);
      }
      S.guestId = cid || null;
      attachLink(link);
      if (hello) onMessage(hello);
    };
    const cur = S.link;
    if (!cur || cur._closed || (cid && cid === S.guestId)) { admit(); return; }
    // Someone is already here. If they do not answer, their connection is dead and the seat is free.
    cur.pong = false;
    cur.send({ t: 'ping' });
    setTimeout(() => {
      if (S.link === cur && !cur._closed && cur.pong) { link.send({ t: 'busy' }); setTimeout(() => link.close(), 400); }
      else if (!S.link || S.link === cur || S.link._closed) admit();
      else link.close();
    }, 3000);
  }
  const connLabel = () => (S.code ? `Room ${S.code} · ${S.link && S.link.kind === 'relay' ? 'connected via relay' : 'connected'}` : 'Direct link · connected');

  function sendState(fresh) {
    send({
      t: 'state', fresh, hostColor: S.my,
      moves: S.game.history.map((h) => h.uci),
      hostName: myName(), hostAv: prefs.av,
      clock: clockState(),
      over: S.over ? { winner: S.over.winner, result: S.over.result, reason: S.over.reason } : null,
    });
  }

  function startOnlineGame(hostColor) {
    S.mode = 'online';
    S.my = hostColor;
    S.started = true;
    S.names = { w: 'White', b: 'Black' };
    S.names[S.my] = myName();
    S.names[other(S.my)] = S.oppName || 'Opponent';
    newGame({ flipped: S.my === 'b' });
    sendState(true);
    closeModal();
    gameOnToast();
  }
  const gameOnToast = () => toast(`Game on. You play ${COLOR_NAME[S.my]}.${S.clock ? ` ${tcText(S.tc)} each.` : ''}`, { timeout: 2600 });

  function applyState(msg) {
    S.mode = 'online';
    S.my = other(msg.hostColor === 'b' ? 'b' : 'w');
    S.started = true;
    S.names = { w: 'White', b: 'Black' };
    S.names[S.my] = myName();
    S.names[other(S.my)] = String(msg.hostName || 'Opponent').slice(0, 16);
    S.oppAv = Faces.parse(msg.hostAv) ? msg.hostAv : null;
    S.review = null; S.reviewing = false; S.replay = null; S.puzzle = null; S.rush = null; S.pre = null;
    const g = new Game();
    for (const u of msg.moves || []) if (!g.moveUci(String(u))) break;
    cancelPromotion();
    S.view = null;
    S.tc = msg.clock && parseTc(msg.clock.tc) ? msg.clock.tc : '';
    S.clock = S.tc ? makeClock(S.tc, msg.clock.left) : null;
    if (msg.fresh) {
      S.game = g; S.over = null; S.rematchAsked = false;
      FX.clear(); S.flipped = S.my === 'b'; S.renderedMoves = 0;
      rebuildBoard(true);
      setTimeout(() => Sound.start(), ms(250));
      gameOnToast();
    } else {
      S.game = g; S.over = msg.over ? Object.assign({ over: true }, msg.over) : null;
      S.flipped = S.my === 'b';
      clearSelection(true);
      layoutSquares();
      syncPieces(null);
      renderMarks();
      toast('Back in sync', { timeout: 1600 });
    }
    closeModal();
    updateUI(true);
  }

  function askRematch() {
    if (S.rematchAsked) return;
    S.rematchAsked = true;
    send({ t: 'rematch?' });
    toast('Rematch requested', { timeout: 2200 });
  }
  function rematchAgreed() {
    if (S.isHost) startOnlineGame(other(S.my));
    else send({ t: 'rematch!' });
  }

  function onMessage(msg) {
    if (!msg || typeof msg !== 'object') return;
    const opp = () => esc(S.names[other(S.my)]);
    switch (msg.t) {
      case 'hello': {
        if (!S.isHost) return;
        const name = String(msg.name || 'Opponent').slice(0, 16);
        S.oppName = name; S.oppAv = Faces.parse(msg.av) ? msg.av : null;
        const label = connLabel();
        if (S.mode === 'online' && S.started) {
          S.names[other(S.my)] = name;
          // a move they made just as the connection dropped may never have reached us
          const h = S.game.history, m = msg.moves;
          if (!S.over && Array.isArray(m) && m.length === h.length + 1 && S.game.turn !== S.my && h.every((x, i) => x.uci === m[i])) {
            const rec = S.game.moveUci(String(m[h.length]));
            if (rec) { pressClock(rec.color); afterMove(rec, { remote: true }); }
          }
          sendState(false);
          setConn('ok', label);
          toast(`${esc(name)} is back`, { timeout: 2000 });
          Sound.notify();
          updateUI();
        } else {
          let c = S.hostColorPref;
          if (c === 'r') c = Math.random() < 0.5 ? 'w' : 'b';
          setConn('ok', label);
          Sound.notify();
          S.tc = prefs.time;
          startOnlineGame(c);
        }
        break;
      }
      case 'state':
        if (S.isHost) return;
        setConn('ok', connLabel());
        applyState(msg);
        break;
      case 'busy':
        toast('That room already has two players.', { timeout: 4000 });
        leaveOnline();
        if ($('joinMsg')) openJoin('');
        break;
      case 'moved':
        toast('You opened this game somewhere else, so it stopped here.', { timeout: 6000 });
        leaveOnline();
        break;
      case 'ping':
        send({ t: 'pong' });
        break;
      case 'pong':
        if (S.link) S.link.pong = true;
        break;
      case 'flag':
        if (S.mode === 'online' && (msg.c === 'w' || msg.c === 'b')) flagFall(msg.c);
        break;
      case 'move': {
        if (S.mode !== 'online' || S.over) return;
        if (S.game.turn === S.my) { if (S.isHost) sendState(false); return; }
        if (msg.n !== S.game.history.length + 1) { if (S.isHost) sendState(false); else send({ t: 'sync?' }); return; }
        const u = String(msg.uci || '');
        const rec = S.game.move(u.slice(0, 2), u.slice(2, 4), u[4]);
        if (!rec) { if (S.isHost) sendState(false); else send({ t: 'sync?' }); return; }
        pressClock(rec.color, typeof msg.left === 'number' ? msg.left : undefined);
        afterMove(rec, { remote: true });
        break;
      }
      case 'sync?':
        if (S.isHost) sendState(false);
        break;
      case 'resign':
        if (S.over) return;
        endGame({ over: true, winner: S.my, result: S.my === 'w' ? '1-0' : '0-1', reason: 'resignation' });
        break;
      case 'draw?':
        if (S.over) return;
        Sound.notify();
        toast(`${opp()} offers a draw`, {
          timeout: 15000, actions: [
            { label: 'Accept', cls: 'primary', fn: () => { send({ t: 'draw!' }); endGame({ over: true, winner: null, result: '1/2-1/2', reason: 'agreement' }); } },
            { label: 'Decline', fn: () => send({ t: 'drawNo' }) },
          ],
        });
        break;
      case 'draw!':
        endGame({ over: true, winner: null, result: '1/2-1/2', reason: 'agreement' });
        break;
      case 'drawNo':
        toast('Draw declined', { timeout: 2000 });
        break;
      case 'rematch?':
        Sound.notify();
        if (S.rematchAsked) { rematchAgreed(); return; }
        toast(`${opp()} wants a ${S.over ? 'rematch' : 'new game'}`, {
          timeout: 20000, actions: [
            { label: 'Accept', cls: 'primary', fn: () => { closeModal(); rematchAgreed(); } },
            { label: 'Decline', fn: () => send({ t: 'rematchNo' }) },
          ],
        });
        break;
      case 'rematch!':
        if (S.isHost) startOnlineGame(other(S.my));
        break;
      case 'rematchNo':
        S.rematchAsked = false;
        toast('Rematch declined', { timeout: 2000 });
        break;
      case 'emoji':
        if (EMOJIS.includes(msg.e) && S.started && notTooFast()) showEmoji(msg.e, other(S.my));
        break;
      case 'chat': {
        const text = typeof msg.m === 'string' ? msg.m.replace(/\s+/g, ' ').trim().slice(0, 200) : '';
        if (!text || S.mode !== 'online' || !S.started || !notTooFast()) return;
        Sound.msg();
        post('opp', text);
        if (EMOJIS.includes(text)) showEmoji(text, other(S.my));
        break;
      }
    }
  }

  /* ================= CHAT & REACTIONS ================= */
  /* Both work in every mode. A message is { from, text }: from is 'me' or 'opp' against the computer and online,
     and 'w' or 'b' in pass & play, where two people share one screen. */
  const compact = window.matchMedia('(max-width: 1000px), (max-height: 560px)'); // same as the phone part of style.css
  const noList = window.matchMedia('(max-width: 1000px) and (orientation: portrait) and (max-height: 519px)'); // too low for the moves
  noList.addEventListener('change', () => updateUI());
  const chat = { log: [], unread: 0, open: false, talk: null, typing: false, run: 0, got: [], sent: 0 };
  const QUICK = {
    ai: ['Hi!', 'Good luck!', 'Nice move!', 'Oops', 'Any tips?', 'Easy!', 'Tell me a joke', 'GG!'],
    online: ['Hi!', 'Good luck!', 'Nice move!', 'Oops', 'Thanks!', 'One sec', 'Your turn!', 'Good game!'],
    local: ['Your turn!', 'Nice move!', 'Oops', 'Hurry up!', 'No take-backs!', 'Watch this', 'Good game!'],
    puzzle: [], study: [],
  };
  const ONLY_EMOJI = /^[\p{Extended_Pictographic}\p{Emoji_Modifier}\u200d\ufe0f\s]{1,14}$/u;
  const canTalk = () => S.mode !== 'puzzle' && S.mode !== 'study' && (S.mode !== 'online' || (S.connected && S.started));
  /** who is talking in pass & play: whoever's turn it is, until you switch */
  const speaker = () => chat.talk || S.game.turn;
  const colorOf = (from) => (from === 'me' ? humanColor() : from === 'opp' ? other(humanColor()) : from);
  /** the other side cannot flood this screen */
  function notTooFast() {
    const now = Date.now();
    chat.got = chat.got.filter((t) => now - t < 5000);
    return chat.got.length < 10 && !!chat.got.push(now);
  }

  function renderChat(fresh) {
    const L = els.chatLog, stick = fresh === 'me' || L.scrollHeight - L.scrollTop - L.clientHeight < 90;
    const rows = chat.log.map((m, i) => `<div class="msg ${m.from === 'me' || m.from === 'b' ? 'r' : 'l'}${m.from === 'w' ? ' w' : ''}${ONLY_EMOJI.test(m.text) ? ' big' : ''}${fresh && i === chat.log.length - 1 ? ' new' : ''}">${esc(m.text)}</div>`);
    if (chat.typing) rows.push('<div class="msg l typing"><i></i><i></i><i></i></div>');
    L.innerHTML = rows.join('') || `<div class="chat-empty">${S.mode === 'ai' ? `Say hi. ${S.names[S.ai.color]} talks back.` : S.mode === 'online' ? 'Say hi to your opponent.' : 'One screen, two players. Tap the king to switch who is talking.'}</div>`;
    if (stick) L.scrollTop = L.scrollHeight;
  }
  function paintChat() {
    const on = canTalk(), local = S.mode === 'local', who = speaker(), opp = S.names[S.mode === 'ai' ? S.ai.color : other(S.my)];
    els.chat.classList.toggle('off', !on);
    els.chatIn.disabled = $('chatSend').disabled = !on;
    els.chatIn.placeholder = !on ? (S.started ? 'Your opponent is away' : 'Waiting for your opponent') : local ? `Message from ${COLOR_NAME[who]}` : `Message ${opp}`;
    $('chatWith').textContent = local ? 'on this screen' : `with ${opp}`;
    document.querySelectorAll('.who').forEach((b) => { b.className = `who ${who}${local ? '' : ' hidden'}`; b.title = `${COLOR_NAME[who]} is talking. Tap to switch.`; });
    $('rxFrom').classList.toggle('hidden', !local);
    $('rxFrom').querySelectorAll('button').forEach((b) => b.classList.toggle('on', b.dataset.c === who));
    document.querySelectorAll('.badge').forEach((b) => { b.textContent = chat.unread > 9 ? '9+' : chat.unread; b.classList.toggle('hidden', !chat.unread); });
    $('tabs').querySelectorAll('button').forEach((b) => b.classList.toggle('on', (b.dataset.tab === 'chat') === (chat.open && !compact.matches)));
    const q = $('chatQuick');
    if (q.dataset.m !== S.mode) { q.dataset.m = S.mode; q.innerHTML = QUICK[S.mode].map((t) => `<button type="button">${t}</button>`).join(''); q.scrollLeft = 0; renderChat(); }
  }
  function openChat(on) {
    closePops();
    chat.open = on;
    document.body.classList.toggle('chat-open', on);
    if (on) {
      chat.unread = 0;
      hush();
      renderChat();
      els.chatLog.scrollTop = els.chatLog.scrollHeight;
      if (!compact.matches) els.chatIn.focus(); // on a phone this would throw the keyboard up at once
    } else { els.chatIn.blur(); updateMoves(); }
    paintChat();
  }
  function clearChat() {
    chat.run++; chat.log = []; chat.unread = 0; chat.typing = false; chat.talk = null; chat.got = [];
    hush(); renderChat(); paintChat();
  }

  /** a speech bubble next to the player's card, for when the chat is closed */
  const bubbles = [$('sayTop'), $('sayBottom')];
  const hush = () => bubbles.forEach((b) => b.classList.remove('on'));
  function bubble(color, text) {
    const own = wide.matches && color === castColor() && els.cast.querySelector('.cast-say'), b = own || bubbles[(S.flipped ? 'b' : 'w') === color ? 1 : 0];
    clearTimeout(b.timer);
    b.classList.remove('on'); void b.offsetWidth;
    b.textContent = text.length > 110 ? text.slice(0, 108) + '…' : text;
    b.classList.add('on');
    b.timer = setTimeout(() => b.classList.remove('on'), Math.min(6500, 2200 + text.length * 45));
  }
  function post(from, text) {
    chat.log.push({ from, text });
    if (chat.log.length > 200) chat.log.shift();
    renderChat(from);
    if (!chat.open) {
      if (from === 'opp') chat.unread++;
      bubble(colorOf(from), text);
      if (from === 'opp' && S.mode === 'online' && !els.modal.classList.contains('hidden')) {
        toast(`<b>${esc(S.names[other(S.my)])}:</b> ${esc(text.length > 60 ? text.slice(0, 58) + '…' : text)}`, { timeout: 5000, actions: [{ label: 'Reply', cls: 'primary', fn: () => { closeModal(); openChat(true); } }] });
      }
    }
    paintChat();
    saveRoom();
  }
  /** you (or whoever holds the device) said something */
  function talk(text) {
    text = String(text).replace(/\s+/g, ' ').trim().slice(0, 200);
    if (!text || !canTalk() || Date.now() - chat.sent < 250) return false;
    chat.sent = Date.now();
    Sound.pop();
    post(S.mode === 'local' ? speaker() : 'me', text);
    if (S.mode === 'online') send({ t: 'chat', m: text });
    if (EMOJIS.includes(text)) showEmoji(text, S.mode === 'local' ? speaker() : humanColor());
    if (S.mode === 'ai' && prefs.banter) {
      const a = Banter.reply(text);
      aiSay(a.text, 350);
      if (a.emoji && Math.random() < 0.4) aiReact(a.emoji, 1900);
    }
    return true;
  }

  /* ---- the computer's side of the conversation ---- */
  let lastBanter = 0, lastMoveAt = Date.now(), nagged = false;
  function aiSay(text, delay = 0) {
    const run = ++chat.run;
    if (!text) return;
    setTimeout(() => {
      if (run !== chat.run || S.mode !== 'ai') return;
      chat.typing = true; renderChat();
      setTimeout(() => {
        if (run !== chat.run || S.mode !== 'ai') return;
        chat.typing = false; lastBanter = Date.now();
        Sound.msg(); post('opp', text);
      }, Math.min(1500, 450 + text.length * 14));
    }, delay);
  }
  function aiReact(e, delay) {
    const g = S.game;
    setTimeout(() => { if (S.mode === 'ai' && S.game === g && !document.hidden && els.modal.classList.contains('hidden')) showEmoji(e, S.ai.color); }, delay);
  }
  /** say something about what just happened, but not all the time */
  function banter(event, chance, delay) {
    if (S.mode !== 'ai' || !prefs.banter || Math.random() > chance) return;
    if (chance < 0.8 && Date.now() - lastBanter < 12000) return;
    lastBanter = Date.now();
    const me = Faces.bot(S.ai.bot), own = { start: me.hi, win: me.win, lose: me.lose }[event]; // some lines are theirs alone
    aiSay(own && (event === 'start' || Math.random() < 0.65) ? own[(Math.random() * own.length) | 0] : (Math.random() < 0.75 && Bots.say(me.id, event)) || Banter.line(event), delay);
  }
  function banterMove(rec) {
    lastMoveAt = Date.now(); nagged = false;
    const ai = rec.color === S.ai.color, big = rec.captured && 'qr'.includes(rec.captured[1]), wait = V3.on ? V3.estimate(rec) : ms(600);
    if (rec.promo) banter(ai ? 'promo' : 'promoed', 0.9, wait);
    else if (big) {
      banter(ai ? 'tookBig' : 'lostBig', 0.8, wait);
      if (prefs.banter && Math.random() < 0.45) aiReact(ai ? (Math.random() < 0.5 ? '😎' : '😂') : ['😱', '😡', '😢'][(Math.random() * 3) | 0], wait + 900);
    } else if (rec.check) banter(ai ? 'check' : 'checked', 0.4, wait);
    else if (rec.castle) { if (ai) banter('castle', 0.5, wait); } else if (rec.captured) banter(ai ? 'took' : 'lost', 0.2, wait);
  }
  setInterval(() => {
    if (S.mode !== 'ai' || S.over || S.thinking || nagged || document.hidden || !S.game.history.length || Date.now() - lastMoveAt < 60000) return;
    nagged = true; banter('slow', 0.7);
  }, 5000);

  /* ---- reactions ---- */
  let lastRx = 0, lastBack = 0;
  function react(e) {
    if (!EMOJIS.includes(e)) return;
    if (!canTalk()) { nudge(S.started ? 'Your opponent is away' : 'Waiting for your opponent'); return; }
    if (Date.now() - lastRx < 700) return;
    lastRx = Date.now();
    showEmoji(e, S.mode === 'local' ? speaker() : humanColor());
    if (S.mode === 'online') send({ t: 'emoji', e });
    if (S.mode === 'ai' && prefs.banter && !S.over && Date.now() - lastBack > 5000 && Math.random() < 0.8) { lastBack = Date.now(); aiReact(Banter.react(e), 2300); }
    if (!prefs.rx.includes(e)) { prefs.rx = [...prefs.rx.slice(0, 5), e]; savePrefs(); drawQuick(); }
  }
  function showEmoji(e, color) {
    if (V3.on) { V3.emote(color, e); return; }
    const king = (c) => { const p = disp(shown().kingSq(c)); return { x: p.c * 12.5 + 6.25, y: p.r * 12.5 + 6.25 }; };
    Reactions.play(e, { layer: els.emoji, king: king(color), foe: king(other(color)), up: (S.flipped ? 'b' : 'w') === color, shake,
      px: (x, y) => { const b = els.board.getBoundingClientRect(); return { x: b.left + (b.width * x) / 100, y: b.top + (b.height * y) / 100, s: b.width / 8 }; } });
  }
  const rxButton = (e, i) => `<button class="rx-b" data-e="${e}" style="--i:${i}" title="${Reactions.NAMES[e]}">${e}</button>`;
  function drawQuick() {
    prefs.rx = [...new Set((Array.isArray(prefs.rx) ? prefs.rx : []).filter((e) => EMOJIS.includes(e)).concat(DEFAULT_PREFS.rx))].slice(0, 6);
    $('rxQuick').innerHTML = `<button type="button" class="who">${Pieces.glyph('k')}</button>${prefs.rx.map(rxButton).join('')}<button class="rx-b" data-all title="All reactions">${I('smile')}</button>`;
    paintChat();
  }
  function closePops() {
    els.reactions.classList.remove('open'); els.more.classList.remove('open');
    $('btnReact').classList.remove('on'); $('btnMore').classList.remove('on');
  }
  function togglePop(el, btn) {
    const open = !el.classList.contains('open');
    closePops();
    el.classList.toggle('open', open);
    if (btn) btn.classList.toggle('on', open);
  }

  /* ================= 2D / 3D SWITCH ================= */
  let loading3D = false;
  const paintSwitch = () => $('viewSeg').querySelectorAll('button').forEach((b) => { b.classList.toggle('on', b.dataset.v === prefs.view); b.setAttribute('aria-pressed', b.dataset.v === prefs.view); });
  async function set3D(on) {
    prefs.view = on ? '3d' : '2d';
    savePrefs();
    paintSwitch();
    if (!on) {
      if (!V3.on) return;
      endDrag(null, true); cancelPromotion();
      V3.stop();
      document.body.classList.remove('d3');
      $('btnCam').classList.add('hidden');
      els.board.style.cursor = '';
      layoutSquares();
      pieces.forEach((p) => placeEl(p, true));
      renderMarks();
      return;
    }
    if (V3.on || loading3D) return;
    loading3D = true;
    $('load3').classList.remove('hidden');
    try {
      await V3.load();
      await new Promise((r) => setTimeout(r, 40)); // let the loading message appear before the heavy part
      if (prefs.view !== '3d') return;
      endDrag(null, true); cancelPromotion(); clearSelection(true);
      config3D();
      document.body.classList.add('d3'); // first, so the canvas knows its size
      V3.start($('board3d'));
      V3.sync(shown().board, takenList(), { flipped: S.flipped, intro: true });
      renderMarks();
      if (!S.view && S.over && S.over.winner) V3.lay(S.game.kingSq(other(S.over.winner)));
    } catch (err) {
      console.error(err);
      toast(esc(err.message || '3D could not start.'), { timeout: 5000 });
      V3.stop();
      document.body.classList.remove('d3');
      prefs.view = '2d'; savePrefs(); paintSwitch();
    } finally {
      loading3D = false;
      $('load3').classList.add('hidden');
    }
  }
  V3.onCamera = (moved) => $('btnCam').classList.toggle('hidden', !moved);
  V3.onLost = () => { toast('The graphics card dropped the 3D view, so this is 2D again.', { timeout: 5000 }); set3D(false); };
  $('viewSeg').onclick = (e) => { const b = e.target.closest('button'); if (b && b.dataset.v !== prefs.view) { Sound.pop(); set3D(b.dataset.v === '3d'); } };
  $('btnCam').onclick = () => V3.resetCamera();

  /* ================= WIRING ================= */
  Icons.hydrate();
  $('brandMark').innerHTML = Pieces.glyph('n');
  $('btnUndo').onclick = undo;
  $('btnLook').onclick = () => stepView(-1);
  [$('reviewBar'), $('mvNav')].forEach((el) => {
    el.onclick = (e) => {
      const b = e.target.closest('button'); if (!b) return;
      if ('auto' in b.dataset) { autoPlay(!autoT); return; }
      autoPlay(false);
      if ('try' in b.dataset) { tryFrom(); return; }
      if ('live' in b.dataset) { if (S.reviewing) endReview(); else setView(Infinity); } else stepView(+b.dataset.step);
    };
  });
  $('btnLive').onclick = () => { autoPlay(false); if (S.reviewing) endReview(); else setView(Infinity); };
  $('btnTry').onclick = tryFrom;
  $('btnThreat').onclick = toggleThreats;
  $('graph').onclick = (e) => { const b = $('graph').getBoundingClientRect(), n = S.game.history.length; autoPlay(false); setView(Math.round(((e.clientX - b.left) / b.width) * n)); };
  els.moves.onclick = (e) => { const m = e.target.closest('.mv[data-n]'); if (m) setView(+m.dataset.n); };
  $('btnHint').onclick = hint;
  $('btnReview').onclick = beginReview;
  $('btnFlip').onclick = () => flip(true);
  $('btnDraw').onclick = offerDraw;
  $('btnResign').onclick = resign;
  $('btnResign').classList.add('danger');
  $('btnNew').onclick = $('btnNew2').onclick = () => newGameButton(false);
  $('btnMenu').onclick = openLobby;
  $('btnHome').onclick = openLobby;
  $('btnSettings').onclick = openSettings;
  $('btnSound').onclick = () => { prefs.sound = !prefs.sound; savePrefs(); applyPrefs(); if (prefs.sound) Sound.pop(); };
  /** light or dark, spreading out from where you tapped */
  function setMode(mode, x, y) {
    const go = () => { prefs.mode = mode; savePrefs(); applyPrefs(); };
    if (!document.startViewTransition || prefs.reduceFx || V3.on) { go(); return; }
    const r = Math.hypot(Math.max(x, innerWidth - x), Math.max(y, innerHeight - y));
    document.startViewTransition(go).ready.then(() => document.documentElement.animate({ clipPath: [`circle(0px at ${x}px ${y}px)`, `circle(${r}px at ${x}px ${y}px)`] }, { duration: 560, easing: 'cubic-bezier(.5,0,.2,1)', pseudoElement: '::view-transition-new(root)' })).catch(() => {});
  }
  $('btnMode').onclick = () => { const b = $('btnMode').getBoundingClientRect(); setMode(prefs.mode === 'dark' ? 'light' : 'dark', b.left + b.width / 2, b.top + b.height / 2); };

  /** play on against the computer from the position you are looking at */
  function tryFrom() { const g = shown(), fen = g.fen(), side = humanColor() || g.turn; autoPlay(false); if (!g.status().over) UI.pickBot({ fen, side }); }

  /* ---- chat and reactions ---- */
  const setSpeaker = (c) => { chat.talk = c; Sound.select(); paintChat(); };
  els.chat.querySelector('.who').innerHTML = Pieces.glyph('k');
  $('rxGrid').innerHTML = EMOJIS.map(rxButton).join('');
  drawQuick();
  els.reactions.onclick = (e) => {
    const b = e.target.closest('button'); if (!b) return;
    if (b.classList.contains('who')) setSpeaker(other(speaker()));
    else if (b.dataset.c) setSpeaker(b.dataset.c);
    else if ('all' in b.dataset) togglePop(els.reactions);
    else { closePops(); react(b.dataset.e); }
  };
  $('btnReact').onclick = () => togglePop(els.reactions, $('btnReact'));
  $('btnMore').onclick = () => togglePop(els.more, $('btnMore'));
  els.more.addEventListener('click', closePops);
  document.addEventListener('pointerdown', (e) => { if (!e.target.closest('#reactions, #more, #btnReact, #btnMore')) closePops(); });
  $('btnChat').onclick = () => openChat(!chat.open);
  $('chatClose').onclick = () => openChat(false);
  $('tabs').onclick = (e) => { const b = e.target.closest('button'); if (b && (b.dataset.tab === 'chat') !== chat.open) openChat(!chat.open); };
  els.chat.querySelector('.who').onclick = () => setSpeaker(other(speaker()));
  $('chatQuick').onclick = (e) => { const b = e.target.closest('button'); if (b) talk(b.textContent); };
  $('chatForm').onsubmit = (e) => { e.preventDefault(); if (talk(els.chatIn.value)) els.chatIn.value = ''; };
  $('chatSend').addEventListener('pointerdown', (e) => { e.preventDefault(); }); // keeps the phone keyboard open between messages
  els.chatIn.addEventListener('keydown', (e) => { if (e.key === 'Escape') openChat(false); });

  /* ---- fitting the screen ---- */
  // On phones the chat is a sheet over the whole page; on big screens it shares a card with the move list.
  function placeChat() { (compact.matches ? document.body : els.side).appendChild(els.chat); closePops(); paintChat(); }
  compact.addEventListener('change', placeChat);
  placeChat();
  // Too low for a move list? Then the moves run in a single line.
  new ResizeObserver(() => {
    const strip = compact.matches && els.side.clientHeight < 104;
    if (strip !== els.side.classList.contains('strip')) { els.side.classList.toggle('strip', strip); updateMoves(); }
  }).observe(els.side);
  // The on-screen keyboard covers the page without resizing it, so lift the chat above it.
  const vv = window.visualViewport;
  if (vv) {
    const fit = () => {
      if (vv.scale > 1.05) return; // zoomed in by hand
      const st = document.documentElement.style, kb = Math.max(0, window.innerHeight - vv.height - vv.offsetTop);
      st.setProperty('--kb', (kb > 60 ? kb : 0) + 'px'); st.setProperty('--vvh', vv.height + 'px'); st.setProperty('--vvt', vv.offsetTop + 'px');
      if (chat.open && kb > 60) els.chatLog.scrollTop = els.chatLog.scrollHeight;
    };
    vv.addEventListener('resize', fit); vv.addEventListener('scroll', fit); fit();
  }
  document.addEventListener('focusout', () => { if (compact.matches) setTimeout(() => window.scrollTo(0, 0), 60); }); // iPhones leave the page shifted up
  document.addEventListener('keydown', (e) => {
    if (e.target.closest('input, textarea, select')) return;
    if (AC.key(e)) return;
    if (e.key === 'Escape') { if (!els.modal.classList.contains('hidden') && !modalLocked) closeModal(); else if (S.reviewing) endReview(); else if (!unplan()) clearSelection(); }
    if (e.key === 'f' || e.key === 'F') flip(true);
    if ((e.key === 'v' || e.key === 'V') && !e.ctrlKey && !e.metaKey) set3D(prefs.view !== '3d');
    if (!els.modal.classList.contains('hidden')) return;
    if ((e.key === 'h' || e.key === 'H') && !$('btnHint').disabled && !$('btnHint').classList.contains('hidden')) hint();
    if (e.key === 'Home') { e.preventDefault(); setView(0); }
    if (e.key === 'End') { e.preventDefault(); setView(Infinity); }
    if ((e.key === 't' || e.key === 'T') && !e.ctrlKey && !e.metaKey) toggleThreats();
    if (e.key === ' ' && (S.reviewing || S.view) && !e.target.closest('button')) { e.preventDefault(); autoPlay(!autoT); }
    if (e.key.startsWith('Arrow')) autoPlay(false);
    if (e.key === 'ArrowLeft') { e.preventDefault(); stepView(-1); }
    if (e.key === 'ArrowRight') { e.preventDefault(); stepView(1); }
    if ((e.ctrlKey || e.metaKey) && e.key === 'z') { e.preventDefault(); if (S.mode === 'online') stepView(-1); else undo(); }
  });
  document.addEventListener('pointerdown', () => Sound.init(), { once: true });
  // Closing or refreshing the tab mid-game asks first. The connection is only closed once the page really goes.
  window.addEventListener('beforeunload', (e) => { if (inProgress()) { e.preventDefault(); e.returnValue = ''; } });
  window.addEventListener('pagehide', () => { saveRoom(); if (S.link) S.link.close(); if (S.room) S.room.destroy(); });
  window.addEventListener('pageshow', (e) => { if (e.persisted && (S.mode === 'online' || S.room)) location.reload(); });

  /* ---- a game against the computer or on one screen is saved too, so a refresh or leaving does not lose it ---- */
  const SOLO_KEY = 'chessArena.solo';
  function saveSolo() {
    if ((S.mode !== 'ai' && S.mode !== 'local') || S.replay) return;
    try {
      if (S.over) { localStorage.removeItem(SOLO_KEY); return; }
      if (S.game.history.length) localStorage.setItem(SOLO_KEY, JSON.stringify({ fen: S.game.startFen === Chess.START ? undefined : S.game.startFen, mode: S.mode, bot: S.ai.bot, my: humanColor(), flipped: S.flipped, moves: S.game.history.map((h) => h.uci), tc: S.tc, clock: clockState(), counted: S.counted, at: Date.now() }));
    } catch (e) { /* storage blocked */ }
  }
  function savedSolo() {
    try { const r = JSON.parse(localStorage.getItem(SOLO_KEY) || 'null'); return r && Array.isArray(r.moves) && r.moves.length && Date.now() - r.at < 30 * 864e5 ? r : null; } catch (e) { return null; }
  }
  function resumeSolo(r) {
    clearChat();
    S.mode = r.mode === 'ai' ? 'ai' : 'local'; S.tc = r.tc || ''; S.counted = !!r.counted;
    S.names = { w: 'White', b: 'Black' };
    if (S.mode === 'ai') { const my = r.my === 'b' ? 'b' : 'w', bot = Faces.bot(r.bot); S.ai = { color: other(my), bot: bot.id }; S.names[my] = myName(); S.names[other(my)] = bot.name; }
    dropWarn();
    const g = new Game(r.fen); for (const u of r.moves) if (!g.moveUci(String(u))) break;
    S.searchId++; S.thinking = false;
    S.review = null; S.reviewing = false; S.replay = null; S.puzzle = null; S.rush = null; S.pre = null; S.view = null; S.over = null; S.sel = -1; S.legal = []; S.renderedMoves = 0;
    S.game = g; S.clock = r.clock ? makeClock(r.clock.tc, r.clock.left) : null; S.flipped = !!r.flipped;
    FX.clear(); rebuildBoard(true); updateUI(true); closeModal(); stayAwake();
    const st = g.status();
    if (st.over) endGame(st); else maybeAI(ms(1200));
  }

  /* ---- as an app on the phone: install, work offline, keep the screen on ---- */
  let installEvent = null, lock = null;
  const standalone = () => window.matchMedia('(display-mode: standalone)').matches || navigator.standalone;
  const isApple = /iP(hone|ad|od)/.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
  window.addEventListener('beforeinstallprompt', (e) => { e.preventDefault(); installEvent = e; const b = $('mInstall'); if (b) offerInstall(b); });
  function offerInstall(b) {
    if (standalone() || !(installEvent || isApple)) return;
    b.classList.remove('hidden');
    b.onclick = async () => {
      if (installEvent) { installEvent.prompt(); const r = await installEvent.userChoice; if (r.outcome === 'accepted') { installEvent = null; b.classList.add('hidden'); } return; }
      showModal(`${head('Put it on your Home Screen', 'It then opens full screen, like an app.')}<div class="stack"><div class="steps"><div class="step"><span>Tap the <b>Share</b> button of your browser.</span></div><div class="step"><span>Choose <b>Add to Home Screen</b>.</span></div></div><button class="btn dark" id="inOk">Got it</button></div>`, () => { $('inOk').onclick = openLobby; }, { narrow: true });
    };
  }
  if ('serviceWorker' in navigator && location.protocol === 'https:') navigator.serviceWorker.register('sw.js').catch(() => {});
  async function stayAwake() { if (!navigator.wakeLock || !compact.matches || lock || document.hidden) return; try { lock = await navigator.wakeLock.request('screen'); lock.addEventListener('release', () => { lock = null; }); } catch (e) { /* not allowed right now */ } }
  document.addEventListener('visibilitychange', () => { if (!document.hidden && S.game.history.length && !S.over) stayAwake(); });

  UI = Screens({ $, esc, I, S, prefs, savePrefs, applyPrefs, showModal, closeModal, head, toast, leaveThen, startAI, openLocalSetup, openHost, openJoin, openManual, savedRoom, resumeRoom, savedSolo, resumeSolo,
    startPuzzle, startRush, sidesPicker, bindPicker, timePicker, bindTime, bindName, updateBar, humanColor, faceOf, newGameButton, beginReview, copyText, loadGame, set3D, setMode, renderMarks, BOARDS, SETS, COLOR_NAME, myName, myFace,
    academy: () => AC, install: offerInstall, flipped: () => S.flipped, box: () => els.modalBox, modalSignal: () => modalAbort.signal,
    profileChanged() { const me = humanColor(); if (me) S.names[me] = myName(); updateUI(); } });
  AC = Academy({ $, esc, I, S, prefs, showModal, closeModal, head, toast, bindPicker, confirmBox, leaveThen, leaveOnline, clearGame, clearChat, openLobby, openChat, chatOpen: () => chat.open, myName, box: () => els.modalBox, av: UI.av, mini: UI.mini,
    newGame, afterMove, syncPieces, renderMarks, updateUI, badge, bubble, center, clearSelection, setView, set3D, flip, beginReview, untopple, wide: () => wide.matches,
    show(rec) { slideTo(rec); if (!V3.on) Sound.move(); renderMarks(); updateUI(); } });
  AC.handle($('btnHome'));

  /* ================= BOOT ================= */
  applyPrefs();
  rebuildBoard(true);
  updateUI();
  paintSwitch();
  if (prefs.view === '3d') set3D(true);
  const lastRoom = readRoom('sessionStorage');
  const joinCode = new URLSearchParams(location.search).get('join');
  if (joinCode) {
    history.replaceState(null, '', location.pathname);
    setTimeout(() => openJoin(joinCode, true), 300);
  } else if (lastRoom) setTimeout(() => resumeRoom(lastRoom), 300); // refreshed in the middle of a game
  else setTimeout(openLobby, 800);

  window.__chessArena = { S };
})();
