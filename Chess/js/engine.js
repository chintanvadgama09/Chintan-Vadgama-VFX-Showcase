/* Chess Arena AI — a self-contained alpha-beta engine.
   The whole module is one function so it can also be started inside a Web Worker
   (see app.js), keeping animations smooth while the computer thinks.
   Board: 10x12 mailbox. Pieces: P1 N2 B3 R4 Q5 K6, black = +8, off-board = 16. */
function ChessEngineModule(scope) {
  'use strict';
  const P = 1, N = 2, B = 3, R = 4, Q = 5, K = 6, BLACK = 8, OFF = 16;
  const MATE = 100000, INF = 1000000;
  const MAP64 = [], MAP120 = new Array(120).fill(-1);
  for (let r = 0; r < 8; r++) for (let c = 0; c < 8; c++) { MAP64[r * 8 + c] = 21 + r * 10 + c; MAP120[21 + r * 10 + c] = r * 8 + c; }
  const NDIR = [-21, -19, -12, -8, 8, 12, 19, 21], BDIR = [-11, -9, 9, 11], RDIR = [-10, -1, 1, 10], KDIR = [-11, -10, -9, -1, 1, 9, 10, 11];
  const VAL = [0, 100, 320, 330, 500, 900, 20000];
  const CASTLE_MASK = new Array(120).fill(15);
  CASTLE_MASK[95] = 12; CASTLE_MASK[98] = 14; CASTLE_MASK[91] = 13;
  CASTLE_MASK[25] = 3; CASTLE_MASK[28] = 11; CASTLE_MASK[21] = 7;

  // piece-square tables, White's view, a8..h8 first
  const T = {
    p: [0,0,0,0,0,0,0,0, 50,50,50,50,50,50,50,50, 10,10,20,30,30,20,10,10, 5,5,10,25,25,10,5,5, 0,0,0,20,20,0,0,0, 5,-5,-10,0,0,-10,-5,5, 5,10,10,-20,-20,10,10,5, 0,0,0,0,0,0,0,0],
    n: [-50,-40,-30,-30,-30,-30,-40,-50, -40,-20,0,0,0,0,-20,-40, -30,0,10,15,15,10,0,-30, -30,5,15,20,20,15,5,-30, -30,0,15,20,20,15,0,-30, -30,5,10,15,15,10,5,-30, -40,-20,0,5,5,0,-20,-40, -50,-40,-30,-30,-30,-30,-40,-50],
    b: [-20,-10,-10,-10,-10,-10,-10,-20, -10,0,0,0,0,0,0,-10, -10,0,5,10,10,5,0,-10, -10,5,5,10,10,5,5,-10, -10,0,10,10,10,10,0,-10, -10,10,10,10,10,10,10,-10, -10,5,0,0,0,0,5,-10, -20,-10,-10,-10,-10,-10,-10,-20],
    r: [0,0,0,0,0,0,0,0, 5,10,10,10,10,10,10,5, -5,0,0,0,0,0,0,-5, -5,0,0,0,0,0,0,-5, -5,0,0,0,0,0,0,-5, -5,0,0,0,0,0,0,-5, -5,0,0,0,0,0,0,-5, 0,0,0,5,5,0,0,0],
    q: [-20,-10,-10,-5,-5,-10,-10,-20, -10,0,0,0,0,0,0,-10, -10,0,5,5,5,5,0,-10, -5,0,5,5,5,5,0,-5, 0,0,5,5,5,5,0,-5, -10,5,5,5,5,5,0,-10, -10,0,5,0,0,0,0,-10, -20,-10,-10,-5,-5,-10,-10,-20],
    km: [-30,-40,-40,-50,-50,-40,-40,-30, -30,-40,-40,-50,-50,-40,-40,-30, -30,-40,-40,-50,-50,-40,-40,-30, -30,-40,-40,-50,-50,-40,-40,-30, -20,-30,-30,-40,-40,-30,-30,-20, -10,-20,-20,-20,-20,-20,-20,-10, 20,20,0,0,0,0,20,20, 20,30,10,0,0,10,30,20],
    ke: [-50,-40,-30,-20,-20,-30,-40,-50, -30,-20,-10,0,0,-10,-20,-30, -30,-10,20,30,30,20,-10,-30, -30,-10,30,40,40,30,-10,-30, -30,-10,30,40,40,30,-10,-30, -30,-10,20,30,30,20,-10,-30, -30,-30,0,0,0,0,-30,-30, -50,-30,-30,-30,-30,-30,-30,-50],
  };
  const PST = [null, T.p, T.n, T.b, T.r, T.q];
  const CENTER_DIST = [];
  for (let i = 0; i < 64; i++) { const r = i >> 3, c = i & 7; CENTER_DIST[i] = Math.max(3 - r, r - 4) + Math.max(3 - c, c - 4); }

  // move = from | to<<7 | promo<<14 | flag<<17   (flag: 1 en passant, 2 castle, 4 double push)
  const mFrom = (m) => m & 127, mTo = (m) => (m >> 7) & 127, mPromo = (m) => (m >> 14) & 7, mFlag = (m) => m >> 17;
  const enc = (f, t, pr, fl) => f | (t << 7) | ((pr || 0) << 14) | ((fl || 0) << 17);

  class Pos {
    constructor(input) {
      this.b = new Int8Array(120).fill(OFF);
      this.kings = [0, 0];
      const CODE = { p: P, n: N, b: B, r: R, q: Q, k: K };
      for (let i = 0; i < 64; i++) {
        const s = MAP64[i], c = input.board[i];
        if (!c) { this.b[s] = 0; continue; }
        const v = CODE[c[1]] | (c[0] === 'b' ? BLACK : 0);
        this.b[s] = v;
        if (c[1] === 'k') this.kings[c[0] === 'b' ? 1 : 0] = s;
      }
      this.side = input.turn === 'b' ? BLACK : 0;
      const cs = input.castle || {};
      this.castle = (cs.K ? 1 : 0) | (cs.Q ? 2 : 0) | (cs.k ? 4 : 0) | (cs.q ? 8 : 0);
      this.ep = input.ep >= 0 ? MAP64[input.ep] : 0;
      this.hist = [];
    }

    attacked(s, by) {
      const b = this.b;
      if (by === 0) { if (b[s + 9] === P || b[s + 11] === P) return true; }
      else if (b[s - 9] === (P | 8) || b[s - 11] === (P | 8)) return true;
      const n = N | by, k = K | by, bb = B | by, r = R | by, q = Q | by;
      for (let i = 0; i < 8; i++) if (b[s + NDIR[i]] === n) return true;
      for (let i = 0; i < 8; i++) if (b[s + KDIR[i]] === k) return true;
      for (let i = 0; i < 4; i++) {
        const d = BDIR[i]; let t = s + d;
        while (b[t] === 0) t += d;
        if (b[t] === bb || b[t] === q) return true;
      }
      for (let i = 0; i < 4; i++) {
        const d = RDIR[i]; let t = s + d;
        while (b[t] === 0) t += d;
        if (b[t] === r || b[t] === q) return true;
      }
      return false;
    }

    inCheck() { return this.attacked(this.kings[this.side >> 3], this.side ^ 8); }

    gen(capsOnly) {
      const b = this.b, us = this.side, them = us ^ 8, out = [];
      const enemy = (q) => q !== 0 && q !== OFF && (q & 8) === them;
      for (let s = 21; s < 99; s++) {
        const p = b[s];
        if (p === 0 || p === OFF || (p & 8) !== us) continue;
        const t = p & 7;
        if (t === P) {
          const dir = us ? 10 : -10;
          const promoRow = us ? s >= 81 : s <= 38;
          const startRow = us ? s <= 38 : s >= 81;
          const to = s + dir;
          if (b[to] === 0) {
            if (promoRow) { out.push(enc(s, to, Q)); if (!capsOnly) { out.push(enc(s, to, R)); out.push(enc(s, to, B)); out.push(enc(s, to, N)); } }
            else if (!capsOnly) { out.push(enc(s, to)); if (startRow && b[to + dir] === 0) out.push(enc(s, to + dir, 0, 4)); }
          }
          for (const c of [to - 1, to + 1]) {
            if (enemy(b[c])) {
              if (promoRow) { out.push(enc(s, c, Q)); out.push(enc(s, c, R)); out.push(enc(s, c, B)); out.push(enc(s, c, N)); }
              else out.push(enc(s, c));
            } else if (c === this.ep && this.ep) out.push(enc(s, c, 0, 1));
          }
        } else if (t === N || t === K) {
          const dirs = t === N ? NDIR : KDIR;
          for (let i = 0; i < 8; i++) {
            const to = s + dirs[i], q = b[to];
            if (q === OFF) continue;
            if (q === 0) { if (!capsOnly) out.push(enc(s, to)); }
            else if ((q & 8) === them) out.push(enc(s, to));
          }
          if (t === K && !capsOnly) {
            if (us === 0 && s === 95) {
              if ((this.castle & 1) && !b[96] && !b[97] && b[98] === R && !this.attacked(95, 8) && !this.attacked(96, 8) && !this.attacked(97, 8)) out.push(enc(95, 97, 0, 2));
              if ((this.castle & 2) && !b[94] && !b[93] && !b[92] && b[91] === R && !this.attacked(95, 8) && !this.attacked(94, 8) && !this.attacked(93, 8)) out.push(enc(95, 93, 0, 2));
            } else if (us === 8 && s === 25) {
              if ((this.castle & 4) && !b[26] && !b[27] && b[28] === (R | 8) && !this.attacked(25, 0) && !this.attacked(26, 0) && !this.attacked(27, 0)) out.push(enc(25, 27, 0, 2));
              if ((this.castle & 8) && !b[24] && !b[23] && !b[22] && b[21] === (R | 8) && !this.attacked(25, 0) && !this.attacked(24, 0) && !this.attacked(23, 0)) out.push(enc(25, 23, 0, 2));
            }
          }
        } else {
          const dirs = t === B ? BDIR : t === R ? RDIR : KDIR;
          for (let i = 0; i < dirs.length; i++) {
            const d = dirs[i]; let to = s + d;
            while (true) {
              const q = b[to];
              if (q === OFF) break;
              if (q === 0) { if (!capsOnly) out.push(enc(s, to)); }
              else { if ((q & 8) === them) out.push(enc(s, to)); break; }
              to += d;
            }
          }
        }
      }
      return out;
    }

    /** Make a move; returns false if it leaves our king in check (call unmake either way). */
    make(m) {
      const b = this.b, from = mFrom(m), to = mTo(m), pr = mPromo(m), fl = mFlag(m), us = this.side;
      const p = b[from];
      this.hist.push(m, b[to], this.castle, this.ep);
      b[to] = pr ? (pr | us) : p;
      b[from] = 0;
      if (fl & 1) b[to + (us ? -10 : 10)] = 0;
      if (fl & 2) {
        if (to === 97) { b[96] = b[98]; b[98] = 0; } else if (to === 93) { b[94] = b[91]; b[91] = 0; }
        else if (to === 27) { b[26] = b[28]; b[28] = 0; } else if (to === 23) { b[24] = b[21]; b[21] = 0; }
      }
      if ((p & 7) === K) this.kings[us >> 3] = to;
      this.castle &= CASTLE_MASK[from] & CASTLE_MASK[to];
      this.ep = fl & 4 ? (from + to) >> 1 : 0;
      this.side = us ^ 8;
      return !this.attacked(this.kings[us >> 3], this.side);
    }

    unmake() {
      const h = this.hist, ep = h.pop(), castle = h.pop(), cap = h.pop(), m = h.pop();
      const b = this.b, from = mFrom(m), to = mTo(m), pr = mPromo(m), fl = mFlag(m);
      this.side ^= 8;
      const us = this.side;
      const p = pr ? (P | us) : b[to];
      b[from] = p; b[to] = cap;
      if (fl & 1) b[to + (us ? -10 : 10)] = P | (us ^ 8);
      if (fl & 2) {
        if (to === 97) { b[98] = b[96]; b[96] = 0; } else if (to === 93) { b[91] = b[94]; b[94] = 0; }
        else if (to === 27) { b[28] = b[26]; b[26] = 0; } else if (to === 23) { b[21] = b[24]; b[24] = 0; }
      }
      if ((p & 7) === K) this.kings[us >> 3] = from;
      this.castle = castle; this.ep = ep;
    }

    evaluate() {
      const b = this.b;
      let score = 0, npm = 0, wb = 0, bb = 0, wk = 0, bk = 0, wMat = 0, bMat = 0;
      for (let i = 0; i < 64; i++) {
        const p = b[MAP64[i]];
        if (!p) continue;
        const t = p & 7, white = !(p & 8), idx = white ? i : i ^ 56;
        if (t === K) { if (white) wk = idx; else bk = i; continue; }
        const v = VAL[t] + PST[t][idx];
        if (white) { score += v; wMat += VAL[t]; } else { score -= v; bMat += VAL[t]; }
        if (t !== P) npm += VAL[t];
        if (t === B) { if (white) wb++; else bb++; }
      }
      const ph = Math.min(1, Math.max(0, (npm - 1300) / 4000)); // 1 = middlegame, 0 = endgame
      const bkM = bk ^ 56;
      score += (T.km[wk] - T.km[bkM]) * ph + (T.ke[wk] - T.ke[bkM]) * (1 - ph);
      if (wb >= 2) score += 30;
      if (bb >= 2) score -= 30;
      // mop-up: when clearly winning an endgame, drive the enemy king to the edge
      if (ph < 0.35 && Math.abs(wMat - bMat) >= 300) {
        const wReal = wk, bReal = bk;
        const kd = Math.abs((wReal >> 3) - (bReal >> 3)) + Math.abs((wReal & 7) - (bReal & 7));
        if (wMat > bMat) score += CENTER_DIST[bReal] * 12 + (14 - kd) * 5;
        else score -= CENTER_DIST[wReal] * 12 + (14 - kd) * 5;
      }
      return this.side ? -score : score;
    }
  }

  /* ---------------- search ---------------- */
  const STOP = { stop: true };
  let nodes = 0, deadline = 0, killers = [], history = null;
  const pvT = []; // the best line found so far, from each depth on

  function orderScores(pos, moves, pvMove, ply) {
    const b = pos.b, sc = new Array(moves.length);
    for (let i = 0; i < moves.length; i++) {
      const m = moves[i];
      let s = 0;
      if (m === pvMove) s = 1e7;
      else {
        const victim = b[mTo(m)] & 7, attacker = b[mFrom(m)] & 7;
        if (victim) s = 1e6 + VAL[victim] * 10 - VAL[attacker] / 10;
        else if (mFlag(m) & 1) s = 1e6 + 1000;
        else if (killers[ply] && (killers[ply][0] === m || killers[ply][1] === m)) s = 9e5;
        else s = history[mFrom(m) * 120 + mTo(m)];
        if (mPromo(m) === Q) s += 8e5;
      }
      sc[i] = s;
    }
    return sc;
  }
  function pickNext(moves, sc, i) {
    let best = i;
    for (let j = i + 1; j < moves.length; j++) if (sc[j] > sc[best]) best = j;
    if (best !== i) { let t = moves[i]; moves[i] = moves[best]; moves[best] = t; t = sc[i]; sc[i] = sc[best]; sc[best] = t; }
    return moves[i];
  }

  function quiesce(pos, alpha, beta, ply) {
    if ((++nodes & 2047) === 0 && Date.now() > deadline) throw STOP;
    const stand = pos.evaluate();
    if (stand >= beta) return beta;
    if (stand > alpha) alpha = stand;
    if (ply > 40) return stand;
    const moves = pos.gen(true), sc = orderScores(pos, moves, 0, ply);
    for (let i = 0; i < moves.length; i++) {
      const m = pickNext(moves, sc, i);
      // delta pruning: skip captures that can't possibly raise alpha
      const victim = pos.b[mTo(m)] & 7;
      if (!mPromo(m) && stand + VAL[victim] + 200 < alpha) continue;
      if (!pos.make(m)) { pos.unmake(); continue; }
      const s = -quiesce(pos, -beta, -alpha, ply + 1);
      pos.unmake();
      if (s >= beta) return beta;
      if (s > alpha) alpha = s;
    }
    return alpha;
  }

  function search(pos, depth, alpha, beta, ply) {
    if ((++nodes & 2047) === 0 && Date.now() > deadline) throw STOP;
    const pv = pvT[ply] || (pvT[ply] = []);
    pv.length = 0;
    const inCheck = pos.inCheck();
    if (inCheck) depth++;
    if (depth <= 0) return quiesce(pos, alpha, beta, ply);
    const moves = pos.gen(false), sc = orderScores(pos, moves, 0, ply);
    let legal = 0, best = -INF;
    for (let i = 0; i < moves.length; i++) {
      const m = pickNext(moves, sc, i);
      if (!pos.make(m)) { pos.unmake(); continue; }
      legal++;
      const quiet = !pos.hist[pos.hist.length - 3] && !mPromo(m);
      let s;
      // late move reduction for quiet moves
      if (legal > 4 && depth >= 3 && !inCheck && quiet) {
        s = -search(pos, depth - 2, -alpha - 1, -alpha, ply + 1);
        if (s > alpha) s = -search(pos, depth - 1, -beta, -alpha, ply + 1);
      } else s = -search(pos, depth - 1, -beta, -alpha, ply + 1);
      pos.unmake();
      if (s > best) best = s;
      if (s > alpha) {
        alpha = s;
        if (s >= beta) {
          if (quiet) {
            if (!killers[ply]) killers[ply] = [0, 0];
            if (killers[ply][0] !== m) { killers[ply][1] = killers[ply][0]; killers[ply][0] = m; }
            history[mFrom(m) * 120 + mTo(m)] += depth * depth;
          }
          return s;
        }
        const sub = pvT[ply + 1]; // a new best line
        pv.length = 1; pv[0] = m;
        if (sub) for (let j = 0; j < sub.length; j++) pv.push(sub[j]);
      }
    }
    if (!legal) return inCheck ? -MATE + ply : 0;
    return best;
  }

  /** Score every root move. exact=true gives true scores (needed for "human-like" noise). multi=n gives true scores for the best n. */
  function rootSearch(pos, depth, rootMoves, exact, multi) {
    let alpha = -INF;
    const tops = [];
    for (const rm of rootMoves) {
      pos.make(rm.m);
      if (pvT[1]) pvT[1].length = 0;
      const s = exact ? -search(pos, depth - 1, -INF, INF, 1) : -search(pos, depth - 1, -INF, -alpha, 1);
      pos.unmake();
      rm.score = s;
      if (multi) {
        rm.pv = pvT[1].slice();
        if (s > alpha || tops.length < multi) { tops.push(s); tops.sort((a, b) => b - a); tops.length = Math.min(tops.length, multi); }
        alpha = tops.length < multi ? -INF : tops[multi - 1];
      } else if (s > alpha) alpha = s;
    }
    rootMoves.sort((a, b) => b.score - a.score);
  }

  const LEVELS = {
    1: { depth: 1, time: 400, noise: 260 },
    2: { depth: 2, time: 600, noise: 110 },
    3: { depth: 3, time: 900, noise: 35 },
    4: { depth: 5, time: 1500, noise: 0 },
    5: { depth: 64, time: 3000, noise: 0 },
  };

  /** input.lv = { depth, time, noise } sets the strength directly; input.skip = [from, to] leaves one move out (to see how good the next best is).
      input.only = [from, to] looks at one move alone; input.multi = n also returns the n best moves with the lines that follow (`top`) */
  function think(input) {
    const lv = input.lv || LEVELS[input.level] || LEVELS[3];
    const pos = new Pos(input);
    const start = Date.now();
    nodes = 0; killers = []; history = new Int32Array(120 * 120);
    const limit = Math.min(lv.time, input.maxTime || Infinity); // play faster when the clock is low
    deadline = start + limit;
    let rootMoves = [];
    for (const m of pos.gen(false)) { const ok = pos.make(m); pos.unmake(); if (ok && !(input.skip && MAP120[mFrom(m)] === input.skip[0] && MAP120[mTo(m)] === input.skip[1]) && !(input.only && (MAP120[mFrom(m)] !== input.only[0] || MAP120[mTo(m)] !== input.only[1]))) rootMoves.push({ m, score: 0 }); }
    if (!rootMoves.length) return null;
    let completed = rootMoves.slice(), depthDone = 0;
    for (let d = 1; d <= lv.depth; d++) {
      try {
        const copy = completed.map((x) => ({ m: x.m, score: x.score }));
        rootSearch(pos, d, copy, lv.noise > 0, input.multi);
        completed = copy; depthDone = d;
        if (completed[0].score > MATE - 100) break;
      } catch (e) {
        if (e !== STOP) throw e;
        while (pos.hist.length) pos.unmake();
        break;
      }
      if (Date.now() - start > limit * 0.45) break;
    }
    let pick = completed[0];
    if (lv.noise > 0) {
      let bestV = -INF;
      for (const rm of completed) {
        const v = rm.score + Math.random() * lv.noise;
        if (v > bestV) { bestV = v; pick = rm; }
      }
    }
    const pr = mPromo(pick.m), plain = (m) => ({ from: MAP120[mFrom(m)], to: MAP120[mTo(m)], promo: mPromo(m) ? ' pnbrq'[mPromo(m)] : undefined });
    return {
      top: input.multi ? completed.slice(0, input.multi).map((r) => ({ ...plain(r.m), score: r.score, line: (r.pv || []).map(plain) })) : undefined,
      from: MAP120[mFrom(pick.m)], to: MAP120[mTo(pick.m)], promo: pr ? ' pnbrq'[pr] : undefined,
      score: pick.score, depth: depthDone, nodes, ms: Date.now() - start,
    };
  }

  scope.ChessAI = { think, LEVELS, MATE };
}
ChessEngineModule(typeof window !== 'undefined' ? window : self);
