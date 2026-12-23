# Star Track

Scan an Indian food packet, get a rating out of 10, and keep track of what you eat. Native Android (Kotlin, Jetpack Compose). Works offline. Signing in with Google is optional; it adds live sync between phones and friends. **[SETUP.md](SETUP.md)** has the two steps in the Firebase console that switch it on.

## Build

```powershell
.\build.ps1          # signed release, copied to StarTrack.apk
.\build.ps1 test     # unit tests: label reader, rating, search, import/export, sync, colours, levels, quests, streaks, steps, competitions, workouts
.\build.ps1 debug
```

To try the shrunk release on an emulator: `.\gradlew.bat assembleRelease -Pemulator`.

`startrack-release.jks` and `keystore.properties` sign the app and are not in git. Keep a copy somewhere safe: without them an update cannot be installed over the old version.

## Where things are

| Folder | What |
| --- | --- |
| `scan/` | Text reader, label parser, voting between photos, rating |
| `data/` | Foods, log database, import/export, all app state (`Hub`), sync (`Sync`, `Wire`), friends, the daily plan (`Plan`), levels, quests and badges (`Game`), competitions (`Race`, `Comps`), step counter (`Steps`), workouts (`Gym` holds the exercises, the plan maker, skipping and progress; `Train` is what the app is doing with them) |
| `Widget.kt` | Home screen widget |
| `Pulse.kt` | Hourly background job, only when signed in or counting steps: reads the step counter and sends totals to competitions |
| `firestore.rules` | Who may read what in the cloud. Holds CVExpense's rules too |
| `ui/` | Screens, charts, motion. `Figure.kt` draws the moving figure for each exercise from a few poses |
| `tools/` | Rebuilds `foods.tsv`, and the logo (`logo.py`). Tests the privacy rules (`test_rules.py`) |
| `app/src/debug/` | Test screens. Never in a normal release |

## Food data

- Indian Nutrient Databank (INDB): 972 recipes. Frying oil corrected, and cooking water added back where a recipe was measured dry. The 42 whose energy or salt cannot be right are left out. The repository states no licence.
- USDA FoodData Central: 263 basics. Public domain.
- Open Food Facts: 11,576 packaged products in search, and about 3,000 more barcodes. `tools/fetch_off.py` reads the public export and keeps what is sold in India (37,356 products); `tools/packs.py` cleans it. More than half list no nutrition at all and are left out, and so are those whose energy does not fit their protein, carbs and fat, and those that give one serving as per 100 g. The same product under another barcode is a `=` line in `foods.tsv`; flag `B` marks a product that only its barcode finds.
- `foods.tsv` contains information from Open Food Facts, made available under the Open Database Licence (ODbL), and is shared under the same licence.
- 335 street and regional dishes, soups and pulaos, worked out from standard recipes.

The rating (`scan/Rating.kt`) follows the 2023 Nutri-Score on a 0-10 scale. Fats and oils are judged by how saturated their fat is. The sugar that is naturally in milk and fruit does not count as added sugar. Fruit, vegetables and pulses earn points for what they are, and protein from red meat counts for less. `RatingTest` holds 63 foods whose band is not in doubt: run it after any change to the rating or the data.

## Workouts

`data/Gym.kt` has no Android in it, so `GymTest` can try thousands of plans. An exercise is one line in `Moves.LIST`: id, name, muscle, equipment (`/` for "or"), level, motion, unit, how to do it. Its motion is one line in `Figure.kt`.

A plan is a queue of sessions and the weekdays you train on. No session belongs to a date: the next training day simply gets the next session. That is why skipping or missing a day moves everything after it along. A finished workout is an activity in the diary with its sets attached, so it syncs, counts and exports like any other.

Ticking an exercise off fills in its planned sets, and `SetDone.ticked` marks them so that unticking takes back only those. The tab is called Workouts, not Gym, because yoga and zumba are meant to join it.

Burned calories do not raise the day's goal unless `Profile.eatBurned` is on. Profiles set to a trained lifestyle never add them: their goal has the training in it already.

## Scanning

The table and the ingredients are two scans, because they are rarely in one frame. `LabelParser.parse` reads the table; `LabelParser.list` finds the ingredients with or without their heading, and is optional everywhere. `LabelTest` runs both on the saved words of real packs in `app/src/test/labels/`.

Typeface: Figtree, SIL Open Font Licence (`licenses/`).