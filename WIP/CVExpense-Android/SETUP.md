# Expense for Android

Native Android version of the web app in `../CVExpense`. Kotlin and Jetpack Compose, no WebView.
Runs on Android 8.0 and newer. Package name: `cvapps.expense`.

## Install on a phone

There are two copies of version 1.4. They are the same app and either one installs over the other, or over an older
version. Your entries and sign-in stay.

| File | Adds UPI payments by itself | Installing |
| --- | --- | --- |
| `CVExpense-v1.4-full.apk` | Yes | From the PC with a cable, see below |
| `CVExpense-v1.4-standard.apk` | No, everything else is there | Open it on the phone |

**Why two?** In India, Google Play Protect blocks apps installed from a file if they ask to read SMS or notifications,
whatever they do with it. The full copy needs exactly that. The standard copy doesn't ask, so it installs normally.

### Full copy, from the PC

1. On the phone: Settings → About phone → tap **Build number** seven times. Then Settings → System → Developer options →
   turn on **USB debugging**.
2. Connect the phone with a cable and allow the PC when the phone asks.
3. In this folder:

   ```powershell
   & "$env:USERPROFILE\AndroidTools\sdk\platform-tools\adb.exe" install -r CVExpense-v1.4-full.apk
   ```

   If your Android SDK is somewhere else, change the path to its `adb.exe`.

If Play Protect stops this too, use the standard copy.

### Switch on automatic payments

1. In the app: Settings → **Add payments automatically**, switch it on, and allow both sources.
2. If Android says **Restricted setting** for notifications: open the phone's App info for Expense, tap ⋮ at the top,
   choose **Allow restricted settings**, then try again. The app shows these steps too.

## Automatic payments: what they can and can't do

GPay, PhonePe and Paytm have no way for another app to ask about payments. So the app reads what your bank and those
apps tell you: bank SMS, payment notifications, and bank emails that show up as Gmail or Outlook notifications.

- Everything is read on the phone. Messages are never stored or sent anywhere; only the finished entry is saved.
- Offers, OTPs, requests, failed payments and money coming in are ignored. The same payment seen twice counts once.
- Written for HDFC, SBI, ICICI and Axis messages first. Other banks work when their wording is similar.
- Banks change their wording. A payment the app doesn't recognise is not added, so look at the list now and then.
- HDFC (from 1 January 2027) and ICICI (from 7 January 2027) stop sending SMS for UPI payments up to ₹500. Keep email
  alerts on at the bank, and keep Gmail or Outlook notifications on, so the app still hears about small payments.

## Sharing trips with friends (again for version 1.4)

Trips work on your own phone right away. Sharing them needs the rules that came with version 1.4, even if you published older ones:

1. Open [`../CVExpense/firestore.rules`](../CVExpense/firestore.rules) and copy all of it.
2. Open the [Rules page](https://console.firebase.google.com/project/cv-expense-ef7de/firestore/rules), select everything
   there, paste, and press **Publish**.

The file holds the rules for CVExpense **and** Star Track, because Firebase keeps one set per project. Always paste the
whole file. Friends need this app or the website, and their own Google sign-in.

Do it in this order: publish the rules, push the website, then install the new app. Someone still on 1.3 or older sees
shared trips but can't change them until they update.

### Who may do what

| | Everybody in the trip | Admins | Whoever started it |
| --- | --- | --- | --- |
| Add expenses, mark as paid, change or delete their own | Yes | Yes | Yes |
| Change or delete what others added | | Yes | Yes |
| Name, picture, people, trip budget, finish and reopen | | Yes | Yes |
| New code, pause joining, **Ask me first**, let people in | | Yes | Yes |
| Remove someone who joined | | Yes, except other admins | Yes |
| Make admins, hand the trip over, delete it for everybody | | | Yes |

Firebase checks these limits itself, so an altered app can't get around them. In a finished trip only payments can still
be added.

## What's in it

- **Automatic payments** (full copy): UPI payments appear by themselves with a category and Undo, and can go straight to a trip.
- **Home**: what is left this month, today, this week, your trip, lending, and one-tap **Add again** chips.
- **Total balance**: what is left this month plus what every earlier month left over (or went over). Spending still comes
  off this month's budget. Tap it on Home to see it month by month; tap a month to correct its budget or leave it out.
  **Show total balance first** (there and in Settings, off by default) makes it the big number on Home and the widget.
- **Savings goal**: on the Total balance page. What finished months left over counts towards it.
- **Trips**: a page per trip with people, who paid, who shares it and the fewest payments that settle everything. Only your
  own share counts as your spending. Invite friends with a link, a code or a QR code. Each trip also has admins, a budget
  for the whole group and a list of who did what.
- **Pay by UPI**: when you settle up with someone who added a UPI ID, your UPI app opens with the name and amount filled
  in. Some apps refuse that for payments between people; **Copy ID** is next to it. Mark it as paid yourself afterwards.
- **Trip alerts**: a notification when friends add, change or settle something. The app looks about every half hour, later
  when the phone saves battery. Switch it off in Settings.
- **Your year / your month**: a short story at the end of each month and year.
- Type **chai 20** as the note and the amount and category fill in.
- **Entries**: every entry, with search and filters.
- **Friends**: trips and lending together. Lending is who owes you and whom you owe. Names come from your contacts or you type them. Due dates with a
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
.\gradlew.bat :app:assembleFullRelease :app:assemblePlainRelease
```

The APKs land in `app\build\outputs\apk\full\release` and `app\build\outputs\apk\plain\release`. Everything that needs
SMS or notification access is only in `app/src/full/AndroidManifest.xml`.

If Gradle stops with a loopback or "unable to establish connection" error, set this first:

```powershell
$env:JAVA_TOOL_OPTIONS = "-Djdk.net.unixdomain.tmpdir=C:/Android/tmp"
```

For a new release, raise `versionCode` and `versionName` in `app/build.gradle.kts`.

## Where things are

| Path (under `app/src/main/java/cvapps/expense`) | What it holds |
| --- | --- |
| `Hub.kt` | App state, preferences, add / edit / delete / undo, import and export |
| `data/` | Data model, maths, lending (`Lend.kt`), trips (`Trip.kt`), formatting, translations, local and cloud storage |
| `pay/` | Automatic payments: reading messages (`Reader.kt`), shop and category (`Guess.kt`), what was already seen (`Log.kt`) |
| `Bell.kt`, `Alerts.kt`, `Lock.kt`, `Widget.kt` | Reminders, trip alerts, app lock, home-screen widget |
| `ui/Theme.kt`, `ui/Motion.kt` | Colours, type, easing, haptics |
| `ui/Nav.kt`, `ui/Shell.kt` | Sheets, back gesture, theme wipe, tab bar, toasts |
| `ui/Home.kt`, `Balance.kt`, `Ledger.kt`, `Lending.kt`, `Insights.kt`, `Budgets.kt`, `Entry.kt`, `More.kt`, `Trips.kt`, `TripPeople.kt`, `PayUi.kt`, `Recap.kt` | The screens |
