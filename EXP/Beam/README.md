# Beam: private screen sharing with one link

Share your PC screen, a window or a browser tab with someone on their phone. The video goes **directly peer-to-peer** (WebRTC); no server ever sees it.

## Put it on GitHub Pages (2 minutes)

1. Create a new repo on GitHub, e.g. `beam`.
2. Upload **everything in this folder** (`index.html`, `style.css`, `app.js`, the `vendor/` folder, `.nojekyll`) to the repo root.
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

**On her phone:** open the link and tap **Join stream**. That's it. Turn the phone sideways or tap fullscreen. Double-tap to switch between fit and fill.

The link is **permanent** (stored in your browser), so she can bookmark it. If she opens it before you're online, it waits and connects automatically when you open Beam.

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
- The **Viewers** panel shows live stats: what you send, what she actually sees, loss and ping. It will warn you if your CPU or network is the bottleneck; drop a profile when that happens.
- Your upload speed is the limit. 8 Mbps needs roughly 10+ Mbps of upload.

## If she can't connect (rare)

Most home and mobile networks connect directly. Carrier-grade NAT (common on Jio/Airtel mobile data, JioFi and AirFiber), phone hotspots and office Wi-Fi often block that. When it happens, the phone shows **"Can't reach … directly"** and your PC shows a warning toast. Then WebRTC needs a **TURN relay**:

1. Make a free account at metered.ca (Open Relay: 20 GB/month free).
2. Copy your credentials API URL (looks like `https://<app>.metered.live/api/v1/turn/credentials?apiKey=…`).
3. In Beam → **Connection & advanced** → paste it → **Apply connection settings**.

Only your PC needs this; she doesn't need to do anything. The viewer's info panel shows **Connection: Direct** or **Relay**.

## How it works

- **Signaling** (the initial handshake) uses the free public PeerJS server. You can point it at your own server under *Connection & advanced*.
- **Media** flows directly PC → phone over encrypted WebRTC (DTLS-SRTP).
- Libraries are bundled in `vendor/` (PeerJS 1.5.5, qrcode-generator), so no CDN is needed.
