# Basil 3.0

Offline-first Android meal planner: weekly plans, shopping list, kitchen (fridge/freezer), nutrition tracking,
Health Connect, barcode scanning, cook mode. Package `it.banta.basil`, minSdk 26, **targetSdk 36**, Java compiled against API 36 (resources linked against 34).

## Build

```
./build.sh
```

Order: `tools/validate_assets.py` → `tools/check_strings.py` → `aapt` resources → **unit tests** (`tests/`) → `javac` → `dx` → zipalign → sign.
Any failure stops the build. Signing passwords come from `BASIL_STORE_PASS`/`BASIL_KEY_PASS` or `keystore.properties`
(never committed). Output: `out/Basil-<version>.apk`.

### Why no Gradle (trade-offs)

- **No AAR dependencies are needed.** Health Connect is the platform API built into Android 14+ (`android.health.connect`),
  barcodes are decoded by `Barcode.java` (pure Java EAN-13/EAN-8/UPC-A) on Camera2 frames, JSON uses the platform `org.json`.
- **Cost:** no R8/ProGuard shrinking (the APK is ~0.5 MB, so little to gain), `dx` only accepts Java 8 bytecode (so: no lambdas
  in app code), and aapt v1 instead of aapt2. Health Connect on Android 13 and older (Play-store app) is not supported;
  that would need the Jetpack `connect-client` AAR and a Gradle build.
- **If you move to Gradle later:** keep `minSdk 26`, `compileSdk 36`, `targetSdk 36`; add `androidx.health.connect:connect-client`
  only if Android 13 support matters; enable R8 (strings are looked up through the generated `StringIds`, so no keep rules are needed for them).
- **targetSdk 36 consequences handled:** edge-to-edge insets (`MainActivity.applyInsets`), predictive back
  (`OnBackInvokedCallback`, only registered when Back stays inside the app), per-app language (`locales_config`).
- **Google Play:** `play/build_bundle.sh` makes the Play bundle, without `USE_EXACT_ALARM`. Forms, signing and listing: `play/README.md`.

## Code map

| Area | Files |
|---|---|
| Activity & screens (one activity, screens chained by inheritance) | `MainActivity` → `CookScreen` → `EditorScreen` → `SettingsScreen` → `RecipeScreen` → `ShopScreen` → `PlanScreen` → `Ui` (shared state + view toolkit) |
| Other screens | `NutriScreen` (Nutrition tab), `Extras` (Kitchen tab, link import, shop finder, barcode flows), `ScanActivity` (camera) |
| Domain (no `android.*`, unit-tested) | `Core` (data, planner, shopping), `Nutrition`, `Kitchen`, `Importer`, `Shops`, `Barcode`, `Food`, `Legacy` |
| Persistence | `Db` (SQLite, versioned schema), `Prefs` (facade over `Db`; settings live in the `meta` table; v1.9 migration, backup), `Migration` (backup formats 1–3) |
| Platform | `Health` (Health Connect), `Reminders`, `Timers`, `PlanWidget`, `Sync` (WebDAV), `Strings`/`Tr` (localisation) |

## Data & migration

- v1.9 kept everything as JSON strings in SharedPreferences. On first start of 2.0, `Prefs.migrate()` moves them into
  SQLite in one transaction, copies the old values to `basil_v19_backup`, then removes them. Tested in `Tests.migration()`.
- Backups (file or WebDAV) are **format 3**: `{app, format, schema, prefs, tables}`. Formats 1 (v1.9) and 2 (2.0) still import.
- Recipes: `assets/recipes.txt` (canonical ids, ingredients, English) + `assets/recipes_it.txt` (Italian text by id).
  `tools/validate_assets.py` enforces EN/IT parity at build time.
- UI text: `res/values/strings.xml` + `res/values-it/strings.xml`. Code keeps calling `tr("English text")`;
  `Strings.init` maps English → current language from resources via the generated `StringIds` table (no reflection). `tools/add_strings.py pairs.txt` adds EN|IT pairs.

## Tests

`tests/java/it/banta/basil/Tests.java` (plain JVM, no JUnit): nutrition maths, balancing, scaling, unit merging, timers,
importer (JSON-LD, microdata, plain HTML), v1.9 migration formats, kitchen rollover, Cook & Log, use-it-up ranking,
lead-time detection, training/rest targets, gap flags, barcode decoding on synthetic frames, Open Food Facts parsing.

`sh tests/android/run.sh` runs the real app on the JVM (Robolectric, Android 8, 14 and 16): clean install, upgrades from data
written by the real 1.9–2.5 code, old backups, Undo, folding and unfolding on every page, every recipe, and a layout check of every
screen (folded, unfolded, landscape, dark, large text, both languages). It needs Maven once and is not part of `build.sh`.
`sh web/run_tests.sh` checks the iPhone version and that both give the same results.

## 3.0 notes
- **New interface on Android and iPhone, same structure on both.** Icon tabs (Plan, Shop, Recipes, Kitchen, Nutrition), Settings
  behind the title bar as a list of ten topics, two columns when unfolded, a side rail in landscape. `ic_*.xml` are generated from
  the web icons by `tools/make_icons.py`.
- **Plan** opens on today; each meal has one main button, Swap, and everything else in its ⋯ menu.
- **New:** pick any recipe for a meal, edit a use-by date, "Cook with these" for food to use soon, portions to freeze when cooking
  extra (bought, cooked and put in the freezer), recipe filters by meal and time.
- **Undo** after Cook & Log also takes back the food log and history entry. Replacing or skipping a meal clears links to its extra portions
  (`Planner.replace`).
- **Data is unchanged:** schema 4, backup format 3, same sync files, so 2.5 and 3.0 can sync with each other.
- **Unknown ingredients:** an own recipe whose ingredient was deleted used to lose the line quietly, allergens included. The line is now kept
  as "not checked" (`Legacy.lostLine` / `B.lostLine`), so the recipe isn't planned automatically while allergies or a diet are set.
- **Start-up:** `applyWindowColors()` asked for the insets controller before the window had content; Android 11+ threw an error that was
  caught and hidden, and bar icon colours were skipped. Fixed.

## 2.5 notes
- **Receipts by shop basket:** "What did I pay?" compares a receipt only with the lines bought at that shop (with a
  split list it asks which shop). `receipts.known_est` (schema 4) keeps the part priced by your own typed prices,
  which is left out of the correction: ratio = (paid − known) / (estimate − known), falling back to paid / estimate for
  older rows or a modelled part under €1. Likely total = Σ shops (known + model × that shop's factor).
- **Schema 4:** `ALTER TABLE receipts ADD COLUMN known_est REAL NOT NULL DEFAULT 0` inside `onUpgrade`; backups stay
  format 3, older backups import with `known_est = 0`; the merge treats a missing `known_est` and 0 as equal.
- **Undo on Android:** deleting a receipt (🗑) and noting thrown-away food both offer Undo. Thrown-away food is written
  in one transaction (`Db.wasteAndFridge` / `Db.undoWaste`); Undo restores only that item and is dropped on a tab
  switch or any other kitchen edit, so a late tap can't overwrite newer changes.
- **Merge rules:** water glasses changed on both phones add up as changes from the shared copy (larger count when
  there's no shared copy); kitchen quantities combine as changes (used up on both → gone; used up vs restocked →
  clash; added on both since the last sync → the larger amount and the earlier expiry); rows added on both phones in
  the same millisecond (`food_log`, `weights`, `receipts`, `waste`) are both kept, the one whose text sorts later
  moved to the next free millisecond, identically on Android and iPhone. Shared cases: `tests/fixtures/merge-deltas.json`.
- New own-recipe ids get 4 random hex digits.

## 2.4 notes
- Receipts correct the estimate per shop once that shop has 2+ receipts (`Kitchen.receiptFactor(receipts, stores, store)`).
- Food thrown away twice in 60 days is flagged on the shopping list; the Kitchen names what's thrown away most.
- "Share the week" (Android Plan tab, iPhone Week menu) shares the same text on both (`Data.weekText` / `B.weekText`,
  checked by the parity test with a per-meal servings override and a partial-week list).
- iPhone: tap a receipt to delete it; "Undo" after noting thrown-away food.

## 2.3 notes
- **Sync merge:** `SyncMerge` (Java) and `B.mergeTables` (core.js) do a three-way merge per table and record against the
  copy both phones had at the last sync (`files/sync-base.json` on Android, `state.syncBase` on iPhone). Record keys are in
  `SyncMerge.key`; the settings row merges field by field; device bookkeeping (`sync*`, `auditAt`…) never syncs.
  `tests/fixtures/merge-case.json` is checked by both test suites, so the two phones merge alike.
- **Schema 3:** `receipts` and `waste` tables, indexes on history/freezer/fridge/food_log, `PRAGMA optimize` on open.
  `Migration.SCHEMA = 3`; backups stay format 3 (a missing table imports as empty, so 2.2 backups still load).
- **Security:** the WebDAV password is sealed with an Android Keystore AES-GCM key (`SecretBox`); backups can be locked
  with a passphrase (`BackupCrypto` / `B.encryptBackup`: PBKDF2-SHA256 200 000 rounds → AES-256-GCM). The frozen fixture
  `tests/fixtures/encrypted-v20-backup.json` is opened by both suites, and the JS encryption is byte-identical to Java's.
- `build.sh` now rebuilds the iPhone version at the end (`SKIP_WEB=1` to skip), so both always come from the same assets.
- `assets/substitutions.txt`: swaps (from|to|ratio|note EN|note IT), validated at build time.

## 2.1 build notes
- `sdk/` is not in the source zip. Put `android-36.jar` (Java compile) and `android-34.jar` (resource link) there. The 36 jar used here came from github.com/Sable/android-platforms.
- Needs `aapt2` (resources) and `aapt` (only to add classes.dex), dx, zipalign, apksigner.
- Frozen migration fixtures live in `tests/fixtures/`; never regenerate them, add new ones for new formats.

## Download
Get the install files from the [latest release](https://github.com/Sebastian-Cammilli/Basil/releases/latest):
- **Basil-3.0.apk**: Android (8.0+). Signed with the Google Play key, so it can't install over 2.5 or earlier: export a backup,
  uninstall, install 3.0, import the backup.
- **Basil-iPhone-3.0.zip**: Basil for iPhone (see `web/share/HOW-TO-INSTALL.md`).
