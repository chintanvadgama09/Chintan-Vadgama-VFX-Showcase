# Expense for Android

Native Android version of the web app in `../CVExpense`. Kotlin and Jetpack Compose, no WebView.
Runs on Android 8.0 and newer. Package name: `cvapps.expense`.

## Install on a phone

1. Copy `CVExpense-v1.0.apk` to the phone and open it.
2. Android asks once to allow installs from that app (Files, Drive, WhatsApp…). Allow it, then install.
3. Tap **Try it on this device** to start right away. Entries stay on the phone.

## Turn on Google sign-in and sync (once, about 2 minutes)

The app uses the same Firebase project as the web app (`cv-expense-ef7de`), so both show the same data.
Google only lets an Android app sign in after you register it:

1. Open <https://console.firebase.google.com>, pick **cv-expense-ef7de**, then **Project settings → General**.
2. Under **Your apps**, press **Add app → Android**.
3. Package name: `cvapps.expense`
4. Debug signing certificate SHA-1 (this is the release key, which is the one that matters):

   ```
   B8:88:5C:BB:79:C4:BD:00:FE:1D:46:F8:B7:D2:6E:14:62:27:47:37
   ```

5. Press **Register app**. Skip the remaining steps; `google-services.json` is not needed.

Wait a few minutes, then press **Continue with Google** in the app. The APK does not need rebuilding.

If you later publish on Google Play with Play App Signing, add Google's own SHA-1
(Play Console → Setup → App signing) to the same Firebase app.

## Back up the signing key

`cvexpense-release.jks` and `keystore.properties` sign every release. They are git-ignored on purpose.
Copy both somewhere safe. Without them you cannot ship an update that installs over the old app.

## Build it yourself

Open this folder in Android Studio, or run:

```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat :app:assembleRelease
```

The APK lands in `app\build\outputs\apk\release\app-release.apk`.

If Gradle stops with a loopback or "unable to establish connection" error, set this first:

```powershell
$env:JAVA_TOOL_OPTIONS = "-Djdk.net.unixdomain.tmpdir=C:/Android/tmp"
```

For a new release, raise `versionCode` and `versionName` in `app/build.gradle.kts`.

## Where things are

| Path (under `app/src/main/java/cvapps/expense`) | What it holds |
| --- | --- |
| `Hub.kt` | App state, preferences, add / edit / delete / undo, import and export |
| `data/` | Data model, maths, formatting, translations, local and cloud storage |
| `ui/Theme.kt`, `ui/Motion.kt` | Colours, type, easing, haptics |
| `ui/Nav.kt`, `ui/Shell.kt` | Sheets, back gesture, theme wipe, tab bar, toasts |
| `ui/Overview.kt`, `Ledger.kt`, `Analytics.kt`, `Budgets.kt`, `Entry.kt`, `More.kt` | The screens |
