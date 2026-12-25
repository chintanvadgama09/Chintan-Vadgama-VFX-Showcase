# Beam for Android

Watch a Beam stream, or share this phone's screen and sound. Android 8 or newer.

**App:** `dist/Beam-1.3.apk`. Send it to the phone and open it. Android asks once to allow installing from that app.

**Updating:** open the new file on the phone. It installs over the old version and keeps your settings and your invite link.

## Watch

**Scan QR code** opens the camera: point it at the code that Beam shows on the other screen (**QR**, next to the invite link) and you're in. **From a picture** reads a code from a screenshot. The camera picture never leaves the phone.

Or paste the invite link, or share the link to Beam from any chat app. To have links open in Beam by themselves, tap **Open Beam links in this app** on the first page and tick chintanart.in.

- Leave the app and the picture carries on in a small window. With the screen off, the sound carries on.
- Rooms you joined stay on the first page.
- **Zoom:** pinch, or tap the magnifier for a slider. Drag to look around.
- The buttons stay for 10 seconds after a tap. Change that in the settings over the video.
- **Share your own screen too:** tap the screen button at the top right. When you pick one app, the other person's picture moves into the small window, so you see both.

## Share

| | One app | Whole screen |
|---|---|---|
| Viewers see | Only that app | Everything |
| Your bubble, messages, reactions | **Hidden from viewers** | Visible to viewers |
| Notifications | Hidden | Visible |

**One app** needs Android 14 or newer. Android has no way to hide the bubble when the whole screen is shared.

**The bubble:** tap it for chat, mic, pause and stop. Hold it and slide to send a reaction. Drag it anywhere, or onto the cross to hide it for this share.

**Sound** needs Android 10 or newer. Some apps don't allow their sound to be shared, Chrome among them. YouTube and most games do.

**Three tabs:** Share (link and QR code), Room (chat, reactions, people, polls) and Settings. The back button goes one step back.

**Mic and speaker:** the small arrow next to the mic button. **Speaker** opens Android's own list of where sound comes out.

**Sounds:** the message tone and the reaction sounds have their own switches under **Settings → Sounds**. They stay out of what you share.

## Good to know

- The website has to be the same version as the app, so publish `EXP/Beam` before you send links to people who watch in a browser.
- **Relay:** the login is not in the app. Copy your private setup link, then tap **Paste setup link** under **Settings → Connection**.

## Keep these two files safe

`beam-release.jks` and `keystore.properties` sign the app. Git skips them, so **back them up yourself and never publish them**. Without them you can't make an update that installs over this version.

## Build it

Open this folder in Android Studio, or run `./gradlew assembleRelease`. The result is `app/build/outputs/apk/release/app-release.apk`. Raise `versionCode` in `app/build.gradle.kts` for every update. The build copies Beam's page from `EXP/Beam` by a fixed list of files, never `private/`.
