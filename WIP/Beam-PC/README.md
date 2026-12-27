# Beam for Windows

Beam as an app: the same rooms, links, chat, voices and drawings as the website, plus an overlay that only you see while you share.

**Installer:** `dist/Beam-Setup-1.5.0.exe`. Windows shows "unknown publisher" the first time, because the app isn't signed: choose **More info → Run anyway**.

**Updating:** close Beam first (also from its icon next to the clock), then run the new installer. It replaces the old version and keeps your settings and your invite link.

## While you share

| Do this | To get |
|---|---|
| Hold **Alt + right mouse button**, flick, let go | Reaction wheel. Scroll for more pages, left-click to send several |
| **Alt + C** | Chat over your game or movie. Enter sends, Esc closes and puts you back where you were |
| **Alt + M** | Mic on or off |
| **Alt + Shift + D** | Draw on your own screen. Viewers see it too |
| **Alt + Shift + P** | Pause: hides your screen from viewers at once |

Change any of these under **Settings → Shortcuts**. The side, size, names and effects of reactions are under **Settings → Overlay**. With Beam itself in front, **Draw** draws on the preview and **Chat** jumps to the chat at the side. Beam takes these shortcuts only while you share or someone is in your room.

Viewers never see the overlay, the chat or the wheel: Windows leaves those windows out of every screen capture. Your own screenshots and recordings leave them out too.

## Several screens at once

Open **Watch someone** and press the screen button at the top right to share your own screen while you watch. The overlay and the shortcuts then work for your screen, just as when you host. When others share in your room, small pictures of their screens appear above the preview: click one to watch it.

## Good to know

- The app has its **own invite link**, different from the one in your browser. It stays the same from then on.
- Viewers can use the app or the website. **The website has to be the same version as the app**, so publish `EXP/Beam` before you send links to people who watch in a browser.
- **Relay:** the login is not in the app. Copy your private setup link, then press **Paste setup link** under **Settings → Connection**. Once is enough.
- Games in *exclusive* full screen can't show any overlay. Use *borderless* in the game's settings.
- **Mic and speaker:** the small arrow next to the mic button lists them. If Windows' default microphone isn't a real one, like "Stereo Mix", Beam picks a real one and tells you.
- **When someone joins,** a big notice and a soft sound tell you, also over your game or movie. Only you see it.
- **Auto close:** the clock at the top. Pick 10 minutes, 30 minutes, 1 hour or your own time. When it runs out, sharing stops, everyone is disconnected and Beam closes. While you watch, it's behind the ✨ button and closes only that window.
- **Ticks, reactions and replies** work in the **Alt + C** chat too. Point at a message for the two small buttons. A message that pops up over your game counts as seen after a moment, so the tick turns green for whoever wrote it.
- **Sounds:** the message tone, the reaction sounds and the welcome sound have their own switches under **Settings → Sounds**. Viewers never hear yours: Windows leaves Beam's own sound out of what you share.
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
