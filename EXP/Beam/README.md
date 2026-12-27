# Beam: private screen sharing and voice chat with one link

Share your PC screen, a window or a browser tab with someone on their phone. The video goes **directly peer-to-peer** (WebRTC); no server ever sees it.

## Put it on GitHub Pages (2 minutes)

1. Create a new repo on GitHub, e.g. `beam`.
2. Upload **everything in this folder except `private/`** to the repo root: `index.html`, `style.css`, all the `.js` files, the `vendor/` and `worklets/` folders, and `.nojekyll`.
   `private/` holds your relay login. Git already skips it (see `.gitignore`), but the GitHub website doesn't, so never drag it in there.
3. Repo → **Settings → Pages** → Source: *Deploy from a branch* → Branch: `main` / `(root)` → Save.
4. After about a minute it's live at `https://<your-username>.github.io/beam/`.

It's pure static files with no build step. If you use your custom domain, put it in a subfolder or a subdomain the same way.

## How to use

**On your PC (Chrome or Edge recommended):**
1. Open your Beam URL. Copy the invite link (or press **WhatsApp**).
2. Click **Start sharing** and pick a tab, window or entire screen.
   - For sound, tick **“Share tab audio”** (tab) or **“Share system audio”** (entire screen) in the picker.
   - Sharing a *window* can't capture audio (browser limitation). Share the tab or the whole screen instead.
3. Pick a profile. You can change profiles, resolution, fps and bitrate **live while streaming**.

**On her phone:** open the link and tap **Join stream**. That's it. Turn the phone sideways or tap fullscreen. Pinch to zoom.

The PC page has three tabs (keys **1**, **2** and **3**):

- **Share:** your picture, the invite link and its QR code.
- **Room:** polls, ready check, countdown, all reactions and the people watching, with their live stats.
- **Settings:** stream quality, mic and speaker, sounds, room and connection.

**Chat and reactions stay at the side** in Share and Room. The bar at the bottom is always there: mic, draw, pause, stop and chat. On a narrow window or a phone, the chat is in the Room tab.

The link is **permanent** (stored in your browser), so she can bookmark it. If she opens it before you're online, it waits and connects automatically when you open Beam.

After you update Beam, everyone should refresh the page once. If someone still has the old one open, Beam says so.

## Several screens at once

Anyone in the room can share while they watch, so two or three people can show their screens at the same time.

- **To share while you watch:** press the screen button at the top right of the video. Press it again to pause, change or stop, or to pick a quality.
- **To choose whom you see:** small pictures of every shared screen sit next to the video. Everyone picks their own.
- Each screen goes straight from the person who shares it to the people who watch it. If two people can't reach each other, your PC passes it on.
- Browsers on phones can't share a screen. The Android app can.
- Don't want it? Turn off **Others can share too** under **Settings → Room**.

## Who comes in, and when it ends

- **Someone joins:** a big notice with their name and a soft sound, for everyone. Both can be turned off under **Settings → Sounds**.
- **Ask me before anyone joins** (**Settings → Room**, off by default): new people wait outside until you press **Let in**. Someone you already let in can come back without asking until you close Beam.
- **Auto close:** 10 minutes, 30 minutes, 1 hour or your own time. A card asks one minute before, so you can stay longer.
  - For the one who shares (the clock at the top, or **Settings → Room**): sharing stops and everyone is disconnected.
  - For a viewer (behind the ✨ button): only they leave.
  - The apps then close themselves. A website can't close its own tab, so there you see a closing screen.

## Zoom

Pinch, use the mouse wheel, or press the magnifier for a slider. Drag to look around. **Fit** and **Fill** are next to the slider. On a keyboard: **+**, **−** and **0** for back to normal. Drawings and reactions stay in the right place.

## Volume and brightness

- **Buttons:** 🔊 and ☀️ at the bottom left of the video open a slider each. With a mouse, just point at them. A click on 🔊 mutes.
- **Swipe on a phone:** up or down on the **left half** of the picture for brightness, on the **right half** for volume. While you're zoomed in, a finger moves the picture instead.
- **Keyboard:** **↑** and **↓** for volume, with **Shift** for brightness.
- The volume is the stream's only. Voices and your other apps stay as they are. In the Android app, brightness changes the screen itself while you watch. In a browser it makes the picture darker or brighter.
- iPhones don't let a website change the volume, so use the buttons on the phone there.

## Apps

There's also an app for Windows and one for Android. They use the same links and rooms as this page.

- **Windows:** your viewers' reactions and messages appear over your screen, and only you see them. Hold **Alt + right mouse button** for a reaction wheel, and press **Alt + C** for chat.
- **Android:** scan the QR code to join, watch in a small window over other apps, or share the phone's own screen and sound.

The page and the apps have to be the same version, so publish this folder when you update the apps.

## Voice chat

Everyone in the room can talk, even before you start sharing. Everyone joins muted.

- **Tap** the mic to switch it on or off, or **hold** it to talk and let go to mute. On the PC, **M** switches it and holding **T** talks.
- Green rings show who's talking. The movie gets quieter while someone talks and comes back afterwards (you can turn that off).
- On the PC, **tap a face** to mute that person for everyone.
- Your PC mixes the voices, so each phone sends and receives just one voice stream.

**Choose the microphone and the speaker** with the small arrow next to the mic button, or under **Settings → Mic & speaker**. The speaker is for voices, the movie and Beam's own sounds. iPhones and most Android browsers don't let a website choose the speaker.

- **Automatic** uses your computer's default microphone. If that isn't a real microphone (some sound cards use "Stereo Mix", which only records what the PC plays), Beam picks a real one and tells you.
- If the mic is on but nothing comes in, Beam says so instead of leaving you talking to nobody.

**Noise removal** runs on each person's own device. Pick a mode under **Settings → Mic & speaker** (PC) or in Settings (phone):

| Mode | What it does | Extra delay |
|------|--------------|------------:|
| Off | Nothing. For music or a studio mic | none |
| Standard | Your browser's own noise removal | none |
| **Strong** (default) | AI (RNNoise) for steady noise like fans and hum | about 20 ms |
| Max | Bigger AI (GTCRN) that also removes typing and clicks. Uses more battery | about 30 ms |

**Test my mic** records 4 seconds and plays it back before and after. Nobody else hears the test. Below it are a noise gate, echo cancellation and volumes.

If viewers hear themselves echo, share a **tab** instead of the whole screen: whole-screen sound can include the voices playing on your PC.

## Sounds

A soft tone when someone writes, and a small sound for each reaction. Everyone sets their own, on their own device, under **Settings → Sounds** (on a phone: the settings button over the video, then **Sounds**).

- **Message tone**, **Reaction sounds** and **Someone joins** each have a switch. There are four message tones to pick from, and one volume for all.
- **Vibrate** (Android): a short buzz for messages, and when someone joins.
- Your own messages are silent. When the chat is open in front of you, the tone is softer.
- They play through the speaker you chose and never go into the stream. If your browser can't keep them out while you share the whole computer's sound, they stay quiet until you stop, and the page says so.
- A viewer who mutes Beam mutes these too.

## Watch party

- **Draw and point:** ✏️ on the PC, or ✨ → **Draw** on the phone. Everyone sees it in the same spot on the picture. The laser follows your finger or mouse. Drawings fade by themselves.
- **Poll:** ask a question with 2 to 4 answers. It runs for 10 seconds, or as long as you choose. The result shows as soon as everyone has voted, and goes in the chat.
- **Ready check:** when everyone has tapped **I'm ready**, a 3 · 2 · 1 starts by itself.
- **3 · 2 · 1:** a countdown on every screen. It also plays when you start sharing (you can turn that off).
- **Ambient light:** the picture's colours glow around it, and fill the black bars on phones.
- **More room for the picture** (PC): fold the chat away with the arrow above it. New messages then pop up, and **Chat** at the bottom brings it back.
- **Ask to pause** (phone, in ✨): you get a message with a Pause button.
- **Snapshot** saves a still picture on the device that took it. Streaming services with copy protection show up black, as they do when you share them.

## Delay

Beam shows the estimated **total delay** on the phone and in the **Room** tab. In the phone's Settings:

- **Auto** (default): no added buffer. It adds a little when the network makes the picture stutter, and takes it away again.
- **Instant**: never adds any.
- **Smooth**: always holds 400 ms, for shaky connections.

For the least delay: 5 GHz Wi-Fi or a cable on the PC, H.264, and a profile your upload can handle.

## Chat & reactions

- **Chat:** everyone in the room can chat. On the phone, tap 💬. It docks under the video when the phone is upright, and beside it when the phone is sideways. In fullscreen it opens as a small floating window over the picture instead. With the chat closed, new messages pop up over the video (also in fullscreen): tap one to open the chat, swipe it away to dismiss it. Late joiners see the recent history.
- **Ticks:** a grey tick means sent. Two green ones mean someone has seen it: it was on their screen in the chat, or popped up over their picture or game. Hold the message (or point at the tick) to see who.
- **React to a message:** hold it on a phone, or point at it with a mouse and press the smiley. Two quick taps send a ❤️. Tap a reaction under a message to add yours, or to take it back.
- **Reply:** swipe a message to the side, or press the arrow next to it. Tap the quote in a reply to jump to the message it answers.
- **Pop-out chat (PC, Chrome/Edge):** click the small window button above the chat. Chat and reactions then float on top of everything while you watch in another tab or app.
- **Reactions:** 18 built-in reactions, each with its own animation (silent). Tap the smiley ➕ for the full set. On a phone held sideways, your recent reactions sit in a rail on the right edge.
- **Custom reactions:** in the reaction picker, tap **＋** and use any emoji, short text (e.g. "LOL"), a picture or a **GIF**. See-through PNGs stay see-through. GIFs longer than 6 seconds are cut. It's shared with everyone in the room automatically, and saved in your browser for next time.

## Phone viewing

- **Fullscreen** (⛶) takes the whole player fullscreen, chat and reactions included, and turns the screen to match the video. On iPhone, Safari only allows the native video player to go fullscreen, so chat and reactions are hidden there. Turning the phone sideways without fullscreen also works well.
- **Reacting with one thumb:**
  - **Double-tap** the video to send your favourite reaction right where you tapped. Keep tapping to send more.
  - **Tap** a reaction to send it. **Hold** it to keep sending.
  - **Slide** your thumb along the reaction rail: the one under your thumb pops up, and letting go sends it.
  - When the controls are hidden, a small ☺ handle stays in the corner. Tap it to bring the controls back, or press it and slide straight onto a reaction.
- **Pinch** the video to zoom, or tap the magnifier for a slider with **Fit** and **Fill**.
- **The buttons and stats stay** for 10 seconds after a tap (5 with a mouse). In ⚙ you can choose 5 seconds, 10 seconds, or until you tap.

## Hidden test mode

Tap the **Beam logo 7 times** quickly (on the PC page). On a phone, tap the logo on the join screen 7 times, or the **Settings** title in ⚙. A countdown toast appears after the 4th tap.

- **PC:** a 🧪 Test button appears in the top bar (hide it again from inside the panel). You can share a **test pattern**, a **portrait pattern**, a **random Blender open movie** (streamed from Wikimedia Commons) or **any video file** to your real viewers without picking a screen. You can also add **pretend viewers** who chat and react (everyone sees them), fire a **reaction storm**, or open a viewer tab or the solo test player.
- **Phone / solo player (`?lab=1`):** plays a test video on the device itself with pretend friends chatting and reacting, so you can try fullscreen, rotation, chat, reactions, voices, drawing, polls and ready checks with no PC at all. Nothing is sent anywhere. Use **Exit test mode** in the 🧪 menu to leave.

## Profiles

| Profile  | Resolution | FPS | Bitrate  | Codec | Use for |
|----------|-----------:|----:|---------:|-------|---------|
| Ultra    | 1440p | 60 | 16 Mbps | VP9   | Fast Wi-Fi on both ends, max sharpness |
| High     | 1080p | 60 | 8 Mbps  | H.264 | **Movies (default)** |
| Balanced | 1080p | 30 | 4.5 Mbps| H.264 | Everyday |
| Smooth   | 720p  | 30 | 2.2 Mbps| H.264 | Weak Wi-Fi |
| Speed    | 540p  | 30 | 900 kbps| VP8   | Mobile data |

Tips:
- **Content type**: “Video / Movie” keeps motion smooth; “Text / Slides” keeps text crisp.
- The **Room** tab shows live stats for each viewer: what you send, what she actually sees, loss and ping. It will warn you if your CPU or network is the bottleneck; drop a profile when that happens.
- Your upload speed is the limit. 8 Mbps needs roughly 10+ Mbps of upload.

## If she can't connect (rare)

Most home and mobile networks connect directly. Carrier-grade NAT (common on Jio/Airtel mobile data, JioFi and AirFiber), phone hotspots and office Wi-Fi often block that. When it happens, the phone shows **"Can't reach … directly"** and your PC shows a warning. Then WebRTC needs a **TURN relay**:

**The quick way:** open `private/Set up TURN relay.html` on your PC and click the link, once, in the browser you host from. It carries the same relay login as Couch. Beam saves it in that browser, removes it from the address bar and tests it. The login is never uploaded and never part of the invite link.

**Or enter one yourself** under **Settings → Connection**: either a relay address with its username and password, or a credentials API URL (e.g. from metered.ca, which looks like `https://<app>.metered.live/api/v1/turn/credentials?apiKey=…`). Then press **Apply connection settings**. **Test** tells you whether the relay really answers.

Only your PC needs this; she doesn't need to do anything. A relay adds delay, so Beam only uses it when there's no direct path. The viewer's Settings show **Connection: Direct** or **Relay**.

## How it works

- **Signaling** (the initial handshake) uses the free public PeerJS server. You can point it at your own server under **Settings → Connection**.
- **Media** flows directly between the PC and each phone over encrypted WebRTC (DTLS-SRTP). One connection per viewer carries the picture, the sound and the voices. It's ready before you press Start, so sharing begins right away, and changing the source or codec doesn't reconnect anyone.
- **Files:** `app.js` (host and viewer), `link.js` (the connection), `voice.js` and `worklets/` (voice chat), `sound.js` (message tones and reaction sounds, worked out in code, no sound files), `party.js` (drawing, polls, countdown, light), `snap.js` (snapshots), `zoom.js` (zooming), `screens.js` (several people sharing), `social.js` (chat and reactions), `msgs.js` (messages: ticks, reactions, replies), `levels.js` (volume and brightness), `gif.js` (makes GIFs small enough to send), `timer.js` (auto close).
- Libraries are bundled in `vendor/` (PeerJS 1.5.5, qrcode-generator, @sapphi-red/web-noise-suppressor 0.4.2 with RNNoise and GTCRN), so no CDN is needed.
