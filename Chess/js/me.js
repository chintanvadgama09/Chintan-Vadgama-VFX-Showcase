/* Your profile: results, streaks, badges, puzzle progress and the last games. Kept in this browser only, never sent anywhere. */
(function () {
  'use strict';
  const KEY = 'chessArena.me';
  const EMPTY = { w: 0, l: 0, d: 0, run: 0, best: 0, played: 0, bots: {}, badges: {}, games: [], pz: { done: [], day: '', days: 0, bestDays: 0, rush: 0 } };
  let data = JSON.parse(JSON.stringify(EMPTY));
  try { const d = JSON.parse(localStorage.getItem(KEY) || 'null'); if (d && typeof d === 'object') data = { ...data, ...d, pz: { ...EMPTY.pz, ...(d.pz || {}) } }; } catch (e) { /* storage blocked */ }
  if (!Array.isArray(data.games)) data.games = [];
  if (!Array.isArray(data.pz.done)) data.pz.done = [];
  const save = () => { try { localStorage.setItem(KEY, JSON.stringify(data)); } catch (e) { /* ignore */ } };

  // id, name, how to get it, piece on the medal, colour number (see faces.js)
  const BADGES = [
    ['win', 'First win', 'Win a game', 'p', 0], ['run3', 'Hat-trick', 'Win 3 in a row', 'b', 1], ['run7', 'Unstoppable', 'Win 7 in a row', 'q', 4],
    ['boulder', 'Wall breaker', 'Beat Boulder', 'r', 6], ['rex', 'Kingslayer', 'Beat Rex', 'k', 7], ['all', 'Full house', 'Beat all eight characters', 'k', 1],
    ['quick', 'In a hurry', 'Win within 20 moves', 'n', 3], ['long', 'Marathon', 'Play a game of 60 moves', 'r', 2], ['friend', 'Good company', 'Finish a game with a friend online', 'n', 5],
    ['pawnmate', 'Small but mighty', 'Checkmate with a pawn', 'p', 4], ['knightmate', 'Horseplay', 'Checkmate with a knight', 'n', 1], ['promo', 'Promotion day', 'Win after promoting a pawn', 'q', 5],
    ['under', 'Underdog', 'Checkmate with fewer pieces', 'p', 2], ['sharp', 'Sharpshooter', '90% accuracy over 15 moves', 'b', 3], ['brill', 'Brilliant!', 'Play a brilliant move', 'q', 2],
    ['pz10', 'Puzzler', 'Solve 10 puzzles', 'b', 0], ['pz50', 'Puzzle brain', 'Solve 50 puzzles', 'r', 5], ['day3', 'Daily habit', 'Solve 3 daily puzzles in a row', 'k', 3], ['rush10', 'Rush hour', 'Solve 10 in one Rush', 'n', 4],
  ];
  /** hand out badges; returns the ones that are new */
  function give(ids) {
    const fresh = ids.filter((id) => !data.badges[id]).map((id) => BADGES.find((b) => b[0] === id)).filter(Boolean);
    fresh.forEach((b) => { data.badges[b[0]] = Date.now(); });
    if (fresh.length) save();
    return fresh;
  }

  /** A finished game. g = { mode, my, bot, winner, reason, result, names, oppAv, history, startFen, board, tc } */
  function game(g) {
    const n = Math.ceil(g.history.length / 2), got = [];
    if (g.history.length < 2) return got;
    data.played++;
    data.games.unshift({ at: Date.now(), mode: g.mode, my: g.my, bot: g.bot, av: g.oppAv, names: g.names, winner: g.winner, result: g.result, reason: g.reason, tc: g.tc, moves: g.history.map((h) => h.uci).join(' ') });
    data.games.length = Math.min(data.games.length, 12);
    if (n >= 60) got.push('long');
    if (g.mode === 'online') got.push('friend');
    if (g.my) {
      const rec = g.bot ? (data.bots[g.bot] = data.bots[g.bot] || { w: 0, l: 0, d: 0 }) : null;
      const r = !g.winner ? 'd' : g.winner === g.my ? 'w' : 'l';
      data[r]++; if (rec) rec[r]++;
      if (r === 'w') {
        data.run++; data.best = Math.max(data.best, data.run);
        got.push('win');
        if (data.run >= 3) got.push('run3');
        if (data.run >= 7) got.push('run7');
        if (g.bot === 'boulder' || g.bot === 'rex') got.push(g.bot);
        if (Faces.BOTS.every((b) => data.bots[b.id] && data.bots[b.id].w)) got.push('all');
        if (n <= 20) got.push('quick');
        if (g.history.some((h) => h.color === g.my && h.promo)) got.push('promo');
        const last = g.history[g.history.length - 1];
        if (g.reason === 'checkmate') {
          if (last.piece[1] === 'p' && !last.promo) got.push('pawnmate');
          if (last.piece[1] === 'n') got.push('knightmate');
          const left = (c) => g.board.filter((p) => p && p[0] === c).length;
          if (left(g.my) < left(Chess.other(g.my))) got.push('under');
        }
      } else if (r === 'l') data.run = 0;
    }
    save();
    return give(got);
  }
  /** what the review found out about your own play */
  function reviewed(R, my, at) {
    const got = [];
    if (my && R.count[my].brilliant) got.push('brill');
    if (my && R.acc[my] >= 90 && R.kind.length >= 30) got.push('sharp');
    const g = data.games.find((x) => x.at === at);
    if (g) { g.acc = R.acc; save(); }
    return give(got);
  }

  const dayKey = (t = Date.now()) => { const d = new Date(t); return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`; };
  const yesterday = () => { const d = new Date(); d.setDate(d.getDate() - 1); return dayKey(d.getTime()); };
  const dailyDone = () => data.pz.day === dayKey();
  const dailyRun = () => (data.pz.day === dayKey() || data.pz.day === yesterday() ? data.pz.days : 0);
  function solved(id, kind) {
    const z = data.pz, got = [];
    if (!z.done.includes(id)) z.done.push(id);
    if (kind === 'daily' && !dailyDone()) { z.days = dailyRun() + 1; z.day = dayKey(); z.bestDays = Math.max(z.bestDays, z.days); }
    if (z.done.length >= 10) got.push('pz10');
    if (z.done.length >= 50) got.push('pz50');
    if (z.days >= 3) got.push('day3');
    save();
    return give(got);
  }
  function rush(score) { const best = score > data.pz.rush; if (best) { data.pz.rush = score; save(); } return { best, badges: score >= 10 ? give(['rush10']) : [] }; }

  window.Me = { get data() { return data; }, BADGES, game, reviewed, solved, rush, dailyDone, dailyRun, dayKey, beaten: (id) => !!(data.bots[id] && data.bots[id].w), lastAt: () => (data.games[0] ? data.games[0].at : 0) };
})();
