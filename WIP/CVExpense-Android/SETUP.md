# Expense for Android

Native Android version of the web app in `../CVExpense`. Kotlin and Jetpack Compose, no WebView.
Runs on Android 8.0 and newer. Package name: `cvapps.expense`.

## Install on a phone

1. Copy `CVExpense-v1.1.apk` to the phone and open it.
2. Android asks once to allow installs from that app (Files, Drive, WhatsApp…). Allow it, then install.
3. Tap **Try it on this device** to start right away. Entries stay on the phone.

Already have an older version? Install 1.1 over it. Your entries and sign-in stay.

## What's in it

- **Home**: what is left this month, today, this week, lending, and one-tap **Add again** chips for things you log often.
- **Entries**: every entry, with search and filters.
- **Lending**: who owes you and whom you owe. Names come from your contacts or you type them. Due dates with a
  reminder, settle up, split a bill, send a reminder message or the full history.
- **Insights**: Month, Budget and Trends, with all the charts.
- **(+)**: tap to add. Hold it to fan out Expense, Income, Lending and Split bill.
- **Every month** in a new entry repeats it on the same day each month. Stop it in Settings.
- **Settings**: evening reminder, app lock (fingerprint or phone PIN), backup and restore, Buy me a coffee.
- **Home-screen widget**: hold an empty spot on the home screen, then Widgets, then Expense.

Lending is kept apart from spending: it never changes your budget, charts or rating. Picking a contact opens the
phone's own contact list, so the app never gets access to the rest of your contacts.

## Turn on Google sign-in and sync (once, about 2 minutes)

The app uses the same Firebase project as the web app (`cv-expense-ef7de`), so both show the same data.
Google only lets an Android app sign in after you register it:

The Android app entry (`cvapps.expense`) already exists in Firebase. It also needs this app's fingerprint:

1. Open [Project settings](https://console.firebase.google.com/project/cv-expense-ef7de/settings/general)
   and scroll to **Your apps**.
2. Select the Android app **cvapps.expense**, then press **Add fingerprint**.
3. Paste this SHA-1 and press **Save**:

   ```
   B8:88:5C:BB:79:C4:BD:00:FE:1D:46:F8:B7:D2:6E:14:62:27:47:37
   ```

Firebase calls this field optional, but Google sign-in does not work without it. If it is missing, Google shows
the account list and then drops you back into the app. The app's error message has a **Copy SHA-1** button too.

Wait about 5 minutes, then press **Continue with Google** in the app. The APK does not need rebuilding, and
`google-services.json` is not needed in the project. To check, download that file again: it should now contain
`"client_type": 1` with a `certificate_hash`.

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
| `data/` | Data model, maths, lending (`Lend.kt`), formatting, translations, local and cloud storage |
| `Bell.kt`, `Lock.kt`, `Widget.kt` | Reminders, app lock, home-screen widget |
| `ui/Theme.kt`, `ui/Motion.kt` | Colours, type, easing, haptics |
| `ui/Nav.kt`, `ui/Shell.kt` | Sheets, back gesture, theme wipe, tab bar, toasts |
| `ui/Home.kt`, `Ledger.kt`, `Lending.kt`, `Insights.kt`, `Budgets.kt`, `Entry.kt`, `More.kt` | The screens |
