/* The opening library of the academy, part 1: how a course is written down, the basics and everything for White.
   Part 2 (Black and the traps) is openings2.js.

   A course is a list of lines. In the text of a line:
     # title | subtitle | moves that lead here (explained in an earlier line) | b when you play Black in this line only
     e4 text          the next move and why it is played ("you" is always the student)
     + d4 (moves) text   another good move instead of the one above, with what could follow
     - f3 (moves) text   a mistake instead of the one above, and what punishes it
     = text           what to do once the line is over
   A move without text is explained by coach.js. */
(function () {
  'use strict';
  const { Game } = Chess, COURSES = [];

  /** play a move written like "Nbd2", returns the move record or null */
  function playSan(g, san) {
    const s = san.replace(/[+#!?]/g, '');
    if (s === 'O-O' || s === 'O-O-O') { const m = g.allLegal().find((x) => x.castle === (s === 'O-O' ? 'K' : 'Q')); return m ? g.move(m.from, m.to) : null; }
    const p = /^([KQRBN]?)([a-h]?)([1-8]?)x?([a-h][1-8])(?:=([QRBN]))?$/.exec(s);
    if (!p) return null;
    const t = (p[1] || 'P').toLowerCase(), to = Chess.sqIdx(p[4]);
    const m = g.allLegal().filter((x) => x.piece[1] === t && x.to === to && (!p[2] || 'abcdefgh'[x.from & 7] === p[2]) && (!p[3] || String(8 - (x.from >> 3)) === p[3]));
    return m.length === 1 ? g.move(m[0].from, m[0].to, p[5] && p[5].toLowerCase()) : null;
  }
  const after = (moves) => { const g = new Game(); for (const s of moves.split(' ').filter(Boolean)) if (!playSan(g, s)) throw new Error(`cannot play ${s} in "${moves}"`); return g; };

  /** turn the text of a course into lines, the first time somebody needs it */
  function parse(c) {
    const lines = [], known = new Map(), bad = []; // known: what has been said about a position already, by the moves that lead to it
    let L = null, g = null, path = '', last = null;
    const oops = (m) => bad.push(`${c.id} / ${L ? L.title : '?'}: ${m}`);
    for (const raw of c.text.split('\n')) {
      const s = raw.trim(); if (!s) continue;
      if (s[0] === '#') {
        const [title, sub, pre, side] = s.slice(1).split('|').map((x) => x.trim());
        L = { id: `${c.id}/${lines.length}`, n: lines.length, course: c, title, sub: sub || '', side: side || c.side, moves: [], end: [], from: 0 };
        lines.push(L); g = new Game(); path = ''; last = null;
        for (const m of (pre || '').split(' ').filter(Boolean)) {
          const rec = playSan(g, m); if (!rec) { oops(`prefix ${m}`); break; }
          path += ' ' + rec.san;
          const k = known.get(path);
          L.moves.push({ san: rec.san, uci: rec.uci, color: rec.color, text: k ? k.text : '', alts: k ? k.alts : [] });
        }
        L.from = L.moves.length; // the new part starts here
        continue;
      }
      if (s[0] === '=') { L.end.push(s.slice(1).trim()); continue; }
      if ((s[0] === '+' || s[0] === '-') && s[1] === ' ') {
        const m = /^. (\S+)(?: \(([^)]*)\))? ?(.*)$/.exec(s), t = new Game(last.fen), rec = playSan(t, m[1]);
        if (!rec) { oops(`side move ${m[1]}`); continue; }
        const line = [rec.uci], sans = [rec.san];
        for (const x of (m[2] || '').split(' ').filter(Boolean)) { const r = playSan(t, x); if (!r) { oops(`side line ${m[1]} … ${x}`); break; } line.push(r.uci); sans.push(r.san); }
        last.move.alts.push({ good: s[0] === '+', san: rec.san, uci: rec.uci, line, sans, text: m[3] });
        continue;
      }
      const i = s.indexOf(' '), san = i < 0 ? s : s.slice(0, i), fen = g.fen(), rec = playSan(g, san);
      if (!rec) { oops(`move ${san}`); break; }
      path += ' ' + rec.san;
      const move = { san: rec.san, uci: rec.uci, color: rec.color, text: i < 0 ? '' : s.slice(i + 1), alts: [] };
      L.moves.push(move); known.set(path, move); last = { move, fen };
    }
    c.lines = lines; c.bad = bad;
    return c;
  }
  function add(meta, text) { COURSES.push(Object.assign({ text, lines: null }, meta)); }
  const load = (c) => (c.lines ? c : parse(c));
  const get = (id) => { const c = COURSES.find((x) => x.id === id); return c ? load(c) : null; };

  /* ---------------- one big book of all lines, looked up by position ---------------- */
  const posKey = (g) => g.fen().split(' ').slice(0, 3).join(' ');
  let book = null;
  function buildBook() {
    book = new Map();
    for (const c of COURSES) for (const L of load(c).lines) {
      const g = new Game();
      L.moves.forEach((m, i) => {
        const k = posKey(g); if (!book.has(k)) book.set(k, []);
        book.get(k).push({ uci: m.uci, san: m.san, text: m.text, side: L.side, course: c, line: L, at: i, good: true, trap: c.group === 'trap' });
        for (const a of m.alts) book.get(k).push({ uci: a.uci, san: a.san, text: a.text, side: L.side, course: c, line: L, at: i, good: a.good, alt: a });
        g.moveUci(m.uci);
      });
    }
  }
  /** what the library knows about this position: [{ uci, san, text, side, course, line, good }] */
  function lookup(g) { if (!book) buildBook(); return book.get(posKey(g)) || []; }

  /** build the book before it is needed, so the first move does not have to wait for it */
  const warm = () => { if (!book) buildBook(); };

  window.Openings = { COURSES, add, get, load, warm, lookup, playSan, after, posKey };

  /* ================================================================== START HERE ================================================================== */
  add({ id: 'basics', side: 'w', group: 'start', lv: 1, name: 'The golden rules', key: 'e4 e5 Nf3 Nc6 Bc4 Bc5 O-O', tag: 'Five rules that work in every opening.', style: 'Start here',
    story: 'Openings change, these rules do not. Take the centre, bring out your pieces, castle early, do not move a piece twice, and connect your rooks. Learn them once and you will never be lost in the first ten moves.',
    plans: ['Put a pawn in the centre on move one', 'Knights and bishops come out before the queen', 'Castle within the first eight moves'], theirs: ['Quick attacks on f7 or f2, the pawn only the king protects', 'Chasing pieces that came out too early'] }, `
# Five rules in one game | A model start, step by step
e4 Rule one: take the centre. A pawn on e4 controls d5 and f5 and opens the way for your bishop and queen.
+ d4 Just as good. It takes the centre from the other side and leads to slower games.
- h4 (d5 Rh3 Bxh3) This does nothing for the centre. And if the rook comes out to h3, the bishop on c8 takes it.
e5 They follow the same rule and claim their share of the centre.
Nf3 Rule two: bring out your pieces, with a threat when you can. The knight attacks e5, so they have to react.
- Qh5 (Nc6 Bc4 g6 Qf3 Nf6) The queen comes out too early. They defend and chase her, and every chase brings out one of their pieces for free.
Nc6 They defend e5 and bring out a piece in one move.
Bc4 Another piece out. The bishop looks at f7, the softest spot in their camp, because only the king protects it.
Bc5 They mirror you and look at f2 in the same way.
O-O Rule three: castle early. Your king leaves the centre before it opens up, and your rook joins the game.
Nf6 They attack your pawn on e4.
d3 Protect the pawn and open the way for your other bishop. One small move that helps two pieces.
- Ng5 (O-O d3 h6 Nf3) Rule four: do not move the same piece twice without a good reason. They castle, chase you back, and you have lost two moves.
d6 The same idea for them.
c3 This takes the square d4 away from their knight and prepares a bigger centre.
O-O Both kings are safe now.
Re1 The rook stands behind your e-pawn and gets ready for the day the file opens.
a6 They make a hiding place for the bishop on a7.
Nbd2 The last knight comes out. It can travel by f1 to g3, toward their king.
Ba7
h3 A small useful move. It keeps their bishop and knight off g4.
h6
Nf1 Now your bishop on c1 can move too, because the knight no longer blocks it.
= Rule five: connect your rooks. When nothing stands between them, your opening is done. Here only the bishop on c1 and the queen still have to move.
= Before every move ask three questions. What do they threaten? Which of my pieces does the least? What does my move leave behind?
# Stop the four-move mate | The Scholar’s Mate, and how to laugh at it | | b
e4
e5 Take your share of the centre.
Bc4 The bishop looks at f7. Beginners often follow up with the queen.
Nc6 Bring out a knight and protect e5. You are ready for the queen.
+ Nf6 Even better in a way: it takes h5 away from the queen before she gets there.
Qh5 Here she comes. She attacks e5, and she threatens mate on f7 together with the bishop.
g6 Block her road to f7 and attack her at the same time.
- Nf6 (Qxf7#) The classic accident. You attack the queen and she gives mate on f7.
+ Qe7 Also stops the mate. But g6 wins time, because she has to move.
Qf3 She aims at f7 again from another side.
Nf6 Block again, and bring out a piece. Her attack is over.
- Nd4 (Qxf7#) Never forget to check f7 while the queen and the bishop both look at it.
Ne2 They finally bring out a knight.
+ g4 (Nd4 Qd1 d5) They want to chase your knight with g5. Jump to d4 and hit the queen, then break open the centre with d5.
Bg7 Your bishop gets a great diagonal, and you can castle next.
d3
d6 Your bishop on c8 can come out now.
Nbc3
Bg4 Every one of your moves attacks something. Theirs are only running away.
= Look at the board: you have four pieces out and their queen is being chased. That is the price of attacking too early.
= Castle next, then play Nd4 or Qd7. You are better, without having done anything special.
# Never touch the f-pawn | What happens after 2…f6 | e4 e5 Nf3
f6 It looks natural to protect e5 with a pawn. It is one of the worst moves they have: it opens the diagonal to their king.
Nxe5 Take it anyway! If they take your knight, your queen comes in with check.
+ Bc4 Also strong. You simply bring out a piece and stop them from castling.
fxe5
- Qe7 (Nf3 Qxe4+ Be2) The better way out. They win the pawn back, but you are far ahead in development.
Qh5+ The diagonal they opened. There is only one good square for the king.
Ke7
- g6 (Qxe5+ Qe7 Qxh8) Blocking loses the rook in the corner. The queen checks on e5 and takes it.
Qxe5+
Kf7
Bc4+ Every move is a check, so they never get time to breathe.
d5
Bxd5+
Kg6
h4 Now you threaten h5 and mate soon. Attacking pawns are pieces too.
h5
Bxb7 A beautiful move. If the bishop takes, your queen checks on f5.
Bxb7
Qf5+
Kh6
d4+ The bishop on c1 joins with a check it had been waiting for.
g5
Qf7 There is no good way to stop mate. You sacrificed a knight and a bishop to pull the king out, and nobody can help him.
= Remember the lesson, not the moves: the pawn in front of the king’s bishop protects the king. Do not move it early without a very good reason.
= When their king is in the open, give checks that bring in new pieces. Do not give checks just because you can.
# The fastest checkmate | Two moves, and it is over | | b
f3 A bad first move. It opens the diagonal to the white king and takes the best square from the knight.
e5 Take the centre and open the road for your queen.
g4 The worst move on the board. The diagonal from e1 to h4 is wide open and nothing can step in between.
Qh4# Checkmate on move two. This is called the Fool’s Mate.
= You will probably never win like this. But look at the diagonal from e1 to h4: many quick wins use exactly that road.
`);

  /* ================================================================== WHITE: 1.e4 ================================================================== */
  add({ id: 'italian', side: 'w', group: 'w', lv: 1, name: 'Italian Game', key: 'e4 e5 Nf3 Nc6 Bc4', tag: 'Quick development and pressure on f7.', style: 'Classic', best: true,
    story: 'People have played this for 500 years, and world champions still do. You bring out your pieces fast, point a bishop at f7 and decide yourself: a slow squeeze or a wild attack. The best first opening for White.',
    plans: ['Castle early, then build up the push d4', 'Bring the knight from b1 by d2 and f1 to g3', 'Keep an eye on f7 all the time'], theirs: ['The central push d5', 'Trading off your bishop on c4 or b3'] }, `
# The quiet main line | Giuoco Pianissimo: build slowly, then strike
e4 Take the centre. The pawn controls d5 and f5, and your bishop and queen can come out.
e5 They take their share of the centre.
+ c5 The Sicilian. It is a different opening, and the library has courses against it.
Nf3 Attack e5 at once and bring a knight to its best square.
Nc6 The natural way to defend e5.
+ d6 (d4) The Philidor. Solid, but it shuts in their own bishop on f8. Take more space with d4.
+ Nf6 (Nxe5 d6 Nf3) The Petrov. They attack your e4 instead of defending. It is in the course on other defences.
Bc4 The Italian bishop. It looks at f7, the one pawn that only their king protects.
+ Bb5 The Ruy Lopez. It puts pressure on the knight that guards e5. It has its own course.
Bc5 They copy you. The bishop looks at f2 and makes a quick d4 harder.
- Nd4 (Nxd4 exd4 O-O) A trick. If you grab e5, their queen comes to g5 and attacks your knight and g2. Just take on d4 and stand better.
- h6 (d4 exd4 Nxd4) A wasted move. Open the centre with d4 while you have more pieces out.
c3 Prepare d4. When you push it, you can take back with a pawn and own the centre.
+ O-O Also fine. You can castle first and play c3 next.
+ b4 The Evans Gambit. You give a pawn to build the centre faster. It is one of the next lines.
Nf6 They attack e4 before you are ready for d4.
+ d6 (d4 exd4 cxd4 Bb6) Slower. Now d4 comes with full force and you get two pawns side by side in the centre.
d3 The quiet way. You protect e4 and keep d4 for later, when all your pieces are ready.
+ d4 The direct way. The centre opens at once. That is the next line.
- Ng5 (O-O d3 h6) One knight and one bishop are not enough to win on f7. They castle and chase you away.
d6 They protect e5 and open the bishop on c8.
O-O King first. Now your rook can support e4.
O-O
Re1 The rook protects e4. That frees the knight on b1 for its long trip to g3.
a6 They make room on a7, so the bishop can hide when you attack it.
Bb3 You do the same. The bishop steps back before Na5 or b5 hits it, and keeps looking at f7.
Ba7 The bishop keeps looking at f2 from a safe place.
h3 Keep their bishop and knight off g4. Your knight on f3 will never be pinned.
h6 They do the same to you.
Nbd2 The start of a famous trip: d2, f1, then g3. From g3 the knight looks at f5.
Re8 Their rook supports e5, which helps them push d5 later.
Nf1 Next stop g3 or e3. From there it watches f5 and d5.
Be6 They offer to trade your strong bishop.
Bc2 Keep it. On c2 it protects e4, and once you push d4 it points at their king.
= Push d4 when it is well supported. That is your main plan in this whole opening.
= Bring the knight to g3 and jump to f5, close to their king.
= Watch for their push d5. When they play it, trade on d5 and press on e5 with your rook.
= Do not rush. In quiet openings the side that improves every piece first usually wins.
# Open the centre | 5.d4, the classical attack | e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6
d4 Strike now. The pawn hits the bishop and e5 at the same time.
exd4
- Bb6 (dxe5 Nxe4 Qd5) Stepping back costs them. You take on e5, and if they take e4, your queen on d5 attacks the knight and threatens mate on f7.
cxd4 Two pawns side by side in the centre. Together they control four squares in front of them.
Bb4+ Their best answer. The check wins time.
- Bb6 (d5 Ne7 e5) Too slow. Your pawns roll forward and chase both knights.
Bd2 Calm and strong. You block the check and keep everything protected.
+ Nc3 (Nxe4 O-O) The old gambit. You let them take e4 and attack. Exciting, but with perfect play Black is fine.
Bxd2+
+ Nxe4 (Bxb4 Nxb4 Bxf7+ Kxf7 Qb3+) They take on e4. Trade bishops, give yours on f7 and win the knight back with a check on b3. Their king has moved, and the game stays open.
Nbxd2 The trade brings out your knight, and it protects e4.
d5 The key move for Black. They must break your centre before it rolls.
exd5
Nxd5 Now your d-pawn stands alone. While there are many pieces on the board that is a strength: it gives you space and open files.
Qb3 Attack the knight on d5 and look at f7 behind it.
Nce7 They protect it a second time.
+ Na5 (Qa4+ Nc6 Qb3) They hit your queen. Check on a4 and come back. If both sides repeat, it is a draw, but you can also try Ne5.
O-O
O-O
Rfe1 Rooks belong on open files. This one is open and looks at their knight on e7.
c6 They hold d5 with a pawn so the knight stays there.
Ne4 The knight heads for c5 and d6, holes in their camp.
= Use the open e-file: double your rooks on it.
= Your pawn on d4 stands alone. Do not trade every piece, or it becomes a weakness in the endgame.
= A knight on e5 or c5 would be very strong, because no pawn can chase it easily.
# Evans Gambit | 4.b4: a pawn for a flying start | e4 e5 Nf3 Nc6 Bc4 Bc5
b4 You offer a pawn to win time. When they take it, your next moves all come with a threat.
Bxb4 Most people take.
+ Bb6 (a4 a6 Nc3) They can say no. You gained space for free. Go on with a4, which threatens to trap the bishop with a5.
c3 Chase the bishop and prepare d4 in one move.
Ba5 From here it still looks at your king along the diagonal.
+ Be7 (d4 Na5 Nxe5 Nxc4 Nxc4) The solid choice. You take the centre with d4 and win the pawn back.
d4 There it is: a full centre, two moves faster than usual.
exd4
+ d6 (Qb3 Qd7) The most careful answer. Attack f7 with your queen and keep the pressure.
O-O Do not hurry to take back. Your king is safe and theirs is not. That matters more than pawns.
dxc3 Greedy. They are three pawns up, but almost none of their pieces are out.
+ Nge7 (cxd4 d5 exd5 Nxd5) The best defence. They give a pawn back with d5 and castle quickly.
Qb3 Queen and bishop both hit f7.
Qf6 They protect f7 with the queen.
e5 Open more lines. The pawn is poisoned.
Qg6
- Nxe5 (Re1 d6 Nxe5 dxe5 Qb5+) Taking loses a piece in the end: the queen checks on b5 and picks up the bishop on a5.
Nxc3 Every white piece has an open road now.
Nge7
Ba3 The bishop cuts across the board and makes castling painful for them.
O-O
Rad1 All your pieces play. They are two pawns ahead, but tied up.
= You gave two pawns for a big lead in development. Keep the pieces on the board and attack, because in a quiet endgame the pawns would tell.
= The pawn on d7 can hardly move, so the bishop on c8 stays buried. Keep it that way.
= Jump in with Nd5, or put the bishop on d3 and chase the queen.
# The Fried Liver | When they play 3…Nf6, jump at f7 | e4 e5 Nf3 Nc6 Bc4
Nf6 They attack e4 at once. This is the Two Knights Defence, and it lets you attack.
+ Be7 (d4 exd4 Nxd4) Careful and a little passive. Take the centre with d4.
Ng5 You break the rule about moving a piece twice, but for a good reason. Now f7 is attacked twice and only the king guards it.
+ d3 (Bc5 c3) The quiet way. You are back in the first line of this course.
d5 The only good answer. It blocks your bishop’s road to f7.
- h6 (Nxf7 Qe7 Nxh8) Too late. The knight takes f7 and attacks the queen and the rook together.
+ Bc5 (Bxf7+ Ke7 Bb3) The wild Traxler. They ignore the threat. Take with the bishop, step back, and you have won a pawn while their king is stuck in the middle.
exd5
Nxd5 Natural, and a mistake. The next line shows the right move, Na5.
Nxf7 The point. You give a knight to drag the king into the open.
+ d4 (exd4 O-O) The calmer way, and just as strong. Open the lines first and keep Nxf7 for the next move.
Kxf7
Qf3+ Check, and the queen attacks the knight on d5 as well.
Ke6 The only way to keep the knight. The king has to walk into the middle of the board.
- Kg8 (Qxd5+ Qxd5 Bxd5+ Be6 Bxe6#) Stepping back loses at once. You take everything on d5 and it ends in mate.
Nc3 Queen, bishop and knight now all hit d5, and the knight there is pinned to the king.
Nce7 They hold it for the moment.
+ Ncb4 (O-O c6 d4) The other defence. Castle and open the centre with d4. Their king will not find shelter.
d4 Open the middle. That is where their king stands.
c6
Bg5 Attack a defender. The knight on e7 is pinned to the queen.
h6
Bxe7
Bxe7
O-O-O All your pieces are in the game. Their king has nowhere to go.
Rf8 They attack your queen.
Qe4 She steps into the centre and presses on e5 and d5.
= You are a piece down for a pawn, but their king stands in the middle of the board. Do not trade queens.
= Take on e5 to open the d-file and the e-file for your rooks.
= The knight on d5 holds their game together. Attack it with everything you have.
# The best defence | 5…Na5, the main line of the Two Knights | e4 e5 Nf3 Nc6 Bc4 Nf6 Ng5 d5 exd5
Na5 The right move. They attack your bishop and give a pawn for quick development.
Bb5+ Check first. It makes them put something in the way.
c6
+ Bd7 (Qe2 Bd6 Nc3) Blocking with the bishop is quieter. You keep the pawn on d5 and protect it with Nc3.
dxc6
bxc6
Be2 Safe and solid. You are a pawn up, so you can afford to step back.
+ Bd3 The modern try. The bishop guards e4, so your knight has a square to return to.
h6
Nf3
e4 They push you around. Stay calm.
Ne5 The knight lands in the centre.
Bd6
d4 Support the knight and open your other bishop.
exd3 They take in passing, or your centre becomes too strong.
Nxd3
Qc7 They look at h2 and stop you from finishing in peace.
b3 The bishop goes to b2, where it looks straight at their king’s side.
O-O
Bb2
= You are a pawn ahead and they have more active pieces. Every trade helps you.
= Finish development with Nc3 (or Nd2) and castling. Then the extra pawn will count.
= Be careful about h2. Their bishop and queen both look at it.
`);

  add({ id: 'ruy', side: 'w', group: 'w', lv: 2, name: 'Ruy Lopez', key: 'e4 e5 Nf3 Nc6 Bb5', tag: 'The king of openings. Pressure that lasts all game.', style: 'Strategic',
    story: 'Named after a Spanish priest who wrote about it in 1561. The bishop on b5 leans on the knight that guards e5. Nothing happens at once, but the pressure never goes away. It teaches you how strong players think.',
    plans: ['Castle, put a rook on e1, then build with c3 and d4', 'Move the knight by d2 and f1 to g3 or e3', 'Keep your bishop: it becomes a monster on the b1 to h7 diagonal'], theirs: ['Space on the queenside with a6, b5 and c5', 'Pressure on d4 and e4'] }, `
# The closed main line | Slow, deep and strong
e4 Take the centre.
e5
Nf3 Attack e5 and bring out a knight.
Nc6 The usual defence.
Bb5 The Spanish bishop. It presses on the knight that guards e5. You are not winning the pawn yet, but they will feel this for the whole game.
+ Bc4 The Italian Game, which has its own course.
a6 The most popular answer. They ask the bishop what it wants.
+ Bc5 (c3 Nf6 d4) An active reply. Hit back with c3 and d4, which gains time on the bishop.
+ f5 (Nc3 fxe4 Nxe4) The Schliemann. Very sharp. Bring out a knight and keep your king safe.
Ba4 Keep the pressure on the knight.
+ Bxc6 The exchange line. It is one of the next lines.
Nf6 They attack e4.
O-O You leave e4 unprotected on purpose. If they take it, the e-file opens toward their king.
Be7 The quiet way. They want to castle before anything opens.
+ b5 (Bb3 Bb7 Re1) They chase the bishop at once and put theirs on b7. Protect e4 with your rook.
Re1 Now e4 is protected, and you really do threaten to take on c6 and then on e5.
b5 So they finally chase the bishop away.
Bb3 A wonderful square. The bishop looks at f7.
d6 They protect e5 and open the other bishop.
+ O-O (c3 d5 exd5 Nxd5 Nxe5) This allows the Marshall Attack: they give a pawn with d5 and attack your king. To avoid it, play h3 or a4 instead of c3.
c3 Two jobs: prepare d4 and give your bishop the square c2.
O-O
h3 Stop their bishop from pinning your knight on g4. That would make d4 much harder.
- d4 (Bg4 Be3) Not wrong, but a little early. The pin on g4 puts your centre under pressure.
Na5 They attack your strong bishop.
Bc2 Keep it. It now protects e4 and quietly points at h7.
c5 They gain space and take aim at d4.
d4 The big moment. You claim the whole centre.
Qc7 They protect e5 with the queen.
Nbd2 The knight starts its trip to f1, and from there to g3 or e3.
= Do not be in a hurry to trade in the centre. The tension favours you.
= Bring the knight by f1 to g3 or e3, looking at f5 and d5.
= If they trade on d4, use the open c-file with your rook too. If you push d5, attack on the kingside with g4 and Ng3.
# The Berlin wall | 3…Nf6 and the simple answer | e4 e5 Nf3 Nc6 Bb5
Nf6 The Berlin Defence. Very solid. World champions use it when they need a draw.
O-O Do not defend e4. Castling is faster and their king is still in the middle.
Nxe4
Re1 The simple way. You win the pawn back and get a clear, safe game.
+ d4 (Nd6 Bxc6 dxc6 dxe5 Nf5 Qxd8+ Kxd8) The famous Berlin endgame. The queens leave early. Strong players love it, but it is hard to win.
Nd6 They step out of the file and attack your bishop.
Nxe5
Be7 They block the e-file just in time.
- Nxb5 (Nxc6+ Be7 Nxd8) Greed is punished. Your knight takes on c6 and uncovers a check from the rook. Then it takes the queen.
Bf1 Back home, and perfectly safe. Your other pieces have open roads.
Nxe5
Rxe5
O-O
d4 Space and an open bishop. You are a little more comfortable.
Bf6
Re1
Re8
c3 Solid. The pawns on c3 and d4 make a wall against their bishop.
= The position is even, but easier for you. You have a pawn in the centre and they do not.
= Bring out the bishop to f4 and the knight by d2 (or a3 and c2).
= Trade rooks only if it helps you take the e-file.
# The exchange | 4.Bxc6, playing for the endgame | e4 e5 Nf3 Nc6 Bb5 a6
Bxc6 You give up the bishop to spoil their pawns.
dxc6 Taking toward the edge opens their queen and bishop.
- bxc6 (d4 exd4 Nxd4) This leaves them slow in the centre. You get a big space advantage.
O-O Now you really threaten to take e5.
- Nxe5 (Qd4 Nf3 Qxe4+) Too early. Their queen hits the knight and e4 at once and wins the pawn back.
f6 They protect e5 with a pawn.
+ Bg4 (h3 h5) A tricky reply. Do not take the bishop: the h-file would open against your king.
d4 Open the position while they are behind in development.
exd4
Nxd4
c5
Nb3
Qxd1
Rxd1 The queens are gone, and that is what you want here.
Bg4
f3
Be6
Nc3
= Count the pawns. On the kingside you have four against three. On the queenside their extra pawn is doubled and cannot get through by itself.
= So trade pieces. If everything came off the board, your extra kingside pawn would win.
= They have two bishops. Try to trade one of them, then push e5 and f4 slowly.
# The Tarrasch trap | 3…d6 and a very natural mistake | e4 e5 Nf3 Nc6 Bb5
d6 The old Steinitz defence. Solid, but cramped.
d4 Take the space they give you.
Bd7 They break the pin.
Nc3
Nf6
O-O
Be7
Re1 It protects e4, and it sets a deep trap.
O-O The most natural move on the board, and it loses material. They had to take on d4 first.
+ exd4 (Nxd4 O-O) This is what they should do. You still have more space.
Bxc6 Start by taking the piece that guards e5.
Bxc6
dxe5
dxe5
Qxd8
Raxd8
Nxe5 You win a pawn, and they think they can win it back.
Bxe4
Nxe4
Nxe4
Nd3 The quiet move that makes it all work. Your rook attacks the knight on e4, and f3 comes next.
f5
f3
Bc5+
Nxc5
Nxc5
Bg5 Attack the rook.
Rd5
Be7 Now attack the other rook and the knight.
Re8
c4 The rook on d5 must move, and the bishop takes the knight on c5.
= You win a piece. This trap was played in a real game in 1892, by Siegbert Tarrasch.
= The idea behind it: before you castle, check whether your centre pawn is attacked more often than it is protected.
# The open Spanish | 5…Nxe4 | e4 e5 Nf3 Nc6 Bb5 a6 Ba4 Nf6 O-O
Nxe4 They take the pawn. They will not keep it, but they get active pieces.
d4 Open the centre while their king is still at home.
+ Re1 (Nc5 Bxc6 dxc6 Nxe5) Simple and fine, but d4 asks more of them.
b5
- exd4 (Re1 d5 Nxd4) Taking again is risky. Your rook pins the knight to the king.
Bb3
d5 They support the knight.
dxe5 You have a strong pawn on e5. It takes f6 away from their pieces.
Be6
Nbd2 Ask the knight on e4 what it wants.
+ c3 Also good. The bishop gets the square c2 first.
Nc5
c3 Make room for the bishop on c2 before they take it.
Be7
Bc2
O-O
Nb3 Challenge their active knight.
= Your pawn on e5 is the base for an attack on the kingside. Bring the queen to d3 and look at h7.
= Put a knight on d4. If they take it, take back with the c-pawn and you own the centre.
= Push f4 and f5 when your pieces support it.
`);

  add({ id: 'scotch', side: 'w', group: 'w', lv: 1, name: 'Scotch Game', key: 'e4 e5 Nf3 Nc6 d4', tag: 'Open the centre on move three. No waiting.', style: 'Active',
    story: 'A match by letter between Edinburgh and London made it famous in 1824. You open the centre at once, so your pieces find good squares quickly and there is less to remember than in the Ruy Lopez.',
    plans: ['Use your knight on d4 and your open bishops', 'Gain space with e5 when a knight stands on f6', 'Castle quickly, because the centre is open'], theirs: ['Pressure on your knight on d4', 'Hitting your pawn on e4'] }, `
# The classical line | 4…Bc5, a fight over d4
e4
e5
Nf3
Nc6
d4 Open the centre right away. You do not wait to be ready: open lines help the side that moves first.
exd4 They have to take. Otherwise you win e5 or push them back with d5.
- d6 (dxe5 dxe5 Qxd8+) You trade queens and they can never castle.
Nxd4 Your knight stands in the middle and both your bishops have open roads.
+ Bc4 The Scotch Gambit. Do not take back yet, just bring out pieces. It has its own line here.
Bc5 They attack the knight on d4.
Be3 Protect it, and set a little trap: now you threaten to take on c6 and then on c5.
+ Nb3 (Bb6 Nc3) Simple. The knight steps away and chases their bishop.
Qf6 They attack d4 for the third time.
c3 Protect it for the third time. Count attackers and defenders: that is the whole game right now.
Nge7
Bc4 Your bishop takes its best diagonal, toward f7.
Ne5 They chase it.
Be2 Step back. The knight on e5 will be chased by your pawn on f4 one day.
Qg6 The queen looks at e4 and g2.
O-O You give up e4 for a moment, to win time.
d6
+ Qxe4 (Nd2 Qg6 N2b3) They take the pawn. You get time for it: your knight comes out with a threat, and all your pieces play.
f3 Now e4 is rock solid.
O-O
Nd2 All your small pieces are out.
= You have more space in the centre. Use it: push f4 and chase the knight on e5.
= Keep the pawn on e4 protected, and their pieces will find no good squares.
= A queen trade is fine for you. Your pawns are healthy.
# Chase the knight | 4…Nf6 and the sharp 6.e5 | e4 e5 Nf3 Nc6 d4 exd4 Nxd4
Nf6 They attack e4.
Nxc6 Take first, so the next move comes with gain of time.
+ Nc3 (Bb4 Nxc6 bxc6 Bd3) The quiet way. Protect e4, trade on c6 and castle. Very safe.
bxc6
- dxc6 (Qxd8+ Kxd8) Then you trade queens and they cannot castle any more.
e5 Push the knight away and take space.
Qe7 They attack your pawn on e5 at once.
- Ne4 (Qf3 Ng5 Qg3) The knight has no safe place there.
Qe2 It looks clumsy, but it is the only good way to hold e5. Their queen blocks her own bishop just as yours does.
Nd5
c4 Chase the knight again.
Ba6 They pin your c-pawn to the queen.
+ Nb6 (Nc3 Qe6 Qe4) The knight steps back. Centralise your queen and bring out your pieces.
b3 Protect c4, and make room for the bishop on b2.
O-O-O
g3 The other bishop goes to g2, where it points at their king.
Re8
Bb2
= If they push f6, step to d2 with your queen. Then castle queenside.
= Both sides have odd queens and unsafe kings. The side that knows the plans wins.
= Your bishops point at their queenside. Open lines there.
# The Scotch Gambit | 4.Bc4, pieces before pawns | e4 e5 Nf3 Nc6 d4 exd4
Bc4 Do not take back yet. Bring out a piece and point it at f7.
Nf6 The best reply. They attack e4.
+ Bc5 (c3 Nf6 cxd4) This leads to the Italian Game with an open centre.
- h6 (O-O Nf6 e5) Too slow. Castle, open lines, and enjoy your lead.
e5 Chase the knight.
d5 The right answer: they hit your bishop instead of running.
+ Ng4 (Qe2 Qe7 Bf4) The knight goes forward. Protect e5 with queen and bishop, then win the pawn on d4 back.
Bb5 Step aside and pin the knight on c6.
Ne4
Nxd4 Win the pawn back. Now you attack c6 twice.
Bd7
Bxc6
bxc6
O-O
Bc5
f3 Ask the knight to leave.
Ng5
f4 Again with gain of time.
Ne4
Be3
= Your knight on d4 is strong and your pawns are healthy. Their two bishops make up for it.
= Play c3 and Nd2 to challenge the knight on e4.
= Push f5 when it is safe. It shuts in the bishop on d7 and starts an attack.
# The early queen | 4…Qh4 wins a pawn and loses time | e4 e5 Nf3 Nc6 d4 exd4 Nxd4
Qh4 They attack e4 with the queen. She will win it, but look what it costs.
Nc3 Protect the pawn and bring out a piece.
Bb4 They pin the knight, so e4 is weak again.
Be2 Let them have it. You will be far ahead in development.
+ Nb5 (Bxc3+ Nxc3) Also good. You threaten to fork on c7.
Qxe4
Nb5 Now you threaten to take on c7 with check and win the rook.
Bxc3+
bxc3
Kd8 They protect c7 with the king. He will never castle now.
O-O Your king is safe, theirs is in the middle, and they are one small pawn up.
= Open lines as fast as you can: Re1, Bf4 and c4 all come quickly.
= Do not try to win the pawn back. Attack the king instead.
= Every time their queen moves, bring out another piece.
`);

  add({ id: 'vienna', side: 'w', group: 'w', lv: 2, name: 'Vienna Game', key: 'e4 e5 Nc3', tag: 'Looks quiet. Is not.', style: 'Tricky',
    story: 'You bring out the other knight and keep your f-pawn free. One move later f4 arrives, with more punch than in the King’s Gambit. Very popular online, because many players answer it wrong.',
    plans: ['Push f4 and open the f-file for your rook', 'Bring the bishop to c4 or d3 and look at the king', 'Castle kingside behind the open file'], theirs: ['The counter strike d5', 'Checks on h4 with the queen'] }, `
# The Vienna Gambit | 3.f4 and the best answer 3…d5
e4
e5
Nc3 A quiet move with a sharp idea. The f-pawn stays free, and f4 comes next.
Nf6 The most common reply.
+ Bc5 (Nf3 d6 d4 exd4 Nxd4) Then forget f4. Play Nf3 and d4 and take the centre.
+ Nc6 One of the next lines.
f4 Attack e5 right away. If they take the pawn, e5 sends the knight home.
+ Bc4 (Nxe4 Qh5) This can turn into the wildest line in chess. It is the last line of this course.
d5 The best answer: hit back in the centre.
+ d6 (Nf3 Nc6 Bb5) Solid but passive. Take your space and develop.
fxe5
Nxe4
Nf3 Take away h4 from their queen and bring out a piece.
+ Qf3 (Nc6 Bb5) More aggressive. The queen attacks the knight on e4 at once.
Be7
+ Bg4 (Qe2 Nxc3 dxc3) They pin your knight. Ask the other one what it wants.
+ Nc6 (Bb5 Be7 O-O) They bring out a knight. Pin it, then castle.
d4 Hold e5 and open your bishop.
O-O
Bd3 Challenge the strong knight on e4 and look at h7.
f5 They support it with a pawn.
exf6 Take in passing, or the knight stays forever.
Bxf6
O-O Your rook already has a half-open road on the f-file.
Nc6
Nxe4 Open the diagonal for your bishop and remove their best piece.
dxe4
Bxe4
Nxd4
Ng5 A nasty jump. The knight and the bishop both look at h7.
= After Ng5 they must be very careful: h7 is attacked twice. Black usually answers Bf5 and gives back a pawn for safety.
= Use the f-file. Every trade on f6 makes your rook stronger.
= If queens come off, your active pieces still give you an easy game.
# They take the pawn | 3…exf4, the mistake you will see most | e4 e5 Nc3 Nf6 f4
exf4 Very common, and wrong.
e5 Now the knight has no good square.
Ng8 All the way home. You have won two free moves.
+ Qe7 (Qe2 Ng8 Nf3) They pin your pawn. Put your queen opposite theirs, and the knight still has to go home.
- Ng4 (Qxg4) This just loses the knight.
Nf3 Stop the check on h4 before you do anything else.
d6 They want to break your pawn on e5.
d4
dxe5
Qe2 A clever move. You pin the pawn on e5 to the king and will take it with the queen or a knight.
Be7
Qxe5
Nf6
Bxf4 You have the pawn back and all your pieces come out fast.
= You have more space, better pieces and an open f-file. Castle queenside: your king is safe there and the rook lands on d1.
= Trade queens only if you win something. The attack is worth more.
= Bishop on c4, rook on e1, and their king will feel it.
# The slow build | 2…Nc6 and a better King’s Gambit | e4 e5 Nc3
Nc6 They protect e5 and wait.
Bc4 Point the bishop at f7 first.
Nf6
d3 Protect e4. Now f4 is a real threat.
Bc5
+ Na5 (Nge2 Nxc4 dxc4) They trade your bishop. That is fine: you get the d-file and a grip on d5.
+ Bb4 (Nge2 d5 exd5 Nxd5) They pin your knight. Develop the other one to e2.
f4 Just like the King’s Gambit, but your good bishop is already outside.
d6
Nf3
Bg4
Na4 Hunt their best piece. The bishop on c5 is the only thing stopping you from castling.
Bb6
Nxb6
axb6
O-O Now you have two bishops and the f-file is about to open.
= Take on e5 or push f5. Both open the way for your rook on f1.
= The queen can go by e1 to g3 or h4, close to their king.
= Play h3 to get rid of the pin on your knight.
# Frankenstein-Dracula | The wildest line in chess | e4 e5 Nc3 Nf6
Bc4
Nxe4 They take, because they plan a fork with d5.
Qh5 Threatening mate on f7. The knight can wait.
+ Nxe4 (d5 Bd3 dxe4 Bxe4) The calm way. They win the piece back with a pawn fork and the game is even.
Nd6 The only good move. It stops the mate and attacks the bishop.
- Nxc3 (Qxf7#) Greedy, and mated on the spot.
Bb3
+ Qxe5+ (Qe7 Qxe7+ Bxe7 Bb3) If you do not like chaos: win the pawn back and trade queens.
Nc6
Nb5 Attack the knight on d6, the one piece that holds everything together.
g6
Qf3 Threatening mate on f7 again.
f5
Qd5 And again.
Qe7
Nxc7+ Win the rook in the corner.
Kd8
Nxa8 You are a whole rook up, but your knight is stuck and their pieces are ready to attack.
b6 They want to trap the knight with Bb7.
d3 Bring out your pieces now. The knight on a8 has done its job.
Bb7
h4 A strange but strong move. The rook may join by h3, and Bg5 will pin the queen’s defender.
= You are ahead in material, so every trade is good for you.
= Their pieces come fast: Nd4, f4 and Bh6. Keep your queen safe and get your king off the open files.
= Play Bg5 as soon as you can. It is your best developing move.
`);

  add({ id: 'kingsgambit', side: 'w', group: 'w', lv: 2, name: 'King’s Gambit', key: 'e4 e5 f4', tag: 'Give a pawn, get a storm.', style: 'Wild',
    story: 'The favourite of the 1800s, when nobody refused a gift. You give your f-pawn to open the file for your rook and take the whole centre. Risky, brave and a lot of fun.',
    plans: ['Take the centre with d4', 'Open the f-file for your rook', 'Attack f7 with bishop, rook and knight'], theirs: ['Keeping the pawn on f4 with g5', 'Hitting back with d5'] }, `
# They hold the pawn | 3…g5, the old main line
e4
e5
f4 You offer a pawn. If they take it, their pawn leaves the centre and you get to build there.
exf4 Accepted.
Nf3 This stops the check on h4, which is their biggest threat.
+ Bc4 (Qh4+ Kf1) The bishop’s gambit. You allow the check and simply move the king. Bold, but playable.
- d4 (Qh4+ Ke2) Too early. Your king has to walk.
g5 They hold on to the pawn on f4.
h4 Attack the pawn chain right away, before it is safe.
+ Bc4 (g4 O-O gxf3 Qxf3) The Muzio. You give a whole knight for an attack. Great fun, and very risky.
g4
Ne5 The knight takes a strong post and attacks g4.
Nf6 They bring out a piece and hit e4.
Bc4 Aim at f7.
d5 The best defence: block the bishop and open lines.
exd5
Bd6
d4 Hold the knight on e5 and open your other bishop.
Nh5 They protect f4.
O-O Your rook joins on the f-file. The pawn on h4 is not important.
Qxh4
Qe1 Trade queens. The attack on their weak pawns goes on without them.
= The pawns on f4, g4 and h7 are far from each other and weak. Attack f4 with your bishop and rook.
= Your knight on e5 is your best piece. Protect it with the d-pawn and do not trade it cheaply.
= Bring out the knight to c3 and rooks to the open files.
# They give it back | 3…d5, the modern way | e4 e5 f4 exf4 Nf3
d5 The easy way to play for Black. They give the pawn back and get out their pieces.
exd5
Nf6
Bc4 Protect d5 and look at f7.
+ Nc3 (Nxd5 Nxd5 Qxd5 d4) Also good. Trade on d5 and take the centre.
Nxd5
O-O Your rook now stands on the same file as the pawn on f4.
Be7
Bxd5 Give the bishop to win time on the queen.
+ d4 (O-O Bxd5 Qxd5 Bxf4) The same idea in another order.
Qxd5
Nc3 The queen has to move again.
Qd8
d4 A strong centre pawn, and the bishop on c1 is about to take f4.
O-O
Bxf4 You have your pawn back.
= You are ahead in development and they have the two bishops. Act before they get organised.
= Put a knight on e5 and a rook on the f-file. The pressure on f7 comes back.
= Your queen goes well to d3 or f3.
# The Falkbeer | 2…d5, a gambit against your gambit | e4 e5 f4
d5 They ignore your pawn and offer one of their own.
exd5
- fxe5 (Qh4+ g3 Qxe4+ Qe2 Qxh1) A painful accident. The check on h4 wins your rook in the corner.
e4 Their pawn cramps you. Your next move is to break it.
+ exf4 (Nf3 Nf6) They change their mind, and you are in the previous line.
d3 Attack the pawn at once. Do not let it settle.
Nf6
dxe4
Nxe4
Nf3
Bc5 They look at f2. Do not panic.
Qe2 Attack the knight on e4 and keep an eye on your king.
Bf5
Nc3 Attack it again.
Qe7
Be3 Block the diagonal and offer a trade.
Bxe3
Qxe3
Nxc3
Qxe7+ The trade works out for you.
Kxe7
bxc3
= You are a pawn up, but your pawns are broken. Play actively: rook to b1 and bishop to d3 or c4.
= Trade pieces when you can. The extra pawn on d5 also takes c6 away from their knight.
# They say no | 2…Bc5 | e4 e5 f4
Bc5 The bishop looks at g1 and makes castling hard. It also sets a trap.
Nf3 Bring out the knight. Now f4 takes on e5 is a real threat.
- fxe5 (Qh4+ g3 Qxe4+ Qe2 Qxh1) The trap. The queen checks and takes your rook.
d6
Nc3
Nf6
Bc4
Nc6
d3
Bg4 They pin your knight.
Na4 Go after the bishop on c5. Without it you can castle.
Bb6
Nxb6
axb6
O-O
= The bishop pair is yours and the f-file will open. That is a good King’s Gambit without giving a pawn.
= Play h3 and make them trade or step back.
= Then f takes e5, and your rook on f1 comes alive.
`);

  add({ id: 'alapin', side: 'w', group: 'w', lv: 1, name: 'Alapin: beat the Sicilian', key: 'e4 c5 c3', tag: 'A simple answer to 1…c5.', style: 'Solid', best: true,
    story: 'The Sicilian is the most popular answer to 1.e4, with a mountain of theory. The Alapin walks around the mountain. You prepare d4, build a real centre and play normal chess.',
    plans: ['Push d4 and take back with the c-pawn', 'Develop fast, because their pieces come late', 'Play against or with a single pawn on d4'], theirs: ['Hitting e4 before you are ready', 'Blocking the pawn on d4'] }, `
# They hit e4 | 2…Nf6, the main answer
e4
c5 The Sicilian. They fight for d4 from the side and want an unbalanced game.
c3 Prepare d4. You will take back with this pawn and get two pawns in the centre.
+ Nf3 The road to the Open Sicilian. It is sharper and has its own course.
Nf6 They attack e4 now, because your knight cannot come to c3 any more.
+ d6 (d4 cxd4 cxd4 Nf6 Nc3) They let you build. Now you have the perfect centre.
+ g6 (d4 cxd4 cxd4 d5 e5) They aim a bishop at d4. Take space and close the centre.
e5 Push the knight around.
Nd5 A safe square, because your c-pawn already stands on c3.
d4 Build the centre.
cxd4
Nf3 Do not hurry. The pawn on d4 will not run away.
+ cxd4 (d6 Nf3) Simply taking back is fine too.
Nc6
cxd4
d6 They attack your front pawn.
Bc4 Come out with a threat against the knight on d5.
Nb6
Bb5 Pin the knight and keep e5 alive.
+ Bb3 (dxe5 d5) A sharper choice: you push d5 and give a pawn for activity.
dxe5
Nxe5
Bd7 They break the pin.
Nxd7 Take the bishop. Bishops are worth a little more than knights in open positions.
Qxd7
Nc3
e6
O-O
= Your pawn on d4 stands alone but gives you space. Put your pieces around it.
= Use the c-file and the e-file for your rooks.
= Aim for the push d5 at a moment when it opens lines for you.
# They bring out the queen | 2…d5 | e4 c5 c3
d5 They break your centre before it is built.
exd5
Qxd5 The queen is out early. Normally Nc3 would chase her, but your own pawn stands on c3.
d4 Take the centre anyway. She stands well now, but your pieces come out with threats later.
Nf6
Nf3
Bg4 They pin your knight and press on d4.
+ e6 (Bd3 Nc6 O-O) The quiet way. Develop and castle.
Be2 Break the pin calmly.
e6
h3 Ask the bishop: trade or retreat?
Bh5
O-O
Nc6
Be3 Now d4 is solid, and you threaten to win a pawn on c5.
cxd4
cxd4
Be7
Nc3 At last your knight comes to c3, and it hits the queen.
Qd6
= You have a free game and more space. Next come Qb3, which looks at b7, and rooks to c1 and d1.
= The pawn on d4 wants to push to d5. Prepare it.
= Avoid trading all the small pieces. Then the single pawn becomes weak.
# They play like the French | 2…e6 | e4 c5 c3
e6
d4
d5
exd5 Open the position. Now their pieces have less time to find good squares.
+ e5 (Nc6 Nf3 Qb6) You close the centre. That is the French Defence, which has its own course.
exd5
Nf3
Nc6
Bb5 Pin the knight and get ready to castle.
Bd6
dxc5 Give them a single pawn on d5. You will block it and attack it.
Bxc5
O-O
Nge7
Nbd2 The knight is on its way to b3 and then d4.
O-O
Nb3 Hit the bishop.
Bd6
Nbd4 The perfect square. The knight stands right in front of the lonely pawn, so it can never move.
= Now everybody knows the plan: block the pawn on d5, trade small pieces and then attack it.
= Put your bishop on e3 or g5 and a rook on e1.
= Do not let them push d4 in one go. That pawn is only weak while it stands still.
`);

  add({ id: 'opensic', side: 'w', group: 'w', lv: 3, name: 'Open Sicilian', key: 'e4 c5 Nf3 d6 d4 cxd4 Nxd4', tag: 'Meet the Sicilian head on.', style: 'Sharp',
    story: 'This is where the wildest games of chess are played. You castle to one side, they castle to the other, and both throw pawns at the king. You need to know a few plans, and then it is pure joy.',
    plans: ['Castle queenside and storm with g4 and h4', 'Use the d-file against their pawn on d6', 'Jump to d5 with a knight when it hurts'], theirs: ['Attack down the c-file', 'The pawn storm b5 and b4'] }, `
# Against the Najdorf | The English Attack with Be3 and f3
e4
c5
Nf3 Get ready for d4.
d6
+ Nc6 That can lead to the Sveshnikov, a later line here.
+ e6 That can lead to the Taimanov and the Kan, the last line here.
d4 Open the centre.
cxd4 They trade a side pawn for a centre pawn. In return you get faster development.
Nxd4
Nf6 They attack e4.
Nc3
a6 The Najdorf. A small move with a big idea: keep your pieces off b5 and prepare b5 themselves.
Be3 The English Attack. The plan is easy to remember: f3, Qd2, castle queenside, then g4.
+ Bg5 (e6 f4 Be7) The old main line. More forcing, and there is more to remember.
+ Be2 (e5 Nb3 Be7) The quiet way. You castle kingside and play in the centre.
e5 They chase your knight and take space.
+ e6 (f3 b5 Qd2) The other setup. Your plan stays the same.
+ Ng4 (Bg5 h6 Bh4) They go after your bishop. Step away and keep it.
Nb3 The knight is safe here and keeps their pieces off c5 and a5.
Be6
f3 Protect e4 and stop Ng4. It also prepares g4.
Be7
Qd2 Clear the way for castling.
O-O
O-O-O Your king goes left, theirs is on the right. Now it is a race.
Nbd7
g4 Off you go. The pawn wants to chase the knight away from f6.
b5
g5 The knight has to leave, and with it goes a defender of their king.
b4 They hit your knight in return.
Ne2
Ne8
= Both sides attack a king. Do not waste a single move.
= Next come h4 and h5, then open a file with g6.
= A useful defensive move is Kb1. It takes your king off the c-file before they use it.
# Against the Dragon | The Yugoslav Attack | e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3
g6 The Dragon. Their bishop goes to g7 and breathes fire down the long diagonal.
Be3 Same plan as before: f3, Qd2, castle queenside.
Bg7
- Ng4 (Bb5+ Bd7 Qxg4) A trap for them, not for you. The check wins a piece.
f3
O-O
Qd2 The queen and bishop want to trade off the dragon bishop with Bh6.
Nc6
Bc4 Stop their freeing move d5 and look at f7.
+ O-O-O (d5) You can castle at once, but then they get to play d5.
Bd7
O-O-O
Rc8 They line up against your king.
Bb3 Step off the c-file before the rook hits you.
Ne5 The knight wants to jump to c4.
h4 The battering ram. The h-file is your road to their king.
h5 They stop the pawn for now.
Bg5 Put pressure on the knight that guards the king.
Rc5 A well-known defence. The rook protects along the row.
Kb1 A quiet move in the middle of a storm. The king leaves the c-file.
= Trade the bishop on g7. Without it their king is naked. That is what Bh6 is for.
= Open the h-file with g4, even if it costs a pawn.
= Bobby Fischer said it best: open the h-file, sacrifice, sacrifice, mate.
# Against the Sveshnikov | 5…e5 and the hole on d5 | e4 c5 Nf3
Nc6
d4
cxd4
Nxd4
Nf6
Nc3
e5 They chase your knight and leave a big hole on d5.
Ndb5 The only move that asks a real question. You threaten to jump into d6.
d6
Bg5 Pin the knight that controls d5.
+ Nd5 (Nxd5 exd5) A simpler choice. Trade once and take space.
a6
Na3 The knight looks silly on the edge, but it will return by c2 to e3 or b4.
b5 They threaten a fork on b4.
Nd5 Sit down in the hole.
Be7
Bxf6
Bxf6
c3 Make room for the other knight: a3, c2, then e3 or b4.
O-O
Nc2
Bg5
a4 Attack their queenside pawns before they settle.
= Your knight on d5 is a giant. Support it with the other knight.
= They have the two bishops and want to push f5. Be ready to answer.
= Trade the dark bishops only if your knight stays on d5.
# Against 2…e6 | The Kan and a big centre | e4 c5 Nf3
e6
d4
cxd4
Nxd4
a6 The Kan. They keep every option open and wait for you.
+ Nc6 (Nc3 Qc7 Be3) The Taimanov. Develop, and use the same Be3, Qd2 and f3 setup.
Bd3 A solid square. You protect e4 and leave c4 free for the pawn.
Nf6
O-O
Qc7
Qe2 Protect e4 a second time and get ready for f4 or c4.
d6
c4 The bind. Your pawns on c4 and e4 take d5 and b5 away from them.
g6
Nc3
Bg7
Be3
O-O
Rac1 Every piece stands well, and they have very little space.
= With more space you do not have to hurry. Stop their pawn breaks b5 and d5, and they will suffocate.
= Slow plan: f3, Qf2 and rook to d1, pressing on d6.
= Faster plan: f4 and f5, right at their king.
`);

  add({ id: 'morra', side: 'w', group: 'w', lv: 2, name: 'Smith-Morra Gambit', key: 'e4 c5 d4 cxd4 c3', tag: 'One pawn against the Sicilian, for easy attacking play.', style: 'Attacking',
    story: 'You give a pawn on move three. In return your pieces fly out and your rooks get two open files, c and d. At club level the attack is often worth more than the pawn.',
    plans: ['Bishop to c4, queen to e2, rooks to d1 and c1', 'Break with e5 at the right moment', 'Sacrifice on e6, b5 or d5 when their king is stuck'], theirs: ['Trading pieces and keeping the pawn', 'Castling before you open the centre'] }, `
# The main setup | Rooks on c1 and d1, queen on e2
e4
c5
d4 Open the centre at once.
cxd4
c3 Here is the gift. Do they take?
dxc3 Accepted.
+ Nf6 (e5 Nd5 cxd4) They decline. You are in the Alapin, which has its own course.
+ d5 (exd5 Qxd5 cxd4) They hit back. Take, and chase the queen with Nc3 later.
Nxc3 You are a pawn down, but look: you have two open files and every piece can move.
Nc6
Nf3
d6
Bc4 The bishop aims at f7 and at e6.
e6 They shut out your bishop.
O-O
Nf6
Qe2 The queen leaves the d-file for the rook and supports the push e5.
Be7
Rd1 Pressure on d6. Now e5 is a threat.
e5 They stop your pawn, but leave a hole on d5.
h3 Keep their bishop off g4, where it would pin your knight.
O-O
Be3
Be6
Bxe6 Trade, and spoil the pawns in front of their king.
fxe6
Rac1 The dream setup: rooks on c1 and d1.
= You have full pressure for the pawn. Attack e6 with Qc4 or b4 and b5.
= Their weak points are d5, d6 and e6. Your pieces know where to go.
= Do not trade queens. In an endgame you would simply be a pawn down.
# Dodge the Siberian trap | When they play Qc7 and Nf6 | e4 c5 d4 cxd4 c3 dxc3 Nxc3 Nc6 Nf3
e6
Bc4
Qc7 Careful now. They are setting a famous trap.
O-O
Nf6
Nb5 Chase the queen before she becomes dangerous.
- Qe2 (Ng4 h3 Nd4 hxg4 Nxe2+) The trap. The knights jump to g4 and d4, mate on h2 is threatened, and you lose your queen.
Qb8
e5 Open everything. Their king is still in the middle.
Nxe5
+ a6 (exf6 axb5 fxg7 Bxg7 Bxb5) The better reply. You still have a strong attack for the pawn.
Nxe5
Qxe5
Re1 Now the rook comes with gain of time.
Qb8
Qd4 The queen joins, looking at the knight and at c5... and Bf4 is coming next.
= You are two pawns down and they have not moved a single queenside piece. Attack with Bf4 and Rad1.
= Look for Nc7 check. It comes up again and again.
= Remember the trap: with their queen on c7 and a knight on f6, never put your queen on e2.
`);

  add({ id: 'vsfrench', side: 'w', group: 'w', lv: 1, name: 'Beat the French', key: 'e4 e6 d4 d5 e5', tag: 'The Advance: take space and keep it.', style: 'Space',
    story: 'Against 1…e6 you push past on move three. Your pawns on d4 and e5 take away their space, and their bishop on c8 is locked in behind its own pawns. Everything turns around one question: can they break your centre?',
    plans: ['Protect d4 at all costs', 'Attack on the kingside, where you have more space', 'Keep their bad bishop on c8 bad'], theirs: ['Attacking d4 with c5, Nc6 and Qb6', 'The second break f6'] }, `
# The main battle | Everything attacks d4
e4
e6 The French. They will hit your pawn with d5 on the next move.
d4
d5
e5 Close the centre and take space. The bishop on c8 is now stuck behind its pawns.
+ exd5 (exd5 Nf3 Nf6) The exchange. Even and quiet. It frees their bad bishop, so it asks the least.
+ Nc3 (Bb4 e5 c5) The main road for experts. Sharper, with more to learn.
c5 They attack the base of your pawn chain. Always expect this move.
c3 Support d4 with a pawn. The chain b2, c3, d4, e5 is your backbone.
Nc6 A second attacker on d4.
Nf3 A second defender.
Qb6 A third attacker, and the queen looks at b2 too.
a3 A clever move. You prepare b4, which will chase everything away and take space.
+ Be2 (cxd4 cxd4 Nh6) Simple development is fine. Castle and protect d4 with pieces.
+ Bd3 The Milner-Barry Gambit. You give d4 for an attack. It is the last line here.
Nh6 The knight is heading for f5 to attack d4 again.
+ c4 They close the queenside. That is the next line.
b4 Take space and ask them to decide.
cxd4
cxd4
Nf5 Now d4 is attacked three times. Count carefully.
Bb2 It is protected three times too. The bishop looks passive but does a big job.
Be7
Bd3 Ask the knight on f5 to trade.
a5 They look for play on the queenside.
Bxf5 Remove the attacker. Now d4 is easy to hold.
exf5
Nc3
= Now d5 is weak. Your knight attacks it and d4 is safe.
= Castle kingside. Then use the c-file and the good squares c5 and b5.
= Their light bishop still has a hard life. Do not help it by opening the position.
# They close it | 6…c4 | e4 e6 d4 d5 e5 c5 c3 Nc6 Nf3 Qb6 a3
c4 They stop b4 for good and look at the hole on b3. But the pressure on d4 is gone.
Nbd2 Guard b3 and attack c4.
Na5
Be2
Bd7
O-O
Ne7
Rb1 A small preparation. You want b3 or a kingside attack, and the rook leaves the danger zone.
h6
Re1
= With the centre closed, attack where you have space: the kingside.
= The knight goes by f1 to g3, then h4 and h5.
= Watch for their push f6. Take on f6 and use the e-file against e6.
# The Milner-Barry | Give d4, get an attack | e4 e6 d4 d5 e5 c5 c3 Nc6 Nf3 Qb6
Bd3 You develop and leave d4 to its fate. Can they take it?
cxd4
cxd4
Bd7 A careful move. It has to come first.
- Nxd4 (Nxd4 Qxd4 Bb5+) The trap. If they take too early, a check on b5 wins the queen on d4.
O-O
Nxd4 Now they can take.
Nxd4
Qxd4
Nc3 Pieces out with threats. Next comes Nb5.
a6 They stop it.
+ Qxe5 (Re1 Qb8 Nxd5) A second pawn is too much. The e-file opens and d5 falls.
Qe2 Protect e5 and get ready for Kh1 and f4.
Ne7
Kh1 Now f4 is possible without a check on the diagonal.
Nc6
f4
= You are a pawn down, but they are not castled and the queen has few squares.
= Play Rd1 and chase the queen, then f5 to open their king.
= This is a gambit for fun and for quick games. In a slow game the first line is safer.
`);

  add({ id: 'vscaro', side: 'w', group: 'w', lv: 2, name: 'Beat the Caro-Kann', key: 'e4 c6 d4 d5 e5', tag: 'Space first, then questions.', style: 'Space',
    story: 'The Caro-Kann is a fortress. The Advance does not knock on the door, it takes the garden. You get space, and their light bishop, which comes out to f5, can become a target.',
    plans: ['Keep the space with pawns on d4 and e5', 'Chase the bishop on f5 with g4 or trade it', 'Break with c4 when they play slowly'], theirs: ['The break c5', 'Developing the bishop to f5 before e6'] }, `
# The solid way | 4.Nf3 and 5.Be2
e4
c6 The Caro-Kann. They want to play d5 and take back with a pawn.
d4
d5
e5 Take space. Unlike in the French, their bishop can still come out.
+ exd5 (cxd5 Bd3 Nc6 c3) The exchange. Easy to play, with a small plus for you.
+ Nc3 (dxe4 Nxe4 Bf5 Ng3) The classical main line. Also very good.
Bf5 The bishop leaves before the door closes.
+ c5 They hit your centre at once. That is the next line.
Nf3 Calm development. You do not have to attack the bishop right away.
+ h4 A sharper idea, and the last line here.
e6
Be2 Castle first.
c5 The break. They lost a move, because the pawn took two steps to get there.
+ Nd7 (O-O Ne7 Nbd2) The slow way. You castle and slowly push them back.
Be3 Protect d4 and invite them to open the game while you are ahead in development.
cxd4
Nxd4 The knight attacks the bishop on f5 and heads for b5.
Ne7
Nd2
Nbc6
N2f3 Everything protects d4 and e5.
Bg4
O-O
Bxf3
Nxf3
= You have the two bishops and more space. That is a lasting advantage.
= Push c4 to open lines for your bishops.
= Their king is still in the centre. Do not give them time.
# They break at once | 3…c5 | e4 c6 d4 d5 e5
c5 They use a second move for this pawn to attack your centre early.
dxc5 Simply take it. They have to spend time to win it back.
+ Nf3 (cxd4 Nxd4 Nc6 c4) Another good way. You keep a strong knight and open the game.
e6
+ Nc6 (Nf3 Bg4 c3) They attack e5 first. Keep your extra pawn for as long as it is easy.
Be3 Protect it once, to win time.
Nd7
Bb5 Pin the knight that wants to take on c5.
Qc7
Nf3
Bxc5
Bxc5
Qxc5
Nc3 They have the pawn back, but you are ahead in development.
a6
Bxd7+
Bxd7
O-O
= Their dark squares are weak now that the bishop is gone. Aim for d4 and d6 with your pieces.
= Bring the queen to d4. If they trade, your knight takes a great square.
= Their bishop on d7 is bad, because its pawns stand on light squares. A knight on d4 beats it.
# Hunt the bishop | 4.h4, a trap with teeth | e4 c6 d4 d5 e5 Bf5
h4 It looks strange. The idea is to take away the squares of the bishop on f5.
h5 The right answer. They stop g4 and h5.
- e6 (g4 Be4 f3 Bg6 h5 Bxc2 Qxc2) The natural move, and it loses a piece. The bishop runs out of squares and has to give itself up for a pawn.
+ h6 (g4 Bd7 h5) It has a square to hide now, but you gain a lot of space.
c4 Now open the other side.
e6
Nc3 Pressure on d5.
Ne7
Nge2 The knight heads for g3 or f4 and attacks the bishop and h5.
dxc4
Ng3
Bg6
Bg5 Pin the knight on e7 and protect h4.
Qb6
Qd2
= Their pawn on h5 is weak for the rest of the game. Your knight on g3 looks at it.
= You win the pawn on c4 back with the bishop, which develops with gain of time.
= Your knight can land on e4 and then on d6.
`);

  add({ id: 'vsrest', side: 'w', group: 'w', lv: 1, name: 'Every other reply to 1.e4', key: 'e4 d5 exd5', tag: 'Scandinavian, Pirc, Alekhine, Petrov, Philidor.', style: 'Toolbox',
    story: 'You will not see these every day, but you will see them. One clear and healthy plan against each, all with the same idea: take the centre, develop, castle.',
    plans: ['Take the space they give you', 'Win time on early queens and knights', 'Castle and only then attack'], theirs: ['Luring your pawns forward and hitting them later'] }, `
# Scandinavian | 1…d5 and the queen comes out
e4
d5 They attack your pawn at once.
exd5
Qxd5
+ Nf6 (d4 Nxd5 Nf3) They want to take with the knight. Take the centre and develop.
Nc3 Win time. The queen has to move again.
Qa5 The main square. She pins nothing yet, but looks at c3.
+ Qd8 (d4 Nf6 Nf3) She goes home. You are two moves ahead.
+ Qd6 (d4 Nf6 Nf3 c6) A modern choice. Develop, and hit her later with Bf4 or Ne5.
d4
Nf6
Nf3
c6 This gives the queen a way back.
Bc4
Bf5
Bd2 Now a knight move can uncover an attack on the queen.
e6
Qe2 Get ready to castle queenside.
Bb4
O-O-O
= You have more space and faster development. The push d5 is often strong.
= Jump to e4 or d5 with the knight. The bishop on d2 attacks the queen when you do.
= Go g4 and h4 if they castle kingside.
# Pirc | 1…d6 and a bishop on g7 | e4
d6 They let you build a centre and plan to attack it later.
d4 Take it, thank you.
Nf6
Nc3
g6 The Pirc.
Be3 The easiest plan for you: Qd2, Bh6, trade the bishop, then push the h-pawn.
+ f4 (Bg7 Nf3 O-O Bd3) The Austrian Attack. Three pawns in a row and a lot of space.
Bg7
Qd2
O-O
+ Ng4 (Bg5 h6 Bh4) They chase your bishop. Just step away.
O-O-O Your king goes left, and the kingside belongs to your pawns.
c6 They prepare b5.
Bh6 Trade the best defender of their king.
b5
f3 Hold e4 before the storm.
Qa5
Kb1
= Take on g7, push h4 and h5, and open the h-file.
= Their attack comes with b4. Your knight goes to e2, where it also defends.
= Your centre is strong. If it stays closed, your attack is faster.
# Alekhine | 1…Nf6, come and chase me | e4
Nf6 They invite your pawns to come forward and hope they become weak.
e5 Accept the invitation, but do not overdo it.
Nd5
d4
+ c4 (Nb6 c5 Nd5) You can chase the knight further. But every pawn move leaves a hole behind, so know when to stop.
d6 They attack the head of your pawns.
Nf3 Protect e5 with a piece. Solid and strong.
Bg4
+ dxe5 (Nxe5 c6 Bd3) They trade. Your knight stands proudly in the middle.
Be2
e6
O-O
Be7
c4 Now chase it, because everything is protected.
Nb6
Nc3
O-O
Be3
= You have more space on the whole board. Keep it and do not rush.
= Play b3 to hold c4, then move the queen to d2.
= Trade on d6 only if it helps you. The pawn on e5 takes f6 away from them.
# Petrov | 2…Nf6, the mirror | e4 e5 Nf3
Nf6 They attack your pawn instead of defending theirs.
Nxe5 Take it. But do you know their trap?
+ d4 (Nxe4 Bd3 d5 Nxe5) The other main road. Open the centre at once.
d6 The correct order: chase your knight first.
- Nxe4 (Qe2 Nf6 Nc6+) Copying you is a mistake. You attack the knight with your queen, and if it moves, your knight gives a check that wins their queen.
Nf3
Nxe4
d4
+ Nc3 (Nxc3 dxc3 Be7 Be3) A modern plan. You castle queenside and attack.
d5
Bd3 Attack the knight on e4.
Nc6
O-O
Be7
c4 Now undermine it: hit d5, the pawn that holds the knight.
Nb4 They go after your bishop.
Be2 Keep it. The knight on b4 will be chased away.
O-O
Nc3
= Their knight on e4 looks strong but stands on shaky ground. Keep hitting d5.
= Play a3 to send the other knight back.
= You have a little more space and the first move. That is a comfortable game.
# Philidor | 2…d6 | e4 e5 Nf3
d6 They protect e5 with a pawn and shut in their own bishop on f8.
d4 Open the centre while they are cramped.
exd4
+ Nf6 (Nc3 Nbd7 Bc4) They hold e5. Develop to c4, and look at f7.
- Bg4 (dxe5 Bxf3 Qxf3 dxe5 Bc4) They pin, but it fails. You win time on f7 and b7. This was played in a famous game at the opera in Paris in 1858.
Nxd4
Nf6
Nc3
Be7
Bf4 A flexible setup. The queen goes to d2 and you castle queenside.
O-O
Qd2
Nc6
O-O-O
= You have more space and a safe king. Push f3, g4 and h4.
= The knight on d5 will be annoying for them.
= Trading one pair of knights on c6 gives them pawns to attack, but also an open b-file. Choose the moment.
`);

  /* ================================================================== WHITE: 1.d4 AND THE REST ================================================================== */
  add({ id: 'london', side: 'w', group: 'w', lv: 1, name: 'London System', key: 'd4 d5 Bf4 Nf6 e3', tag: 'One setup against almost everything.', style: 'Solid', best: true,
    story: 'Learn one setup and use it against nearly every reply. The bishop goes to f4 before the pawn goes to e3, the pawns on c3, d4 and e3 make a pyramid, and a knight lands on e5. Easy to learn and hard to break.',
    plans: ['Pyramid: c3, d4, e3, with the bishop outside on f4 or g3', 'Knight to e5, then push f4', 'Bishop to d3 and attack h7'], theirs: ['The queen on b6 looking at b2', 'Hitting d4 with c5'] }, `
# The pyramid | Against d5 and e6
d4 Take the centre with the pawn that is already protected by the queen.
d5
Bf4 The London bishop. It comes out before e3 closes the door behind it.
+ Nf3 You can play this first. The order does not matter much.
Nf6
e3 The pyramid begins.
e6
+ Bf5 (c4 e6 Nc3) They copy your idea. Then change plans and hit the centre with c4, because b7 is not protected.
Nf3
Bd6 They offer to trade your good bishop.
Bg3 Let them. If they take, your h-file opens toward their king.
+ Bxd6 (Qxd6 c4) Trading is fine too, but the game gets quieter.
O-O
Bd3 The other bishop looks at h7.
c5 The usual hit at d4.
c3 Finish the pyramid. Now d4 stands like a rock.
Nc6
Nbd2 This knight supports the other one, which wants to go to e5.
b6
Ne5 The heart of the London. The knight takes the best square on the board.
Bb7
f4 Glue it in place. The knight will not leave, and your attack begins.
Ne7 They try to bring a knight closer to their king.
Qf3 The queen joins in and looks at h3 or h5.
= The attack plays itself: Qf3 to h3, take on h7 if you can, or push g4 and g5.
= If they take on e5, take back with the f-pawn. The f-file opens for your rook.
= Castle kingside, or even queenside if you want to throw every pawn.
# They hit b2 | The queen comes to b6 | d4 d5 Bf4 Nf6 e3
c5 They attack d4 right away.
c3 Build the pyramid first.
Nc6
Nd2 A useful order. The knight on d2 helps you answer the queen.
Qb6 The move every London player has to know. She attacks b2.
Qb3 The simple answer: offer a trade of queens.
c4 They gain space and chase your queen.
+ Qxb3 (axb3) A gift for you. The a-file opens for your rook.
Qc2 Back to safety, with an eye on e4.
g6 They prepare Bf5, to chase your queen again.
Ngf3
Bf5
Qc1 Step aside. The queen protects b2 and does not get chased any more.
Bg7
Be2
O-O
O-O
= Now break their pawn chain with e4 or b3. Prepare it first.
= Their queenside pawns have moved far. Attack them with a4 and b3.
= Knight to e5 is still a good idea. The London plan does not change.
# They take on b2 | Greedy queens get trapped | d4 d5 Bf4 Nf6 e3 c5
Nf3 This order gives b2 as bait.
Nc6
Nbd2
Qb6 She comes to eat.
dxc5 Leave b2 and take a pawn yourself. Your pieces are ready.
Qxb2 Greedy.
+ Qxc5 (Bd3 Bg4 O-O) The sensible way to take. The game is even, and you develop easily.
Rb1 The queen has to run.
Qc3 The only square that keeps her in the game.
Bb5 Pin the knight and hit c6 again.
e6
O-O You are castled. They have a queen out and a king in the middle.
Bxc5
Ne5 Three pieces attack c6 now.
= You gave a pawn and got a big lead in development. Use it soon, because a lead in development does not last.
= Bring the other knight to b3 or f3 with threats against the queen and the bishop.
= Keep opening lines while their king is still in the middle.
# Against the King’s Indian setup | They hide behind g6 | d4
Nf6
Bf4
g6 They put the bishop on g7, so your bishop on d3 would bite on granite.
Nf3
+ Nc3 (d5 e3 Bg7) A sharper version. You keep the option of h4 and a quick attack.
Bg7
e3
O-O
Be2 Better than d3 here. It is modest and safe, because h7 is well protected.
d6
h3 A little hole on h2 for your bishop. Without it they chase it with Nh5.
c5
c3
Nc6
O-O
b6
a4 Take space on the queenside, where they are slower.
Bb7
Nbd2
= Here the game is about the centre and the queenside, not about mate on h7.
= Push a5 to loosen their pawns, and put a rook on e1 for a later e4.
= If they push e5, step back to h2 with the bishop and keep calm.
`);

  add({ id: 'qg', side: 'w', group: 'w', lv: 2, name: 'Queen’s Gambit', key: 'd4 d5 c4', tag: 'The classic way to fight for the centre.', style: 'Classic',
    story: 'It is hardly a gambit, because you always get the pawn back. You offer the c-pawn to pull their d-pawn out of the centre. Whatever they do, you get space and active pieces. A lifetime opening.',
    plans: ['Win the centre with e4 when they allow it', 'Use the half-open c-file', 'Minority attack: push b4 and b5 against their pawns'], theirs: ['Breaking free with c5 or e5', 'Developing the light bishop, their problem piece'] }, `
# Declined | The exchange and the minority attack
d4 Take the centre.
d5
c4 Attack d5 from the side. If they take, your centre can grow.
e6 The Queen’s Gambit Declined. Solid, but the bishop on c8 is shut in.
+ c6 The Slav, a later line.
+ dxc4 Accepted, the next line.
Nc3 Add a second attacker to d5.
Nf6
cxd5 The exchange. You make the pawn structure clear, and you know the plans better than they do.
+ Bg5 (Be7 e3 O-O Nf3) The classical main line. Keep the tension and develop.
exd5
Bg5 Pin the knight that protects d5.
Be7
e3
c6 They make d5 solid.
Bd3 The bishop finds its best diagonal and stops theirs from coming to f5.
O-O
Qc2 Look at h7 and keep the bishop on c8 at home.
Nbd7
Nge2 A flexible square. The other knight can still go to f4 or g3.
+ Nf3 Also good, for a quieter game.
Re8
O-O
Nf8 A typical defence. The knight protects h7.
Rab1 The start of the minority attack. The rook supports b4.
= The minority attack: push b4 and b5. Two pawns attack three, and when you take on c6, they are left with a weak pawn there.
= Then put your rooks on the c-file and your knight on a4, looking at c5.
= The other plan is f3 and e4. It is slower, but very strong if it works.
# Accepted | 2…dxc4 | d4 d5 c4
dxc4 They take. Now you own the centre.
e3 The easy way. Your bishop attacks c4 at once.
+ e4 (e5 Nf3 exd4 Bxc4) The ambitious way. A full centre, but they hit back quickly.
+ Nf3 (Nf6 e3 e6 Bxc4) The most careful order.
Nf6
- b5 (a4 c6 axb5 cxb5 Qf3) They try to keep the pawn, and lose something instead. The queen on f3 attacks the rook in the corner and nothing can save everything.
Bxc4 You have the pawn back, and a great bishop.
e6
Nf3
c5 They attack your centre. That is their only good plan.
O-O
a6 They want b5, to chase the bishop and develop theirs to b7.
Bb3 Step back before it is hit.
+ dxc5 (Qxd1 Rxd1 Bxc5) You can trade queens into an easy endgame.
Nc6
Nc3
Be7
dxc5
Qxd1
Rxd1
Bxc5
= The position is even and clear. Good technique wins here.
= Bring your king to the centre, and push e4 to free your bishop.
= The rook on d1 owns the open file. Bring its friend.
# The Slav | 2…c6 | d4 d5 c4
c6 They protect d5 and keep the road open for the bishop on c8.
Nf3
Nf6
Nc3
dxc4 Now they do take, because b5 can hold the pawn.
+ e6 (e3 Nbd7 Bd3) The Semi-Slav. A solid wall, and a tense game.
+ a6 (e3 b5 c5) They prepare b5. Take space.
a4 Stop b5. That is the whole point.
Bf5 They stop e4 in return.
e3 Now win back the pawn.
e6
Bxc4
Bb4
O-O
O-O
Qe2 Prepare e4, the move that opens your game.
Nbd7
e4 There it is. It costs the bishop nothing and chases theirs.
Bg6
Bd3
= You have the centre, and they are solid with a good bishop. Keep your pawns side by side.
= The push e5 gives you space for an attack on the kingside.
= Watch b4 and b3. They are a little weak since you pushed a4.
# Albin’s countergambit | 2…e5 and Lasker’s trap | d4 d5 c4
e5 A tricky surprise. They give a pawn to get a strong one on d4.
dxe5
d4 That pawn cramps you. Do not attack it the obvious way.
Nf3 Develop and attack d4 with a piece.
- e3 (Bb4+ Bd2 dxe3 Bxb4 exf2+ Ke2 fxg1=N+) Lasker’s trap. The pawn runs all the way to g1 and turns into a knight with check. You are losing.
Nc6
g3 The bishop on g2 will look at c6 and b7.
Bg4
Bg2
Qd7 They plan to castle queenside and trade your bishop with Bh3.
O-O
O-O-O
Qb3 Look straight at their king.
Bh3
Rd1 Keep attacking d4.
= You are a pawn up and your bishop looks at their king. Push a4, a5 and b4 quickly.
= Give the pawn on e5 back if it opens lines for you.
= Trade on h3 only when you have to. Your bishop on g2 is worth more than theirs.
`);

  add({ id: 'catalan', side: 'w', group: 'w', lv: 3, name: 'Catalan', key: 'd4 Nf6 c4 e6 g3 d5 Bg2', tag: 'A quiet bishop that never sleeps.', style: 'Positional',
    story: 'The Queen’s Gambit with the bishop on g2. It looks at d5, c6, b7 and a8 all game long. Nothing seems to happen, and yet Black is always a little uncomfortable. The favourite of many world champions.',
    plans: ['Pressure along the long diagonal', 'Win back the c4 pawn without hurry', 'Push e4 when it is ready'], theirs: ['Keeping the extra pawn on c4', 'Freeing the bishop on c8 with b6 or b5'] }, `
# The open Catalan | They take on c4
d4
Nf6
c4
e6
g3 The bishop goes to g2, the best square it can have here.
d5
Bg2
dxc4 They take the pawn. It opens your diagonal, so you do not mind.
+ Be7 They keep it closed. That is the next line.
Nf3 No hurry. Development first.
Be7
+ c5 (O-O Nc6 Qa4) They attack your centre. Castle and win the pawn back.
O-O
O-O
Qc2 Attack c4 and support e4.
a6 They want to protect it with b5.
Qxc4 Take it before they do. The pawn is back.
+ a4 (Bd7 Qxc4 Bc6) Stop b5 first, then take.
b5
Qc2
Bb7 They fight for your diagonal.
Bd2 A sly little move. It looks at a5, so they can hardly play c5.
Be4
Qc1
= They need the push c5 to be happy. Everything you do should stop it.
= Put rooks on c1 and d1 and a knight on b3, and c5 becomes your square.
= Do not trade the bishop on g2 without a good reason.
# The closed Catalan | They keep the wall | d4 Nf6 c4 e6 g3 d5 Bg2
Be7
Nf3
O-O
O-O
Nbd7
Qc2 Prepare e4 and protect c4.
c6 They build a wall of small pawns.
Nbd2 The knight supports e4. That is the move you are waiting for.
b6
e4 Break. The wall starts to crack.
Bb7
e5 Take space and chase the knight.
Ne8
cxd5
cxd5
Re1
= Your space on the kingside gives you an attack: h4, Nf1 and then toward h5 and g5.
= They will play on the queenside with Rc8. Trade rooks when they get there.
= The pawn on e5 takes f6 from them. Without a knight there, their king misses its best guard.
`);

  add({ id: 'english', side: 'w', group: 'w', lv: 2, name: 'English Opening', key: 'c4 e5 Nc3 Nf6 g3', tag: 'Control the centre from the side.', style: 'Flexible',
    story: 'You do not occupy the centre, you watch it. The pawn on c4 and the bishop on g2 both look at d5. It avoids most of what your opponents have learned, and rewards players who like plans.',
    plans: ['Control d5 with c4, Nc3 and Bg2', 'Take space on the queenside with a3, Rb1 and b4', 'Push d4 when it suits you'], theirs: ['A strong pawn on e5', 'An attack on the kingside with f5'] }, `
# The reversed Sicilian | They take the centre with e5
c4 Fight for d5 from the side.
e5 They grab the centre. Now it is a Sicilian with colours reversed, and you have an extra move.
Nc3
Nf6
Nf3 Attack e5.
Nc6
g3 The bishop belongs on g2, where it looks at d5.
d5 They open the position.
+ Bb4 (Bg2 O-O O-O) They pin your knight. Castle, and do not worry if they take.
cxd5
Nxd5
Bg2 Pressure on the knight and on everything behind it.
Nb6 They step out of the way before it hurts.
+ Nxc3 (bxc3 e4 Ng1 f5 d3) They trade and push. Go back to g1 without fear, then break their pawns with d3.
O-O
Be7
d3
O-O
a3 Prepare b4. The queenside is your side.
Be6
b4 Take space and threaten b5, which chases the defender of e5.
a5
b5
Nd4
= You attack on the queenside, they attack on the kingside. Yours comes with gain of time.
= Bishop to b2 and rook to c1. Then everything looks at e5 and c7.
= A knight on e4 and c5 would be a dream.
# Symmetrical | 1…c5, who blinks first? | c4
c5 They copy you.
Nc3
Nc6
g3
g6
Bg2
Bg7
Nf3
Nf6
O-O
O-O
d4 You move first, so you strike first.
cxd4
Nxd4 You have a little more space, and the pawn on c4 holds down d5.
Nxd4
Qxd4
d6
Qd3 Step away before a knight move uncovers their bishop.
= Your grip on d5 is worth a lot. Put a knight there at the right moment.
= Push the queenside: b3, Bb2, rooks to c1 and d1.
= Watch out for b5. That break is their best hope.
# The Botvinnik setup | A wall from c4 to e4 | c4 e5
Nc3
Nc6
g3
g6
Bg2
Bg7
e4 A wall of pawns on c4, d3 and e4. It leaves a hole on d4 but makes d5 yours forever.
d6
Nge2 Not to f3: the f-pawn wants to move later.
Nge7
d3
O-O
O-O
f5 They attack where they can.
Nd5 Jump in.
Be6
Be3 Cover the hole on d4.
Qd7
Qd2
= You can play on both sides: f4 in the centre, or b4 on the queenside.
= Meet f takes e4 with d takes e4. Then you keep control of d5.
= This setup works against nearly everything. Learn it once.
`);

  add({ id: 'kia', side: 'w', group: 'w', lv: 1, name: 'King’s Indian Attack', key: 'Nf3 d5 g3 Nf6 Bg2 e6 O-O', tag: 'The same moves every game, then attack the king.', style: 'System',
    story: 'Bobby Fischer used it to beat grandmasters. You make the same first eight moves against almost anything: knight, bishop, castle, d3, Nbd2, e4. Then you push e5 and march toward their king.',
    plans: ['Set up: Nf3, g3, Bg2, O-O, d3, Nbd2, e4', 'Push e5 to cut the board in two', 'Attack with h4, Nf1, Bf4 and Ng5'], theirs: ['A pawn storm on the queenside with b5 and a5', 'Opening the centre before you are ready'] }, `
# The attack | Against d5 and e6
Nf3 A flexible start. You do not show your plan yet.
d5
g3
Nf6
Bg2 Your king’s future bodyguard.
e6
O-O
Be7
d3 Prepare e4 without letting them trade everything.
O-O
Nbd2
c5
e4 Now you take the centre, with everything behind it.
Nc6
Re1 Support e5. If they trade on e4, the file opens for you.
b5 They run on the queenside. Now the race starts.
e5 The pawn chases the knight away from f6 and cuts the board in two.
Nd7
Nf1 On the way to e3, g4 or h2.
a5
h4 Take the square g5 for your pieces and start the attack.
b4
Bf4 Protect e5 for good, so the rook and queen are free.
= Now comes Ng5, Qh5 or N1h2 and Ng4. All your pieces go to the same place.
= Their attack is on the side without your king. Do not spend too many moves on it.
= The classic sacrifice is on h7 or e6. Look for it every move.
# When the bishop comes out | Against c6 and Bg4 | Nf3 d5 g3 Nf6 Bg2
c6 They make a wall against your bishop.
O-O
Bg4
d3
Nbd7
Nbd2
e5 They take the centre.
e4 Hit it.
dxe4
+ Bd6 (exd5 cxd5 h3) Then open the e-file.
dxe4
Be7
h3 Ask the bishop to decide.
Bxf3
+ Bh5 (Qe1 O-O Nh4) They keep it. Your knight goes to h4 and f5.
Qxf3
O-O
Nc4 Attack e5, and look at a5 and d6.
= You have the two bishops, and there is nothing wrong with your position.
= Use the d-file with your rook, and push a4 to hold the knight on c4.
= A knight on f5 would tie them down. Go by e3.
`);

  add({ id: 'surprise', side: 'w', group: 'w', lv: 2, name: 'Surprise weapons', key: 'e4 e5 d4 exd4 c3', tag: 'Danish, Blackmar-Diemer, Jobava and Trompowsky.', style: 'Tricky',
    story: 'Four openings your opponent has probably never studied. Some are a little risky, all of them are easy to play and full of traps. Perfect for quick games.',
    plans: ['Get your pieces out faster than they do', 'Keep queens on the board', 'Set problems on every move'], theirs: ['Giving the pawn back at the right moment', 'Trading into an endgame'] }, `
# Danish Gambit | Two pawns for two monster bishops
e4
e5
d4 Open the centre.
exd4
c3 Offer a second pawn.
dxc3
+ d5 (exd5 Qxd5 cxd4) The careful answer. They give it back and stand well.
Bc4 And even a third.
cxb2
Bxb2 Two pawns down, but look at those bishops. Both point at their king.
d5 The best defence. They give back pawns to breathe.
+ Bb4+ (Nc3 Nf6 Nge2) They keep both pawns. You get a strong attack, but you have to prove it.
Bxd5
Nf6
Bxf7+ A pretty trick. You win the queen for a moment.
Kxf7
Qxd8
Bb4+ And here is their trick. They win your queen back.
Qd2
Bxd2+
Nxd2
= After all that the material is even. You have more pawns in the centre, they have more on the queenside.
= Use your extra kingside pawns: f4, e5 and go.
= If they do not know 5…d5, you get a real attack. That is why people play it.
# Blackmar-Diemer | A pawn for the f-file | d4 d5
e4 You offer the e-pawn to open lines.
dxe4
Nc3
Nf6
f3 The real gambit. Open the f-file.
exf3
Nxf3 For the pawn you have an open file, quick development and a simple plan.
Bg4
+ g6 (Bc4 Bg7 O-O O-O) They build a fortress. Attack it with the queen by e1 to h4.
+ e6 (Bg5 Be7 Bd3) They stay solid. Same plan: castle, queen to e1 and h4.
h3 Make them decide.
Bxf3
Qxf3 The queen looks at b7 and f7 at once.
c6
Be3
e6
Bd3
Nbd7
O-O
= The plan is always the same: rook on f1, bishop on d3, queen to the h-file.
= Push g4 and g5 if the knight on f6 stays there.
= Against good defence you are just a pawn down, so keep making threats.
# Jobava London | The London with a sword | d4 d5
Nc3 A knight where the London normally has a pawn.
Nf6
Bf4 Now you threaten Nb5, hitting c7.
c5 The sharpest answer.
+ e6 (Nb5 Na6 e3) Already a little annoying for them. The knight goes to the edge to protect c7.
+ a6 (e3 e6 g4) They stop Nb5. Then you can go wild with g4.
e3
cxd4
exd4
a6 They stop Nb5 now.
Nf3
Bg4
h3
Bxf3
Qxf3
Nc6
O-O-O Castle queenside. The kingside pawns are for attacking.
e6
g4
= You have the two bishops and a clear plan: g5, h4 and h5.
= Protect d4. It is your only weak point.
= The bishop on f1 goes to g2 or d3.
# Trompowsky | 2.Bg5 before they are ready | d4 Nf6
Bg5 You bother the knight on move two and leave all known paths.
Ne4 The main reply. They attack your bishop.
+ e6 (e4 h6 Bxf6 Qxf6 Nf3) You get a big centre, they get the two bishops.
+ d5 (Bxf6 exf6 e3) You spoil their pawns and play against them.
Bf4 Step back. The knight on e4 will be chased with f3 later.
d5
+ c5 (f3 Qa5+ c3 Nf6 d5) They attack. Chase the knight and take space.
e3
c5
Bd3 Challenge the knight.
cxd4
Bxe4 Take it while you can.
dxe4
exd4
Nc6
Ne2
= Their pawn on e4 is far from home. Attack it with Nc3, Nd2 and f3.
= You are ahead in development. Castle and open the f-file.
= Your d-pawn wants to push to d5.
`);
})();
