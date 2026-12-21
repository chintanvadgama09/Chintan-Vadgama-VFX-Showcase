/* The opening library of the academy, part 2: everything for Black, and the traps. The way a course is written down is explained in openings.js. */
(function () {
  'use strict';
  const { add } = Openings;

  /* ================================================================== BLACK AGAINST 1.e4 ================================================================== */
  add({ id: 'b-e5', side: 'b', group: 'e4', lv: 1, name: 'Open Game: 1…e5', key: 'e4 e5 Nf3 Nc6', tag: 'One answer to the Italian, Ruy Lopez, Scotch and all gambits.', style: 'Classic', best: true,
    story: 'The most natural answer to 1.e4. You take your share of the centre and bring out your pieces to good squares. This course gives you one clear reply to everything White can try after it.',
    plans: ['Knights to c6 and f6, then castle', 'Play d5 when you can: it solves most problems', 'In quiet games, put the bishop on a7 and a knight on g6'], theirs: ['Pressure on f7 and e5', 'Building a centre with c3 and d4'] }, `
# Against the Italian | Meet 3.Bc4 with 3…Bc5
e4
e5 Take your share of the centre. Now White cannot simply push d4 for free.
Nf3 They attack e5.
Nc6 Protect it and bring out a piece in one move.
- f6 (Nxe5 fxe5 Qh5+) Never protect e5 with this pawn. It opens the diagonal to your king.
Bc4 The Italian. The bishop looks at f7.
Bc5 You look at f2 in the same way, and you are ready to castle.
+ Nf6 Also strong, but you must know what to do after Ng5. That is a later line here.
c3 They prepare d4.
+ O-O (Nf6 d3 d6) They castle first. Your moves stay the same.
+ b4 (Bxb4 c3 Ba5 d4 d6) The Evans Gambit. Take the pawn, step back to a5 and play d6. You stand well.
Nf6 Attack e4 before they get d4 in.
d3 The quiet way.
+ d4 (exd4 cxd4 Bb4+ Bd2 Bxd2+ Nbxd2 d5) The direct way. Remember this line: take, check on b4, trade, and then d5 breaks their centre.
- Ng5 (O-O O-O h6 Nf3) A lone attack. Just castle and chase the knight away.
d6 Protect e5 and open the way for your bishop on c8.
O-O
O-O Your king is safe.
Re1
a6 Give the bishop a hiding place on a7.
Bb3
Ba7 It keeps looking at f2 from far away, and no pawn can hit it.
h3
h6 No knight or bishop comes to g5 now.
Nbd2
Re8 Support e5 and prepare your freeing move d5.
Nf1
Be6 Offer to trade their best piece.
Bxe6
Rxe6 The rook takes back and stays active.
= Your plan is d5. Prepare it with Ne7 or Qd7, then push.
= Your knight can go by e7 to g6, looking at f4.
= The position is even. The better plan wins, and now you have one.
# Against the Ruy Lopez | A solid wall and play on the queenside | e4 e5 Nf3 Nc6
Bb5 The Spanish bishop leans on the knight that protects e5.
a6 Ask the bishop right away. If it takes, you get the two bishops.
+ Nf6 The Berlin. Solid too, but this course keeps things simple.
Ba4
+ Bxc6 (dxc6 O-O f6 d4 exd4) They trade. Take with the d-pawn so your bishop and queen come alive, and hold e5 with f6.
Nf6 Attack e4.
O-O They leave e4 as bait.
Be7 Do not bite yet. Get ready to castle.
+ Nxe4 (d4 b5 Bb3 d5 dxe5 Be6) The open variation. Active, but there is more to remember.
Re1 Now e4 is protected, and e5 is really in danger.
b5 So chase the bishop first.
- O-O (Bxc6 dxc6 Nxe5) Too early. You lose the e-pawn.
Bb3
d6 Hold e5 and open your other bishop.
c3
O-O
h3
Na5 Hit their best piece and make room for the c-pawn.
Bc2
c5 Take space and fight for d4.
d4
Qc7 One more defender for e5.
Nbd2
cxd4 Open the c-file. Your queen already stands on it.
cxd4
Nc6 The knight returns and attacks d4.
Nb3
a5 Chase this knight too, with a4.
= Your play is on the queenside: a4, Rb8 and pressure down the c-file.
= Keep e5 protected. It is the pillar of your whole position.
= When White pushes d5, move the knight to b4 or a5 and attack c4 and d3.
# Against the Scotch | Attack e4 and castle | e4 e5 Nf3 Nc6
d4 They open the centre at once.
exd4 You have to take, or they gain space for free.
Nxd4
Nf6 Bring out a piece and attack e4.
Nc3
+ Nxc6 (bxc6 e5 Qe7 Qe2 Nd5) The sharp line. Hit back with Qe7: their queen has to block her own bishop.
Bb4 Pin the knight. Now e4 is in danger again.
Nxc6 They have to solve that somehow, so they trade first.
bxc6 Take toward the centre. The b-file opens and d5 gets support.
Bd3
d5 The freeing move. Now you have no problems at all.
exd5
cxd5
O-O
O-O
Bg5 They pin your knight.
c6 Make d5 solid.
Qf3
Be7 Go back and break the pin. This bishop has done its job.
= Your pieces are free and the b-file is yours. Put a rook on b8.
= Attack b2 and c3. Trade a pair of bishops if you like.
= If they press on d5, protect it calmly with Be6.
# Against Ng5 | The Two Knights: give a pawn, take the lead | e4 e5 Nf3 Nc6 Bc4
Nf6 The active way. You attack e4 and allow Ng5 on purpose.
Ng5 They attack f7 twice. Do not panic.
+ d3 (Be7 O-O O-O) The quiet way. Develop, castle, and play d5 or d6.
d5 The only good move. Block the bishop and open your own.
exd5
Na5 Attack the bishop. This is the move to remember.
- Nxd5 (Nxf7 Kxf7 Qf3+) Natural, and it runs into the Fried Liver attack. Your king gets dragged into the middle.
Bb5+
+ d3 (h6 Nf3 e4) They keep the pawn for now. Chase the knight and push e4.
c6 Block with a pawn and attack the bishop.
dxc6
bxc6 You are a pawn down, but every one of your next moves gains time.
Be2
h6 Chase the knight.
Nf3
e4 Chase it again.
Ne5
Bd6 And again. This is what you paid the pawn for.
d4
exd3
Nxd3
Qc7 Look at h2 and take away e5.
b3
O-O
= You have faster development and open lines for a pawn. Do not trade queens.
= Bring the bishop to f5 or b7, and rooks to e8 and d8.
= The knight on a5 comes back by b7 or c4. Do not forget it.
# Against the King’s Gambit | Take it, then give it back | e4 e5
f4 They offer a pawn for a fast attack.
exf4 Take it.
Nf3
+ Bc4 (Nf6 Nc3 c6 d4 d5) They allow a check on h4. You do not need it. Play c6 and d5 and win time on the bishop.
d5 The cure for most gambits: give the pawn back and get your pieces out.
exd5
Nf6
Bc4
Nxd5
O-O
Be7
d4
O-O Your king is safe, and the storm is over before it began.
Bxd5
Qxd5
Bxf4
c5 Hit their centre at once.
Nc3
Qc4 The queen stays active and keeps an eye on d4.
= You have the two bishops in an open position. That is a real advantage.
= Bring out the knight to c6 and the bishop to g4 or f5.
= Keep attacking d4. It has no pawn beside it any more.
# Against the Danish | The easy way to say no | e4 e5
d4
exd4
c3 They offer two pawns for a big attack.
d5 You do not have to accept. Hit the centre instead.
+ dxc3 (Bc4 cxb2 Bxb2 d5) Taking both is fine too, if you give one back with d5 at once.
exd5
Qxd5 The queen is safe here, because their own pawn stands on c3.
cxd4
Nc6 Attack d4.
Nf3
Bg4 Attack it again, by pinning its defender.
Nc3
Bb4 And pin the other knight. The queen does not have to move.
Be2
Bxf3 Now trade the defender of d4.
Bxf3
Qc4 A lovely move. Your queen stops them from castling.
Bxc6+
bxc6
Qe2+
Qxe2+
Kxe2
O-O-O You are castled with a rook on the d-file.
= Attack the single pawn on d4 with rooks and knight. It is weak in every endgame.
= Your knight goes by e7 to f5 or d5.
= The gambit is gone, and White is the one who has to defend.
`);

  add({ id: 'b-caro', side: 'b', group: 'e4', lv: 1, name: 'Caro-Kann Defence', key: 'e4 c6 d4 d5', tag: 'Rock solid, and your bishop gets out.', style: 'Solid', best: true,
    story: 'You prepare d5 with the c-pawn, so your bishop on c8 is not locked in. You get a healthy position without any weak points. World champions rely on it when they need to be hard to beat.',
    plans: ['Get the bishop to f5 or g4 before you play e6', 'Then e6, knights out, castle', 'Break with c5 later'], theirs: ['Space with e5', 'Chasing your bishop with h4 and g4'] }, `
# The classical line | 4…Bf5
e4
c6 A small move with a clear plan: d5 comes next, and you can take back with a pawn.
d4
+ Nf3 (d5 Nc3 Bg4) They wait with d4. Play d5 and bring your bishop to g4.
d5 Challenge the centre.
Nc3
+ Nd2 The same thing after you take on e4.
dxe4 Take, so your bishop gets time to come out.
Nxe4
Bf5 There it is, with gain of time: you attack the knight.
Ng3 They hit back.
Bg6 A safe square.
h4 They want to trap it with h5.
h6 Give it a square on h7. Every Caro-Kann player knows this move.
- e6 (h5 Be4 Nxe4) Forgetting the threat costs you the bishop.
Nf3
Nd7 It keeps the white knight out of e5.
- Nf6 (Ne5 Bh7 Bc4) Natural, but the white knight jumps to e5 and f7 starts to hurt.
h5
Bh7
Bd3 They offer to trade.
Bxd3 Gladly. You traded the piece that is usually your problem.
Qxd3
e6 Now you can play this, because the bishop is already gone.
Bd2
Ngf6
O-O-O
Be7
Kb1
O-O Castling short is fine. Their pawn on h5 blocks their own attack.
Ne4
c5 The break. You free your game and open the c-file.
= The position is solid and even. Your plan is c5, then use the c-file and the d-file.
= Watch for g4 and g5. If the pawn on g4 is free, your knight may take it.
= Every trade makes your king safer.
# Against the Advance | 3.e5, bishop out first | e4 c6 d4 d5
e5 They take space.
Bf5 First the bishop, then e6. That is the whole point of the Caro-Kann.
- e6 (Nf3 c5 c3) Then you have a French Defence with one move less.
Nf3
+ h4 (h5 c4 e6 Nc3) They want to hunt your bishop. Stop the pawn with h5.
+ g4 (Bd7 Bg2 e6) They chase it at once. Step back to d7 and stay calm: their kingside is full of holes now.
e6
Be2
c5 Hit the base of their centre.
Be3
cxd4
Nxd4
Ne7 Protect the bishop on f5, and leave the d-pawn alone.
Nd2
Nbc6
N2f3
Bg4 Put pressure on the defender of d4 and e5.
O-O
Bxf3
Nxf3
g6 Your other bishop goes to g7, where it attacks e5.
c4
Bg7
cxd5
Nxd5
= Aim at e5. Bishop g7, knight c6 and queen c7 all look at it.
= Your knight on d5 stands beautifully. No pawn can chase it.
= Castle, then use the open files for your rooks.
# Against the Exchange | Easy equality | e4 c6 d4 d5
exd5
cxd5 You take back with a wing pawn and have one more pawn in the centre.
Bd3
+ c4 That is the Panov Attack, the next line.
Nc6 Bring out a knight and look at d4.
c3
Nf6
Bf4
Bg4 The good bishop comes out, with gain of time.
Qb3 They hit b7.
Qd7 Protect it calmly.
Nd2
e6
Ngf3
Bxf3 Trade the bishop before it becomes a target.
Nxf3
Bd6 Trade the other strong bishop too.
Bxd6
Qxd6
O-O
O-O
= Plan one: the minority attack. Push b5 and b4 against their pawns on b2 and c3.
= Plan two: put a knight on e4 or push e5.
= Everything is safe and simple. That is why people love this line.
# Against the Panov | 4.c4, playing against a single pawn | e4 c6 d4 d5 exd5 cxd5
c4 They want open lines and quick development.
Nf6
Nc3
e6 Solid. Hold d5 and get ready to castle.
Nf3
Bb4 Pin the knight that presses on d5.
+ Be7 (cxd5 Nxd5 Bd3) Quieter, and also good.
cxd5
Nxd5
Bd2
Nc6
Bd3
O-O
O-O
Be7 Bring the bishop home, and leave them with the single pawn on d4.
= The pawn on d4 stands alone. Block it, trade small pieces and attack it later.
= Be careful of Be4 and Qe2 with Qd3, aiming at h7. A pawn on g6 or a knight on f6 is enough.
= Put your bishop on b7 (or d7) and a rook on c8.
`);

  add({ id: 'b-french', side: 'b', group: 'e4', lv: 2, name: 'French Defence', key: 'e4 e6 d4 d5', tag: 'Let them have space, then break it down.', style: 'Counter-attack',
    story: 'You build a wall on e6 and d5 and invite White to push forward. Then you attack the pawn chain at its base with c5, and later at its head with f6. You will always know what you are playing for.',
    plans: ['Attack d4 with c5, Nc6 and Qb6', 'Break with f6 when you are ready', 'Find a job for the bishop on c8'], theirs: ['A kingside attack behind the pawn on e5', 'Trading your good bishop on f8'] }, `
# Against the Advance | Everything at d4
e4
e6 Prepare d5 with solid support.
d4
d5 Challenge the centre.
e5 They gain space. Now their centre is fixed, and that makes it a target.
c5 Attack the chain at its base.
c3
+ dxc5 (Bxc5 Nf3 Nc6) They give up the centre. Take back with your bishop, with an easy game.
Nc6 A second attacker on d4.
Nf3
+ f4 (Qb6 Nf3 Nh6) It supports e5, not d4. Keep hitting d4.
Qb6 A third one. And the queen looks at b2.
a3
+ Bd3 (cxd4 cxd4 Bd7) Careful: do not take on d4 with the knight yet, or a check on b5 wins your queen. First Bd7, then take.
+ Be2 (cxd4 cxd4 Nh6) Trade, then bring the knight to f5.
Nh6 The knight goes to f5, where it attacks d4 too.
b4
cxd4
cxd4
Nf5 Now three pieces attack d4.
Bb2
Bd7 Develop and clear c8 for the rook.
g4 They chase your knight.
Nfe7 Step back. Their kingside is full of holes now.
= Hit back with h5 or f6. Their pawns have gone too far.
= Put a rook on c8 and use the open file.
= Trade off your light bishop with a6 and Bb5 if you get the chance.
# Against 3.Nc3 | The classical 3…Nf6 | e4 e6 d4 d5
Nc3 The most ambitious move.
Nf6 Attack e4 a second time.
Bg5 They pin your knight.
+ e5 The Steinitz, the next line.
+ exd5 (exd5 Bd3 c5) They open the centre. That frees your bishop.
Be7 Break the pin.
e5
Nfd7 Make them trade bishops, or lose time.
Bxe7
Qxe7
f4 They support e5.
O-O
Nf3
c5 Your break. It always comes.
Qd2
Nc6
O-O-O
a6 Prepare b5. Your attack is on the queenside.
= They castled queenside, so throw your pawns: b5, b4, a5.
= You can also hit e5 with f6 when it opens lines for you.
= Do not take on d4 too early. It helps their knight.
# The Steinitz | 4.e5 and pressure on d4 | e4 e6 d4 d5 Nc3 Nf6
e5
Nfd7 Step back and get ready for c5.
f4
c5
Nf3
Nc6
Be3 They hold d4 with everything they have.
cxd4 Now the trade is good, because your bishop gains time on the knight.
Nxd4
Bc5 Pin and pressure.
Qd2
O-O
O-O-O
a6 Prepare b5 and stop their knight.
h4
Nxd4 Trade the defender.
Bxd4
b5 Start the race.
= Push b4 and chase the knight, then bring the queen to a5.
= Trade the dark bishops if you can. It weakens their centre.
= Keep an eye on h5 and h6. Meet them only when you must.
# Against the Tarrasch | 3.Nd2 | e4 e6 d4 d5
Nd2 They avoid the pin on b4, but their own bishop is blocked now.
c5 Take advantage. The centre opens while their knight stands in the way.
exd5
exd5 You accept a single pawn, and in return all your pieces are free.
Ngf3
Nc6
Bb5
Bd6 The best square. It looks at h2 and keeps the king side covered.
dxc5
Bxc5
O-O
Nge7 Break the pin before it hurts.
Nb3
Bd6
Re1
O-O
= Your pawn on d5 gives you space and open files. Use it to be active.
= Bishop to g4, rook to e8, and a knight on f5 or g6.
= If they block on d4, trade that knight and keep your pieces busy.
# Against the Exchange | Do not fall asleep | e4 e6 d4 d5
exd5
exd5 Your bad bishop is free. That is good news.
Nf3
Nf6
Bd3
Bd6
O-O
O-O
Bg5 They pin your knight.
Bg4 You pin theirs.
Nbd2
Nbd7
c3
c6
= The position is a mirror. The winner is the one who makes a plan.
= Play Qc7 to break the pin and look at h2.
= Or go for a fight with Re8 and Nf8, bringing the knight to g6.
`);

  add({ id: 'b-dragon', side: 'b', group: 'e4', lv: 2, name: 'Accelerated Dragon', key: 'e4 c5 Nf3 Nc6 d4 cxd4 Nxd4 g6', tag: 'The Sicilian with one powerful bishop.', style: 'Active',
    story: 'The Sicilian is the best scoring answer to 1.e4. In this version your bishop goes to g7 as fast as possible, and you keep the option of d5 in one move. It also covers what White plays when they avoid the main lines.',
    plans: ['Bishop to g7 and keep the long diagonal open', 'Push d5 in one go when you can', 'Use the c-file with your rook'], theirs: ['A grip on d5 with c4 and e4', 'Castling queenside and attacking with h4'] }, `
# The main line | Bishop on c4
e4
c5 Fight for d4 from the side. You trade a wing pawn for a centre pawn.
Nf3
+ c3 The Alapin, a later line here.
+ Nc3 The Closed Sicilian, the last line here.
Nc6
d4
+ Bb5 (g6 O-O Bg7 Re1 e5) They want to trade on c6. Carry on with your plan.
cxd4
Nxd4
g6 The Accelerated Dragon. You skip d6, so d5 may come in one move.
Nc3
+ c4 The Maróczy Bind, the next line.
Bg7 The dragon wakes up. It attacks d4 already.
Be3
Nf6
Bc4 They stop d5 and look at f7.
+ f3 (O-O Qd2 d5) Too slow. You play d5 in one move, and that is exactly what you wanted.
+ Nxc6 (bxc6 e5 Ng8 Bd4 f6) They trade and push. Go all the way back to g8. It looks silly, but then f6 breaks their centre.
O-O
Bb3 A careful move. The bishop was in danger of a trick with Nxe4 and d5.
+ f3 (Qb6 Bb3 Nxe4) Here is a trick: the queen on b6 attacks b2 and pins d4. It costs them material.
d6
f3
Bd7
Qd2
Nxd4 Trade to make room for your pawns.
Bxd4
b5 Attack. The pawn wants to go to b4 and chase the knight.
= Your attack is on the queenside: b4, a5, a4. The rook goes to c8 or b8.
= If they trade the bishops on g7, take back with the king and keep going.
= If they castle queenside, you are usually faster.
# The Maróczy Bind | Playing against c4 and e4 | e4 c5 Nf3 Nc6 d4 cxd4 Nxd4 g6
c4 They clamp down on d5.
Nf6
Nc3
d6 Keep it flexible.
Be2
Nxd4 With less space, trade pieces. It gives you room to breathe.
Qxd4
Bg7
Be3
O-O
Qd2
Be6 Look at c4, the pawn that holds the bind.
O-O
Qa5 Put pressure on the queenside.
f3
Rfc8 Three pieces look at c4 now.
b3
a6 Prepare b5, the move that breaks the bind.
= Your one big idea is b5. Prepare it with a6 and Rab8.
= A second idea: knight to d7 and c5, where it looks at b3 and e4.
= Do not hurry. They have more space, but no clear target.
# Against the Alapin | 2.c3 | e4 c5
c3 They want two pawns in the centre.
Nf6 Hit e4 now, because their knight cannot use c3.
e5
Nd5 A good square. No pawn attacks it yet.
d4
cxd4
Nf3
Nc6
cxd4
d6 Attack the head of their pawns.
Bc4
Nb6 Chase the bishop.
Bb5
dxe5
Nxe5
Bd7 Break the pin and offer trades.
Nxd7
Qxd7
Nc3
e6 Solid. Now their pawn on d4 stands alone.
= Block the pawn on d4: put a knight on d5.
= Trade small pieces. The fewer there are, the weaker that pawn gets.
= Bishop to e7 or b4, castle, and rooks to d8 and c8.
# Against the Closed Sicilian | 2.Nc3 and g3 | e4 c5
Nc3
Nc6
g3
g6 Your bishop does the same as theirs, on the other diagonal.
Bg2
Bg7
d3
d6
Be3
Rb8 It looks odd, but it is the plan: b5 and b4 come next.
Qd2
b5 Go. White attacks on the kingside, you attack on the queenside.
Nf3
b4 Chase the knight and open the long diagonal.
Ne2
Nf6
h3
O-O
= Continue with a5, a4 and open a file for your rooks.
= Your bishop on g7 looks at b2. That is where the pawns will open lines.
= Stop their f5 push by keeping a pawn on g6 and a knight on f6 or e8.
`);

  add({ id: 'b-najdorf', side: 'b', group: 'e4', lv: 3, name: 'Najdorf Sicilian', key: 'e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 a6', tag: 'The favourite weapon of Fischer and Kasparov.', style: 'Sharp',
    story: 'One little pawn move, a6, and a world of chances. You keep everything flexible and fight for a win from move one. There is a lot to know, so start here only when you are comfortable with sharp games.',
    plans: ['Take space with e5 (or e6)', 'Queenside pawns forward: b5 and b4', 'Pressure on the c-file and on e4'], theirs: ['Castling queenside and pushing g4 and h4', 'A knight on d5'] }, `
# The English Attack | A race to the kings
e4
c5
Nf3
d6 Take e5 away from their pieces and prepare Nf6.
d4
cxd4
Nxd4
Nf6 Attack e4 so that the knight has to go to c3 and block the c-pawn.
Nc3
a6 The Najdorf. No piece can come to b5 now, and you will push b5 yourself.
Be3
+ Be2 The quiet line, the next one here.
+ Bg5 The old main line, also here.
+ Bc4 Fischer’s favourite, the last line here.
e5 Gain space and chase the knight.
Nb3
Be6 Cover d5, the hole you just made.
f3
Be7
Qd2
O-O
O-O-O
Nbd7
g4 They come for your king.
b5 You go for theirs.
g5
b4 Hit the knight before you move your own.
Ne2
Ne8 It looks passive, but it guards everything around your king.
f4
a5 No fear. Your pawns are just as fast.
f5
a4 Attack the knight. Both sides leave pieces hanging: that is the Najdorf.
= Count moves, not pieces. The side that opens lines first wins.
= The pawns go to a3 or b3 and rip open their king.
= Your bishop goes to c4 when it is attacked, not backwards.
# The quiet line | 6.Be2 | e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 a6
Be2 They want a calm game with short castling.
e5
Nb3
Be7
O-O
O-O
Be3
Be6 Control d5.
Qd2
Nbd7
a4 They stop b5.
Rc8 Use the c-file instead.
a5
Qc7
Rfd1
Rfd8
= Your key move is d5. If you get it in safely, you are at least equal.
= The knight goes to c5, where it attacks e4 and b3.
= Trade when White’s knight lands on d5, and keep the c-file.
# The old main line | 6.Bg5 | e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 a6
Bg5
e6 Do not let them spoil your pawns.
f4
Be7
Qf3
Qc7 Watch the c-file and stop e5.
O-O-O
Nbd7 Support the knight on f6, so you can take back with a knight.
g4
b5 As always.
Bxf6
Nxf6
g5
Nd7
f5
Nc5 The knight joins the defence of e6 and attacks e4.
= Your king is often safest in the middle or on the queenside. Do not castle into the attack.
= Push b4 to chase the defender of d5 and e4.
= Both kings are in danger. Look for checks on every move.
# Fischer’s bishop | 6.Bc4 | e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 a6
Bc4 The bishop aims at e6 and f7.
e6 Shut the door.
Bb3
b5 Gain space and make room for the bishop on b7.
O-O
Be7
+ b4 (Na4 Nxe4 Re1) Greedy. It wins a pawn, but your king is still in the middle.
Qf3 They hit f6 and look at a8.
Qc7 Now the pawn push e5 does nothing.
Qg3 They attack g7.
O-O
Bh6 It threatens mate on g7.
Ne8 Protects g7 and stays safe. The bishop will have to go back.
= Next play Bd7, Nc6 and b4. You have an easy plan.
= Watch out for sacrifices on e6. If the knight takes there, count carefully.
= When you trade on d4, your pieces get more room.
`);

  add({ id: 'b-scandi', side: 'b', group: 'e4', lv: 1, name: 'Scandinavian Defence', key: 'e4 d5 exd5 Qxd5', tag: 'Attack on move one. Very little to learn.', style: 'Simple',
    story: 'You challenge White before they have made a second move. They cannot avoid it, so you always get your opening. The setup is the same every time: queen, c6, bishop out, e6.',
    plans: ['Queen to a5, then c6 so she can go home', 'Bishop to f5 or g4 before e6', 'Castle and break with c5'], theirs: ['Winning time by attacking your queen', 'Space with d4 and Ne5'] }, `
# The main line | 3…Qa5
e4
d5 Hit the pawn at once.
exd5
+ e5 They push past. That is the last line here.
Qxd5
Nc3 They win time on your queen.
+ d4 (Nc6 Nf3 Bg4) Without the attack on your queen you can develop with threats.
Qa5 Far enough away, and still useful: she pins the knight as soon as d4 is played.
- Qe5+ (Be2 c6 Nf3) A check that does nothing. They develop and chase you again.
d4
Nf6
Nf3
c6 Give the queen a road home. Do not forget this move.
Bc4
Bf5 The bishop gets out before you play e6.
Bd2 They prepare a discovered attack on your queen.
e6 Close the diagonal to f7.
Nd5 There it is.
Qd8 Home again, and nothing happened.
Nxf6+
Qxf6 Take with the queen: your pawns stay healthy.
Qe2
Bg4 Pin the knight and put pressure on d4.
= You have a solid position without weak points. Finish with Nd7 and Bd6, then castle.
= Trade on f3 if they let you. Their pawns get broken or they lose time.
= Break with c5 or e5 when everything is ready.
# The modern way | 2…Nf6 | e4 d5 exd5
Nf6 Leave the pawn for a moment. The knight will take it.
d4
+ c4 (e6 dxe6 Bxe6) They hold on to the pawn. Give another one for a quick lead in development.
+ Bb5+ (Bd7 Bc4 Bg4 f3 Bf5) A check. Block it, then develop with gain of time.
Nxd5
Nf3
g6 The bishop goes to g7 and attacks d4.
c4
Nb6 The knight looks at c4 from here.
Nc3
Bg7
h3 They stop your bishop from pinning.
O-O
Be3
Nc6 Third attacker on d4.
Qd2
e5 Break the centre before it moves.
d5
Ne7 The knight heads for f5.
= Attack the pawns on c4 and d5. They need a lot of protection.
= Play c6 at the right moment to open lines.
= Your bishop on g7 is your best piece. Open its diagonal with e4 or by trades.
# When they push | 2.e5 | e4 d5
e5 They avoid the trade. Now you have a better version of the French or the Caro-Kann.
Bf5 The bishop comes out before e6. Perfect.
+ c5 (c3 Nc6 d4) Also strong. Attack d4 before it is there.
d4
e6
Bd3
Bxd3 Trade it. Your remaining pawns stand on light squares.
Qxd3
c5 The usual break against the chain.
c3
Nc6
Nf3
Qb6 Pressure on d4 and b2.
O-O
Nge7
= The knight goes to f5 and attacks d4 again.
= Trade on d4 and use the c-file.
= You are simply fine, with less to remember than your opponent.
`);

  add({ id: 'b-pirc', side: 'b', group: 'e4', lv: 2, name: 'Pirc Defence', key: 'e4 d6 d4 Nf6 Nc3 g6', tag: 'Let them build, then take it apart.', style: 'Flexible',
    story: 'You let White take the whole centre and develop behind a small wall. Then you hit the centre with c5 or e5. It works against almost any first move and leads to fresh games.',
    plans: ['Bishop to g7, castle, stay flexible', 'Hit the centre with c5 or e5', 'Expand on the queenside with c6 and b5'], theirs: ['Three pawns in the centre with f4', 'Bishop to h6 and an attack on the h-file'] }, `
# The Austrian Attack | 4.f4, three pawns against you
e4
d6 A modest start. It stops e5 for now and keeps your plan hidden.
d4
Nf6 Attack e4.
Nc3
g6 The bishop goes to g7.
f4 The sharpest setup. They want to roll over you with e5.
Bg7
Nf3
c5 Hit the centre at once, before e5 comes.
+ O-O (Bd3 Na6 O-O c5) A calmer way with the same idea.
dxc5
+ Bb5+ (Bd7 e5 Ng4) A wild line. Block with the bishop and jump to g4.
+ d5 (O-O Bd3 e6) They close it. Break again with e6.
Qa5 The point. The queen attacks e4 by pinning the knight, and takes on c5 next.
Bd3
Qxc5 The pawn is back and your queen stops them from castling.
Qe2
O-O
Be3
Qa5
O-O
Bg4 Pin the knight that supports e5.
= You traded a wing pawn for a centre pawn, like in the Sicilian. Use the c-file.
= Knight to c6 (or d7), rook to c8, and press on c3 and e4.
= Watch f5 and Qe1 to h4. Trade pieces to slow the attack.
# The 150 Attack | Be3, Qd2 and Bh6 | e4 d6 d4 Nf6 Nc3 g6
Be3 They want to trade your best defender with Bh6.
c6 So do not castle yet. Without a king on g8, there is nothing to attack.
+ Bg7 (Qd2 O-O O-O-O) Playable, but you castle right into the attack.
Qd2
b5 Take space and threaten b4.
Bd3
Nbd7
Nf3
Qc7 Everything supports e5 now.
O-O
e5 Your share of the centre at last.
= If they trade on e5, your pieces get good squares, and the bishop goes to g7 or e7.
= Put your bishop on b7 and look at e4.
= Castle when Bh6 is no longer a problem.
# The classical line | 4.Nf3 and 5.Be2 | e4 d6 d4 Nf6 Nc3 g6
Nf3
Bg7
Be2
O-O
O-O
Bg4 Pin the knight that protects d4.
Be3
Nc6 Second attacker on d4.
Qd2
e5 Now hit it with a pawn.
d5
+ dxe5 (dxe5 Rad1 Qc8) They open the d-file. You are fine: move the queen and keep e5.
Ne7 Just like the King’s Indian. The knight goes to g6 or stays for f5.
= Trade on f3. Your bishop on c8 has no better future, and d5 closes its road.
= Then play Nd7 and f5, and attack on the kingside.
= White plays on the queenside. Be faster.
`);

  /* ================================================================== BLACK AGAINST 1.d4 AND OTHERS ================================================================== */
  add({ id: 'b-qgd', side: 'b', group: 'd4', lv: 1, name: 'Queen’s Gambit Declined', key: 'd4 d5 c4 e6', tag: 'Solid and healthy against 1.d4, plus the London.', style: 'Solid', best: true,
    story: 'The oldest and most trusted answer to the Queen’s Gambit. You hold d5, develop, castle and free yourself later with c5. If you want one safe opening against 1.d4 for life, take this one.',
    plans: ['Hold d5 with e6 and Nf6', 'Castle quickly', 'Free your game with c5 or dxc4', 'Bring the bishop from c8 to b7'], theirs: ['Pressure on d5', 'The minority attack with b4 and b5'] }, `
# The Tartakower | A plan for the difficult bishop
d4
d5 Take your half of the centre.
c4 They attack d5 from the side.
e6 Hold it. Your bishop on f8 can come out now, the one on c8 has to wait.
- Nf6 (cxd5 Nxd5 e4) Protecting with the knight lets them win the centre with gain of time.
Nc3
+ Nf3 (Nf6 g3 Be7 Bg2) This can become a Catalan. Play the same solid moves.
Nf6
Bg5 They pin the knight that protects d5.
+ cxd5 The exchange, the next line.
Be7 Break the pin.
e3
O-O
Nf3
h6 Ask the bishop. It also gives your king some air.
Bh4
+ Bxf6 (Bxf6 Rc1 c6) They give up the bishop. Yours on f6 is strong.
b6 The answer to the big question: where does the bishop on c8 go? To b7.
cxd5
Nxd5 Trades help the side with less space.
Bxe7
Qxe7
Nxd5
exd5
Rc1
Be6 With the pawn on d5 the bishop is good here. It holds d5.
= Your break is c5. Then you have two pawns side by side in the centre.
= The knight goes to d7 and later f6.
= Put your rooks on c8 and d8.
# Against the Exchange | Hold d5 and attack on the kingside | d4 d5 c4 e6 Nc3 Nf6
cxd5
exd5 Good news: your bishop on c8 has a free road now.
Bg5
c6 Make d5 rock solid.
e3
Be7
Bd3
Nbd7
Qc2 They stop Bf5.
O-O
Nf3
Re8 Your rook looks at e4.
O-O
Nf8 A typical move. The knight covers h7 and frees the bishop on c8.
Rab1 The minority attack is coming: b4 and b5.
a5 Slow it down.
a3
Ng6
= They play on the queenside, you play on the kingside. Knight to e4, queen to d6, rook up to e6.
= When they push b5, take with the c-pawn or play c5. Do not stay with a weak pawn on c6.
= Trade the dark bishops when you can. It takes pressure off your king.
# Against the London | Hit d4, then b2 | d4 d5
Bf4 The London System. You will see it all the time.
Nf6
e3
c5 Attack the pyramid before it is finished.
c3
Nc6
Nd2
Qb6 Ask about b2.
+ e6 (Ngf3 Bd6 Bg3 O-O) The quiet way. Offer to trade their best bishop.
Qb3
c4 Gain space with an attack on the queen.
Qc2
g6 Prepare Bf5. With the pawn on g6 the bishop is protected there.
- Bf5 (Qxf5 Qxb2 Rb1) A trick that is too clever. They take the bishop, and your queen only finds pawns.
Ngf3
Bf5 Chase her again and take control of e4.
Qc1
Bg7
Be2
O-O
O-O
= Your pawns on the queenside march: b5, a5, b4.
= Watch out for their break e4. Your bishop on f5 helps to stop it.
= Trade their bishop on f4 with Nh5 if you get the chance.
# Against the Catalan | Take on c4 and catch up later | d4 d5 c4 e6
Nf3
Nf6
g3 The quiet bishop. It will look at d5 and b7.
Be7
Bg2
O-O
O-O
dxc4 Take it. They need time to get it back.
Qc2
a6 Threaten to hold it with b5.
a4 They stop b5.
Bd7 The bishop goes to c6, right in front of theirs.
Qxc4
Bc6 Now both bishops look at each other, and your diagonal problem is solved.
Bg5
Bd5 Chase the queen with gain of time.
= Your break is c5. After that you are completely fine.
= The knight from b8 goes to d7 or c6, and then b4, a square they weakened with a4.
= Trade the bishops on g2 when you can. It is their best piece.
`);

  add({ id: 'b-slav', side: 'b', group: 'd4', lv: 2, name: 'Slav Defence', key: 'd4 d5 c4 c6', tag: 'Hold d5 and keep your bishop free.', style: 'Solid',
    story: 'Like the Queen’s Gambit Declined, but the bishop on c8 is not locked in. A little more active, and just as solid. If you play the Caro-Kann against e4, this feels like home.',
    plans: ['Bishop to f5 before e6', 'Take on c4 at the right moment', 'Then e6, Bb4 and castle'], theirs: ['A big centre with e4', 'Attacking b7 with the queen on b3'] }, `
# The main line | Take on c4 and develop
d4
d5
c4
c6 Hold d5 without closing the road of the bishop on c8.
Nf3
+ Nc3 (Nf6 e3 e6) The same ideas. A quick e3 shuts in their bishop.
+ cxd5 The exchange, the next line.
Nf6
Nc3
dxc4 Take now. You threaten to keep the pawn with b5.
- Bf5 (cxd5 cxd5 Qb3) Too early. The queen attacks b7 and d5 at the same time.
a4 They stop b5, but leave a hole on b4.
Bf5 The bishop comes out and stops e4.
e3
+ Ne5 (e6 f3 Bb4) They want to build with f3 and e4. Pin the knight.
e6
Bxc4
Bb4 Use the hole. The pin on the knight stops e4 again.
O-O
Nbd7
Qe2
Bg6 Step back in time, before e4 hits you.
e4
O-O
Bd3
Bh5 Pin the knight on f3 and attack d4.
= Your break is e5 (or c5). It opens the centre while their pawns are stretched.
= The square b4 is yours for the whole game.
= Trade on f3 when it leaves d4 without a defender.
# Against the Exchange | A mirror, but a healthy one | d4 d5 c4 c6
cxd5
cxd5
Nc3
Nf6
Bf4
Nc6
e3
Bf5 The bishop gets out first.
Nf3
e6
Bd3
Bxd3 Trade and keep it simple.
Qxd3
Bd6 Trade this one too.
Bxd6
Qxd6
O-O
O-O
= Everything is even. The c-file is the only open road, so put your rooks there.
= A knight on c4 or e4 would be a small success.
= Do not play for a draw. Play for a better knight.
# Against the slow setup | 4.e3 | d4 d5 c4 c6 Nf3 Nf6
e3 They protect c4 and lock in their own bishop.
Bf5 Yours is not locked in. Enjoy it.
Nc3
e6
Nh4 They hunt your bishop.
Bg6 Let them. The h-file will open for your rook.
Nxg6
hxg6
Bd3
Nbd7
O-O
Bd6 Look at h2. Your rook on h8 looks there too.
= Keep your king in the middle for a while. The h-file may be worth more than castling.
= The push e5 opens the diagonal to h2.
= They have the two bishops, so keep the position closed on the other side.
`);

  add({ id: 'b-kid', side: 'b', group: 'd4', lv: 2, name: 'King’s Indian Defence', key: 'd4 Nf6 c4 g6 Nc3 Bg7 e4 d6', tag: 'Give them the centre, attack their king.', style: 'Attacking',
    story: 'White gets a huge centre and feels great. Then you push e5, close the middle and throw your kingside pawns at their king. Some of the most beautiful attacks ever played started like this.',
    plans: ['Setup: Nf6, g6, Bg7, d6, castle', 'Push e5, and when they play d5, go f5', 'Attack with g5, Ng6 and h5'], theirs: ['Breaking through with c5 on the queenside', 'Trading your bishop on g7'] }, `
# The classical battle | They go left, you go right
d4
Nf6 Stop e4 and wait for them to show their plan.
c4
g6 The bishop goes to g7.
Nc3
+ Nf3 The same setup works against everything. Continue with Bg7, castle and d6.
Bg7
e4 They take everything.
d6 Stop e5 and prepare your own.
Nf3
+ f3 The Sämisch, the next line.
+ f4 (O-O Nf3 c5 d5 e6) The Four Pawns Attack. Then hit from the side with c5 and e6.
O-O King first.
Be2
e5 Now strike.
O-O
+ dxe5 (dxe5 Qxd8 Rxd8 Nxe5 Nxe4) They cannot win a pawn this way. You get it back with a tactic on the long diagonal.
Nc6 Ask them what they do with d4.
d5 They close the centre. Now you know your plan.
Ne7 The knight goes to g6 later.
Ne1
Nd7 Free the f-pawn.
Be3
f5 The attack begins.
f3
f4 Gain space and chase the bishop. Do not trade on e4: a closed centre helps your attack.
Bf2
g5 The pawn storm rolls. g4 is next.
= Your moves almost play themselves: Rf6, Ng6, h5, Nf6 and g4.
= They need about as many moves to break through with c5. So never waste one.
= Your bishop on c8 looks silly, but it is the star of the attack. It often takes on h3.
# Against the Sämisch | 5.f3 | d4 Nf6 c4 g6 Nc3 Bg7 e4 d6
f3 They build a very strong centre and want to castle queenside.
O-O
Be3
c5 Against f3 this break is better than e5. You offer a pawn.
Nge2 They decline.
+ dxc5 (dxc5 Qxd8 Rxd8 Bxc5 Nc6) They take it. The queens go, and your pieces take over the dark squares.
Nc6
d5
Ne5 A big square in the centre. The knight attacks c4.
Ng3
e6 Open the centre from the other side.
Be2
exd5
cxd5
a6 Prepare b5.
= Push b5 and use your extra pawns on the queenside.
= The h-pawn is a weapon too: h5 and h4 chase the knight on g3.
= Your bishop on g7 and knight on e5 control the whole board. Do not trade them easily.
# Against the fianchetto | 3.Nf3 and g3, their solid way | d4 Nf6 c4 g6
Nf3
Bg7
g3 They put a bodyguard in front of their king. A direct attack is harder.
O-O
Bg2
d6
O-O
Nbd7
Nc3
e5
e4
c6 Watch d5 and make room for the queen.
h3
Qb6 Put pressure on d4 and b2.
Re1
exd4
Nxd4
Re8 Attack e4.
= Your knight goes to e5 or c5 and hits c4, d3 and e4.
= The pawn on d6 is a little weak, but your pieces are active. Keep them active.
= a5 and a4 gain space on the queenside.
`);

  add({ id: 'b-nimzo', side: 'b', group: 'd4', lv: 2, name: 'Nimzo-Indian Defence', key: 'd4 Nf6 c4 e6 Nc3 Bb4', tag: 'Pin the knight, control e4.', style: 'Strategic',
    story: 'Many strong players call it the best defence to 1.d4. The bishop pins the knight that wants to support e4. You often give the bishop for that knight and leave White with doubled pawns for the rest of the game.',
    plans: ['Control e4 with pieces, not with pawns', 'Give White doubled pawns and attack them', 'Break with c5 or d5'], theirs: ['The two bishops', 'Pushing e4'] }, `
# The main line | 4.e3, the Rubinstein
d4
Nf6 Stop e4.
c4
e6 Open the road for the bishop.
Nc3 They want e4 now.
+ Nf3 Then there is no knight to pin. That is the Queen’s Indian, the last line here.
Bb4 The Nimzo-Indian. The pinned knight does not support e4 any more.
e3 The solid answer.
+ Qc2 They avoid doubled pawns. That is the next line.
+ a3 (Bxc3+ bxc3 c5) They force you to take. Go after the doubled pawns: c5, Nc6, b6 and Ba6.
O-O
Bd3
d5
Nf3
c5 Attack the centre from both sides.
O-O
Nc6
a3 They ask your bishop.
Bxc3 Take. They get two bishops, you get targets.
bxc3
dxc4 Make them use their bishop to take back.
Bxc4
Qc7 The queen looks at c4 and prepares e5.
= Your break is e5. It opens your bishop on c8 and fights for the centre.
= Play against c3 and c4. The c-file is your friend.
= If they push e4, attack it at once with everything.
# Against 4.Qc2 | They keep their pawns healthy | d4 Nf6 c4 e6 Nc3 Bb4
Qc2 They will take back with the queen.
O-O
a3
Bxc3+
Qxc3
b6 You are ahead in development. Put the bishop on b7, where it watches e4.
Bg5
Bb7
f3 They prepare e4 with everything.
h6
Bh4
d5 Stop it. e4 stays yours.
e3
Nbd7
cxd5
Nxd5 A nice little trick: your queen looks at the bishop on h4 now.
Bxd8
Nxc3 You take the queen back.
Bh4
Nd5 And attack e3.
= You have quick development, they have two bishops. Open the game before they catch up.
= Push c5 or f5 and use your better pieces.
= The knight on d5 is a strong point. Support it.
# The Queen’s Indian | When they avoid the pin with 3.Nf3 | d4 Nf6 c4 e6
Nf3
b6 Now control e4 from b7 or attack c4 from a6.
+ d5 Then you are in the Queen’s Gambit Declined.
g3
Ba6 A modern idea. Attack c4 first and make them react.
b3
Bb4+ A small trick to disturb them.
Bd2
Be7 Back again. Now their bishop stands a bit worse on d2.
Bg2
c6 Prepare d5.
Bc3
d5 Your share of the centre.
Ne5
Nfd7 Trade their best piece.
Nxd7
Nxd7
Nd2
O-O
O-O
= Put a rook on c8 and break with c5 or b5.
= Attack c4: the bishop on a6 and the pawn on d5 already do.
= The position is very solid. Be patient.
`);

  add({ id: 'b-grunfeld', side: 'b', group: 'd4', lv: 3, name: 'Grünfeld Defence', key: 'd4 Nf6 c4 g6 Nc3 d5', tag: 'Let them build a centre and shoot at it.', style: 'Dynamic',
    story: 'You let White have a perfect pawn centre and then attack it from every side: with the bishop on g7, with c5, with Nc6 and Bg4. A favourite of Kasparov. Exciting, but you need to know your moves.',
    plans: ['Bishop on g7 plus c5 against d4', 'Nc6 and Bg4 add pressure', 'Your extra queenside pawn wins endgames'], theirs: ['Pushing d5 with a strong passed pawn', 'An attack behind the big centre'] }, `
# The exchange | Bishop on c4
d4
Nf6
c4
g6
Nc3
d5 The Grünfeld. You give up the centre on purpose.
cxd5
+ Nf3 The Russian system comes from here. It is the last line of this course.
Nxd5
e4
Nxc3 Trade. The pawn on c3 becomes a target.
bxc3
Bg7 The bishop looks right through the centre to a1.
Bc4
+ Nf3 The modern line, the next one here.
c5 The most important move of the whole opening.
Ne2 Better than f3, where the knight could be pinned.
Nc6
Be3
O-O
O-O
Bg4 Provoke a weakness.
f3
Na5 Hit the bishop first.
Bd3
cxd4
cxd4
Be6 Now look at a2 and c4.
= They can give a rook on a1 for an attack, or a pawn on a2. Take with care.
= The square c4 is yours for a knight or a bishop.
= In an endgame your two pawns against one on the queenside are worth gold.
# The modern line | 7.Nf3 and Rb1 | d4 Nf6 c4 g6 Nc3 d5 cxd5 Nxd5 e4 Nxc3 bxc3 Bg7
Nf3
c5
Rb1 The rook leaves the long diagonal and looks at b7.
O-O
Be2
cxd4
cxd4
Qa5+ Check first, then win a pawn.
Bd2
+ Qd2 (Qxd2+ Bxd2 b6) They allow the queen trade. You are happy with that endgame.
Qxa2 A free pawn, but your queen is far away for a moment.
O-O
Bg4 Attack the defender of d4.
Bg5 They hit e7.
h6 Ask the bishop.
Be3
Nc6 Everything attacks d4.
d5 They push.
Na5
= You are a pawn up, they have a strong centre. Get your queen back into play.
= Your passed a-pawn is a big trump later. Push it when it is safe.
= Trade pieces. Every trade makes their centre less dangerous.
# The Russian system | Queen to b3 | d4 Nf6 c4 g6 Nc3 d5
Nf3
Bg7
Qb3 They attack d5 without giving you a target on c3.
dxc4 Give up the centre and win time on the queen later.
Qxc4
O-O
e4
a6 Prepare b5, which attacks the queen.
Be2
b5
Qb3
Nc6 Attack d4 right away.
e5 They push.
Be6 Chase the queen and take control of d5.
exf6
Bxb3
fxg7
Kxg7
axb3
Nxd4 You have a queen and a pawn for three small pieces.
= This is a sharp and rare balance. Your queen wants open lines, so push c5.
= If you want something calmer, play Bg4 on move seven and attack d4 slowly.
= Rooks on the d-file, and your queen becomes a monster.
`);

  add({ id: 'b-dutch', side: 'b', group: 'd4', lv: 2, name: 'Dutch Defence', key: 'd4 f5', tag: 'Fight for e4 and for their king.', style: 'Ambitious',
    story: 'With f5 on move one you say it openly: I want to attack on the kingside. It is a little risky, because your own king loses a pawn, but the plans are clear and White is often not prepared.',
    plans: ['Keep control of e4', 'Stonewall: pawns on f5, e6, d5 and c6', 'Attack with Qe8 to h5 or a knight on e4'], theirs: ['The holes on e5 and around your king', 'The break e4'] }, `
# The Stonewall | A wall of four pawns
d4
f5 Take e4 away from them.
g3 The usual answer. The bishop on g2 fights for e4.
+ Nc3 (Nf6 Bg5 d5) They want e4. Stop it with d5.
+ e4 The Staunton Gambit, the last line here.
Nf6
Bg2
e6
Nf3
d5 The Stonewall. Nothing moves in the centre any more.
O-O
Bd6 Your good bishop looks at h2.
c4
c6 The wall is complete.
b3 They want to trade your good bishop with Ba3.
Qe7 Stop that.
Ne5
O-O
Bb2
Bd7 The famous bad bishop has a long trip: d7, e8, h5.
= The knight belongs on e4. From there it holds the whole kingside.
= The bishop goes by e8 to h5 and suddenly becomes good.
= Attack with g5 and Rf6 to h6. Their king is your goal.
# The Leningrad | f5 with a bishop on g7 | d4 f5
c4
Nf6
g3
g6 A mix of the Dutch and the King’s Indian.
Bg2
Bg7
Nf3
O-O
O-O
d6
Nc3
Qe8 A clever move. The queen supports e5 and may go to h5 or f7.
d5 They stop e5.
Na6 The knight goes to c5.
Rb1
c5 Stop b4 and take space.
dxc6
bxc6 Now your centre pawns are ready to roll.
= Your dream is e5, with pawns side by side on e5 and f5.
= The knight on a6 goes to c7 or c5.
= Watch the pawn on c6 and the long diagonal. Protect them with Bd7.
# The Staunton Gambit | 2.e4, a pawn for a fast attack | d4 f5
e4 They give a pawn to open your king.
fxe4 Take it.
Nc3
Nf6
Bg5 They want to remove the defender of e4.
Nc6 Develop and attack d4 instead of clinging to the pawn.
- d5 (Bxf6 exf6 Qh5+) Holding on too tightly. The check hurts.
d5
Ne5
Qd4
Nf7 Attack the bishop.
Bxf6
exf6 Your pawns look strange, but your king is safe and the e-file is closed.
Nxe4
Be7
O-O-O
O-O
= They won the pawn back, but you have the two bishops.
= Push f5 to chase the knight and open the bishop on e7.
= Then d6, and your pieces find good squares.
`);

  add({ id: 'b-gambits', side: 'b', group: 'd4', lv: 2, name: 'Benko and Budapest', key: 'd4 Nf6 c4 c5 d5 b5', tag: 'Two gambits against 1.d4 with easy plans.', style: 'Gambit',
    story: 'The Benko gives a pawn for pressure that lasts until the endgame. The Budapest gives one for quick threats, and you usually win it back. Both take White out of quiet waters.',
    plans: ['Benko: rooks on a8 and b8, bishop on g7', 'Budapest: win back e5 and swing a rook to h6'], theirs: ['Keeping the extra pawn', 'Pushing e5 in the Benko'] }, `
# The Benko Gambit | A pawn for two open files
d4
Nf6
c4
c5 Hit d4 at once.
d5 They take space.
+ Nf3 (cxd4 Nxd4 e5 Nb5 d5) They keep it open. Strike with e5.
b5 The gambit. You attack the base of their pawns.
cxb5
+ Nf3 (b4 a3 g6) They decline. Push on and gain space.
a6 Open the files.
bxa6
+ b6 (Qxb6 Nc3 g6) They give it back to keep the files closed. You have an easy game.
g6 Get ready first. You can take on a6 later.
Nc3
Bxa6 Look at f1. If they play e4, they lose the right to castle.
e4
Bxf1
Kxf1
d6
Nf3
Bg7
g3 They have to walk the king to g2 by hand.
O-O
Kg2
Nbd7 Next come Qa5 and the rooks to b8.
= Your rooks belong on a8 and b8. They press on a2 and b2 all game long.
= Trade queens! This is a rare gambit where the endgame is good for the side with less pawns.
= The knight goes to e8 and c7, or by g4 to e5. The bishop on g7 does the rest.
# The Budapest | 2…e5 | d4 Nf6 c4
e5 A surprise on move two.
dxe5
+ d5 (Bc5 Nc3 d6) They push past. You get a free and easy game.
Ng4 The knight comes for e5.
Bf4 They protect it.
+ e4 (Nxe5 f4 Nec6) They give it back for a big centre. Attack it with Bc5 and d6.
+ Nf3 (Bc5 e3 Nc6 Be2 Ncxe5) Hit f2 first. Then you win the pawn back.
Nc6
Nf3
Bb4+ Development with check.
Nbd2
+ Nc3 (Bxc3+ bxc3 Qe7) They keep the pawn, but look at those doubled pawns.
Qe7 Third attacker on e5.
e3
- a3 (Ngxe5 axb4 Nd3#) If they get greedy, it is mate. The pawn on e2 is pinned, and the king has no square.
Ngxe5 The pawn is back.
Nxe5
Nxe5
Be2
O-O
O-O
Bxd2 Trade before they win the bishop with a3 and c5.
Qxd2
d6
= You have a rock on e5. They have two bishops and more space.
= A typical plan is a5, Ra6 and then swing the rook to g6 or h6.
= Play b6 and Bb7 (or Bf5) and look at e4.
`);

  add({ id: 'b-flank', side: 'b', group: 'd4', lv: 1, name: 'English, Réti and odd starts', key: 'c4 e5', tag: 'A calm answer to every other first move.', style: 'Toolbox',
    story: 'What if they start with neither e4 nor d4? Then you usually get the centre for free. Take it, develop, castle. Here is a clean setup against each of them.',
    plans: ['Take the centre with e5 or d5', 'Develop normally, do not hunt for a refutation', 'Castle and then use your space'], theirs: ['Attacking your centre from the side', 'Long diagonals'] }, `
# Against the English | 1.c4 e5
c4
e5 Take the centre. You play a Sicilian with White’s pieces, only one move behind.
Nc3
Nf6
Nf3
Nc6
g3
Bb4 The most active square. You are ready to trade on c3.
+ d5 (cxd5 Nxd5 Bg2 Nb6) Open the game like a Sicilian. Also good.
Bg2
+ Nd5 (Bc5 Bg2 d6 O-O O-O) They jump in. Step back and carry on.
O-O
O-O
e4 Gain space and chase the knight.
Ng5
Bxc3 Trade, so e4 stays strong.
bxc3
Re8 Protect e4.
f3 They break it.
exf3
Nxf3
d5 And you take the centre.
= Their pawns on the queenside are doubled. Attack c4.
= Your knight can go to e4 and take a strong square.
= Bring out the bishop to g4 or f5 and use the e-file.
# Against the Réti | 1.Nf3 and g3
Nf3
d5 If they do not take the centre, you do.
g3
+ c4 (e6 g3 Nf6 Bg2 Be7) The Réti proper. Hold d5 and develop.
+ d4 Then it is a normal queen’s pawn game. Use your other courses.
Nf6
Bg2
c6 A wall against the bishop on g2.
O-O
Bg4 The bishop is out before e6.
d3
Nbd7 Prepare e5.
Nbd2
e5 A full centre. What more could you want?
e4 They strike.
dxe4
dxe4
Be7
h3
Bxf3
Qxf3
O-O
= Your position has no weak points. The knight goes to c5 and e6, looking at d4.
= Take the d-file with a rook.
= Push a5 to hold back their queenside.
# Against 1.b3 | The sleepy bishop on b2
b3 They aim at e5 from far away.
e5 Give the bishop something to look at. Your centre is worth it.
Bb2
Nc6 Protect it.
e3
Nf6
Bb5 They attack the defender.
Bd6 It looks clumsy, but it is best. You hold e5 with pieces.
Na3
Na5 Trade the bishop that annoys you.
Be2
a6
c4
O-O
= Later play Re8, Bf8 and d6 (or d5). Your pieces untangle quickly.
= They gave up time with their knight on a3. Use your space in the centre.
= e4 can shut out the bishop on b2.
# Against 1.f4 | The Bird, and a sharp surprise
f4 They want control over e5. They also weaken their king.
d5 The simple answer. Take the centre.
+ e5 (fxe5 d6 exd6 Bxd6) From’s Gambit. You give a pawn and threaten a quick mate with Qh4. Fun, and risky.
Nf3
g6 Your bishop will look straight through their centre.
e3
Bg7
d4
+ Be2 (Nf6 O-O O-O d3 c5) The classical setup. Take space with c5 and Nc6.
Nf6
Bd3
O-O
O-O
b6 Trade their good bishop with Ba6.
Qe2
c5
c3
a5 Now Ba6 is really coming.
= They play a Stonewall with colours reversed. The hole on e4 is yours.
= Put a knight on e4 and break with f6 if their knight sits on e5.
= Trade the light bishops and their attack loses its teeth.
`);

  /* ================================================================== TRAPS ================================================================== */
  add({ id: 'traps-w', side: 'w', group: 'trap', lv: 1, name: 'Traps to set as White', key: 'e4 e5 Nf3 d6 Bc4 Bg4 Nc3 g6 Nxe5', tag: 'Five famous wins, and why they work.', style: 'Traps',
    story: 'A trap is worth learning when the moves that set it are good moves anyway. All of these come from healthy openings, so you lose nothing if your opponent sees it coming.',
    plans: ['Only set a trap with a move you would play anyway', 'Look for kings without squares', 'Count the escape squares'], theirs: ['Seeing it. Then simply play on'] }, `
# Légal’s mate | Give the queen, win the game
e4
e5
Nf3
d6 They protect with a pawn. Solid, but it leaves them behind in development.
Bc4
Bg4 They pin your knight. But is it really pinned?
Nc3 Bring out another piece and wait.
g6 A slow move, and the trap is ready. Moves like h6 allow the same idea.
Nxe5 The queen is only protected by your nerves. Leave her!
Bxd1 They grab her. After dxe5 instead you take the bishop on g4 and are a pawn up.
+ dxe5 (Qxg4) The best they have. You win a pawn and keep a great position.
Bxf7+
Ke7
Nd5# Three small pieces give mate. The queen is not needed.
= It works when three things are true: the bishop looks at f7, both knights are out, and their pinning bishop is not protected.
= Check first: if they have a knight on c6, it can take on e5 and the trick fails.
# The smothered king | Mate in six against the Caro-Kann
e4
c6
d4
d5
Nc3
dxe4
Nxe4
Nd7 They want to play Ngf6 and trade knights. Perfectly normal.
Qe2 A strange move that blocks your own bishop. It has one single idea.
Ngf6 The automatic move, and it loses at once.
+ e6 (Nf3 Ngf6 Nxf6+) The careful move. Then just develop. You lost very little.
Nd6# Checkmate. The pawn on e7 is pinned by your queen, and the king is buried under his own pieces.
= Every smothered mate has the same picture: a knight gives check and the king’s own pieces take away all his squares.
= Look for it whenever a king has not moved and is surrounded.
# The copycat | Why Black cannot mirror you forever
e4
e5
Nf3
Nf6 They attack instead of defending.
Nxe5
Nxe4 Copying one move too long.
+ d6 (Nf3 Nxe4 d4) The right order. They chase your knight first.
Qe2 Attack the knight. It seems they can just move it.
Nf6 They do.
+ Qe7 (Qxe4 d6 d4) The best way out. You still win a pawn.
Nc6+ A discovered check. Your queen checks and your knight attacks theirs.
Qe7
Nxe7 The queen is gone.
= A discovered check is the strongest weapon on the board. The piece that moves can do anything it likes.
= So always look at a queen or rook standing opposite the king, with a single piece in between.
# The Halosar trap | A mate by the rook’s long arm
d4
d5
e4 The Blackmar-Diemer Gambit.
dxe4
Nc3
Nf6
f3
exf3
Qxf3 You take back with the queen and leave d4 to its fate.
Qxd4 Greedy.
Be3 Win time.
Qb4 She attacks b2.
O-O-O The rook lands on the open d-file. Watch what it sees.
Bg4 It looks great for them: the bishop attacks your queen and your rook.
+ c6 (h3 e6 g4) The careful move. It takes b5 from your knight.
Nb5 You ignore it. The threat is mate on c7.
Bxf3 They take the queen.
+ e5 (Nxc7+ Ke7 Qxb7) They make room for the king. You attack with everything.
Nxc7# Your rook covers d7 and d8 from far away. Mate.
= The rook on d1 is the hero. It took two squares away from the king without moving.
= Open files and kings in the middle do not go together. Remember that for your own king too.
# The Rubinstein trap | Two grandmasters fell for it
d4
d5
Nf3
Nf6
c4
e6
Bg5
Nbd7
e3
Be7
Nc3
O-O
Rc1 A normal move, and the first part of the trap. The rook looks down the c-file.
Re8
Qc2
a6
cxd5
exd5
Bd3
c6
O-O
Ne4 They jump into the centre.
Bf4 Step back. Now your bishop looks at c7.
f5 They support the knight, and it costs them the queen or a pawn.
Nxd5 Take! The pawn on c6 is not free to take back.
cxd5
Bc7 The queen has no square left.
= The queen on d8 was surrounded by her own pieces. That happens more often than you think.
= If they do not take on d5, you have simply won a pawn.
`);

  add({ id: 'traps-b', side: 'b', group: 'trap', lv: 1, name: 'Traps to set as Black', key: 'd4 d5 c4 e6 Nc3 Nf6 Bg5 Nbd7 cxd5 exd5 Nxd5 Nxd5 Bxd8 Bb4+', tag: 'Eight ways to win early with Black.', style: 'Traps',
    story: 'Some of these are perfectly sound and some are pure mischief. Each lesson tells you which is which, and what happens when White does not fall for it. Know them from both sides: you will meet them too.',
    plans: ['Sound traps: Elephant, Noah’s Ark, Lasker, Kieninger, Siberian', 'Tricky ones for quick games: Shilling, Fishing Pole, Englund'], theirs: ['Taking something that looks free'] }, `
# The Elephant trap | A pinned knight that is not pinned
d4
d5
c4
e6
Nc3
Nf6
Bg5 They pin your knight to the queen.
Nbd7 You leave d5 with one defender less. It looks like a mistake.
cxd5
exd5
Nxd5 They think your knight on f6 cannot move. It wins a pawn, right?
+ e3 (Be7 Bd3 O-O) If they do not bite, you have a normal, healthy game.
Nxd5 It can move.
Bxd8 They win your queen.
Bb4+ And you win theirs. There is only one way to block.
Qd2
Bxd2+
Kxd2
Kxd8 Count: you are a whole piece up.
= A pin to the queen is not a wall. If the check behind it is strong enough, the pinned piece may go.
= This trap costs you nothing. The moves before it are good moves.
# Noah’s Ark | A bishop caught by pawns
e4
e5
Nf3
Nc6
Bb5
a6
Ba4
d6
d4 They open the centre a little too soon.
+ c3 (Bd7 d4 Nf6) The careful move gives the bishop a way out. Then there is no trap.
b5
Bb3
Nxd4 Start the trades.
Nxd4
exd4
Qxd4 The mistake. The queen takes and gets chased.
+ c3 (dxc3 Nxc3 Nf6) The right idea for them. They give a pawn for quick development.
c5 Gain time on the queen.
Qd5 She threatens mate on f7 and your rook.
Be6 You cover both.
Qc6+
Bd7
Qd5
c4 The ark is closed. The bishop on b3 has nowhere to go.
= Pawns can catch a bishop when it runs out of diagonals. The pattern is always the same: a6, b5, c5, c4.
= Remember it when you play the Ruy Lopez as White. Keep the square c2 free.
# Lasker’s trap | The pawn that became a knight
d4
d5
c4
e5 The Albin Countergambit.
dxe5
d4 The pawn gets in their way.
e3 A natural reply, and a bad one.
+ Nf3 (Nc6 g3 Bg4) The correct move. You still have active play for the pawn.
Bb4+
Bd2
dxe3 Leave the bishop. The pawn runs.
Bxb4 They take it.
+ fxe3 (Qh4+ g3 Qe4) The lesser evil. Your queen forks the king’s rook and e3.
exf2+
Ke2 The king cannot take: your queen would take theirs.
fxg1=N+ Not a queen! The knight gives check, and that wins time.
Ke1
+ Rxg1 (Bg4+) A bishop check wins the queen.
Qh4+
Kd2
Nc6
= A knight can do what a queen cannot. When a pawn reaches the end, always look at the knight too.
= Emanuel Lasker, world champion for 27 years, showed this one.
# The Siberian trap | The end of the Smith-Morra
e4
c5
d4
cxd4
c3
dxc3
Nxc3
Nc6
Nf3
e6
Bc4
Qc7 A healthy move. The queen looks at c4 and h2.
O-O
Nf6
Qe2 The normal plan in this gambit, and it is a mistake here.
+ Nb5 (Qb8 e5 a6) The right answer. Now you need care: push a6 and hit back.
Ng4 Your queen and knight look at h2.
h3 They chase the knight.
Nd4 The hammer. You attack the queen and the knight on f3, the only defender of h2.
Nxd4
Qh2# Mate. The knight on g4 supports the queen.
= The idea is called removing the defender. One piece guards the key square, so attack that piece.
= It also works when they take on g4: you take on e2 with check.
# Kieninger’s trap | Smothered in the Budapest
d4
Nf6
c4
e5
dxe5
Ng4
Bf4
Nc6
Nf3
Bb4+
Nbd2
Qe7
a3 They want to win your bishop. It looks strong.
+ e3 (Ngxe5 Nxe5 Nxe5 Be2) The correct move. You have your pawn back and a normal game.
Ngxe5 You leave the bishop.
axb4 Greedy.
+ Nxe5 (Nxe5 e3 Bxd2+ Qxd2 d6) If they see it, you just have a fine game.
Nd3# The pawn on e2 is pinned by your queen. The king has no square. Mate on move eight.
= The same picture as in the Caro-Kann trap: a knight, a queen behind it, and a king locked in by his own pieces.
= The Budapest is a real opening, so you can play for this in every game.
# The Shilling trap | Blackburne’s mischief
e4
e5
Nf3
Nc6
Bc4
Nd4 A bad move that sets a wicked trap. Use it in quick games only.
Nxe5 It looks free.
+ Nxd4 (exd4 O-O d6) The right answer. White stands better, so do not try this against strong players.
+ c3 (Nxf3+ Qxf3 Nf6) Also good for them.
Qg5 A double attack: the knight on e5 and the pawn on g2.
Nxf7 They fork your queen and rook.
+ Bxf7+ (Kd8 O-O Qxe5 c3) Their best chance: castle and give a piece for some pawns.
Qxg2 You do not care.
Rf1
Qxe4+
Be2
Nf3# Another smothered mate.
= A free pawn in the opening is always worth a second look. What does it open?
= If White answers with Nxd4, you are a little worse. That is the price of the joke.
# The Fishing Pole | Bait on g4
e4
e5
Nf3
Nc6
Bb5
Nf6
O-O
Ng4 It breaks the rules, but there is a hook in it.
h3 They chase the knight.
+ d4 (exd4 Nxd4) The sober answer. They open the centre and stand better.
h5 You offer it.
hxg4 They bite.
+ d3 (a6 Ba4 Bc5) They leave it alone, which is wise. Keep the knight there and bring more pieces.
hxg4 The h-file is open, and your rook stands on it.
Ne1
Qh4 Threatening mate on h1 or h2.
f3 They make room for the king.
g3 And you close the door. Mate on h1 cannot be stopped.
= An open h-file, a queen on h4 and a pawn on g3: remember this picture, it wins many games.
= Against a calm opponent it is not a good opening. Use it for fun.
# The Englund trap | Mate on move eight
d4
e5 Not a sound gambit, but a tricky one.
dxe5
Nc6
Nf3
Qe7 Attack e5.
Bf4 A natural move, and the start of their trouble.
+ Nc3 (Nxe5 Nxe5 Qxe5 e4) Simple and strong. White is clearly better.
Qb4+ Check and a double attack: b2 and f4.
Bd2
Qxb2
Bc3 They attack your queen. It is the losing move.
+ Nc3 (Bb4 Rb1 Qa3) The right defence. Then White is better.
Bb4 Pin the bishop!
Qd2
Bxc3
Qxc3
Qc1# Checkmate.
= Look at the squares c1 and d1. When the queen leaves the back row, the king is alone.
= If you play the London as White: never answer this with Bf4 and Bc3.
`);
})();
