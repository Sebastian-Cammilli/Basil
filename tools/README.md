# Basil tools

Nothing in this folder is packaged into the APK (only `assets/`, `res/` and compiled `src/` are).

| Script | Purpose |
|---|---|
| `validate_assets.py` | **Build gate.** Checks `assets/`: ingredient rows (16 fields, units, Italian names, numbers), recipe rows, known ingredient ids, meal/pack codes, scalable `{N ml}`/`{N g}` placeholders, and EN/IT parity (every recipe in both files, same step count, same placeholders). Run by `build.sh`. |
| `check_strings.py` | **Build gate.** Every `tr()`/`trf()` literal in the Java source exists in `res/values/strings.xml`; `values-it` has exactly the same string and plural names; `%d`/`%s` placeholders match between languages. Run by `build.sh`. |
| `add_strings.py` | Adds `English|Italian` pairs (one per line in a text file) to both `strings.xml` files with generated resource names. Usage: `python3 tools/add_strings.py pairs.txt` |
| `append_recipes.py` | Appends a recipe batch (a Python file defining `R`, like those in `recipes/`) to `assets/recipes.txt` and `assets/recipes_it.txt` after checking ids and ingredients. Usage: `python3 tools/append_recipes.py tools/recipes/b5.py` |
| `add_nutrients.py` | One-time script (v1.8) that added carbs/fat/fibre/sugars/salt/fruit-veg columns to `assets/ingredients.txt`. Kept for reference. |
| `gen_strings.py` | One-time converter (v2.0) from the old `Tr.java` table to `strings.xml`. Kept for reference; edit `res/values*/strings.xml` directly now. |
| `recipes/*.py` | Source batches for recipes and detailed steps (b1–b5 steps/recipes, n1–n3 new recipes, s1 sourced recipes, sn snacks). Already applied; kept as the editable source of record. |

Unit tests live in `tests/` (plain JVM, run by `build.sh`): `tests/java/.../Tests.java`, with a small JVM `org.json` in `tests/support/` because the `android.jar` copy is only a stub.
