# Beam for Windows

Beam as an app: the same rooms, links, chat, voices and drawings as the website, plus an overlay that only you see while you share.

**Installer:** `dist/Beam-Setup-1.0.0.exe`. Windows shows "unknown publisher" the first time, because the app isn't signed: choose **More info → Run anyway**.

## While you share

| Do this | To get |
|---|---|
| Hold **Alt + right mouse button**, flick, let go | Reaction wheel. Scroll for more pages, left-click to send several |
| **Alt + C** | Chat over your game or movie. Enter sends, Esc closes and puts you back where you were |
| **Alt + M** | Mic on or off |
| **Alt + Shift + D** | Draw on your own screen. Viewers see it too |
| **Alt + Shift + P** | Pause: hides your screen from viewers at once |

Change any of these in the **Overlay** card, and set the side, size, names and effects of reactions there too. Beam takes these shortcuts only while you share or someone is in your room.

Viewers never see the overlay, the chat or the wheel: Windows leaves those windows out of every screen capture. Your own screenshots and recordings leave them out too.

## Good to know

- The app has its **own invite link**, different from the one in your browser. It stays the same from then on.
- Viewers can use the app or the website. **The website has to be the same version as the app**, so publish `EXP/Beam` before you send links to people who watch in a browser.
- **Relay:** the login is not in the app. Copy your private setup link, then press **Paste setup link** in the connection settings. Once is enough.
- Games in *exclusive* full screen can't show any overlay. Use *borderless* in the game's settings.
- The mouse wheel can't open over programs that run as administrator. Windows blocks that.

## Build it

```
npm install
npm run web       copies Beam's page from EXP/Beam (a fixed list of files, never private/)
npm run helper    builds the mouse helper (needs Rust)
npm start         runs it
npm run dist      makes the installer in dist/
```

After a change in `EXP/Beam`, run `npm run web` and `npm run dist` again.

- `src/main.js`: windows, capture, shortcuts, tray
- `src/ui/`: the overlay, the quick chat and the additions to Beam's page
- `helper/main.rs`: the reaction wheel's mouse button. It looks at the mouse only, and only while you share or someone is in your room
