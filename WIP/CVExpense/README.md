# CV Expense

A fast, keyboard-friendly expense tracker. Sign in with Google and your data lives in
Firestore, synced across devices and usable offline. Works on desktop and phone, and can
be installed as an app (PWA).

There is no build step: plain HTML, CSS and ES modules. Firebase loads from Google's CDN.

```
index.html            app shell + sign-in screen
css/app.css           design system, layouts, animations
js/config.js          ← paste your Firebase config here
js/main.js            boot, auth, routing, sidebar + top bar, shortcuts
js/firebase.js        Google sign-in + Firestore cloud store (offline cache)
js/store.js           device-only store (used for "Try it on this device")
js/data.js            categories, money/date formatting, stats, insights, sample data
js/ui.js              odometer, trend chips, tooltips, sheets, toasts
js/charts.js          bar chart, pace line chart, rating dial, sparklines
js/appearance.js      accent colour, text size, spacing, light/dark
js/txn-sheet.js       add/edit entry
js/pad.js             the amount with its calculator keypad
js/lend.js            lending: balances, add/settle/split sheets, person sheet
js/trip.js            trips: sums, pictures, sheets (expense, settle up, invite, join)
js/guess.js           shop names → category, "chai 20" (generated from the Android app)
js/palette.js         Ctrl/⌘ K command palette
js/views/*.js         Overview, Ledger, Friends (lending.js), Trip, Analytics, Budgets, Settings
firestore.rules       security rules for the whole Firebase project (CVExpense and Star Track)
firebase.json         Firebase Hosting + rules config
sw.js, manifest.webmanifest, icon.svg   offline + installable app
```

## 1. Run it locally

From this folder:

```powershell
python -m http.server 5173
```

Then open http://localhost:5173. Before Firebase is set up you can use **Try it on this
device**: entries are saved in the browser only.

## 2. Turn on Google sign-in + cloud sync (about 5 minutes, free tier)

1. Go to https://console.firebase.google.com → **Add project**. Google Analytics is optional.
2. **Project overview → Add app → Web (`</>`)**. Give it a nickname. Skip Hosting for now.
   Copy the `firebaseConfig` object it shows into [`js/config.js`](js/config.js).
3. **Build → Authentication → Get started → Sign-in method → Google → Enable**, choose a
   support email, then **Save**.
4. **Build → Firestore Database → Create database**. Pick a location near you and start in
   **production mode**.
5. In Firestore, open the **Rules** tab, paste the contents of
   [`firestore.rules`](firestore.rules), then **Publish**.
6. Reload the app and click **Continue with Google**.

> `firestore.rules` is also used by Star Track, which shares this Firebase project. Always publish the whole file.

`localhost` is authorised by default. When you deploy somewhere else, add that domain under
**Authentication → Settings → Authorised domains**.

> The values in `config.js` are not secrets. Firebase web keys are meant to be public;
> `firestore.rules` is what keeps each person's data private.

If you used "Try it on this device" first, the app offers to move those entries into your
account the first time you sign in.

## 3. Put it online

**Firebase Hosting** (recommended, same project). Needs Node.js:

```powershell
npm install -g firebase-tools
```
```powershell
firebase login
```
```powershell
firebase use --add
```
```powershell
firebase deploy
```

`firebase.json` is already set up to serve this folder and deploy the Firestore rules.
You get `https://<project>.web.app`.

**GitHub Pages** also works because it's static files. Add the Pages domain to Firebase's
authorised domains.

## 4. Later: Android app

The app is already an installable PWA. On Android Chrome, open the site and use
**Add to Home screen**. For a Play Store app you have two routes:

- **Trusted Web Activity** (wraps the deployed site): use
  [Bubblewrap](https://github.com/GoogleChromeLabs/bubblewrap) or https://www.pwabuilder.com.
  Least work; updates ship when you redeploy the site.
- **Capacitor** (native shell around these files): `npm i @capacitor/core @capacitor/cli @capacitor/android`,
  `npx cap init`, set `webDir` to this folder, `npx cap add android`. For native Google
  sign-in, add `@capacitor-firebase/authentication`, because popup sign-in doesn't run inside a WebView.

For store listings, also export PNG icons (192 and 512 px) from `icon.svg`.

## Using it

| | |
|---|---|
| `N` / `I` / `L` | new expense / income / lending |
| `Ctrl K` | command palette: actions, navigation, search entries |
| `/` | search the ledger |
| `1`–`6` | switch pages |
| Keypad | supports maths, e.g. `1200-350` |
| Phone | swipe a ledger row left to delete; drag a sheet down to close |

Every delete shows an **Undo** toast.

**Language** — English (default), हिन्दी, ગુજરાતી. Switch in Settings → Preferences or from `Ctrl K`; it syncs to your account.

**Lending** — who owes you and whom you owe, with due dates, settle up and split a bill. It never touches your spending, budget or rating. The Android app shows the same people.

**Trips** — add people, note who paid, split equally or by amount, and see the fewest payments that settle everything. Only your own share counts as your spending. Invite friends with a link (`?trip=CODE`) or a code; that needs Google sign-in and the published rules. In a shared trip everybody changes only what they added; admins can change everything and let people in. Choosing admins, the trip budget, pausing joining and the activity list are in the Android app.

**Quick add** — type `chai 20` as the note and leave the amount empty: both the amount and the category fill in.

**Spend rating (0–5)** — set a monthly budget (and optionally a max limit) on the Budgets page. The rating projects your month-end spend from your recent daily pace (one-off big days are smoothed out):
up to 60% of budget = 5 · up to the budget slides to 3 · budget → max limit falls to 1 · past the max heads to 0.
Already over budget caps it at 2.5; already past the max is a flat 0. A tighter max limit makes the score fall faster.

## Data model

```
users/{uid}/transactions/{id}  { type: "expense"|"income", amount, category, date: "YYYY-MM-DD",
                                 method, note, createdAt, updatedAt? }
users/{uid}/meta/settings      { currency, monthlyBudget, maxLimit, lang, accent, catBudgets: {catId: amount}, customCats: [...],
                                 recurring: [...] }   // monthly repeats, added by the Android app
users/{uid}/meta/person_{id}   { kind: "person", name, phone, due, createdAt,
                                 entries: { id: { dir: "gave"|"got", amount, date, note, createdAt } } }
users/{uid}/meta/trip_{id}     { kind: "trip", … }   // a trip that is not shared yet, plus me: personId
trips/{id}                     { kind: "trip", name, look, cur, done, createdAt, owner, code, uids: [...],
                                 admins?: [uid], ask?, paused?, asks?: { uid: { name, at } }, budget?,
                                 log: { id: { u, a, at, k, id, n?, v? } }, last,   // every change adds one line; the rules check it
                                 people: { id: { name, at, uid?, upi? } },          // items also carry u: the account that added them
                                 items: { id: { kind: "spend", amount, note, date, by, createdAt, category, mode, split: { personId: amount } }
                                            | { kind: "pay", amount, note, date, by, to, createdAt } } }
trip_codes/{code}              { trip, name, by }    // the invitation
```
