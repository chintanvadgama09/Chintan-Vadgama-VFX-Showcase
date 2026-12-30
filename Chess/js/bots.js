/* How each computer opponent opens a game and talks while playing. Who they are and how strong they play is in faces.js,
   how a character changes the choice of a move is in engine.js (`like`, `slip`, `blind`).
   An opening line is plain moves. As long as the game follows one, the next move of that line is played without thinking. */
(function () {
  'use strict';
  const MAIN = ['e4 e5 Nf3 Nc6 Bb5 a6 Ba4 Nf6 O-O Be7 Re1 b5 Bb3 d6 c3 O-O h3', 'e4 e5 Nf3 Nc6 Bc4 Bc5 c3 Nf6 d3 d6 O-O O-O', 'e4 e5 Nf3 Nf6 Nxe5 d6 Nf3 Nxe4 d4 d5 Bd3 Nc6',
    'e4 c6 d4 d5 Nc3 dxe4 Nxe4 Bf5 Ng3 Bg6 h4 h6', 'e4 e6 d4 d5 Nc3 Nf6 Bg5 Be7 e5 Nfd7 Bxe7 Qxe7', 'd4 d5 c4 e6 Nc3 Nf6 Bg5 Be7 e3 O-O Nf3 h6 Bh4 b6', 'd4 d5 c4 c6 Nf3 Nf6 Nc3 dxc4 a4 Bf5 e3 e6 Bxc4',
    'd4 Nf6 c4 e6 Nc3 Bb4 Qc2 O-O a3 Bxc3+ Qxc3', 'd4 Nf6 c4 e6 Nf3 d5 Nc3 Be7 Bf4 O-O e3', 'c4 e5 Nc3 Nf6 Nf3 Nc6 g3 d5 cxd5 Nxd5 Bg2', 'Nf3 d5 g3 Nf6 Bg2 e6 O-O Be7'];
  const SHARP = ['e4 c5 Nf3 d6 d4 cxd4 Nxd4 Nf6 Nc3 a6 Be2 e5 Nb3 Be7 O-O O-O', 'e4 c5 Nf3 Nc6 d4 cxd4 Nxd4 Nf6 Nc3 e5 Ndb5 d6 Bg5 a6 Na3 b5', 'd4 Nf6 c4 g6 Nc3 d5 cxd5 Nxd5 e4 Nxc3 bxc3 Bg7 Nf3 c5', 'd4 Nf6 c4 g6 Nc3 Bg7 e4 d6 Nf3 O-O Be2 e5 O-O Nc6'];
  const BOOK = {
    pip: { w: ['a4', 'h4', 'e3', 'a3', 'e4 e5 a4', 'h4 e5 a4'], b: ['e4 a6', 'e4 h5', 'd4 a5', 'd4 h6', 'e4 e5 Nf3 a5'] },
    biscuit: { w: ['Nf3 d5 Nc3 Nf6', 'Nc3 d5 e4', 'Nc3 e5 Nf3 Nc6', 'Nf3 Nf6 Nc3 d5'], b: ['e4 Nf6 e5 Nd5 d4 Nc6', 'e4 Nc6 d4 Nf6', 'e4 Nf6 Nc3 Nc6', 'd4 Nf6 c4 Nc6', 'd4 Nc6 Nf3 Nf6', 'c4 Nf6 Nc3 Nc6'] },
    olive: { w: ['g3 d5 Bg2 Nf6 b3 e6 Bb2', 'b3 e5 Bb2 Nc6 e3 d5 Bb5', 'g3 e5 Bg2 d5 b3 Nf6 Bb2', 'e4 e5 Bc4 Nf6 d3', 'e4 e5 Bc4 Nc6 Nf3', 'b3 d5 Bb2 Nf6 g3'], b: ['e4 g6 d4 Bg7 Nc3 b6', 'e4 b6 d4 Bb7 Nc3 e6', 'd4 g6 c4 Bg7 Nc3 b6', 'd4 b6 c4 Bb7 Nc3 e6', 'e4 b6 Nf3 Bb7', 'e4 e5 Nf3 Nc6 Bc4 Bc5'] },
    boulder: { w: ['d4 d5 Bf4 Nf6 e3 e6 Nf3 Bd6 Bg3 O-O Bd3', 'd4 Nf6 Bf4 e6 e3 d5 Nf3 c5 c3', 'd4 Nf6 Bf4 g6 e3 Bg7 Nf3 O-O Be2 d6 O-O', 'd4 e6 Bf4 d5 e3'], b: ['e4 c6 d4 d5 Nc3 dxe4 Nxe4 Nd7 Nf3 Ngf6', 'e4 c6 d4 d5 exd5 cxd5 Bd3 Nc6 c3 Nf6', 'e4 c6 d4 d5 e5 Bf5 Nf3 e6 Be2 c5', 'e4 c6 Nf3 d5 Nc3 dxe4 Nxe4', 'd4 d5 c4 c6 Nf3 Nf6 Nc3 e6 e3 Nbd7', 'd4 d5 Nf3 Nf6 c4 c6', 'd4 d5 Bf4 Nf6 e3 e6'] },
    dash: { w: ['e4 e5 Qh5 Nc6 Bc4 g6 Qf3 Nf6 Ne2', 'e4 e5 Nc3 Nf6 f4 d5 fxe5 Nxe4 Nf3', 'e4 e5 Nf3 Nc6 d4 exd4 Nxd4 Nf6 Nc3', 'e4 c5 d4 cxd4 c3 dxc3 Nxc3 Nc6 Nf3', 'e4 e6 d4 d5 e5 c5 Qg4', 'e4 c6 d4 d5 e5 Bf5 h4 h5'], b: ['e4 d5 exd5 Qxd5 Nc3 Qa5 d4 Nf6 Nf3 Bf5', 'e4 d5 e5 Bf5', 'd4 f5 c4 Nf6 Nc3 e6', 'd4 e5 dxe5 Nc6 Nf3 Qe7', 'c4 f5 Nc3 Nf6'] },
    marlow: { w: ['e4 e5 f4 exf4 Nf3 g5 h4 g4 Ne5', 'e4 e5 f4 d5 exd5 e4 d3', 'e4 e5 Nf3 Nc6 Bc4 Bc5 b4 Bxb4 c3 Ba5 d4', 'e4 c5 d4 cxd4 c3 dxc3 Nxc3 d6 Bc4', 'd4 d5 e4 dxe4 Nc3 Nf6 f3'], b: ['e4 e5 Nf3 Nf6 Nxe5 Nc6 Nxc6 dxc6 d3 Bc5', 'e4 e5 Nf3 Nc6 Bc4 Nd4', 'd4 Nf6 c4 e5 dxe5 Ng4 Nf3 Nc6', 'd4 d5 c4 e5 dxe5 d4 Nf3 Nc6', 'e4 e5 f4 exf4 Nf3 g5'] },
    vera: { w: MAIN.filter((l) => l[0] === 'd' || l[0] === 'c'), b: MAIN },
    rex: { w: [...MAIN, ...SHARP], b: [...MAIN, ...SHARP] },
  };
  const bare = (san) => san.replace(/[+#]/g, '');
  /** the next move of an opening this opponent knows, as a legal move, or null when the game has left the book */
  function open(id, g) {
    const set = BOOK[id]; if (!set || g.startFen !== Chess.START) return null;
    const h = g.history.map((m) => bare(m.san)), next = set[g.turn].map((l) => l.split(' ').map(bare)).filter((l) => l.length > h.length && h.every((m, i) => m === l[i])).map((l) => l[h.length]);
    if (!next.length) return null;
    const san = next[(Math.random() * next.length) | 0];
    return g.allLegal().find((m) => !m.promo && g._san(m) === san) || null;
  }

  // what they say when something happens. Anything not here comes from banter.js
  const SAY = {
    pip: { tookBig: ['Wait, I can KEEP this?', 'Mum! I got a big one!'], lostBig: ['Oh no. Was that important?', 'Hey! I just learned what that one does!'], check: ['Is that check? I think that’s check!'], checked: ['Eek! What do I do now?'], castle: ['I moved TWO pieces! Is that allowed?'] },
    biscuit: { tookBig: ['Yoink! Hoofed it.', 'Hop, hop, gone!'], lostBig: ['Neigh! That came from miles away!', 'I should look at the corners more.'], check: ['Giddy-up, king!', 'Boing! Check!'], checked: ['Whoa there!'] },
    olive: { tookBig: ['Slid right in there.', 'You were standing on my diagonal.'], lostBig: ['Straight down the file. Of course.', 'I never look forwards. Only sideways.'], check: ['Peekaboo, from the corner!'], checked: ['Ooh, that’s a straight one. I hate those.'] },
    boulder: { tookBig: ['Hmph. Rubble.', 'It ran into me. They always do.'], lostBig: ['A crack. Nothing more.', 'Hmph. I will remember this for a thousand years.'], check: ['Hmph. Check.'], checked: ['You knock. Nobody opens.'], castle: ['Walls up.'] },
    dash: { tookBig: ['Too slow!', 'Grabbed it at full speed!'], lostBig: ['Who needs that one anyway? Weight off!', 'Missed the brakes there.'], check: ['Beep beep! Check!', 'Coming through!'], checked: ['A speed bump. Cute.'], slow: ['Tick tock! I could have played nine games by now.'] },
    marlow: { tookBig: ['And the trap closes.', 'Chapter four: never take the free one.'], lostBig: ['A sacrifice, naturally. Probably.', 'Curious. That was not in the book.'], check: ['Check. Do take notes.'], checked: ['How very forward of you.'] },
    vera: { tookBig: ['Thank you, darling. I’ll look after it.', 'Oh, were you using that?'], lostBig: ['How rude. And how clever.', 'Keep it, darling. It clashed with my position.'], check: ['Check, darling. No rush.'], checked: ['Mind the dress.'] },
    rex: { tookBig: ['As calculated.', '…'], lostBig: ['Accounted for.', 'Interesting.'], check: ['Check.'], checked: ['Noted.'], slow: ['Take your time. It changes nothing.'], undo: ['I remember both versions.'], hint: ['Even that will not help.'] },
  };
  window.Bots = { open, say: (id, event) => { const l = SAY[id] && SAY[id][event]; return l ? l[(Math.random() * l.length) | 0] : null; }, BOOK };
})();
