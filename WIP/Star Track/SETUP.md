# Turning on Google sign-in, sync and friends

Star Track uses the Firebase project you already have for CVExpense (`cv-expense-ef7de`), on its free plan. No card, no new project, no file to download.

**Both steps below were done on 21 December 2026.** They are kept here in case the project or the signing key ever changes. They are made in the [Firebase console](https://console.firebase.google.com/project/cv-expense-ef7de) and take about 5 minutes. Without them everything else in the app works, and "Continue with Google" says what is missing.

## 1. Tell Firebase about the app

1. Open **Project settings** (the gear) > **General** > **Your apps** > **Add app** > **Android**.
2. Package name: `cvapps.startrack`
3. Nickname: `Star Track`
4. **Register app**, then close the remaining pages: `google-services.json` is not needed.
5. Back in **Your apps**, open Star Track, choose **Add fingerprint**, paste this SHA-1 and **Save**:

   ```
   D3:96:BB:97:45:31:35:DC:4F:E2:2D:43:43:54:32:D5:29:80:86:BF
   ```

To sign in with builds from `build.ps1 debug` as well, open the new app in Project settings and use **Add fingerprint** for `36:62:2C:BC:EA:3A:D3:F1:01:06:04:DD:DE:16:C1:85:F8:40:78:C0`.

## 2. Publish the privacy rules

1. Open **Firestore Database** > **Rules**.
2. Replace everything there with the contents of [`firestore.rules`](firestore.rules), then **Publish**.

A project has one set of rules for all its apps, so this file holds CVExpense's rules too, unchanged. **From now on, publish this file and not `CVExpense/firestore.rules`**: that one does not know Star Track and would switch its sync off. The same goes for `firebase deploy` in the CVExpense folder: use `firebase deploy --only hosting` there.

Wait about 5 minutes, then sign in from the app's profile page.

**Version 1.2 needed this step again** (done on 22 December 2026). Its rules add competitions and the level on a friend's card. Without them, 1.2 keeps syncing and friends work as before, but competitions say "The cloud said no" and friends see a rank instead of a level.

**Version 2.2 does not need it.** The locked copy of the Cycle section goes where the diary already is, and the published rules cover it.

## If it does not work

| The app says | Do this |
| --- | --- |
| Google does not know this app yet | Step 1 is missing, or the SHA-1 belongs to another key. "Copy SHA-1" in the message copies the right one. A new entry can take a few minutes. |
| Firebase said no / refused the last sync | Step 2 is missing, or CVExpense's own rules were published later. |
| Add a Google account to this phone first | Android settings > Passwords & accounts. |

## What is stored, and who can read it

| Where | What | Who |
| --- | --- | --- |
| `startrack/{you}` | Diary, weight, water, your own foods, saved meals, your plan and what you ticked off, settings | Only you |
| `startrack_cards/{you}` | Name, colour, level, streak, stars this week, and today's meals if you switch that on | You and friends you accepted |
| `startrack_codes` | Friend codes. They can be looked up one at a time, never listed | Anyone signed in who knows the code |
| `startrack_comps/{id}` | A competition: its name, dates, what it counts, who was asked | The people in it. Only friends of whoever started it can be asked |
| `startrack_comps/{id}/p/{you}` | Your name, colour and totals for what it counts | The people in it. Only you can write yours |

"Sign out" on the profile page can also delete all of it from the cloud.

Free limits are 50,000 reads and 20,000 writes a day for the whole project. By my estimate one person uses a few hundred of each a day at most, even with ten friends.

## Testing the rules

`tools/test_rules.py` attacks the rules as four different people, on a local copy of Firestore. It never touches the real project. The commands are at the top of the file.
