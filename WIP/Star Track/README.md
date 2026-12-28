# Star Track

Scan an Indian food packet, get a rating out of 10, and keep track of what you eat. Native Android (Kotlin, Jetpack Compose). Works offline. Signing in with Google is optional; it adds live sync between phones and friends. **[SETUP.md](SETUP.md)** has the two steps in the Firebase console that switch it on.

## Build

```powershell
.\build.ps1          # signed release, copied to StarTrack-<version>.apk
.\build.ps1 test     # unit tests: label reader, rating, search, sentences, meal ideas, import/export, sync, colours, levels, quests, streaks, steps, sleep, vrat days, fasting, weekly report, competitions, workouts, injuries, questions, yoga, dance, the 3D figure, beats, versions, and the Cycle section: predictions, patterns, the assistant, reminders, what a pregnancy changes
.\build.ps1 debug
```

To try the shrunk release on an emulator: `.\gradlew.bat assembleRelease -Pemulator`.

`startrack-release.jks` and `keystore.properties` sign the app and are not in git. Keep a copy somewhere safe: without them an update cannot be installed over the old version.

## Versions

The version is in one place, `versionCode` and `versionName` in `app/build.gradle.kts`. The settings show it and `build.ps1` names the APK after it.

The app looks once a day for a newer one in the [Releases](https://github.com/chintanvadgama09/Chintan-Vadgama-VFX-Showcase/releases) of this repository (`data/Update.kt`). To hand out a version: raise both numbers, run `.\build.ps1`, make a release on GitHub with any tag, and drop `StarTrack-x.y.z.apk` into it. The file name is what counts, so it must stay as the script made it. Drafts and pre-releases are ignored. What the app says is new is at the end of `ui/Tour.kt`: one list for women, one for men. A version with nothing in it for somebody does not open the list by itself.

## Where things are

| Folder | What |
| --- | --- |
| `scan/` | Text reader, label parser, voting between photos, rating |
| `data/` | Foods, log database, import/export, all app state (`Hub`), sync (`Sync`, `Wire`), friends, the daily plan (`Plan`), levels, quests and badges (`Game`), competitions (`Race`, `Comps`), step counter (`Steps`), workouts: `Gym` (exercises, plan maker, skipping, progress), `Yoga`, `Dance`, `Fit` (what a body changes about a plan), `Flow` (cuts a class or a song into timed steps), `Load` (what every exercise asks of every joint), `Quiz` (the questions before a plan), `Beat` (makes every sound), `Speak` (what the voice says, in three languages), `Learn` (what the figure's page says: names of the poses, breathing, common mistakes, what to look for on YouTube), `Lead` (which moment of a move belongs to which moment of a class), `Worked` (which muscles something trained); `Train` is what the app is doing with them. `Eaten` reads "2 roti, dal and chaas", `Suggest` finds what to eat now, `Moon` works out the vrat days, `Fast` is the fasting timer, `Health` reads Health Connect, `Report` writes the week up, `Update` looks for a newer version |
| `cycle/` | The Cycle section, for women only: see below |
| `body/` | The 3D figure: the two bodies, their bones, how every exercise goes, and the things around it. No Android in it |
| `Widget.kt` | Home screen widget |
| `Pulse.kt` | Two background jobs. About every hour, when signed in or counting steps: the step counter, the diary and competitions. Every quarter of an hour, only with friends on: requests, cheers and new friends, which become notifications. Android allows nothing faster without a paid push service |
| `Remind.kt` | Reminders. Android may deliver one an hour late, so one that is due is left alone, and one that Android has lost (a restart, an app that was stopped) is planned again |
| `firestore.rules` | Who may read what in the cloud. Holds CVExpense's rules too |
| `ui/` | Screens, charts, motion. `Studio.kt` draws the 3D figure on a thread of its own and `Painter.kt` has the light and the muscles; `Model.kt` is the figure as a part of a screen, `Show.kt` everything around it, `Library.kt` all exercises and the maps of muscles. `Poses.kt` and `Figure.kt` are the flat figures from before, for a phone that cannot do it. `Setup.kt` makes a plan, `Player.kt` runs a gym workout, `Guide.kt` a yoga or dance session, `Sound.kt` plays the beat and the voice. `Tour.kt` is the first look round and the version card |
| `tools/` | Rebuilds `foods.tsv`, the logo (`logo.py`) and the two bodies (`body.py`). Tests the privacy rules (`test_rules.py`) |
| `app/src/debug/` | Test screens. Never in a normal release |

## Food data

- Indian Nutrient Databank (INDB): 972 recipes. Frying oil corrected, and cooking water added back where a recipe was measured dry. The 42 whose energy or salt cannot be right are left out. The repository states no licence.
- USDA FoodData Central: 263 basics. Public domain.
- Open Food Facts: 11,576 packaged products in search, and about 3,000 more barcodes. `tools/fetch_off.py` reads the public export and keeps what is sold in India (37,356 products); `tools/packs.py` cleans it. More than half list no nutrition at all and are left out, and so are those whose energy does not fit their protein, carbs and fat, and those that give one serving as per 100 g. The same product under another barcode is a `=` line in `foods.tsv`; flag `B` marks a product that only its barcode finds.
- `foods.tsv` contains information from Open Food Facts, made available under the Open Database Licence (ODbL), and is shared under the same licence.
- 358 street, home and regional dishes, soups and pulaos, worked out from standard recipes.

**Sentences.** `Eaten` cuts a sentence into numbers, units and names, in English, Hindi and Gujarati, in their own letters or in Latin ones, and works offline. Everyday names and the size of one of each are lines in `DAILY`. `EatenTest` holds some fifty sentences with what they have to mean: add the one that went wrong before fixing it. What somebody corrects by hand is remembered for that phone.

**What to eat now.** `Suggest` puts together plates from `Suggest`'s own menu, the foods somebody logs often and their own foods, and keeps those that fit the calories, protein, salt, sugar and saturated fat left today. Diet, allergies and vrat days come first.

The rating (`scan/Rating.kt`) follows the 2023 Nutri-Score on a 0-10 scale. Fats and oils are judged by how saturated their fat is. The sugar that is naturally in milk and fruit does not count as added sugar. Fruit, vegetables and pulses earn points for what they are, and protein from red meat counts for less. `RatingTest` holds 63 foods whose band is not in doubt: run it after any change to the rating or the data.

## Workouts

There are three modes: **Gym, Yoga and Dance**. One is followed at a time and the plans of the others wait inside it (`Train.kept`), because three plans in one week is more than most bodies want. Dance is not called Zumba: that is a registered trademark.

None of the plan code has Android in it, so `GymTest` and `ModesTest` can try thousands of plans. A gym exercise is one line in `LIST` in `Gym.kt`: id, name, muscle, equipment (`/` for "or"), level, motion, unit, how to do it. Poses and dance steps are lines in the `LIST` of `Yoga.kt` and `Dance.kt`. How each is shown is one line too, see the figure below.

**The figure.** A body in 3D shows every exercise. Nothing is recorded: the phone works it out, so it can be turned, slowed down and stopped anywhere, works offline and takes little room. Each exercise is one line in `GymMoves.kt`, `YogaMoves.kt` or `DanceMoves.kt`: its poses, how long each takes, what is in the hands and the room, and the muscles that work, help and are stretched. How to write one is at the top of `Move.kt` and `Pose.kt`. A pose says where hands and feet should be; `Pose.kt` finds out how the body gets there without bending a joint further than a person can, for the man and for the woman. In a class the figure does not run by itself: `Lead` says which moment to show, so it breathes and changes sides with the voice, and dances on the beat that is heard.

`MoveTest` tries all of them on both bodies. It fails when an exercise has no move, when a joint bends the wrong way, and when anything in a class goes too fast or jumps. `Look`, next to it, draws moves on the PC without a phone, and `ModelActivity` in the test builds shows them on one: `adb shell am start -n cvapps.startrack/.ModelActivity --es id squat`, or `--es id "'y.*'"` for the pictures of many.

The bodies are made by `python tools/body.py --fetch` from the free figures of MakeHuman.

**Who a plan is for.** `Fit` takes age, sex, height, weight, daily life, goal, experience, health problems and wishes, and is the only place that turns them into limits: what is left out, rests, warm-up, holds, tempo, breathing, heart rate, starting weights. Each exercise says whom it is not for with letters (`Care.code`, then `j` jumps, `o` past sixty, `v` with a lot of weight, `y` under sixteen, `m` period days). A plan remembers the body it was made for (`Routine.fit`); when that changes the app offers a new one and never swaps it unasked. `Tune` adjusts a session to "too hard" and "too easy".

**Injuries.** Eight digits per exercise in `Load.kt` say how much it asks of the knee, hip, ankle, lower back, neck, shoulder, elbow and wrist, from 0 to 3. `Hurt` says how much a joint may still take: injured or healing now 0, often sore 1, an old injury 2. One rule compares the two, for all three modes. An exercise without digits counts as 3 everywhere, so forgetting one keeps it out of the plan instead of hurting somebody, and `LoadTest` fails until it has them. A plan from before that breaks the rule is offered a repair (`Maker.mend`), which swaps only what does not fit.

**Questions.** `Quiz` decides which questions come before a plan. The ones no good plan can be made without have to be answered; the rest can be skipped one by one or all at once, and nothing is asked that would not change the plan.

Health notes and the switch for period days are part of the profile. They sync to the person's own document only and must never go into the friends' card.

**Sound.** `Beat` makes drums, strings and bells out of sums, so there are no recordings and no licences. A song is a few lines of text, one per instrument. The figure waits for the sound (`Band.lag`), so it stays in time on wireless earphones too. The voice is the phone's own text-to-speech; a language the phone lacks falls back to English.

A plan is a queue of sessions and the weekdays you train on. No session belongs to a date: the next training day simply gets the next session. That is why skipping or missing a day moves everything after it along. A finished workout is an activity in the diary with its sets attached, so it syncs, counts and exports like any other.

Ticking an exercise off fills in its planned sets, and `SetDone.ticked` marks them so that unticking takes back only those.

A workout nobody touches for three hours counts as forgotten (`Live.left`). Those hours are not training time, and it never stands in the way of the next day.

Burned calories do not raise the day's goal unless `Profile.eatBurned` is on. Profiles set to a trained lifestyle never add them: their goal has the training in it already.

Sources: energy from the [2024 Adult Compendium of Physical Activities](https://pacompendium.com/), limits from the exercise guidelines of the WHO and the ACSM, yoga cautions from the [Common Yoga Protocol](https://www.mea.gov.in/images/pdf/common-yoga-protocol-english.pdf) of the Ministry of Ayush.

## The Cycle section

Only there when the profile says woman. A man sees no trace of it, and nothing in his app runs differently.

| File | What |
| --- | --- |
| `Cycle.kt` | The periods, and what follows from them: `Story` finds the usual length, the next periods with how sure that is, ovulation and the fertile days. A temperature that stays up or a positive ovulation test counts for more than the calendar |
| `Days.kt` | What one day can hold: bleeding, signs, mood, sleep, temperature, tests, a note |
| `Patterns.kt` | What the days have in common. Everything is counted, a pattern needs two cycles, and flags say when a doctor should know |
| `Bump.kt` | A pregnancy: weeks, sizes, check-ups, kicks, contractions, weight |
| `Book.kt`, `assets/health.txt` | The library, a text file. How a line is read is at the top of `Book.kt` |
| `Ask.kt` | The assistant. It looks up, it never makes anything up: every answer is a page of the library, or counted from her own days. Danger comes before everything else |
| `Gentle.kt`, `Beyond.kt`, `Lesson.kt` | What it changes elsewhere: exercises that are out, plans that move along with a pregnancy, no fasting, food; and four short yoga classes |
| `Rows.kt`, `Her.kt` | Its own database, and the state the screens read |
| `Vault.kt`, `HerSync.kt` | The copy in her own account, if she turns it on: locked on the phone first, with a password only she knows |
| `Nudge.kt` | Its reminders. They say nothing private unless she allows it |
| `Gate.kt` | The lock |
| the others | The pages. `Dash.kt` is the first one, `Look.kt` has the colours and the parts |

**Private.** What she writes down is in a file of its own that Android's cloud backup leaves out. It is never in the friends' card, the widget or a log. The weekly report only leaves out advice that would not fit a pregnancy, and does not say why. Without the switch for sync nothing of it leaves the phone. Only a question that is spoken goes through the phone's own voice input, which may use the internet, and the app says so. With it, documents whose names begin with `cyc` lie next to the diary, and nobody can read them without her password, not even in the Firebase console. A forgotten password cannot be brought back; the phone still has everything. The backup file she saves by hand has it in plain text, and the app says so. While the section is locked, other pages say that something is different, never what.

**Under 18** there are no fertile days, no pregnancy, no sex or pregnancy tests in the diary, no breast check, and pages for adults are left out or written differently (`# id | title | 18` in `health.txt`).

**Changing the library.** Every topic names its sources (`@`), and `AskTest` fails when one is missing, when a topic points at another that is not there, or when the questions of the library no longer find their own pages. The numbers are from the NHS, the WHO, the ICMR and NIN, India's Ministry of Health, ACOG and FIGO, a baby's weight from Hadlock 1991. Where India's advice differs, India's is used. Write in your own words, say when to see a doctor (`!`), and never name a dose that a doctor has to choose.

It is information, not a diagnosis, and not contraception. The app says so where it matters.

`CycleTest`, `PatternTest`, `AskTest`, `HerTest`, `GentleTest` and `WordsTest` go with it. `GentleTest` makes some 17,000 plans and looks for one exercise that should not be there.

## Fasting and vrat

`Moon` works out sunrise, the lunar day and the lunar month for Ujjain with the series from Meeus, *Astronomical Algorithms*, and `Vrats` turns them into Ekadashi, Pradosh, Purnima, Sankashti, Navratri and the rest. There is no table to run out. `FastTest` compares Ekadashi of 2026 and 2027, and Pradosh, Purnima and Sankashti of 2026, with published calendars. Family calendars can still differ by a day, and the app says so.

Vrat food is judged by name (`Vrats.because`): what holds grain, pulses, onion, garlic, egg, meat or alcohol is out. The timer never offers more than 20 hours, and 12 to anybody under 18 or underweight. A kept fast neither breaks a streak nor adds to one.

## Watch and health data

`Health` reads steps, sleep, heart rate and weight from Android's Health Connect, only what is allowed there, and never writes. One number a day is kept. The same steps from the phone and the watch are not added up: the larger number counts. Android's own total leaves out apps that are not on its list of sources; when it is empty, the app adds up the last week itself and takes the app with the most. It is never in the friends' card.

## Friends

A person has one code on all their phones. After every start `Friends.findCode` compares it with the cloud before the card goes out, so a second phone neither brings back an old code nor a card that was switched off elsewhere. What the app has told you once is remembered on the phone and not told again.

## Weekly report

`Report` is plain arithmetic over seven days, so `ReportTest` can try any week. It names up to four things that went well and exactly one to try, does not praise eating too little or losing more than a kilo a week, and leaves the weight out of the shared picture unless asked.

## Scanning

The table and the ingredients are two scans, because they are rarely in one frame. `LabelParser.parse` reads the table; `LabelParser.list` finds the ingredients with or without their heading, and is optional everywhere. `LabelTest` runs both on the saved words of real packs in `app/src/test/labels/`.

Typeface: Figtree, SIL Open Font Licence. The 3D bodies: made from MakeHuman, CC0. Both are in `licenses/`.