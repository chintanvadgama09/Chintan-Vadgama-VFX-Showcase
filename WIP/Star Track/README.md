# Star Track

Scan an Indian food packet, get a rating out of 10, and keep track of what you eat. Native Android (Kotlin, Jetpack Compose). Works offline. Signing in with Google is optional; it adds live sync between phones and friends. **[SETUP.md](SETUP.md)** has the two steps in the Firebase console that switch it on.

## Build

```powershell
.\build.ps1          # signed release, copied to StarTrack.apk
.\build.ps1 test     # unit tests: label reader, rating, search, import/export, sync, colours, levels, quests, streaks, steps, competitions
.\build.ps1 debug
```

To try the shrunk release on an emulator: `.\gradlew.bat assembleRelease -Pemulator`.

`startrack-release.jks` and `keystore.properties` sign the app and are not in git. Keep a copy somewhere safe: without them an update cannot be installed over the old version.

## Where things are

| Folder | What |
| --- | --- |
| `scan/` | Text reader, label parser, voting between photos, rating |
| `data/` | Foods, log database, import/export, all app state (`Hub`), sync (`Sync`, `Wire`), friends, the daily plan (`Plan`), levels, quests and badges (`Game`), competitions (`Race`, `Comps`), step counter (`Steps`) |
| `Widget.kt` | Home screen widget |
| `Pulse.kt` | Hourly background job, only when signed in or counting steps: reads the step counter and sends totals to competitions |
| `firestore.rules` | Who may read what in the cloud. Holds CVExpense's rules too |
| `ui/` | Screens, charts, motion |
| `tools/` | Rebuilds `foods.tsv`, and the logo (`logo.py`). Tests the privacy rules (`test_rules.py`) |
| `app/src/debug/` | Test screens. Never in a normal release |

## Food data

- Indian Nutrient Databank (INDB): 972 recipes. Frying oil corrected, and cooking water added back where a recipe was measured dry. The 42 whose energy or salt cannot be right are left out. The repository states no licence.
- USDA FoodData Central: 263 basics. Public domain.
- Open Food Facts: 11,576 packaged products in search, and about 3,000 more barcodes. `tools/fetch_off.py` reads the public export and keeps what is sold in India (37,356 products); `tools/packs.py` cleans it. More than half list no nutrition at all and are left out, and so are those whose energy does not fit their protein, carbs and fat, and those that give one serving as per 100 g. The same product under another barcode is a `=` line in `foods.tsv`; flag `B` marks a product that only its barcode finds.
- `foods.tsv` contains information from Open Food Facts, made available under the Open Database Licence (ODbL), and is shared under the same licence.
- 335 street and regional dishes, soups and pulaos, worked out from standard recipes.

The rating (`scan/Rating.kt`) follows the 2023 Nutri-Score on a 0-10 scale. Fats and oils are judged by how saturated their fat is. The sugar that is naturally in milk and fruit does not count as added sugar. Fruit, vegetables and pulses earn points for what they are, and protein from red meat counts for less. `RatingTest` holds 63 foods whose band is not in doubt: run it after any change to the rating or the data.

Typeface: Figtree, SIL Open Font Licence (`licenses/`).