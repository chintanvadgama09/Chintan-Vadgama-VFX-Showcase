# Couch

Your own Steam Link. Share your PC screen, send a link or QR code, and anyone who opens it plays
on your PC with an on-screen Xbox controller, from the same Wi-Fi or from anywhere on mobile
data. You don't need an account or an app on the phone, and no server of your own.

```
             encrypted "here's how to reach me" notes
 Phone  ◄──────────── public MQTT relays ────────────►  PC host page
   │                                                         │
   └─────── video + audio + controls, direct (WebRTC) ───────┘
                                                             │ localhost
                                          server.py ──► virtual Xbox controller ──► game
```

## 1. Put the phone page on GitHub Pages (once)

1. On GitHub, create a public repository named **couch**.
2. Upload everything inside `web/phone/` to the root of that repo (keep the `css` and `js`
   folders; `index.html` should sit at the top).
3. In the repo, open **Settings → Pages**. Under "Build and deployment" pick **Deploy from a
   branch**, choose `main` and `/ (root)`, and save.
4. After a minute it's live at `https://chintanvadgama09.github.io/couch/`. That address is
   already in `config.json`. If your GitHub Pages uses your own domain, it will redirect to
   `https://chintanart.in/couch/`. That's fine, or put that address in `config.json` instead.

The page has no secrets in it. Your link carries the secret after the `#`, and that part
is never sent to GitHub or any server.

## 2. Set up the PC (once)

1. Install **Python 3.10+** from python.org. Tick "Add python.exe to PATH".
2. Double-click **start.bat**. The first run installs what it needs. Accept the ViGEmBus
   controller driver installer when it pops up. Reboot if it asks.
3. When Windows Firewall asks, allow Python on **Private networks**.
4. Set Windows to never sleep while plugged in (Settings → System → Power).

## 3. Play

On the PC (or ask whoever is at home):

1. Double-click **start.bat**. The host page opens.
2. Click **Share screen**, choose **Entire screen**, turn on **Also share system audio**, and click Share.
3. Start the game. Keep the Couch tab open; it can sit behind the game.

Press **Copy link** on the host page and send it to your phone, or scan the QR code. The first time,
type your name and press **Join**; after that, opening a link connects straight away (tap once for
full screen and sound). Bookmark it or add it to your home screen, and next time you just open that.
The speaker button at the top of the phone's screen turns game sound off and on.

- **No link at hand?** Open the phone page by itself and type the **6-digit code** shown under the
  QR code on the host page (on the Anywhere and Android app tabs). Pasting the link works too.
- **How the 6-digit code stays safe:** the phone and the PC check the code with a password-style
  exchange (SPAKE2) over the public relays. Someone watching the relays can't learn the code or the
  link from it. After 10 wrong codes the PC stops taking codes; press **New code** on the host page.
  **Make a new link** also makes a new code.
- The link stays the same every time Couch starts. **Make a new link** cancels the old one, and the
  new code is easy to type. Each PC has its own link.
- The code has to be in the link. The address without it is the same for everyone, so it can't know
  which PC you mean.

## Control modes

Switch with the four icons at the top of the phone's screen. The phone remembers the last one.

1. **Controller**: the on-screen Xbox pad.
2. **Driving**: steering wheel, gas, brake and handbrake, with buttons labelled for GTA V. It sends
   normal Xbox input, so it works in any game. Slide down on a pedal to ease off. Drag an empty area
   to look around. The settings sheet has steering range and tilt steering.
3. **Touchscreen**: touch the picture to touch the PC, with several fingers. Needs **Entire screen**
   shared.
4. **Keyboard and mouse**: drag to move the mouse, tap to click, two-finger tap to right-click,
   two-finger drag to scroll. Double-tap Shift, Ctrl or Alt to keep it held. **Type** opens the
   phone's keyboard. A real keyboard and mouse connected to the phone or tablet work too.

**Your own layout:** the four-arrow button at the top of the game screen (or **Move and resize** in
the settings sheet) lets you drag each on-screen control somewhere else, and make it bigger or
smaller (pinch it, or use the slider). Controller, Driving and Keyboard at the top of the editor
switch between the three modes' layouts, whichever mode you're playing in. **Done** keeps them
all, **Cancel** puts back what you had, **Reset** puts the mode on screen back to the start.
**Controls size** still scales them all together.

**A real controller:** connect a game controller to the phone (USB or Bluetooth). The on-screen
controls hide, and the controller plays as the PC's Xbox controller; unplug it and they come back.
In the app it works at once, its rumble included, and its input goes straight to the PC without a
trip through the page. In a browser, press any button once first: browsers don't tell a page about
a controller before that.

Modes 3 and 4 only work while **Touch, keyboard and mouse** is on in the host page. It's off at
first, because anyone with your link could then control the whole PC. Windows doesn't let Couch
control programs that run as administrator.

## When it can't connect over mobile data

Phone and PC need a path to each other. Open **Mobile data** under the QR code on the host page
to see what this PC has.

**1. Direct, over IPv6 (best: free, no signup, least lag).** Jio, Airtel and most mobile networks
have IPv6. The PC needs it too. If the page says "not available":

- Join the Wi-Fi of the router closest to your internet line, or plug into it. A second router
  behind it often doesn't pass IPv6 on.
- Or turn on IPv6 in your own router's settings, or switch that router to access point mode.

The page updates by itself a few seconds after IPv6 starts working.

**2. Through a relay.** It passes the encrypted video along. You set it up once; players never need
an account. Pick one on the host page and click **Save and test**:

- **No card needed**: any TURN server with a username and password. ExpressTURN's free plan gives
  1,000 GB a month. Its free server is in Europe, so expect noticeable lag from India.
- **Cloudflare**: closer servers, but asks for a card. 1,000 GB a month free, then $0.05 per GB.

At 15 Mbps an hour of play uses about 7 GB. Couch only uses the relay when there's no direct path.

## Getting the lowest lag

- **Fast video** captures and encodes the screen on your GPU instead of in the browser, which cuts
  the video delay roughly in half and keeps 60 fps. It's on by default and needs two things: FFmpeg
  on the PC (`winget install Gyan.FFmpeg`, then restart Couch) and **Entire screen** shared. Phones
  using the Same Wi-Fi link, and anything that can't keep up, get the browser's standard video
  automatically.
- **Which chip encodes.** Couch tries an Intel graphics chip first, then the processor, and the card
  that runs the game last, because a busy card also holds up its encoder. If one takes over 35 ms
  per frame, Couch moves on to the next by itself. The `start.bat` window shows which one is in use.
- **Over the internet** the video starts at 540p or 720p and sharpens as the connection proves itself.
  When the signal drops, the picture gets softer before it gets late. Both browsers need to be up
  to date for this (Chromium 141 or newer).
- **Look at the game's own frame rate.** Couch can't show more real frames than the game draws, and
  frame generation adds delay. Keep a laptop plugged in and lower the graphics settings.
- **Frame generation.** With DLSS, FSR or Lossless Scaling frame generation, the PC may show 60 to
  90 fps while the phone gets only the game's base rate, around 30. Turn on **Frame generation
  mode** on the host page. It captures the screen through Windows Graphics Capture instead of
  Desktop Duplication, and sends only frames that changed. The phone's frame count then shows what
  really arrives: if it's still the base rate, those frames don't reach any screen capture, and
  turning frame generation off in the game gives the same picture with less delay. Needs FFmpeg 8
  or newer (`winget upgrade Gyan.FFmpeg`).
- **See the delay.** The bar at the top of the phone shows the controls delay and the video delay.
  In its settings, **Stats on screen** switches between Off, Short and Full. Full splits the video
  delay into the PC, the network (Travel) and the phone. A "+" means standard video, where the real
  delay is higher than browsers can measure.
- **Avoid the relay if you can.** The phone's settings sheet shows **Path**. "Relay" means every
  press and every frame makes a detour, often through another continent. "Direct" over IPv6 is
  several times faster. See the section above.
- Put the PC on **Ethernet**. At home, use **5 GHz Wi-Fi** on the phone.
- On mobile data, pick **720p** in the phone's settings sheet. It looks nearly as good on a phone screen
  and holds up far better on a weak signal.
- Run games in **borderless windowed** mode. Exclusive fullscreen can capture as black.
- For standard video, leave the codec on **Auto** (H.264): most PCs encode it on the GPU. The player list shows "on GPU"
  when that's working.

Already tuned: video and audio are sent separately so video never waits for audio sync. The
phone shows frames the moment they're decoded. Video starts at a high bitrate instead of
ramping up. Controls go over an unordered channel that never resends, with the full state
sent every 33 ms.

## The Android app (fastest video)

Couch for Android takes the video over Couch's own connection instead of the browser's (WebRTC),
and shows each frame the moment the phone's hardware decoder finishes it. The controls are the
same page you know, drawn on top of the video.

**Install:** on the host page, pick **Android app** under the QR code and scan it with the phone,
or send that link to a friend: it downloads from the website (`TC/Couch.apk`), so it works on any
network. Without a `phoneUrl` in the config, the link points at this PC instead and works on the
same Wi-Fi only; then send the phone `app/Couch.apk` another way, for example on WhatsApp. Android
asks once to allow installing. Open Couch and press **Scan QR code** to scan the code on the PC
(it reads QR codes itself, no other app needed), **From a photo** to pick a screenshot or photo of
it, or type the 6-digit code. Sharing the link to Couch from any app works too. Android asks once
for the camera the first time you scan; picking a photo needs no permission. Then check your name
and press **Join**.

**Where it plays:** anywhere the browser does. On the same Wi-Fi the app finds the PC by itself.
Elsewhere the two swap addresses over the same encrypted relays the browser uses, then both send
at once, which opens both routers (UDP hole punching), over IPv6 when both have it. If the routers
won't allow that, the video goes through the relay you set up under **Mobile data**. ExpressTURN's
free server is far from India: measured from here it adds about 150 ms to the video and twice that
to the controls, so it's a fallback. The phone's stats say **Relay** then.

**Game sound:** Couch hears what the PC plays on its default speakers (Windows' own loopback
capture), FFmpeg turns it into Opus in 10 ms pieces, and it goes to app players along with the
video. No screen sharing needed, and it follows you when Windows switches speakers, for example to
headphones. If that can't work on a PC, the host page's shared screen is used instead, when it was
shared with **Also share system audio** on; the app says so once if neither has sound. The
speaker button at the top turns it off, and then the PC stops sending it. The phone's volume keys
set how loud it is. Turning the PC's own volume all the way down may quiet the phone too.

**For now:** the video and sound aren't encrypted yet. Only a phone with your link can join or
press anything: every packet is signed with a key made from the link.

What it does about delay:
- Every frame travels with spare repair pieces. A lost packet costs nothing; the phone rebuilds it
  instead of waiting for it again. The share follows the loss it measures.
- Packets are spread over a few milliseconds instead of sent in one burst, which phones and Wi-Fi
  routers would partly drop.
- The phone reports ten times a second. The bitrate drops the moment delay builds up on the way,
  and climbs back when all is calm, but for a minute and a half it stays below the rate where the
  delay started. Otherwise it keeps climbing into the same wall and the picture lags every few
  seconds.
- A short Wi-Fi hiccup is let pass. Wi-Fi stops for a moment now and then, and the delay it leaves
  is gone half a second later, so only delay that's still there then lowers the bitrate. Reacting
  sooner turned a short blip into a second of stutter.
- While anyone plays, a PC on Wi-Fi is asked not to look for other networks, which pauses its Wi-Fi
  for a moment every minute or so. Windows switches that back when Couch stops or the Wi-Fi
  disconnects. On Ethernet this does nothing.
- The picture size changes only when the bitrate is well past the line, since each change restarts
  the phone's decoder.
- **Hitches** in the phone's stats counts the moments the picture came late or stood still, and
  says where the time went: network, PC, phone, or a lost frame (the picture waits for a fresh
  one).
- On the same Wi-Fi, **Auto** stays under 12 Mbps: phone Wi-Fi often can't carry more without the
  router holding frames back. Pick **1080p** in the settings sheet to allow the full rate. The app
  also keeps the phone's Wi-Fi from napping while you play.
- If the phone's decoder can't keep up, the PC sends a smaller picture (1080p, 720p, 540p, then
  30 fps) instead of letting frames pile up, and remembers it for that phone.
- The host page's player list shows each app player's delay, frame rate and bitrate.

If the app keeps saying it can't find the PC, allow Python through Windows Firewall (Windows
asks the first time Couch starts). The app uses UDP on the same port as the page (8787). Couch
asks Google's and Cloudflare's STUN servers which address the PC has on the internet: they see
only that, nothing of the game.

**Building it** (only to change the app; the built one is in `app/Couch.apk`): install JDK 17 and
the Android SDK with `platforms;android-36` and `build-tools;37.0.0`, then run
`python android\build.py`. It also copies the app to `../TC/Couch.apk` for the website. The first
build makes a signing key in `private/android.keystore`.
Keep it: phones only accept an update signed with the same key.

## How the connecting part works

The PC and phone have to swap a few kilobytes of connection details before they can talk
directly. They do that through free public MQTT brokers (EMQX, HiveMQ, Mosquitto, shiftr.io), four at
once so one being down doesn't matter. Every message is encrypted (AES-GCM) with a key made
from your link's secret, on a topic name also derived from it, so the brokers only see random
bytes. Nothing else ever goes through them: no video, no controls, no account.

To use your own broker, list it under `brokers` in `config.json`. Links then carry it
automatically.

## Options

```
start.bat --port 8788      use another port
start.bat --no-browser     don't open the host page
start.bat --verbose        log every controller input (for testing)
```

`config.json` keys: `phoneUrl`, `name` (shown to players), `iceServers`, `brokers`, `appMaxMbps`
(the Android app's top bitrate, 20 by default; on the same Wi-Fi, Auto stays under 12).

## Good to know

- Your link's secret and the relay key are stored in the `private` folder. `.gitignore` keeps it
  out of Git. Never upload it.
- The PC and the phone both show a 4-character check code. If they differ, the phone has an old
  link. It can't be used to connect.
- The link only gives control of a virtual Xbox controller, unless you turn on **Touch, keyboard
  and mouse**. Removing a player in the list disconnects them right away.
- Up to 4 players, each on their own controller. A phone that drops and comes back within
  30 seconds keeps its controller.
- Phone controls: double-tap and hold a stick to click it (L3/R3). Fingers can slide between
  buttons. A controller connected to the phone works too, and its rumble works.
- Vibration works on Android. iPhones don't let websites vibrate.
- On iPhone, tap Share, then Add to Home Screen, to get full screen.
- The PC browser should be Chrome or Edge.
- If you update the phone files, re-upload `web/phone/` to the GitHub repo.
