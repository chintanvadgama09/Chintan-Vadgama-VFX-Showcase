# ♞ Chess Arena

A 2D chess game for the browser. Play a friend on the same Wi-Fi or anywhere on the internet, or pass one device back and forth.
It is all static files (HTML/CSS/JS), so it runs on GitHub Pages with no build step and no server.

## Play modes

| Mode | How it works |
|---|---|
| **Play the computer** | Built-in chess engine (alpha-beta search, runs in a background Web Worker). 5 levels: Rookie, Casual, Club, Expert, Master. Also powers the **Hint** button. |
| **Pass & Play** | Two players on one device. Undo and optional auto-flip are available. |
| **Host / Join (room code)** | The host gets a 5-letter code and a share link. The friend types the code or opens the link. Works on the same Wi-Fi or across different networks. Moves go **directly device-to-device** over WebRTC when the networks allow it. When they do not (mobile data, strict routers), the game switches to an **encrypted relay** through two free public MQTT brokers (EMQX and HiveMQ, no account needed). |
| **Offline pairing** | No internet or broker. The host copies a code to the friend, and the friend sends a reply code back. Both devices must be on the same network. |

If a connection drops, both sides reconnect by themselves and the game carries on. After a refresh, the game comes back on its own. After closing the page or leaving by mistake, either player (host or guest) can use **Rejoin** in the menu on the same device for up to 6 hours. The guest can also type the room code again on any device.

## Features
- Full chess rules: castling, en passant, promotion picker, check, checkmate, stalemate, 50-move rule, threefold repetition, insufficient material. The move generator passes the standard perft test positions.
- Original vector pieces with drag & drop or tap-to-move, and legal-move hints.
- Animations: moves are animated frame by frame with directional motion blur, stretch, afterimages and speed lines. Knights and castling rooks jump in an arc, and pieces squash when they land with a ripple on the square. Captured pieces get knocked off the board after a brief hit-stop. The king wiggles when in check, and the mating move plays in slow motion with a camera punch, a toppling king and confetti. Dragged pieces swing like they're being held from the top.
- Timer for every mode: 1, 3, 5, 10 or 30 minutes each, plus 3 min +2s and 15 min +10s. Each side's first move is free. Online, the clocks pause while someone is disconnected.
- Look back through the moves with the arrows, the ← → keys or by clicking a move. Only you see it, and the game is not changed.
- Leaving a game in progress asks for confirmation, including closing the tab and the phone's back button.
- The move highlight defaults to 10% strength, adjustable in Settings.
- Sound effects made with WebAudio (no audio files).
- Online extras: emoji reactions, draw offers, resign, and rematch with colours swapped.
- 6 board themes, 3 animation speeds, a reduced-effects mode, and a layout that works on phones.

## Hosting on GitHub Pages
The game lives in the `Chess/` folder of this site, so once it's pushed it is served at `https://<your-site>/Chess/`.
For a standalone repo, copy the folder's contents to the repo root and enable **Settings → Pages → Deploy from branch**.

## Run locally
Double-click `index.html`, or serve the folder:
```
python -m http.server 8000
```
To play online or over LAN, open the hosted GitHub Pages URL on both devices. After changing any JS or CSS, raise the `?v=` number in `index.html` so browsers do not keep using old files. Opening `localhost` on the other device won't work.
