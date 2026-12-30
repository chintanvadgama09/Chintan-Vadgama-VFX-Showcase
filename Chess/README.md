# ♞ Chess Arena

A chess game for the browser, with a clean 2D board and a silly 3D one. Play a friend on the same Wi-Fi or anywhere on the internet, or pass one device back and forth.
It is all static files (HTML/CSS/JS), so it runs on GitHub Pages with no build step and no server.

## Play modes

| Mode | How it works |
|---|---|
| **Play the computer** | Built-in chess engine (alpha-beta search, runs in a background Web Worker). Eight characters, from Pip (250) to Rex (2150), each with its own rating, openings, habits, weak spot and lines. Also powers the **Hint** button, the game review and the puzzles. |
| **Pass & Play** | Two players on one device. Undo and optional auto-flip are available. |
| **Host / Join (room code)** | The host gets a 5-letter code and a share link. The friend types the code or opens the link. Works on the same Wi-Fi or across different networks. Moves go **directly device-to-device** over WebRTC when the networks allow it. When they do not (mobile data, strict routers), the game switches to an **encrypted relay** through two free public MQTT brokers (EMQX and HiveMQ, no account needed). |
| **Offline pairing** | No internet or broker. The host copies a code to the friend, and the friend sends a reply code back. Both devices must be on the same network. |

If a connection drops, both sides reconnect by themselves and the game carries on. After a refresh, the game comes back on its own. After closing the page or leaving by mistake, either player (host or guest) can use **Rejoin** in the menu on the same device for up to 6 hours. The guest can also type the room code again on any device.

## Characters, review and puzzles
- **Characters** (`faces.js`): your opponent stands beside the board on wide screens, follows your mouse with its eyes and reacts to the game. Under **You** in the menu you build your own face from six pieces, nine colours and five things to wear. Friends online see it.
- **How the computer players differ** (`BOTS` in `faces.js`, openings and lines in `bots.js`): each has a search depth, a chance to slip, things it likes (checks, castling, trades, bishops on long diagonals...) and something it tends to miss. The choice is made in `choose()` in `engine.js`. The ratings are estimates: the order and the size of the steps were measured by letting neighbours play each other, not against people.
- **Game review** (`review.js`): after each game the engine checks every move and gives both sides an accuracy score, a graph of who was better, and marks from brilliant to blunder. Step through it with the arrows; a green arrow shows the better move. The same screen names the opening, makes a picture to share and copies the moves as PGN. The engine is a small one, so treat the marks as a good hint and not as the last word.
- **Puzzles** (`puzzles.js`): 168 positions with one winning move, found by letting this engine play itself. A new one every day (the same for everybody), a path from easy to hard, and **Rush**: as many as you can in 3 minutes with 3 mistakes.
- **Profile** (`me.js`): wins, streaks, 19 badges and your last 12 games, each of which you can review again. It is kept in this browser only.

## Hidden room
There is a door in here that no menu mentions. It only hides things: the code is public, so do not treat it as security. Behind it is a teacher for openings.

- `openings.js`, `openings2.js`: 35 courses with 132 lines for White and Black. How they are written down is explained at the top of `openings.js`, so a new line is a few lines of text.
- `coach.js`: says in words what any move does, what is wrong with it, what the other side threatens and what to aim for. It also asks the engine for the best few moves.
- `academy.js`: lessons move by move, practice from memory (lines come back after 1, 3, 7, 16 and 35 days), games with the teacher and a free board. What you have learned is kept in this browser only.

## On the board
- **Plan a move** while the other side is thinking. It is played as soon as it is your turn, if it is still possible. Tap the board to cancel it.
- **Right-click and drag** to draw arrows, right-click a square to circle it (2D).
- **Back and Forward** buttons under the moves, with jump to the start, play by itself and jump to the end. Looking back never changes the game.
- **Play from here** appears while you look back: carry on against any character from that position. Such a game is practice and does not count for your stats.
- **Evaluation bar** beside the board (above it on phones): the light part is White's share. It can be turned off in Settings.
- **Mistake warning** against the computer: if your move gives a lot away, the game says so before the computer answers, shows the answer and offers to take the move back. It can be turned off in Settings.
- **Threats** marks your pieces that can be won right now and what attacks them.
- During an online game the bar, the threats and Play from here are not available, so nobody gets help. They come back when the game is over.
- Keys: ← → step through the moves, Home / End jump, Space plays them by itself, T threats, F flip, V 2D / 3D, C chat, H hint, Esc back.
- A game against the computer or on one screen is saved. **Continue** in the menu brings it back after a refresh or after leaving.

## Install it
Opened over https, the game can be installed like an app: **Install** in the menu (Chrome, Edge, Android), or Share → Add to Home Screen (iPhone, iPad). After that it also opens without internet (`sw.js`). 3D works offline once it has been opened online.

## 3D mode
Switch any time with the **2D / 3D** buttons next to the game status, or press **V**. It only changes your own screen, so one player can use 3D while the other plays in 2D.

- Every piece has a face: they watch the action, blink, get nervous when you could take them, gossip, sneeze, and fall asleep if nobody moves for a while.
- Each piece moves its own way: pawns hop, knights somersault, bishops ice-skate, rooks drive like trucks, queens pirouette and kings waddle.
- 12 capture gags. Pawn: bonk into the sky. Knight: pancake. Bishop: one clean slice (they are fruit inside). Rook: turns into a cannon. Queen: laser eyes. King: slaps the victim into the camera. Any piece: trapdoor, UFO, 1000 kg weight, boxing glove, rocket, balloon. The gag is picked from the move itself, so two players in 3D see the same one.
- Special scenes for castling, promotion, check, checkmate, resigning, running out of time and draws.
- Drag an empty part of the board to turn the camera, pinch or scroll to zoom, **Reset view** to go back.
- Settings: Toy, Wood, Metal or Jelly pieces, faces on/off, silly moves on/off, moving camera on/off. "Reduce effects" gives short, plain animations.
- A new move never waits for an animation: the current one is fast-forwarded. With a timer running, gags are also shorter.

The models (`models3d.js`), board (`view3d.js`) and gags (`gags3d.js`) are all code, with no model files. Drawing uses [Three.js](https://threejs.org) r160 (free, MIT licence), loaded from a public CDN the first time 3D is opened and checked against a fixed fingerprint. 2D does not need it.

## Chat and reactions
Both work in every mode: against the computer, pass & play, offline pairing and online.

- Open chat with the **Chat** tab or button, or press **C**. There are ready-made phrases for quick replies. While chat is closed, messages show up as speech bubbles on the board.
- The computer answers messages and reactions and comments on the game. Its lines are written in advance (`banter.js`), so there is no AI service and it works offline. Turn it off in Settings with **Computer chats back**.
- In pass & play, the side to move is the one talking. Tap the king next to the message box to switch.
- 24 reactions, each with its own animation and sound. In 2D they play over the board (`react2d.js`). In 3D the pieces act them out (`gags3d.js`): sunglasses, party hats, clown noses, a flying tomato, the whole army fainting.
- The six reactions in the quick row are the last ones you used.

## Features
- Full chess rules: castling, en passant, promotion picker, check, checkmate, stalemate, 50-move rule, threefold repetition, insufficient material. The move generator passes the standard perft test positions.
- Original vector pieces (`pieces.js`): one outline around the whole piece, a flat colour and one soft shade. Drag & drop or tap-to-move, with legal-move hints.
- Animations: moves are animated frame by frame with directional motion blur, stretch, afterimages and speed lines. Knights and castling rooks jump in an arc, and pieces squash when they land with a ripple on the square. Captured pieces get knocked off the board after a brief hit-stop. The king wiggles when in check, and the mating move plays in slow motion with a camera punch, a toppling king and confetti. Dragged pieces swing like they're being held from the top.
- Timer for every mode: 1, 3, 5, 10 or 30 minutes each, plus 3 min +2s and 15 min +10s. Each side's first move is free. Online, the clocks pause while someone is disconnected.
- Look back through the moves with the arrows, the ← → keys or by clicking a move. Only you see it, and the game is not changed.
- Leaving a game in progress asks for confirmation, including closing the tab and the phone's back button.
- The move highlight defaults to 10% strength, adjustable in Settings.
- Sound effects made with WebAudio (no audio files).
- Online extras: draw offers, resign, and rematch with colours swapped.
- 10 boards, 5 piece sets (2D), 3 animation speeds, a reduced-effects mode, and dark mode.
- On phones and tablets everything fits on one screen without scrolling, upright or sideways. Extra buttons are under **More**, and chat slides in over the board.

## Hosting on GitHub Pages
The game lives in the `Chess/` folder of this site, so once it's pushed it is served at `https://<your-site>/Chess/`.
For a standalone repo, copy the folder's contents to the repo root and enable **Settings → Pages → Deploy from branch**.

## Run locally
Double-click `index.html`, or serve the folder:
```
python -m http.server 8000
```
To play online or over LAN, open the hosted GitHub Pages URL on both devices. After changing any JS or CSS, raise the `?v=` number in `index.html` so browsers do not keep using old files. Opening `localhost` on the other device won't work.
