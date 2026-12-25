# Beam for Android

Watch a Beam stream, or share this phone's screen and sound. Android 8 or newer.

**App:** `dist/Beam-1.0.apk`. Send it to the phone and open it. Android asks once to allow installing from that app.

## Watch

Paste the invite link, or share the link to Beam from any chat app. To have links open in Beam by themselves, tap **Open Beam links in this app** on the first page and tick chintanart.in.

- Leave the app and the picture carries on in a small window. With the screen off, the sound carries on.
- Rooms you joined stay on the first page.

## Share

| | One app | Whole screen |
|---|---|---|
| Viewers see | Only that app | Everything |
| Your bubble, messages, reactions | **Hidden from viewers** | Visible to viewers |
| Notifications | Hidden | Visible |

**One app** needs Android 14 or newer. Android has no way to hide the bubble when the whole screen is shared.

**The bubble:** tap it for chat, mic, pause and stop. Hold it and slide to send a reaction. Drag it anywhere, or onto the cross to hide it for this share.

**Sound** needs Android 10 or newer. Some apps don't allow their sound to be shared, Chrome among them. YouTube and most games do.

## Good to know

- The website has to be the same version as the app, so publish `EXP/Beam` before you send links to people who watch in a browser.
- **Relay:** the login is not in the app. Copy your private setup link, then tap **Paste setup link** in the connection settings.

## Keep these two files safe

`beam-release.jks` and `keystore.properties` sign the app. Git skips them, so **back them up yourself and never publish them**. Without them you can't make an update that installs over this version.

## Build it

Open this folder in Android Studio, or run `./gradlew assembleRelease`. The result is `app/build/outputs/apk/release/app-release.apk`. Raise `versionCode` in `app/build.gradle.kts` for every update. The build copies Beam's page from `EXP/Beam` by a fixed list of files, never `private/`.
