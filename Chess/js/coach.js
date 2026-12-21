/* The coach: looks at any position or move and says in plain words what is going on.
   explain() = what a move does and what is wrong with it, plan() = what to do next, look() = the engine's best few moves,
   judge() = how good a move was and why. No app state in here. */
(function () {
  'use strict';
  const { Game, other, sqName, sqIdx } = Chess;
  const NAME = { p: 'pawn', n: 'knight', b: 'bishop', r: 'rook', q: 'queen', k: 'king' };
  const V = { p: 1, n: 3, b: 3.1, r: 5, q: 9, k: 99 };
  const N = [[-2, -1], [-2, 1], [-1, -2], [-1, 2], [1, -2], [1, 2], [2, -1], [2, 1]], B4 = [[-1, -1], [-1, 1], [1, -1], [1, 1]], R4 = [[-1, 0], [1, 0], [0, -1], [0, 1]], ALL8 = B4.concat(R4);
  const RAYS = { b: B4, r: R4, q: ALL8 };
  const on = (r, f) => r >= 0 && r < 8 && f >= 0 && f < 8;
  const S = sqIdx, CENTRE = ['d4', 'e4', 'd5', 'e5'].map(S);
  const HOME = { w: { n: ['b1', 'g1'].map(S), b: ['c1', 'f1'].map(S), q: S('d1'), k: S('e1') }, b: { n: ['b8', 'g8'].map(S), b: ['c8', 'f8'].map(S), q: S('d8'), k: S('e8') } };
  /** how far up the board a square is for that colour, 1 to 8 */
  const rank = (sq, c) => (c === 'w' ? 8 - (sq >> 3) : 1 + (sq >> 3));
  const copy = (g) => new Game(g.fen());
  const list = (a) => (a.length < 2 ? a.join('') : a.slice(0, -1).join(', ') + ' and ' + a[a.length - 1]);
  const cap = (s) => s.charAt(0).toUpperCase() + s.slice(1);

  /* ---------------- the board, seen by a player ---------------- */
  /** every square this piece covers, also those of its own side (it protects them) */
  function seen(b, sq) {
    const p = b[sq], r = sq >> 3, f = sq & 7, out = [];
    if (!p) return out;
    if (p[1] === 'p') { const d = p[0] === 'w' ? -1 : 1; for (const k of [-1, 1]) if (on(r + d, f + k)) out.push((r + d) * 8 + f + k); return out; }
    if (p[1] === 'n' || p[1] === 'k') { for (const [x, y] of p[1] === 'n' ? N : ALL8) if (on(r + x, f + y)) out.push((r + x) * 8 + f + y); return out; }
    for (const [x, y] of RAYS[p[1]]) { let a = r + x, c = f + y; while (on(a, c)) { out.push(a * 8 + c); if (b[a * 8 + c]) break; a += x; c += y; } }
    return out;
  }
  function covers(b, i, sq) {
    const p = b[i], dr = (sq >> 3) - (i >> 3), df = (sq & 7) - (i & 7), a = Math.abs(dr), c = Math.abs(df);
    switch (p[1]) {
      case 'p': return c === 1 && dr === (p[0] === 'w' ? -1 : 1);
      case 'n': return a * c === 2;
      case 'k': return Math.max(a, c) === 1;
      default: {
        if (!(a || c) || !((p[1] !== 'r' && a === c) || (p[1] !== 'b' && (!a || !c)))) return false;
        const step = Math.sign(dr) * 8 + Math.sign(df);
        for (let s = i + step; s !== sq; s += step) if (b[s]) return false;
        return true;
      }
    }
  }
  const hitters = (b, sq, c) => { const out = []; for (let i = 0; i < 64; i++) if (b[i] && b[i][0] === c && i !== sq && covers(b, i, sq)) out.push(i); return out; };
  const kingOf = (b, c) => b.indexOf(c + 'k');
  const inCheck = (b, c) => hitters(b, kingOf(b, c), other(c)).length > 0;
  /** what colour c wins by taking on this square, if both sides trade there sensibly */
  function see(b, to, c) {
    const t = b[to]; if (!t || t[0] === c) return 0;
    for (const from of hitters(b, to, c).sort((x, y) => V[b[x][1]] - V[b[y][1]])) {
      const n = b.slice(); n[to] = b[from]; n[from] = null;
      if (inCheck(n, c)) continue; // it is pinned, or the king would walk into check
      return Math.max(0, V[t[1]] - see(n, to, other(c)));
    }
    return 0;
  }
  /** pieces of colour c that the other side can win right now */
  const loose = (b, c) => { const out = []; for (let i = 0; i < 64; i++) if (b[i] && b[i][0] === c && b[i][1] !== 'k') { const gain = see(b, i, other(c)); if (gain > 0.5) out.push({ sq: i, gain }); } return out.sort((x, y) => y.gain - x.gain); };
  const minorsHome = (b, c) => [...HOME[c].n.filter((s) => b[s] === c + 'n'), ...HOME[c].b.filter((s) => b[s] === c + 'b')];
  const pawnsOn = (b, f, c) => { const out = []; for (let r = 0; r < 8; r++) { const p = b[r * 8 + f]; if (p && p[1] === 'p' && (!c || p[0] === c)) out.push(r * 8 + f); } return out; };
  const heavy = (b) => b.reduce((s, p) => s + (p && !'pk'.includes(p[1]) ? V[p[1]] : 0), 0);
  function passed(b, sq) { const c = b[sq][0], f = sq & 7, r = rank(sq, c); return ![f - 1, f, f + 1].some((x) => x >= 0 && x < 8 && pawnsOn(b, x, other(c)).some((s) => rank(s, c) > r)); }
  /** no enemy pawn can ever chase a piece away from here */
  function outpost(b, sq, c) { const f = sq & 7, r = rank(sq, c); return ![f - 1, f + 1].some((x) => x >= 0 && x < 8 && pawnsOn(b, x, other(c)).some((s) => rank(s, c) > r)); }
  /** the same position with the other side to move, to see what they are up to */
  function pass(g, c) { const t = copy(g); t.turn = c; t.ep = -1; return t; }
  function mateIn1(g) { for (const m of g.allLegal()) { const t = copy(g), r = t.move(m.from, m.to, 'q'); if (r && r.san.endsWith('#')) return r; } return null; }

  /* ================= WHAT A MOVE DOES ================= */
  /** g = the position before, uci = the move, me = whose eyes to look through ('w', 'b' or null).
      -> { rec, facts: [{ k, w, t, sq, ar }], cons: [same], text } ; w is how much it matters */
  function explain(g, uci, me) {
    const c = g.turn, o = other(c), A = g.board, g2 = copy(g), rec = g2.moveUci(uci);
    if (!rec) return null;
    const B = g2.board, t = rec.piece[1], from = rec.from, to = rec.to, F = [], C = [], full = g.full, npm = heavy(A), early = full <= 12 && npm > 44;
    const add = (k, w, text, sq = [], ar = []) => F.push({ k, w, t: text, sq, ar }), con = (k, w, text, sq = [], ar = []) => C.push({ k, w, t: text, sq, ar });
    const whose = (x) => (me ? (x === me ? 'your' : 'their') : x === 'w' ? 'White’s' : 'Black’s');
    const the = (sq, b = B) => `${whose(b[sq][0])} ${NAME[b[sq][1]]} on ${sqName(sq)}`;
    const mine = NAME[t], over = g2.status(), mate = over.reason === 'checkmate';
    const risk = see(B, to, o); // what they win by taking the piece that just moved
    const prev = g.history[g.history.length - 1];

    if (mate) add('mate', 100, 'is checkmate', [g2.kingSq(o)]);
    if (rec.promo) add('promo', 95, `turns the pawn into a ${NAME[rec.promoPiece]}`, [to]);
    if (rec.check && !mate) add('check', 78, 'gives check', [], hitters(B, kingOf(B, o), c).slice(0, 1).map((s) => [s, kingOf(B, o)]));
    if (rec.castle) add('castle', 76, `tucks ${whose(c)} king away and brings a rook into play`, [to]);
    const wasCheck = g.inCheck();
    if (wasCheck) {
      const by = hitters(A, kingOf(A, c), o)[0];
      add('out', 71, t === 'k' ? 'steps out of check' : rec.captured && rec.captureSq === by ? 'takes the piece that gave check' : 'blocks the check', [to]);
    }
    if (rec.captured) {
      const got = V[rec.captured[1]], net = got - risk, what = NAME[rec.captured[1]], back = prev && prev.captured && prev.to === to;
      if (rec.enpassant) add('take', 84, 'takes the pawn in passing (en passant)', [to]);
      else if (back && net - V[prev.captured[1]] < 0.9) add('take', 72, `takes back on ${sqName(to)}`, [to]);
      else if (net > 0.6) add('take', 92, risk < 0.5 ? `wins ${whose(o)} ${what} on ${sqName(to)}` : `wins a ${what} for a ${mine}`, [to]);
      else if (net > -0.6) add('take', 67, what === mine ? `trades ${what}s on ${sqName(to)}` : `trades the ${mine} for a ${what}`, [to]);
      else if (!mate) add('sac', 86, `gives up a ${mine} for a ${what}`, [to]);
    }
    // the other side's threats that are gone now
    if (!wasCheck && !mate) {
      const was = mateIn1(pass(g, o)), still = was && mateIn1(pass(g2, o));
      if (was && !still) add('stop', 87, `stops the threat of ${was.san}`, [was.to]);
    }
    const lossNow = new Map(loose(B, c).map((x) => [x.sq, x.gain])), lossWas = new Map(loose(A, c).map((x) => [x.sq, x.gain]));
    if (!rec.captured && !rec.castle && lossWas.has(from) && !lossNow.has(to)) add('save', 63, `moves the attacked ${mine} to safety`, [to]);
    const kept = [...lossWas.keys()].filter((s) => s !== from && B[s] && B[s][0] === c && !lossNow.has(s));
    if (kept.length) add('guard', 65, `protects ${the(kept[0])}`, [kept[0]], covers(B, to, kept[0]) ? [[to, kept[0]]] : []);

    // new attacks
    const hits = [], opened = [];
    for (let s = 0; s < 64; s++) {
      if (!B[s] || B[s][0] !== o) continue;
      const now = hitters(B, s, c); if (!now.length) continue;
      const old = A[s] ? hitters(A, s, c) : [], gain = B[s][1] === 'k' ? 99 : see(B, s, c);
      if (now.includes(to) && !old.includes(from)) hits.push({ s, gain, alone: !hitters(B, s, o).length });
      else { const x = now.find((i) => i !== to && !old.includes(i)); if (x !== undefined && gain > 0.6) opened.push([x, s]); }
    }
    hits.sort((x, y) => y.gain - x.gain || V[B[y.s][1]] - V[B[x.s][1]]);
    const big = hits.filter((h) => h.gain > 0.9);
    const short = (s) => (B[s][1] === 'k' || B[s][1] === 'q' ? `the ${NAME[B[s][1]]}` : `the ${NAME[B[s][1]]} on ${sqName(s)}`);
    if (!mate && risk < 0.5) {
      if (big.length > 1) add('fork', 90, `${t === 'n' || t === 'p' ? 'forks' : 'attacks both'} ${list(big.slice(0, 3).map((h) => short(h.s)))}`, big.map((h) => h.s), big.slice(0, 3).map((h) => [to, h.s]));
      else if (big.length && B[big[0].s][1] !== 'k') { const h = big[0]; add('hit', t === 'p' ? 66 : 64, `${t === 'p' && B[h.s][1] !== 'p' ? 'chases' : 'attacks'} ${h.alone && V[B[h.s][1]] < V[t] + 0.5 ? the(h.s).replace(' ', ' unprotected ') : the(h.s)}`, [h.s], [[to, h.s]]); }
      else {
        const p = hits.find((h) => B[h.s][1] === 'p' && (CENTRE.includes(h.s) || t === 'p'));
        if (p) add('press', t === 'p' ? 58 : 52, t === 'p' ? `challenges ${the(p.s)}` : `puts pressure on ${the(p.s)}`, [p.s], [[to, p.s]]);
      }
    }
    if (opened.length && !mate) add('open', 73, `uncovers an attack on ${the(opened[0][1])}`, [opened[0][1]], [opened[0]]);
    // pins
    if (RAYS[t]) {
      for (const [x, y] of RAYS[t]) {
        let r = (to >> 3) + x, f = (to & 7) + y, a = -1;
        for (; on(r, f); r += x, f += y) {
          const s = r * 8 + f; if (!B[s]) continue;
          if (B[s][0] !== o) break;
          if (a < 0) { a = s; if ('kq'.includes(B[s][1])) break; continue; }
          if (B[s][1] === 'k' || (B[s][1] === 'q' && B[a][1] !== 'p')) add('pin', 68, `pins ${the(a)} to the ${NAME[B[s][1]]}`, [a, s], [[to, a]]);
          break;
        }
      }
    }
    if (!rec.check && !over.over) { const m = mateIn1(pass(g2, c)); if (m) add('mating', 88, `threatens ${m.san}, checkmate`, [m.to], [[m.from, m.to]]); }

    // getting the pieces out
    const see2 = seen(B, to), eyes = see2.filter((s) => CENTRE.includes(s) && s !== from);
    if ((t === 'n' || t === 'b') && HOME[c][t].includes(from)) {
      const long = t === 'b' && ['b2', 'g2', 'b7', 'g7'].map(S).includes(to), weak = S(c === 'w' ? 'f7' : 'f2');
      if (long) add('dev', 57, 'puts the bishop on the long diagonal', [to]);
      else if (t === 'b' && early && see2.includes(weak) && B[weak]) add('dev', 57, `points the bishop at ${sqName(weak)}, next to ${whose(o)} king`, [weak], [[to, weak]]);
      else add('dev', 55, `brings the ${mine} into the game${t === 'n' && eyes.length ? ` with an eye on ${list(eyes.map(sqName))}` : ''}`, eyes);
    }
    if (t === 'p') {
      const f = to & 7, r = rank(to, c);
      if (CENTRE.includes(to) && !rec.captured) { const s = see2.filter((x) => !B[x] || B[x][0] !== c); add('centre', 57, `takes space in the centre${s.length ? ` and controls ${list(s.map(sqName))}` : ''}`, [to, ...s]); }
      else if (early && !rec.captured && (f === 2 || f === 5) && see2.some((s) => CENTRE.includes(s))) { const s = see2.find((x) => CENTRE.includes(x)); if (rank(s, c) >= 5 || rec.double) add('side', 49, `fights for ${sqName(s)} from the side`, [s]); }
      const bh = { g: 5, b: 2 }['abcdefgh'[f]];
      if (bh !== undefined && r === 3 && B[(c === 'w' ? 7 : 0) * 8 + bh] === c + 'b') add('fian', 48, `makes a home for the bishop on ${'abcdefgh'[f]}${c === 'w' ? 2 : 7}`, [(c === 'w' ? 6 : 1) * 8 + f]);
      const ahead = see2.find((s) => CENTRE.includes(s) && !B[s] && rank(s, c) === 4 && B[s + (c === 'w' ? 16 : -16)] === c + 'p' && !B[s + (c === 'w' ? 8 : -8)]);
      if (ahead !== undefined && r === 3) add('prep', 47, `gets ready to push ${sqName(ahead)}`, [ahead]);
      if ('ah'.includes('abcdefgh'[f]) && r === 3) {
        const spot = see2.find((s) => !B[s] && B.some((p, i) => p && p[0] === o && 'nb'.includes(p[1]) && covers(B, i, s)));
        if (spot !== undefined) add('keep', 46, `keeps ${whose(o)} pieces off ${sqName(spot)}`, [spot]);
      }
      if (passed(B, to) && r >= 5 && npm < 40) add('run', 60, 'pushes a passed pawn closer to promotion', [to]);
    }
    if (t === 'r' && !rec.captured) {
      const f = to & 7, own = pawnsOn(B, f, c).length, any = pawnsOn(B, f).length;
      if (!own && f !== (from & 7)) add('file', 59, any ? `puts the rook on the half-open ${'abcdefgh'[f]}-file` : `takes over the open ${'abcdefgh'[f]}-file`, [to]);
      else if (rank(to, c) === 7) add('file', 59, 'reaches the seventh rank, where it attacks pawns from the side', [to]);
      else if (early) add('file', 42, `lines the rook up behind the ${'abcdefgh'[f]}-pawn`, [to]);
    }
    if (t === 'n' && rank(to, c) >= 5 && outpost(B, to, c) && hitters(B, to, c).some((s) => B[s][1] === 'p')) add('post', 62, 'lands on an outpost where no pawn can chase it', [to]);
    // lines that open for the pieces behind
    const freed = [];
    for (let s = 0; s < 64; s++) if (A[s] && A[s] === B[s] && A[s][0] === c && 'bq'.includes(A[s][1]) && seen(B, s).length - seen(A, s).length >= 3) freed.push(s);
    if (freed.length) add('line', 45, `opens the way for the ${list(freed.map((s) => NAME[A[s][1]]).filter((x, i, a) => a.indexOf(x) === i))}`, freed);
    const lane = (b, k) => { const h = HOME[c].k; return k > 0 ? !b[h + 1] && !b[h + 2] : !b[h - 1] && !b[h - 2] && !b[h - 3]; };
    if (B[HOME[c].k] === c + 'k' && g2.castle[c === 'w' ? 'K' : 'k'] && lane(B, 1) && !lane(A, 1)) add('lane', 44, 'clears the way to castle', [HOME[c].k + 2]);
    if (t === 'k' && npm < 20 && !wasCheck) { const mid = (s) => Math.max(Math.abs((s >> 3) - 3.5), Math.abs((s & 7) - 3.5)); if (mid(to) < mid(from)) add('king', 50, 'brings the king toward the centre, where it is strong in an endgame', [to]); }
    const supp = CENTRE.find((s) => s !== to && B[s] === c + 'p' && covers(B, to, s) && !(A[from] && covers(A, from, s)) && hitters(B, s, o).length);
    if (supp !== undefined && !kept.includes(supp)) add('back', 43, `backs up the pawn on ${sqName(supp)}`, [supp], [[to, supp]]);
    if (!F.length || F.every((x) => x.w < 40)) {
      const more = see2.length - seen(A, from).length;
      add('quiet', 20, t === 'p' ? `gains a little space on the ${(to & 7) < 3 ? 'queenside' : (to & 7) > 4 ? 'kingside' : 'centre files'}` : more >= 2 ? `gives the ${mine} more room to work` : `improves the ${mine}`, [to]);
    }

    /* what is wrong with it */
    if (!mate) {
      const got = rec.captured ? V[rec.captured[1]] : 0;
      for (const [s, gain] of lossNow) {
        if (gain < 0.9 || gain - got < 0.6) continue;
        const by = hitters(B, s, o).slice(0, 1).map((x) => [x, s]), old = s !== to && gain - (lossWas.get(s) || 0) < 0.6;
        con('hang', (old ? 55 : 60) + gain, s === to ? `puts the ${mine} where it can be taken` : old ? `does nothing about the attack on ${the(s)}` : `leaves ${the(s)} without enough protection`, [s], by);
      }
      if (early && !rec.captured && !rec.check) {
        if (t === 'q' && from === HOME[c].q && full <= 6 && minorsHome(B, c).length >= 3) con('queen', 40, 'brings the queen out early, where smaller pieces can chase her', [to]);
        if ('nb'.includes(t) && !HOME[c][t].includes(from) && !lossWas.has(from) && minorsHome(B, c).length >= 2) con('twice', 32, 'moves the same piece again while others wait at home', minorsHome(B, c));
        if (t === 'n' && ((to & 7) === 0 || (to & 7) === 7)) con('rim', 30, 'puts a knight on the edge, where it reaches only a few squares', [to]);
        if (t === 'n' || t === 'b') { const p = to + (c === 'w' ? 8 : -8); if ((to & 7) > 2 && (to & 7) < 5 && rank(to, c) === 3 && B[p] === c + 'p') con('block', 31, `blocks the ${'abcdefgh'[to & 7]}-pawn`, [p]); }
      }
      if (npm > 40 && t === 'p' && !rec.captured && full <= 20) {
        const f = to & 7, k = kingOf(B, c), kf = k & 7;
        if ((f === 5 || f === 6) && kf >= 4 && !(f === 6 && rank(to, c) === 3) && !(f === 5 && rec.double && full <= 6 && kf === 4 && c === 'w')) con('weak', 38, `loosens the squares around ${whose(c)} king`, [k]);
      }
      if (t === 'k' && !rec.castle && npm > 40 && (g.castle[c === 'w' ? 'K' : 'k'] || g.castle[c === 'w' ? 'Q' : 'q'])) con('stuck', 45, 'gives up the right to castle', [to]);
    }
    F.sort((x, y) => y.w - x.w); C.sort((x, y) => y.w - x.w);
    return { rec, facts: F, cons: C, text: sentence(F) };
  }
  /** the two or three things that matter most, as one sentence */
  function sentence(F, n = 3) {
    const pick = [], skip = { mate: ['check', 'take'], fork: ['hit', 'press', 'check'], check: ['dev'], take: ['press', 'out'], sac: ['press'], castle: ['back', 'line'] };
    const no = new Set();
    for (const f of F) { if (pick.length >= n || no.has(f.k) || (pick.length && f.w < 43) || (pick.length && F[0].k === 'mate')) continue; pick.push(f); (skip[f.k] || []).forEach((x) => no.add(x)); }
    const s = pick.map((f) => f.t), last = s.pop();
    return last ? cap(s.length ? `${s.join(', ')}${s.length > 1 || s.concat(last).some((x) => x.includes(' and ')) ? ',' : ''} and ${last}` : last) + '.' : '';
  }

  /* ================= THE ENGINE'S VIEW ================= */
  let pool = [], jobs = [], nr = 0;
  function start() {
    const src = '(' + ChessEngineModule.toString() + ')(self);self.onmessage=function(e){var r=null;try{r=self.ChessAI.think(e.data.input);}catch(x){}self.postMessage({id:e.data.id,res:r});};';
    const url = URL.createObjectURL(new Blob([src], { type: 'application/javascript' }));
    for (let i = 0; i < 2; i++) { const w = new Worker(url); w.busy = null; w.onmessage = (e) => { const j = w.busy; w.busy = null; next(); if (j && j.id === e.data.id) j.ok(e.data.res); }; w.onerror = () => { const j = w.busy; pool = pool.filter((x) => x !== w); if (j) j.ok(null); }; pool.push(w); }
  }
  function next() { for (const w of pool) { if (w.busy) continue; const j = jobs.shift(); if (!j) return; w.busy = j; w.postMessage({ id: j.id, input: j.input }); } }
  const input = (g, x) => ({ board: g.board.slice(), turn: g.turn, castle: { ...g.castle }, ep: g.ep, ...x });
  function ask(inp) {
    if (!pool.length) { try { start(); } catch (e) { return new Promise((ok) => setTimeout(() => ok(ChessAI.think(inp)), 20)); } }
    return new Promise((ok) => { jobs.push({ id: ++nr, input: inp, ok }); next(); });
  }
  /** nobody is waiting for the older questions any more */
  const forget = () => { jobs.forEach((j) => j.ok(null)); jobs = []; };
  const uciOf = (m) => sqName(m.from) + sqName(m.to) + (m.promo || '');
  /** the best few moves: { depth, top: [{ uci, san, score, line: [uci...] }] }, scores from the mover's side */
  async function look(g, n = 4, time = 900, only) {
    const h = copy(g), r = await ask(input(h, { multi: n, only, lv: { depth: only ? only.depth || 8 : 10, time, noise: 0 } }));
    if (!r) return { depth: 0, top: [] };
    return { depth: r.depth, top: r.top.map((m) => { const t = copy(h), rec = t.move(m.from, m.to, m.promo); return rec && { uci: rec.uci, san: rec.san, score: m.score, line: m.line.map(uciOf) }; }).filter(Boolean) };
  }
  const reply = (g, lv, maxTime) => ask(input(copy(g), { lv, maxTime })).then((r) => r && uciOf(r));

  const KIND = (loss, same) => (same || loss < 1 ? 'best' : loss < 5.5 ? 'good' : loss < 11 ? 'inaccuracy' : loss < 21 ? 'mistake' : 'blunder');
  /** how good was this move? `base` is look() at the position before it */
  async function judge(g, uci, base) {
    if (!base || !base.top.length) base = await look(g);
    const best = base.top[0]; if (!best) return null;
    let mine = base.top.find((m) => m.uci === uci);
    if (!mine) { const l = await look(g, 1, 900, Object.assign([sqIdx(uci.slice(0, 2)), sqIdx(uci.slice(2, 4))], { depth: Math.max(4, base.depth) })); mine = l.top[0]; }
    if (!mine) return null;
    const loss = Math.max(0, Review.win(best.score) - Review.win(mine.score));
    return { kind: KIND(loss, best.uci === uci), loss, best, mine, score: mine.score };
  }
  /** play a line out: [{ rec, before }] */
  function walk(g, line) { const t = copy(g), out = []; for (const u of line) { const before = copy(t), rec = t.moveUci(u); if (!rec) break; out.push({ rec, before }); } return out; }
  /** why a move is bad: the answer it runs into, in words */
  function trouble(g, uci, line, me) {
    const t = copy(g); t.moveUci(uci);
    const u = line && line[0], e = u && explain(t, u, me);
    return e ? { uci: u, san: e.rec.san, text: e.text, line, marks: e.facts[0] } : null;
  }

  /* ================= WHAT IS GOING ON ================= */
  /** what the side that just moved wants to do next */
  function threats(g, me) {
    const o = other(g.turn), out = [];
    if (g.inCheck()) return out;
    const t = pass(g, o), m = mateIn1(t);
    if (m) out.push({ t: `Watch out: they threaten ${m.san}, checkmate.`, sq: [m.to], ar: [[m.from, m.to]], big: true });
    const l = loose(g.board, g.turn)[0];
    if (l && !m) { const by = hitters(g.board, l.sq, o)[0]; out.push({ t: `${me === g.turn ? 'Your' : COLOR(g.turn)} ${NAME[g.board[l.sq][1]]} on ${sqName(l.sq)} is under attack.`, sq: [l.sq], ar: [[by, l.sq]], big: l.gain > 2 }); }
    return out;
  }
  const COLOR = (c) => (c === 'w' ? 'White’s' : 'Black’s');

  /** what to aim for from here, most urgent first: [{ h: heading, t: text, sq, ar }] */
  function plan(g, c, me) {
    const b = g.board, o = other(c), out = [], npm = heavy(b), your = me === c ? 'your' : COLOR(c), their = me === c ? 'their' : COLOR(o), endgame = npm <= 22;
    const add = (w, h, t, sq = [], ar = []) => out.push({ w, h, t, sq, ar });
    const win = loose(b, o)[0];
    if (win && g.turn === c) add(95, 'Something is loose', `${cap(their)} ${NAME[b[win.sq][1]]} on ${sqName(win.sq)} can be won.`, [win.sq], [[hitters(b, win.sq, c)[0], win.sq]]);
    const k = kingOf(b, c), rights = c === 'w' ? g.castle.K || g.castle.Q : g.castle.k || g.castle.q, home = minorsHome(b, c);
    if (rights && !endgame && k === HOME[c].k) {
      const ks = c === 'w' ? g.castle.K : g.castle.k, block = ks ? [k + 1, k + 2].filter((s) => b[s]) : [k - 1, k - 2, k - 3].filter((s) => b[s]);
      add(80, 'Get castled', block.length ? `${cap(your)} king is still in the middle. Move ${list(block.map((s) => `the ${NAME[b[s][1]]} on ${sqName(s)}`))} out of the way first.` : `${cap(your)} king is still in the middle and the way is clear. Castle soon.`, [k]);
    }
    if (home.length && !endgame) add(70 + home.length, 'Finish getting pieces out', `Still at home: ${list(home.map((s) => `the ${NAME[b[s][1]]} on ${sqName(s)}`))}. Bring ${home.length > 1 ? 'them' : 'it'} into play before starting an attack.`, home);
    const m = g.material(), diff = m[c] - m[o];
    if (diff >= 2) add(60, 'You are ahead', 'Trade pieces, not pawns. Every trade makes your extra material count for more.');
    if (diff <= -2) add(60, 'You are behind', 'Avoid trades, keep the position complicated and look for chances against their king.', [kingOf(b, o)]);
    // rooks and open files
    const rooks = []; b.forEach((p, i) => { if (p === c + 'r') rooks.push(i); });
    if (rooks.length && (!home.length || endgame)) {
      const open = [0, 1, 2, 3, 4, 5, 6, 7].filter((f) => !pawnsOn(b, f, c).length && !rooks.some((r) => (r & 7) === f)).sort((x, y) => pawnsOn(b, x).length - pawnsOn(b, y).length)[0];
      if (open !== undefined && !rooks.some((r) => !pawnsOn(b, r & 7, c).length)) add(55, 'Use your rooks', `The ${'abcdefgh'[open]}-file is ${pawnsOn(b, open).length ? 'half open' : 'open'}. Put a rook on it.`, [(c === 'w' ? 7 : 0) * 8 + open]);
    }
    // a pawn push that hits their pawns
    const t = g.turn === c ? copy(g) : pass(g, c), br = [];
    for (const mv of t.allLegal()) {
      if (mv.piece[1] !== 'p' || mv.captured) continue;
      const n = b.slice(); n[mv.to] = mv.piece; n[mv.from] = null;
      const hit = seen(n, mv.to).find((s) => n[s] === o + 'p'); if (hit === undefined || see(n, mv.to, o) > 0.5) continue;
      br.push({ mv, hit, w: ((mv.to & 7) > 1 && (mv.to & 7) < 6 ? 2 : 0) + (CENTRE.includes(hit) ? 2 : 0) });
    }
    br.sort((x, y) => y.w - x.w);
    if (br.length && !endgame) add(50 + br[0].w, 'Look for a pawn break', `Pushing ${sqName(br[0].mv.to)} hits ${their} pawn on ${sqName(br[0].hit)} and opens lines for your pieces.`, [br[0].hit], [[br[0].mv.from, br[0].mv.to]]);
    // targets
    const weak = []; b.forEach((p, i) => { if (p === o + 'p' && rank(i, o) < 7) { const f = i & 7; if (![f - 1, f + 1].some((x) => x >= 0 && x < 8 && pawnsOn(b, x, o).length)) weak.push(i); } });
    if (weak.length) add(46, 'A target', `${cap(their)} pawn on ${sqName(weak[0])} has no pawn beside it to protect it. Aim your pieces at it.`, [weak[0]]);
    // a home for a knight
    if (b.includes(c + 'n')) {
      const spot = b.findIndex((p, s) => !p && rank(s, c) >= 5 && rank(s, c) <= 6 && (s & 7) > 1 && (s & 7) < 6 && outpost(b, s, c) && hitters(b, s, c).some((x) => b[x][1] === 'p'));
      if (spot >= 0) add(44, 'A home for a knight', `No pawn can chase a piece from ${sqName(spot)}. A knight there would be a giant.`, [spot]);
    }
    // the laziest piece
    if (!home.length) {
      let low = null; b.forEach((p, i) => { if (p && p[0] === c && 'nbr'.includes(p[1])) { const n = seen(b, i).filter((s) => !b[s] || b[s][0] === o).length; if (n <= 2 && (!low || n < low.n)) low = { i, n }; } });
      if (low) add(42, 'Wake up a sleeper', `The ${NAME[b[low.i][1]]} on ${sqName(low.i)} has almost nowhere to go. Find it a better square.`, [low.i]);
    }
    if (endgame) {
      add(66, 'Use your king', 'With few pieces left the king is safe and strong. Walk it toward the centre.', [k]);
      const run = b.findIndex((p, i) => p === c + 'p' && passed(b, i));
      if (run >= 0) add(72, 'Push the passed pawn', `Nothing stops the pawn on ${sqName(run)} but pieces. Support it and march.`, [run]);
      const foe = b.findIndex((p, i) => p === o + 'p' && passed(b, i));
      if (foe >= 0) add(64, 'Stop their passed pawn', `Put a piece in front of ${their} pawn on ${sqName(foe)}.`, [foe]);
    }
    return out.sort((x, y) => y.w - x.w);
  }

  /** a school report for the opening: [{ ok: true | false | null, t, tip }] */
  function report(g, c, grades) {
    const b = g.board, home = minorsHome(b, c), k = kingOf(b, c), castled = g.history.some((h) => h.color === c && h.castle), m = g.material(), diff = m[c] - m[other(c)];
    const mid = CENTRE.filter((s) => b[s] && b[s][0] === c && b[s][1] === 'p').length, eye = CENTRE.filter((s) => hitters(b, s, c).length).length, out = [];
    out.push(castled ? { ok: true, t: 'Your king is castled and safe' } : { ok: k === HOME[c].k ? false : null, t: k === HOME[c].k ? 'Your king is still in the middle' : 'Your king moved without castling', tip: 'Aim to castle within the first eight moves or so.' });
    out.push({ ok: home.length ? (home.length > 1 ? false : null) : true, t: home.length ? `${4 - home.length} of 4 knights and bishops are out` : 'All your knights and bishops are out', tip: home.length ? `Next time find a moment for ${list(home.map((s) => `the ${NAME[b[s][1]]} on ${sqName(s)}`))}.` : '' });
    out.push({ ok: mid || eye >= 3 ? true : eye ? null : false, t: mid ? `You hold the centre with ${mid === 1 ? 'a pawn' : `${mid} pawns`}` : eye >= 3 ? 'Your pieces control the centre' : 'You have little say in the centre', tip: mid || eye >= 3 ? '' : 'Fight for e4, d4, e5 and d5 with pawns first, then with pieces.' });
    if (Math.abs(diff) >= 1) out.push({ ok: diff > 0, t: diff > 0 ? `You are ${diff === 1 ? 'a pawn' : `${diff} points`} up` : `You are ${diff === -1 ? 'a pawn' : `${-diff} points`} down`, tip: diff < 0 ? 'Before each move, check what they can take.' : '' });
    const bad = grades.filter((x) => x === 'mistake' || x === 'blunder').length, soft = grades.filter((x) => x === 'inaccuracy').length;
    out.push({ ok: bad ? false : soft > 1 ? null : true, t: bad ? `${bad} real mistake${bad > 1 ? 's' : ''}` : soft ? `No real mistakes, ${soft} small one${soft > 1 ? 's' : ''}` : 'No mistakes at all', tip: bad ? 'Step back through the moves to see where it went wrong.' : '' });
    return out;
  }
  const mark = (rows) => { const p = rows.reduce((s, r) => s + (r.ok ? 1 : r.ok === null ? 0.5 : 0), 0) / rows.length; return p > 0.92 ? 'A' : p > 0.72 ? 'B' : p > 0.5 ? 'C' : 'D'; };

  /** the score as a few words and a share of the bar for White */
  function balance(cp) {
    if (Review.isMate(cp)) return { w: cp > 0 ? 100 : 0, t: `${cp > 0 ? 'White' : 'Black'} has a forced mate` };
    const a = Math.abs(cp), who = cp > 0 ? 'White' : 'Black';
    return { w: Math.max(4, Math.min(96, Review.win(cp))), t: a < 35 ? 'Even game' : a < 90 ? `${who} is a little better` : a < 200 ? `${who} is clearly better` : `${who} is winning` };
  }

  window.Coach = { explain, sentence, look, reply, judge, walk, trouble, threats, plan, report, mark, balance, forget, seen, copy, NAME, _: { see, loose, hitters, mateIn1 } };
})();
