/* Game review: lets the built-in engine look at every position of a finished game and grades each move.
   Also opening names, PGN text, the advantage graph and the picture you can share. No app state in here. */
(function () {
  'use strict';
  const { Game, other, VALUE, sqName } = Chess;

  /* ================= OPENINGS ================= */
  const BOOK = `e4|King’s pawn
d4|Queen’s pawn
c4|English opening
Nf3|Réti opening
b3|Nimzo-Larsen attack
f4|Bird’s opening
g3|King’s fianchetto
b4|Polish opening
g4|Grob’s attack
Nc3|Van Geet opening
e4 e5|Open game
e4 e5 Nf3|King’s knight opening
e4 e5 Nf3 Nc6|King’s knight opening
e4 e5 Nf3 Nc6 Bb5|Ruy Lopez
e4 e5 Nf3 Nc6 Bb5 a6|Ruy Lopez, Morphy defence
e4 e5 Nf3 Nc6 Bb5 a6 Ba4|Ruy Lopez, Morphy defence
e4 e5 Nf3 Nc6 Bb5 a6 Ba4 Nf6 O-O|Ruy Lopez, main line
e4 e5 Nf3 Nc6 Bb5 a6 Bxc6|Ruy Lopez, exchange variation
e4 e5 Nf3 Nc6 Bb5 Nf6|Ruy Lopez, Berlin defence
e4 e5 Nf3 Nc6 Bb5 d6|Ruy Lopez, Steinitz defence
e4 e5 Nf3 Nc6 Bb5 f5|Ruy Lopez, Schliemann defence
e4 e5 Nf3 Nc6 Bc4|Italian game
e4 e5 Nf3 Nc6 Bc4 Bc5|Italian game, Giuoco piano
e4 e5 Nf3 Nc6 Bc4 Bc5 c3|Italian game, Giuoco piano
e4 e5 Nf3 Nc6 Bc4 Bc5 b4|Evans gambit
e4 e5 Nf3 Nc6 Bc4 Nf6|Two knights defence
e4 e5 Nf3 Nc6 Bc4 Nf6 Ng5|Two knights, knight attack
e4 e5 Nf3 Nc6 Bc4 Nf6 Ng5 d5 exd5 Nxd5 Nxf7|Fried liver attack
e4 e5 Nf3 Nc6 Bc4 Be7|Hungarian defence
e4 e5 Nf3 Nc6 d4|Scotch game
e4 e5 Nf3 Nc6 d4 exd4 Nxd4|Scotch game
e4 e5 Nf3 Nc6 d4 exd4 Bc4|Scotch gambit
e4 e5 Nf3 Nc6 Nc3|Three knights opening
e4 e5 Nf3 Nc6 Nc3 Nf6|Four knights game
e4 e5 Nf3 Nc6 c3|Ponziani opening
e4 e5 Nf3 Nf6|Petrov’s defence
e4 e5 Nf3 d6|Philidor defence
e4 e5 Nf3 f6|Damiano defence
e4 e5 Nf3 d5|Elephant gambit
e4 e5 Nf3 f5|Latvian gambit
e4 e5 Nc3|Vienna game
e4 e5 Nc3 Nf6 f4|Vienna gambit
e4 e5 Bc4|Bishop’s opening
e4 e5 f4|King’s gambit
e4 e5 f4 exf4|King’s gambit accepted
e4 e5 f4 Bc5|King’s gambit declined
e4 e5 d4|Centre game
e4 e5 d4 exd4 c3|Danish gambit
e4 e5 Qh5|Wayward queen attack
e4 e5 Qf3|Napoleon opening
e4 e5 Ke2|Bongcloud attack
e4 c5|Sicilian defence
e4 c5 Nf3|Sicilian defence
e4 c5 Nf3 d6|Sicilian defence
e4 c5 Nf3 d6 d4 cxd4 Nxd4|Open Sicilian
e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 a6|Sicilian, Najdorf
e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 g6|Sicilian, Dragon
e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 Nc6|Sicilian, Classical
e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 e6|Sicilian, Scheveningen
e4 c5 Nf3 d6 Bb5+|Sicilian, Moscow variation
e4 c5 Nf3 Nc6|Old Sicilian
e4 c5 Nf3 Nc6 Bb5|Sicilian, Rossolimo
e4 c5 Nf3 Nc6 d4 cxd4 Nxd4 g6|Sicilian, accelerated Dragon
e4 c5 Nf3 Nc6 d4 cxd4 Nxd4 Nf6 Nc3 e5|Sicilian, Sveshnikov
e4 c5 Nf3 e6|Sicilian, French variation
e4 c5 Nf3 e6 d4 cxd4 Nxd4 a6|Sicilian, Kan
e4 c5 Nf3 e6 d4 cxd4 Nxd4 Nc6|Sicilian, Taimanov
e4 c5 Nc3|Closed Sicilian
e4 c5 c3|Sicilian, Alapin
e4 c5 d4 cxd4 c3|Smith-Morra gambit
e4 c5 f4|Sicilian, Grand Prix attack
e4 e6|French defence
e4 e6 d4 d5|French defence
e4 e6 d4 d5 e5|French, advance variation
e4 e6 d4 d5 exd5|French, exchange variation
e4 e6 d4 d5 Nc3|French defence
e4 e6 d4 d5 Nc3 Bb4|French, Winawer
e4 e6 d4 d5 Nc3 Nf6|French, Classical
e4 e6 d4 d5 Nd2|French, Tarrasch
e4 c6|Caro-Kann defence
e4 c6 d4 d5|Caro-Kann defence
e4 c6 d4 d5 e5|Caro-Kann, advance variation
e4 c6 d4 d5 exd5|Caro-Kann, exchange variation
e4 c6 d4 d5 Nc3 dxe4 Nxe4|Caro-Kann, main line
e4 c6 d4 d5 f3|Caro-Kann, Fantasy variation
e4 d5|Scandinavian defence
e4 d5 exd5 Qxd5|Scandinavian defence
e4 d5 exd5 Nf6|Scandinavian, modern variation
e4 Nf6|Alekhine’s defence
e4 Nf6 e5|Alekhine’s defence
e4 d6|Pirc defence
e4 d6 d4 Nf6 Nc3 g6|Pirc defence
e4 g6|Modern defence
e4 Nc6|Nimzowitsch defence
e4 b6|Owen’s defence
e4 a6|St. George defence
d4 d5|Closed game
d4 d5 c4|Queen’s gambit
d4 d5 c4 e6|Queen’s gambit declined
d4 d5 c4 e6 Nc3 Nf6 Bg5|Queen’s gambit declined
d4 d5 c4 e6 Nc3 c5|Tarrasch defence
d4 d5 c4 dxc4|Queen’s gambit accepted
d4 d5 c4 c6|Slav defence
d4 d5 c4 c6 Nf3 Nf6 Nc3 e6|Semi-Slav defence
d4 d5 c4 e5|Albin countergambit
d4 d5 c4 Nc6|Chigorin defence
d4 d5 Bf4|London system
d4 d5 Nf3 Nf6 Bf4|London system
d4 Nf6 Bf4|London system
d4 Nf6 Nf3 e6 Bf4|London system
d4 d5 e4|Blackmar-Diemer gambit
d4 d5 Nc3 Nf6 Bg5|Richter-Veresov attack
d4 d5 Nf3 Nf6 e3|Colle system
d4 Nf6|Indian defence
d4 Nf6 c4|Indian defence
d4 Nf6 c4 e6 Nc3 Bb4|Nimzo-Indian defence
d4 Nf6 c4 e6 Nf3 b6|Queen’s Indian defence
d4 Nf6 c4 e6 Nf3 Bb4+|Bogo-Indian defence
d4 Nf6 c4 e6 g3|Catalan opening
d4 Nf6 c4 g6|King’s Indian setup
d4 Nf6 c4 g6 Nc3 Bg7|King’s Indian defence
d4 Nf6 c4 g6 Nc3 d5|Grünfeld defence
d4 Nf6 c4 c5|Benoni defence
d4 Nf6 c4 c5 d5 b5|Benko gambit
d4 Nf6 c4 e5|Budapest gambit
d4 Nf6 Bg5|Trompowsky attack
d4 f5|Dutch defence
d4 e6|Horwitz defence
d4 c5|Old Benoni
d4 e5|Englund gambit
c4 e5|English, reversed Sicilian
c4 c5|English, symmetrical
c4 Nf6|English, Anglo-Indian
Nf3 d5 c4|Réti opening
Nf3 d5 g3|King’s Indian attack`.split('\n').map((l) => l.split('|'));
  const book = new Map(BOOK);
  /** -> { name, ply } of the longest known opening this game went through */
  function opening(sans) {
    for (let n = Math.min(sans.length, 12); n > 0; n--) { const name = book.get(sans.slice(0, n).join(' ')); if (name) return { name, ply: n }; }
    return null;
  }

  /* ================= ANALYSIS ================= */
  const MATE = ChessAI.MATE;
  const isMate = (cp) => Math.abs(cp) > MATE - 200;
  /** chance to win in percent, from a score in hundredths of a pawn */
  const win = (cp) => (isMate(cp) ? (cp > 0 ? 100 : 0) : 100 / (1 + Math.exp(-0.00368208 * cp)));
  const cpText = (cp) => (isMate(cp) ? `${cp < 0 ? '-' : ''}M${Math.max(1, Math.ceil((MATE - Math.abs(cp)) / 2))}` : `${cp > 0 ? '+' : ''}${(cp / 100).toFixed(1)}`);
  const KINDS = {
    brilliant: ['!!', 'Brilliant'], great: ['!', 'Great find'], best: ['★', 'Best move'], good: ['✓', 'Good move'], book: ['≡', 'Opening move'],
    inaccuracy: ['?!', 'Inaccuracy'], mistake: ['?', 'Mistake'], blunder: ['??', 'Blunder'],
  };

  function workers(n) {
    const src = '(' + ChessEngineModule.toString() + ')(self);self.onmessage=function(e){var r=null;try{r=self.ChessAI.think(e.data.input);}catch(x){}self.postMessage({id:e.data.id,res:r});};';
    const url = URL.createObjectURL(new Blob([src], { type: 'application/javascript' }));
    const list = Array.from({ length: n }, () => new Worker(url));
    setTimeout(() => URL.revokeObjectURL(url), 5000);
    return list;
  }

  /** did this move knowingly put a piece where it can be taken for less? */
  function sacrifice(before, rec) {
    const v = VALUE[rec.promo ? rec.promoPiece : rec.piece[1]];
    if (v < 3 || rec.piece[1] === 'k') return false;
    const g = new Game(before); g.moveUci(rec.uci);
    let worst = 0;
    for (const m of g.allLegal()) {
      if (m.to !== rec.to) continue;
      const t = new Game(g.fen()); t.move(m.from, m.to);
      const back = t.allLegal().some((x) => x.to === rec.to);
      worst = Math.max(worst, v - (back ? VALUE[m.piece[1]] : 0));
    }
    return worst - (rec.captured ? VALUE[rec.captured[1]] : 0) >= 2;
  }

  /** Look at a whole game. `alive` lets the caller call it off, `progress` gets 0..1. Resolves to null when called off. */
  function analyse(startFen, ucis, { alive = () => true, progress = () => {} } = {}) {
    const g = new Game(startFen), at = [];
    const note = () => { const st = g.status(), legal = g.allLegal().length; at.push({ fen: g.fen(), turn: g.turn, legal, fixed: st.over ? (st.winner ? (st.winner === 'w' ? MATE : -MATE) : 0) : null, input: { board: g.board.slice(), turn: g.turn, castle: { ...g.castle }, ep: g.ep, lv: { depth: 7, time: 300, noise: 0 } } }); };
    note();
    for (const u of ucis) { if (!g.moveUci(u)) break; note(); }
    const h = g.history, ev = new Array(at.length).fill(0), top = new Array(at.length).fill(null);
    return new Promise((resolve) => {
      let pool = [];
      try { pool = workers(Math.max(1, Math.min(4, Math.floor((navigator.hardwareConcurrency || 2) / 2)))); } catch (e) { /* no workers: below */ }
      let next = 0, done = 0, ended = false;
      const finish = (r) => { if (ended) return; ended = true; pool.forEach((w) => w.terminate()); resolve(r); };
      const take = (i, res) => {
        if (res) { ev[i] = Math.round(res.score) * (at[i].turn === 'w' ? 1 : -1); top[i] = { from: res.from, to: res.to, uci: sqName(res.from) + sqName(res.to) + (res.promo || '') }; }
        progress(++done / at.length);
        if (done === at.length) finish(grade(at, h, ev, top));
      };
      const feed = (run) => {
        if (ended) return;
        if (!alive()) { finish(null); return; }
        while (next < at.length && at[next].fixed !== null) { ev[next] = at[next].fixed; next++; take(-1, null); if (ended) return; }
        if (next < at.length) run(next++);
      };
      if (pool.length) {
        pool.forEach((w) => {
          const run = (i) => w.postMessage({ id: i, input: at[i].input });
          w.onmessage = (e) => { take(e.data.id, e.data.res); feed(run); };
          w.onerror = () => finish(null);
          feed(run);
        });
      } else {
        const run = (i) => setTimeout(() => { take(i, ChessAI.think(at[i].input)); feed(run); }, 8);
        feed(run);
      }
    });
  }

  function grade(at, h, ev, top) {
    const op = at[0].fen === Chess.START ? opening(h.map((x) => x.san)) : null, kind = [], acc = { w: [], b: [] }, count = { w: {}, b: {} }, best = [];
    let lost = 0;
    h.forEach((rec, i) => {
      const s = rec.color === 'w' ? 1 : -1, a = win(s * ev[i]), b = win(s * ev[i + 1]), loss = Math.max(0, a - b), t = top[i], same = !!t && t.uci === rec.uci;
      let k;
      if (op && i < op.ply) k = 'book';
      else if (at[i].legal === 1) k = 'good';
      else if ((same || loss < 1.5) && b >= 45 && a < 97 && sacrifice(at[i].fen, rec)) k = 'brilliant';
      else if ((same || loss < 2) && lost >= 13 && a < 99.5) k = 'great';
      else if (same || loss < 0.6) k = 'best';
      else k = loss < 5.5 ? 'good' : loss < 11 ? 'inaccuracy' : loss < 21 ? 'mistake' : 'blunder';
      kind.push(k); lost = k === 'book' ? 0 : loss;
      count[rec.color][k] = (count[rec.color][k] || 0) + 1;
      acc[rec.color].push(Math.max(0, Math.min(100, 103.1668 * Math.exp(-0.04354 * loss) - 3.1669)));
      if (t && !same) { const g = new Game(at[i].fen), r = g.moveUci(t.uci); best.push(r ? { ...t, san: r.san } : null); } else best.push(null);
    });
    const mean = (l) => { if (!l.length) return null; const m = l.reduce((x, y) => x + y, 0) / l.length, q = l.length / l.reduce((x, y) => x + 1 / Math.max(y, 5), 0); return Math.round((m + q) / 2); };
    return { ev, kind, best, count, opening: op, acc: { w: mean(acc.w), b: mean(acc.b) } };
  }

  /** the line of who was better, move by move. White is the light area at the bottom. */
  function graph(R, cur) {
    const n = Math.max(1, R.ev.length - 1), y = R.ev.map((e) => 100 - Math.max(3, Math.min(97, win(e))));
    const pts = y.map((v, i) => `${((i / n) * 100).toFixed(2)},${v.toFixed(1)}`).join(' L');
    const dots = R.kind.map((k, i) => (['brilliant', 'great', 'mistake', 'blunder'].includes(k) ? `<i class="q-${k}" style="left:${(((i + 1) / n) * 100).toFixed(2)}%;top:${y[i + 1].toFixed(1)}%"></i>` : '')).join('');
    return `<svg viewBox="0 0 100 100" preserveAspectRatio="none"><path class="g-w" d="M0,100 L${pts} L100,100Z"/><path class="g-l" d="M${pts}"/><path class="g-m" d="M0,50 H100"/></svg>${dots}${cur === undefined ? '' : `<b style="left:${((cur / n) * 100).toFixed(2)}%"></b>`}`;
  }

  function pgn({ names, result, date, sans, tc }) {
    const d = new Date(date || Date.now()), p = (v) => String(v).padStart(2, '0');
    const tag = (k, v) => `[${k} "${String(v).replace(/["\\]/g, '')}"]`;
    let body = '';
    sans.forEach((s, i) => { body += (i % 2 ? '' : `${i / 2 + 1}. `) + s + ' '; });
    return [tag('Event', 'Chess Arena'), tag('Date', `${d.getFullYear()}.${p(d.getMonth() + 1)}.${p(d.getDate())}`), tag('White', names.w), tag('Black', names.b), tag('Result', result), ...(tc ? [tag('TimeControl', tc)] : [])].join('\n') +
      '\n\n' + (body + result).replace(/(.{1,78})(\s|$)/g, '$1\n').trim() + '\n';
  }

  /* ================= THE PICTURE TO SHARE ================= */
  const picture = (svg) => new Promise((ok, no) => { const i = new Image(); i.onload = () => ok(i); i.onerror = no; i.src = 'data:image/svg+xml;charset=utf-8,' + encodeURIComponent(svg); });
  /** Draws the final board with both players. Colours come from the page, so it matches the board you play on. */
  async function card({ board, last, flipped, title, sub, players, bg }) {
    const W = 1080, H = 1350, c = document.createElement('canvas'); c.width = W; c.height = H;
    const x = c.getContext('2d'), css = getComputedStyle(document.documentElement), v = (n) => css.getPropertyValue(n).trim();
    const font = (w, s, f = 'DM Sans') => `${w} ${s}px "${f}", system-ui, sans-serif`;
    if (document.fonts && document.fonts.load) await Promise.all([document.fonts.load(font(800, 80, 'Bricolage Grotesque')), document.fonts.load(font(700, 34))]).catch(() => {});
    x.fillStyle = bg; x.fillRect(0, 0, W, H);
    const fit = (text, size, max, w, f) => { do { x.font = font(w, size, f); size -= 2; } while (x.measureText(text).width > max && size > 14); };
    x.fillStyle = '#1C1A17'; x.textBaseline = 'alphabetic';
    fit(title, 92, W - 120, 800, 'Bricolage Grotesque'); x.fillText(title, 60, 132);
    x.globalAlpha = 0.65; fit(sub, 36, W - 120, 600); x.fillText(sub, 60, 186); x.globalAlpha = 1;
    const B = 880, bx = (W - B) / 2, by = 226, s = B / 8;
    x.save(); x.beginPath(); x.roundRect(bx, by, B, B, 30); x.clip();
    const paint = (code) => { const w = code[0] === 'w', q = w ? 'w' : 'b';
      return Pieces.svg(code).replace('<svg ', '<svg xmlns="http://www.w3.org/2000/svg" width="220" height="220" ').replace('aria-hidden="true">', `><defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="0.25">${[0, 0.42, 0.78, 1].map((o, i) => `<stop offset="${o}" stop-color="${v(`--${q}${i + 1}`)}"/>`).join('')}</linearGradient></defs><style>.body{fill:url(#g);stroke:${v(`--${q}s`)};stroke-width:3;stroke-linejoin:round}.d{fill:none;stroke:${v(`--${q}s`)};stroke-width:2.6;stroke-linecap:round}.e{fill:${v(`--${q}e`)}}.hl{fill:#fff;opacity:${w ? 1 : 0.3}}.hs{fill:none;stroke:#fff;stroke-width:3;stroke-linecap:round;opacity:${w ? 1 : 0.22}}.sh{fill:rgba(0,0,0,.18)}</style>`); };
    const art = {};
    for (const code of new Set(board.filter(Boolean))) art[code] = await picture(paint(code));
    for (let i = 0; i < 64; i++) {
      const r = flipped ? 7 - (i >> 3) : i >> 3, f = flipped ? 7 - (i & 7) : i & 7;
      x.fillStyle = ((i >> 3) + (i & 7)) % 2 ? v('--dark') : v('--light'); x.fillRect(bx + f * s, by + r * s, s + 1, s + 1);
      if (last && (i === last.from || i === last.to)) { x.fillStyle = `rgba(${v('--hl-rgb')}, .34)`; x.fillRect(bx + f * s, by + r * s, s + 1, s + 1); }
    }
    for (let i = 0; i < 64; i++) if (board[i]) { const r = flipped ? 7 - (i >> 3) : i >> 3, f = flipped ? 7 - (i & 7) : i & 7; x.drawImage(art[board[i]], bx + f * s, by + r * s, s, s); }
    x.restore();
    for (let k = 0; k < 2; k++) {
      const p = players[k], px = k ? W - 60 : 60, y = 1152, dir = k ? -1 : 1;
      x.fillStyle = p.bg; x.beginPath(); x.roundRect(k ? px - 124 : px, y, 124, 124, 34); x.fill();
      x.drawImage(await picture(p.face.replace('<svg ', '<svg xmlns="http://www.w3.org/2000/svg" width="248" height="248" ')), (k ? px - 124 : px) + 5, y + 5, 114, 114);
      x.fillStyle = '#1C1A17'; x.textAlign = k ? 'right' : 'left';
      fit(p.name, 42, 330, 800, 'Bricolage Grotesque'); x.fillText(p.name, px + dir * 146, y + 56);
      x.globalAlpha = 0.65; x.font = font(600, 30); x.fillText(p.note, px + dir * 146, y + 98); x.globalAlpha = 1;
    }
    x.textAlign = 'center'; x.globalAlpha = 0.5; x.font = font(700, 26); x.fillText('Chess Arena', W / 2, 1322); x.globalAlpha = 1;
    return new Promise((ok) => c.toBlob(ok, 'image/png'));
  }

  window.Review = { analyse, opening, graph, pgn, card, win, cpText, isMate, KINDS, BOOK };
})();
