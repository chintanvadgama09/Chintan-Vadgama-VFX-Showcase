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

  // Zobrist numbers: every position gets two 32-bit fingerprints, for the table and to spot repetitions
  let seed = 20240607;
  const r32 = () => { seed = (seed + 0x6D2B79F5) | 0; let t = Math.imul(seed ^ (seed >>> 15), 1 | seed); t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t; return (t ^ (t >>> 14)) | 0; };
  const Z1 = new Int32Array(16 * 120), Z2 = new Int32Array(16 * 120), ZC1 = new Int32Array(16), ZC2 = new Int32Array(16), ZE1 = new Int32Array(120), ZE2 = new Int32Array(120), ZS1 = r32(), ZS2 = r32();
  for (const a of [Z1, Z2, ZC1, ZC2, ZE1, ZE2]) for (let i = 0; i < a.length; i++) a[i] = r32();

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
      this.h1 = 0; this.h2 = 0;
      for (let i = 0; i < 64; i++) { const s = MAP64[i], v = this.b[s]; if (v) { this.h1 ^= Z1[v * 120 + s]; this.h2 ^= Z2[v * 120 + s]; } }
      if (this.side) { this.h1 ^= ZS1; this.h2 ^= ZS2; }
      this.h1 ^= ZC1[this.castle] ^ ZE1[this.ep]; this.h2 ^= ZC2[this.castle] ^ ZE2[this.ep];
      this.keys = []; // the positions before this one, two numbers each
    }
    /** has this position been on the board before? */
    repeated() { const k = this.keys, a = this.h1, b = this.h2; for (let i = k.length - 4; i >= 0; i -= 4) if (k[i] === a && k[i + 1] === b) return true; return false; }
    pass() { this.keys.push(this.h1, this.h2); this.hist.push(this.ep); this.h1 ^= ZS1 ^ ZE1[this.ep] ^ ZE1[0]; this.h2 ^= ZS2 ^ ZE2[this.ep] ^ ZE2[0]; this.ep = 0; this.side ^= 8; }
    unpass() { this.ep = this.hist.pop(); this.side ^= 8; this.h2 = this.keys.pop(); this.h1 = this.keys.pop(); }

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
      const p = b[from], cap = b[to], np = pr ? (pr | us) : p;
      this.hist.push(m, cap, this.castle, this.ep);
      this.keys.push(this.h1, this.h2);
      let h1 = this.h1 ^ ZS1 ^ ZC1[this.castle] ^ ZE1[this.ep] ^ Z1[p * 120 + from] ^ Z1[np * 120 + to], h2 = this.h2 ^ ZS2 ^ ZC2[this.castle] ^ ZE2[this.ep] ^ Z2[p * 120 + from] ^ Z2[np * 120 + to];
      const x = (v, s) => { h1 ^= Z1[v * 120 + s]; h2 ^= Z2[v * 120 + s]; };
      if (cap) x(cap, to);
      if (fl & 1) x(P | (us ^ 8), to + (us ? -10 : 10));
      if (fl & 2) { const rf = to === 97 ? 98 : to === 93 ? 91 : to === 27 ? 28 : 21, rt = (from + to) >> 1; x(R | us, rf); x(R | us, rt); }
      b[to] = np;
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
      this.h1 = h1 ^ ZC1[this.castle] ^ ZE1[this.ep]; this.h2 = h2 ^ ZC2[this.castle] ^ ZE2[this.ep];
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
      this.h2 = this.keys.pop(); this.h1 = this.keys.pop();
    }

    evaluate() {
      const b = this.b, wk120 = this.kings[0], bk120 = this.kings[1], wk = MAP120[wk120], bk = MAP120[bk120];
      let score = 0, npm = 0, wb = 0, bb = 0, wMat = 0, bMat = 0, wAtt = 0, bAtt = 0, mid = 0, rooks = 0;
      wPawns.fill(0); bPawns.fill(0); wBack.fill(-1); bBack.fill(9);
      for (let i = 0; i < 64; i++) {
        const s = MAP64[i], p = b[s];
        if (!p) continue;
        const t = p & 7, white = p < 8;
        if (t === K) continue;
        const v = VAL[t] + PST[t][white ? i : i ^ 56];
        if (white) { score += v; wMat += VAL[t]; } else { score -= v; bMat += VAL[t]; }
        if (t === P) { const f = i & 7, r = i >> 3; if (white) { wPawns[f]++; if (r > wBack[f]) wBack[f] = r; } else { bPawns[f]++; if (r < bBack[f]) bBack[f] = r; } continue; }
        npm += VAL[t];
        if (t === B) { if (white) wb++; else bb++; }
        if (t === R) rookAt[rooks++] = i;
        // how many squares it reaches, and how many of those are next to the other king
        const dirs = DIRS[t], foe = MAP120[white ? bk120 : wk120], fr = foe >> 3, ff = foe & 7;
        let n = 0, near = 0;
        for (let d = 0; d < dirs.length; d++) {
          let q = s + dirs[d];
          while (b[q] !== OFF) {
            const o = b[q], j = MAP120[q], dr = (j >> 3) - fr, df = (j & 7) - ff;
            if (!o || (o < 8) !== white) n++;
            if (dr < 2 && dr > -2 && df < 2 && df > -2) near++;
            if (o || t === N) break;
            q += dirs[d];
          }
        }
        const mob = MOB[t] * (n - MID[t]);
        if (white) { score += mob; if (near) wAtt += ATT[t] + near; } else { score -= mob; if (near) bAtt += ATT[t] + near; }
      }
      const ph = Math.min(1, Math.max(0, (npm - 1300) / 4000)), end = 1 - ph; // 1 = middlegame, 0 = endgame
      for (let f = 0; f < 8; f++) {
        const w = wPawns[f], k = bPawns[f];
        if (w) { if (w > 1) score -= 14 * (w - 1); if (!(f && wPawns[f - 1]) && !(f < 7 && wPawns[f + 1])) score -= 13; }
        if (k) { if (k > 1) score += 14 * (k - 1); if (!(f && bPawns[f - 1]) && !(f < 7 && bPawns[f + 1])) score += 13; }
        // passed pawns: nothing in front of them that could stop or take them
        if (w) for (let r = 1; r < 7; r++) if (b[MAP64[r * 8 + f]] === P) { if (bBack[f] >= r && (!f || bBack[f - 1] >= r) && (f === 7 || bBack[f + 1] >= r)) score += PASSED[7 - r] * (0.6 + 0.8 * end); break; }
        if (k) for (let r = 6; r > 0; r--) if (b[MAP64[r * 8 + f]] === (P | 8)) { if (wBack[f] <= r && (!f || wBack[f - 1] <= r) && (f === 7 || wBack[f + 1] <= r)) score -= PASSED[r] * (0.6 + 0.8 * end); break; }
      }
      for (let n = 0; n < rooks; n++) { const i = rookAt[n], f = i & 7, white = b[MAP64[i]] < 8, own = white ? wPawns[f] : bPawns[f], his = white ? bPawns[f] : wPawns[f], v = own ? 0 : his ? 11 : 22; score += white ? v : -v; }
      const bkM = bk ^ 56;
      mid += T.km[wk] - T.km[bkM] + shield(b, wk120, 0) - shield(b, bk120, 8) + Math.min(260, wAtt * wAtt * 0.9) - Math.min(260, bAtt * bAtt * 0.9);
      score += mid * ph + (T.ke[wk] - T.ke[bkM]) * end;
      if (wb >= 2) score += 30;
      if (bb >= 2) score -= 30;
      // mop-up: when clearly winning an endgame, drive the enemy king to the edge
      if (ph < 0.35 && Math.abs(wMat - bMat) >= 300) {
        const kd = Math.abs((wk >> 3) - (bk >> 3)) + Math.abs((wk & 7) - (bk & 7));
        if (wMat > bMat) score += CENTER_DIST[bk] * 12 + (14 - kd) * 5;
        else score -= CENTER_DIST[wk] * 12 + (14 - kd) * 5;
      }
      return Math.round(this.side ? -score : score);
    }
  }
  const DIRS = [null, null, NDIR, BDIR, RDIR, KDIR], MOB = [0, 0, 4, 4, 2, 1], MID = [0, 0, 4, 6, 7, 13], ATT = [0, 0, 2, 2, 3, 4], PASSED = [0, 5, 10, 20, 38, 65, 105, 0];
  const wPawns = new Int8Array(8), bPawns = new Int8Array(8), wBack = new Int8Array(8), bBack = new Int8Array(8), rookAt = new Int8Array(64);
  /** the pawns in front of a king that has not walked off */
  function shield(b, k, us) {
    const r = Math.floor(k / 10) - 2; if (us ? r > 1 : r < 6) return -20;
    const up = us ? 10 : -10, pawn = P | us; let n = 0;
    for (let f = k - 1; f <= k + 1; f++) { if (b[f] === OFF) continue; n += b[f + up] === pawn ? 12 : b[f + 2 * up] === pawn ? 5 : -12; }
    return n;
  }

  /* ---------------- search ---------------- */
  const STOP = { stop: true };
  let nodes = 0, deadline = 0, killers = [], history = null;
  const pvT = []; // the best line found so far, from each depth on
  // what is already known about positions seen before, reached by whatever order of moves
  const TT = 1 << 18, ttKey = new Int32Array(TT), ttMove = new Int32Array(TT), ttScore = new Int32Array(TT), ttInfo = new Int16Array(TT); // info = depth * 4 + (1 at least, 2 at most, 3 exact)
  const heavy = (pos) => { const b = pos.b; for (let i = 0; i < 64; i++) { const p = b[MAP64[i]], t = p & 7; if (p && (p & 8) === pos.side && t !== P && t !== K) return true; } return false; };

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

  function search(pos, depth, alpha, beta, ply, still) {
    if ((++nodes & 2047) === 0 && Date.now() > deadline) throw STOP;
    const pv = pvT[ply] || (pvT[ply] = []);
    pv.length = 0;
    if (pos.repeated()) return 0;
    const inCheck = pos.inCheck();
    if (inCheck) depth++;
    if (depth <= 0 || ply > 60) return quiesce(pos, alpha, beta, ply);
    const wide = beta - alpha > 1, slot = pos.h1 & (TT - 1), known = ttKey[slot] === pos.h2 && ttInfo[slot] !== 0, first = known ? ttMove[slot] : 0;
    if (known && !wide && ttInfo[slot] >> 2 >= depth) {
      const how = ttInfo[slot] & 3; let v = ttScore[slot];
      if (v > MATE - 1000) v -= ply; else if (v < 1000 - MATE) v += ply;
      if ((how & 1 && v >= beta) || (how & 2 && v <= alpha)) return v;
    }
    // if even doing nothing is good enough, a real move will be too
    if (!wide && !inCheck && !still && depth >= 3 && beta < MATE - 1000 && heavy(pos) && pos.evaluate() >= beta) {
      pos.pass();
      const s = -search(pos, depth - 3 - (depth > 6 ? 1 : 0), -beta, -beta + 1, ply + 1, true);
      pos.unpass();
      if (s >= beta) return s > MATE - 1000 ? beta : s;
      pv.length = 0;
    }
    const moves = pos.gen(false), sc = orderScores(pos, moves, first, ply), low = alpha;
    let legal = 0, best = -INF, bestMove = 0;
    for (let i = 0; i < moves.length; i++) {
      const m = pickNext(moves, sc, i);
      if (!pos.make(m)) { pos.unmake(); continue; }
      legal++;
      const quiet = !pos.hist[pos.hist.length - 3] && !mPromo(m);
      let s;
      if (legal === 1) s = -search(pos, depth - 1, -beta, -alpha, ply + 1);
      else { // expect the first move to be best, and only check that the others are not better. Late quiet moves get a shorter look
        const less = legal > 4 && depth >= 3 && !inCheck && quiet ? (legal > 14 && depth > 4 ? 2 : 1) : 0;
        s = -search(pos, depth - 1 - less, -alpha - 1, -alpha, ply + 1);
        if (s > alpha && (less || s < beta)) s = -search(pos, depth - 1, -beta, -alpha, ply + 1);
      }
      pos.unmake();
      if (s > best) { best = s; bestMove = m; }
      if (s > alpha) {
        alpha = s;
        if (s >= beta) {
          if (quiet) {
            if (!killers[ply]) killers[ply] = [0, 0];
            if (killers[ply][0] !== m) { killers[ply][1] = killers[ply][0]; killers[ply][0] = m; }
            history[mFrom(m) * 120 + mTo(m)] += depth * depth;
          }
          if (ply === 1) { pv.length = 1; pv[0] = m; } // the answer that spoils a move, see `blind`
          break;
        }
        const sub = pvT[ply + 1]; // a new best line
        pv.length = 1; pv[0] = m;
        if (sub) for (let j = 0; j < sub.length; j++) pv.push(sub[j]);
      }
    }
    if (!legal) return inCheck ? -MATE + ply : 0;
    ttKey[slot] = pos.h2; ttMove[slot] = bestMove; ttInfo[slot] = depth * 4 + (best >= beta ? 1 : best > low ? 3 : 2);
    ttScore[slot] = best > MATE - 1000 ? best + ply : best < 1000 - MATE ? best - ply : best;
    return best;
  }

  /** Score every root move. Moves within `margin` of the best one get a true score, the rest only "worse than that". multi=n gives true scores for the best n. */
  function rootSearch(pos, depth, rootMoves, margin, multi) {
    let alpha = -INF;
    const tops = [];
    for (const rm of rootMoves) {
      pos.make(rm.m);
      if (pvT[1]) pvT[1].length = 0;
      const low = alpha === -INF ? -INF : alpha - margin;
      const s = -search(pos, depth - 1, -INF, -low, 1);
      pos.unmake();
      rm.score = s; rm.reply = (pvT[1] && pvT[1][0]) || 0;
      if (multi) {
        rm.pv = pvT[1].slice();
        if (s > alpha || tops.length < multi) { tops.push(s); tops.sort((a, b) => b - a); tops.length = Math.min(tops.length, multi); }
        alpha = tops.length < multi ? -INF : tops[multi - 1];
      } else if (s > alpha) alpha = s;
    }
    rootMoves.sort((a, b) => b.score - a.score);
  }

  /* ---------------- character ----------------
     What makes one opponent feel different from another. All of it only changes which root move gets picked:
     like: { taste: centipawns }, how much it wants certain moves, whatever the search says
       p n b r q k  moving that piece     check  giving check       attack  each step closer to the other king
       push  each step forward            castle castling           trade   swapping equal pieces (and `cash`: only when ahead)
       edge  pawns on the a and h files   shelter  leaving the pawns in front of its own king alone
     slip: how often (0 to 1) it plays a move without looking at the answer
     blind: 'line' or 'diagonal', attacks it often does not see coming */
  function taste(pos, m, L, ahead) {
    const b = pos.b, from = mFrom(m), to = mTo(m), t = b[from] & 7, us = pos.side, cap = b[to] & 7, foe = pos.kings[us ? 0 : 1];
    const dist = (a, c) => Math.max(Math.abs(Math.floor(a / 10) - Math.floor(c / 10)), Math.abs((a % 10) - (c % 10)));
    let v = L[' pnbrqk'[t]] || 0;
    if (L.attack && t !== K) v += L.attack * (dist(from, foe) - dist(to, foe));
    if (L.push) v += L.push * (us ? 1 : -1) * (Math.floor(to / 10) - Math.floor(from / 10));
    if (L.castle && mFlag(m) & 2) v += L.castle;
    if (L.edge && t === P && (to % 10 === 1 || to % 10 === 8)) v += L.edge;
    if (cap && Math.abs(VAL[cap] - VAL[t]) < 60) v += (L.trade || 0) + (ahead > 90 ? L.cash || 0 : 0);
    if (L.shelter && t === P && dist(from, pos.kings[us >> 3]) < 3 && dist(from, foe) > 3) v -= L.shelter;
    if (L.check) { if (pos.make(m) && pos.inCheck()) v += L.check; pos.unmake(); }
    return v;
  }
  /** pick a move the way this opponent would */
  function choose(pos, moves, lv, last) {
    const best = moves[0].score, careless = Math.random() < (lv.slip || 0);
    if (best > MATE - 1000 && !careless) return moves[0];
    const plain = (rm) => { pos.make(rm.m); const v = -pos.evaluate(); pos.unmake(); return v; }; // what the board looks like right after the move
    const now = pos.evaluate();
    let pick = moves[0], top = -INF;
    for (const rm of moves) {
      let v = rm.score;
      if (careless && Math.random() < 0.7) v = plain(rm);
      else if (lv.blind && rm.reply && Math.random() < 0.55) {
        const f = mFrom(rm.reply), t = mTo(rm.reply), dr = Math.abs(Math.floor(f / 10) - Math.floor(t / 10)), df = Math.abs((f % 10) - (t % 10)), far = Math.max(dr, df) > 1;
        if (far && (lv.blind === 'line' ? !dr || !df : dr === df)) v = Math.max(v, plain(rm));
      }
      v += Math.random() * (lv.noise || 0);
      if (lv.like) v += taste(pos, rm.m, lv.like, now);
      if (last !== undefined && MAP120[mFrom(rm.m)] === last && !pos.b[mTo(rm.m)]) v -= 14; // rather not the same piece again
      if (v > top) { top = v; pick = rm; }
    }
    return pick;
  }

  const LEVELS = {
    1: { depth: 1, time: 400, noise: 260 },
    2: { depth: 2, time: 600, noise: 110 },
    3: { depth: 3, time: 900, noise: 35 },
    4: { depth: 5, time: 1500, noise: 0 },
    5: { depth: 64, time: 3000, noise: 0 },
  };

  /** input.lv = { depth, time, noise, like, slip, blind } sets the strength and character directly; input.skip = [from, to] leaves one move out (to see how good the next best is).
      input.only = [from, to] looks at one move alone; input.multi = n also returns the n best moves with the lines that follow (`top`).
      input.past = earlier positions of this game, so that it does not repeat them by accident; input.last = the square its own last move went to */
  function think(input) {
    const lv = input.lv || LEVELS[input.level] || LEVELS[3];
    const pos = new Pos(input);
    for (const p of input.past || []) { const q = new Pos(p); pos.keys.push(q.h1, q.h2); }
    const start = Date.now();
    nodes = 0; killers = []; history = new Int32Array(120 * 120); ttInfo.fill(0);
    const limit = Math.min(lv.time, input.maxTime || Infinity); // play faster when the clock is low
    deadline = start + limit;
    let rootMoves = [];
    for (const m of pos.gen(false)) { const ok = pos.make(m); pos.unmake(); if (ok && !(input.skip && MAP120[mFrom(m)] === input.skip[0] && MAP120[mTo(m)] === input.skip[1]) && !(input.only && (MAP120[mFrom(m)] !== input.only[0] || MAP120[mTo(m)] !== input.only[1]))) rootMoves.push({ m, score: 0 }); }
    if (!rootMoves.length) return null;
    const own = !!(lv.noise || lv.like || lv.slip || lv.blind), margin = own ? (lv.noise || 0) + (lv.like ? 120 : 0) : 0, base = pos.keys.length;
    let completed = rootMoves.slice(), depthDone = 0;
    for (let d = 1; d <= lv.depth; d++) {
      try {
        const copy = completed.map((x) => ({ m: x.m, score: x.score }));
        rootSearch(pos, d, copy, margin, input.multi);
        completed = copy; depthDone = d;
        if (completed[0].score > MATE - 100) break;
      } catch (e) {
        if (e !== STOP) throw e;
        return finish(input, lv, new Pos(input), completed, own, depthDone, start);
      }
      if (Date.now() - start > limit * 0.45) break;
    }
    pos.keys.length = base;
    return finish(input, lv, pos, completed, own, depthDone, start);
  }
  function finish(input, lv, pos, completed, own, depthDone, start) {
    const pick = own ? choose(pos, completed, lv, input.last) : completed[0];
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
