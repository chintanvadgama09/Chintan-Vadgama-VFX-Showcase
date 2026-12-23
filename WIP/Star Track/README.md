# Star Track

Scan an Indian food packet, get a rating out of 10, and keep track of what you eat. Native Android (Kotlin, Jetpack Compose). Works offline. Signing in with Google is optional; it adds live sync between phones and friends. **[SETUP.md](SETUP.md)** has the two steps in the Firebase console that switch it on.

## Build

```powershell
.\build.ps1          # signed release, copied to StarTrack.apk
.\build.ps1 test     # unit tests: label reader, rating, search, import/export, sync, colours, levels, quests, streaks, steps, competitions, workouts, yoga, dance, beats
.\build.ps1 debug
```

To try the shrunk release on an emulator: `.\gradlew.bat assembleRelease -Pemulator`.

`startrack-release.jks` and `keystore.properties` sign the app and are not in git. Keep a copy somewhere safe: without them an update cannot be installed over the old version.

## Where things are

| Folder | What |
| --- | --- |
| `scan/` | Text reader, label parser, voting between photos, rating |
| `data/` | Foods, log database, import/export, all app state (`Hub`), sync (`Sync`, `Wire`), friends, the daily plan (`Plan`), levels, quests and badges (`Game`), competitions (`Race`, `Comps`), step counter (`Steps`), workouts: `Gym` (exercises, plan maker, skipping, progress), `Yoga`, `Dance`, `Fit` (what a body changes about a plan), `Flow` (cuts a class or a song into timed steps), `Beat` (makes every sound), `Speak` (what the voice says, in three languages); `Train` is what the app is doing with them |
| `Widget.kt` | Home screen widget |
| `Pulse.kt` | Hourly background job, only when signed in or counting steps: reads the step counter and sends totals to competitions |
| `firestore.rules` | Who may read what in the cloud. Holds CVExpense's rules too |
| `ui/` | Screens, charts, motion. `Poses.kt` holds the poses of every exercise and works out the limbs, `Figure.kt` puts them on the screen. `Setup.kt` makes a plan, `Player.kt` runs a gym workout, `Guide.kt` a yoga or dance session, `Sound.kt` plays the beat and the voice |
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

There are three modes: **Gym, Yoga and Dance**. One is followed at a time and the plans of the others wait inside it (`Train.kept`), because three plans in one week is more than most bodies want. Dance is not called Zumba: that is a registered trademark.

None of the plan code has Android in it, so `GymTest` and `ModesTest` can try thousands of plans. A gym exercise is one line in `LIST` in `Gym.kt`: id, name, muscle, equipment (`/` for "or"), level, motion, unit, how to do it. Poses and dance steps are lines in the `LIST` of `Yoga.kt` and `Dance.kt`. The motion of each is one line in `Poses.kt`. `ModesTest.aSheetOfFigures` writes every pose to `~/.startrack-build/figures/*.html`: look at it after changing one.

**Who a plan is for.** `Fit` takes age, sex, height, weight, daily life, goal, experience, health problems and wishes, and is the only place that turns them into limits: what is left out, rests, warm-up, holds, tempo, breathing, heart rate, starting weights. Each exercise says whom it is not for with letters (`Care.code`, then `j` jumps, `o` past sixty, `v` with a lot of weight, `y` under sixteen, `m` period days). A plan remembers the body it was made for (`Routine.fit`); when that changes the app offers a new one and never swaps it unasked. `Tune` adjusts a session to "too hard" and "too easy".

Health notes and the period switch are part of the profile. They sync to the person's own document only and must never go into the friends' card.

**Sound.** `Beat` makes drums, strings and bells out of sums, so there are no recordings and no licences. A song is a few lines of text, one per instrument. The figure waits for the sound (`Band.lag`), so it stays in time on wireless earphones too. The voice is the phone's own text-to-speech; a language the phone lacks falls back to English.

A plan is a queue of sessions and the weekdays you train on. No session belongs to a date: the next training day simply gets the next session. That is why skipping or missing a day moves everything after it along. A finished workout is an activity in the diary with its sets attached, so it syncs, counts and exports like any other.

Ticking an exercise off fills in its planned sets, and `SetDone.ticked` marks them so that unticking takes back only those.

Burned calories do not raise the day's goal unless `Profile.eatBurned` is on. Profiles set to a trained lifestyle never add them: their goal has the training in it already.

Sources: energy from the [2024 Adult Compendium of Physical Activities](https://pacompendium.com/), limits from the exercise guidelines of the WHO and the ACSM, yoga cautions from the [Common Yoga Protocol](https://www.mea.gov.in/images/pdf/common-yoga-protocol-english.pdf) of the Ministry of Ayush.

## Scanning

The table and the ingredients are two scans, because they are rarely in one frame. `LabelParser.parse` reads the table; `LabelParser.list` finds the ingredients with or without their heading, and is optional everywhere. `LabelTest` runs both on the saved words of real packs in `app/src/test/labels/`.

Typeface: Figtree, SIL Open Font Licence (`licenses/`).