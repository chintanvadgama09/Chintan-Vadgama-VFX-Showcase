/* Chess rules engine — full legal move generation, SAN, FEN, draws.
   Board: 64 squares, index = row*8 + col, row 0 = rank 8 (top from White's view).
   Piece codes: 'wp','wn','wb','wr','wq','wk','bp',...  */
(function () {
  'use strict';
  const FILES = 'abcdefgh';
  const START = 'rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1';
  const DIRS = {
    n: [[-2, -1], [-2, 1], [-1, -2], [-1, 2], [1, -2], [1, 2], [2, -1], [2, 1]],
    b: [[-1, -1], [-1, 1], [1, -1], [1, 1]],
    r: [[-1, 0], [1, 0], [0, -1], [0, 1]],
  };
  DIRS.q = DIRS.k = DIRS.b.concat(DIRS.r);
  const VALUE = { p: 1, n: 3, b: 3, r: 5, q: 9, k: 0 };

  const sqName = (i) => FILES[i & 7] + (8 - (i >> 3));
  const sqIdx = (n) => (8 - +n[1]) * 8 + FILES.indexOf(n[0]);
  const other = (c) => (c === 'w' ? 'b' : 'w');
  const onBoard = (r, f) => r >= 0 && r < 8 && f >= 0 && f < 8;

  function applyToBoard(b, m, promo) {
    const c = m.piece[0];
    b[m.to] = m.promo ? c + (promo || 'q') : m.piece;
    b[m.from] = null;
    if (m.enpassant) b[m.to + (c === 'w' ? 8 : -8)] = null;
    if (m.castle === 'K') { b[m.to - 1] = b[m.to + 1]; b[m.to + 1] = null; }
    if (m.castle === 'Q') { b[m.to + 1] = b[m.to - 2]; b[m.to - 2] = null; }
  }

  function attacked(b, sq, by) {
    const r = sq >> 3, f = sq & 7;
    const pr = r + (by === 'w' ? 1 : -1);
    for (const df of [-1, 1]) if (onBoard(pr, f + df) && b[pr * 8 + f + df] === by + 'p') return true;
    for (const [dr, df] of DIRS.n) if (onBoard(r + dr, f + df) && b[(r + dr) * 8 + f + df] === by + 'n') return true;
    for (const [dr, df] of DIRS.k) if (onBoard(r + dr, f + df) && b[(r + dr) * 8 + f + df] === by + 'k') return true;
    const slide = (dirs, a, q) => {
      for (const [dr, df] of dirs) {
        let rr = r + dr, ff = f + df;
        while (onBoard(rr, ff)) {
          const p = b[rr * 8 + ff];
          if (p) { if (p === a || p === q) return true; break; }
          rr += dr; ff += df;
        }
      }
      return false;
    };
    return slide(DIRS.b, by + 'b', by + 'q') || slide(DIRS.r, by + 'r', by + 'q');
  }

  class Game {
    constructor(fen) { this.load(fen || START); }

    load(fen) {
      let [pos, turn, cas, ep, hm, fm] = fen.trim().split(/\s+/);
      this.board = new Array(64).fill(null);
      let i = 0;
      for (const ch of pos) {
        if (ch === '/') continue;
        if (/\d/.test(ch)) { i += +ch; continue; }
        this.board[i++] = (ch === ch.toUpperCase() ? 'w' : 'b') + ch.toLowerCase();
      }
      this.turn = turn || 'w';
      cas = cas || '-';
      this.castle = { K: cas.includes('K'), Q: cas.includes('Q'), k: cas.includes('k'), q: cas.includes('q') };
      this.ep = !ep || ep === '-' ? -1 : sqIdx(ep);
      this.half = +hm || 0;
      this.full = +fm || 1;
      this.startFen = fen;
      this.stack = [];
      this.history = [];
      this.reps = {};
      this._bump(1);
    }

    fen() {
      let s = '';
      for (let r = 0; r < 8; r++) {
        let empty = 0;
        for (let f = 0; f < 8; f++) {
          const p = this.board[r * 8 + f];
          if (!p) { empty++; continue; }
          if (empty) { s += empty; empty = 0; }
          s += p[0] === 'w' ? p[1].toUpperCase() : p[1];
        }
        if (empty) s += empty;
        if (r < 7) s += '/';
      }
      const c = ['K', 'Q', 'k', 'q'].filter((k) => this.castle[k]).join('') || '-';
      return `${s} ${this.turn} ${c} ${this.ep < 0 ? '-' : sqName(this.ep)} ${this.half} ${this.full}`;
    }

    _key() {
      // en-passant square only counts if a capture is actually possible
      let ep = '-';
      if (this.ep >= 0) {
        const r = this.ep >> 3, f = this.ep & 7, pr = r + (this.turn === 'w' ? 1 : -1);
        for (const df of [-1, 1]) if (onBoard(pr, f + df) && this.board[pr * 8 + f + df] === this.turn + 'p') ep = this.ep;
      }
      return this.board.map((p) => p || '.').join('') + this.turn + JSON.stringify(this.castle) + ep;
    }
    _bump(d) { const k = this._key(); this.reps[k] = (this.reps[k] || 0) + d; }

    kingSq(c) { return this.board.indexOf(c + 'k'); }
    inCheck(c = this.turn) { return attacked(this.board, this.kingSq(c), other(c)); }

    pseudo(sq) {
      const b = this.board, p = b[sq];
      if (!p) return [];
      const c = p[0], t = p[1], r = sq >> 3, f = sq & 7, out = [];
      const add = (to, extra) => out.push(Object.assign({ from: sq, to, piece: p, captured: b[to] }, extra));
      if (t === 'p') {
        const d = c === 'w' ? -1 : 1, start = c === 'w' ? 6 : 1, last = c === 'w' ? 0 : 7, r1 = r + d;
        if (r1 >= 0 && r1 < 8) {
          const to = r1 * 8 + f;
          if (!b[to]) {
            add(to, { promo: r1 === last });
            const to2 = (r + 2 * d) * 8 + f;
            if (r === start && !b[to2]) add(to2, { double: true });
          }
          for (const df of [-1, 1]) {
            if (f + df < 0 || f + df > 7) continue;
            const t2 = r1 * 8 + f + df, tp = b[t2];
            if (tp && tp[0] !== c) add(t2, { promo: r1 === last });
            else if (t2 === this.ep && !tp) add(t2, { enpassant: true, captured: other(c) + 'p' });
          }
        }
      } else if (t === 'n' || t === 'k') {
        for (const [dr, df] of DIRS[t]) {
          if (!onBoard(r + dr, f + df)) continue;
          const to = (r + dr) * 8 + f + df, tp = b[to];
          if (!tp || tp[0] !== c) add(to);
        }
        if (t === 'k') {
          const home = c === 'w' ? 60 : 4, opp = other(c);
          const K = c === 'w' ? 'K' : 'k', Q = c === 'w' ? 'Q' : 'q';
          if (sq === home && !attacked(b, home, opp)) {
            if (this.castle[K] && !b[home + 1] && !b[home + 2] && b[home + 3] === c + 'r' &&
              !attacked(b, home + 1, opp) && !attacked(b, home + 2, opp)) add(home + 2, { castle: 'K' });
            if (this.castle[Q] && !b[home - 1] && !b[home - 2] && !b[home - 3] && b[home - 4] === c + 'r' &&
              !attacked(b, home - 1, opp) && !attacked(b, home - 2, opp)) add(home - 2, { castle: 'Q' });
          }
        }
      } else {
        for (const [dr, df] of DIRS[t]) {
          let rr = r + dr, ff = f + df;
          while (onBoard(rr, ff)) {
            const to = rr * 8 + ff, tp = b[to];
            if (tp) { if (tp[0] !== c) add(to); break; }
            add(to);
            rr += dr; ff += df;
          }
        }
      }
      return out;
    }

    legal(sq) {
      const p = this.board[sq];
      if (!p || p[0] !== this.turn) return [];
      return this.pseudo(sq).filter((m) => {
        const b = this.board.slice();
        applyToBoard(b, m);
        return !attacked(b, b.indexOf(p[0] + 'k'), other(p[0]));
      });
    }

    allLegal() {
      const out = [];
      for (let i = 0; i < 64; i++) if (this.board[i] && this.board[i][0] === this.turn) out.push(...this.legal(i));
      return out;
    }

    find(from, to) { return this.legal(from).find((m) => m.to === to) || null; }

    _san(m, promo) {
      if (m.castle) return m.castle === 'K' ? 'O-O' : 'O-O-O';
      const t = m.piece[1];
      let s = '';
      if (t === 'p') {
        if (m.captured) s = FILES[m.from & 7] + 'x';
        s += sqName(m.to);
        if (m.promo) s += '=' + (promo || 'q').toUpperCase();
        return s;
      }
      s = t.toUpperCase();
      const rivals = this.allLegal().filter((o) => o.piece === m.piece && o.to === m.to && o.from !== m.from);
      if (rivals.length) {
        const sameFile = rivals.some((o) => (o.from & 7) === (m.from & 7));
        const sameRank = rivals.some((o) => (o.from >> 3) === (m.from >> 3));
        if (!sameFile) s += FILES[m.from & 7];
        else if (!sameRank) s += 8 - (m.from >> 3);
        else s += sqName(m.from);
      }
      if (m.captured) s += 'x';
      return s + sqName(m.to);
    }

    /** Make a move. Returns the move record or null if illegal. */
    move(from, to, promo) {
      if (typeof from === 'string') from = sqIdx(from);
      if (typeof to === 'string') to = sqIdx(to);
      const m = this.find(from, to);
      if (!m) return null;
      promo = m.promo ? (['q', 'r', 'b', 'n'].includes(promo) ? promo : 'q') : undefined;
      let san = this._san(m, promo);

      this.stack.push({ board: this.board.slice(), turn: this.turn, castle: { ...this.castle }, ep: this.ep, half: this.half, full: this.full });
      const c = this.turn;
      applyToBoard(this.board, m, promo);

      // castling rights
      if (m.piece[1] === 'k') { if (c === 'w') this.castle.K = this.castle.Q = false; else this.castle.k = this.castle.q = false; }
      const touch = (sq) => {
        if (sq === 63) this.castle.K = false; if (sq === 56) this.castle.Q = false;
        if (sq === 7) this.castle.k = false; if (sq === 0) this.castle.q = false;
      };
      touch(m.from); touch(m.to);

      this.ep = m.double ? (m.from + m.to) / 2 : -1;
      this.half = m.piece[1] === 'p' || m.captured ? 0 : this.half + 1;
      if (c === 'b') this.full++;
      this.turn = other(c);
      this._bump(1);

      const check = this.inCheck();
      if (check) san += this.allLegal().length ? '+' : '#';
      const rec = Object.assign({}, m, {
        color: c, promoPiece: promo, san, check,
        uci: sqName(from) + sqName(to) + (promo || ''),
        captureSq: m.enpassant ? m.to + (c === 'w' ? 8 : -8) : m.captured ? m.to : -1,
      });
      this.history.push(rec);
      return rec;
    }

    moveUci(uci) { return this.move(uci.slice(0, 2), uci.slice(2, 4), uci[4]); }

    undo() {
      if (!this.stack.length) return null;
      this._bump(-1);
      const s = this.stack.pop();
      Object.assign(this, s);
      return this.history.pop();
    }

    insufficient() {
      const pcs = [];
      this.board.forEach((p, i) => { if (p && p[1] !== 'k') pcs.push({ p, i }); });
      if (!pcs.length) return true;
      if (pcs.length === 1 && (pcs[0].p[1] === 'n' || pcs[0].p[1] === 'b')) return true;
      if (pcs.every((x) => x.p[1] === 'b')) {
        const shades = new Set(pcs.map((x) => ((x.i >> 3) + (x.i & 7)) % 2));
        if (shades.size === 1) return true;
      }
      return false;
    }

    /** {over, result:'1-0'|'0-1'|'1/2-1/2', winner, reason, check} */
    status() {
      const check = this.inCheck();
      const hasMoves = this.allLegal().length > 0;
      if (!hasMoves && check) {
        const winner = other(this.turn);
        return { over: true, winner, result: winner === 'w' ? '1-0' : '0-1', reason: 'checkmate', check };
      }
      const draw = (reason) => ({ over: true, winner: null, result: '1/2-1/2', reason, check });
      if (!hasMoves) return draw('stalemate');
      if (this.insufficient()) return draw('insufficient material');
      if (this.half >= 100) return draw('50-move rule');
      if (this.reps[this._key()] >= 3) return draw('threefold repetition');
      return { over: false, check };
    }

    material() {
      const m = { w: 0, b: 0 };
      for (const p of this.board) if (p) m[p[0]] += VALUE[p[1]];
      return m;
    }
  }

  window.Chess = { Game, START, sqName, sqIdx, other, VALUE };
})();
