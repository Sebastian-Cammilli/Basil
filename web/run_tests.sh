#!/bin/sh
# All checks for Basil for iPhone: core logic, Android parity, and the phone-sized browser runs (side by side, about a minute).
# PART=logic or PART=ui runs only half of them.
set -e
cd "$(dirname "$0")"
TMP=${TMPDIR:-/tmp}
python3 build_web.py
logic() {
  python3 tests/strings_test.py
  python3 -c "import build_web as b, json; s,p=b.importer_data(); open('$TMP/basil_syn.js','w').write('global.BASIL_SYN=%s;global.BASIL_PIECE=%s;'%(json.dumps(s),json.dumps(p)))"
  SYN=$TMP/basil_syn.js node tests/core_test.js
  mkdir -p "$TMP/basil_parity"
  J=../src/it/banta/basil
  javac -nowarn -d "$TMP/basil_parity" -cp ../sdk/android-36.jar ../tests/support/org/json/*.java tests/parity/Parity.java ../build/gen/it/banta/basil/*.java \
    $J/Core.java $J/Kitchen.java $J/Nutrition.java $J/Legacy.java $J/Tr.java $J/Strings.java $J/Pal.java $J/BuildInfo.java $J/Shops.java $J/Importer.java \
    $J/Food.java $J/Barcode.java $J/Migration.java $J/SyncLogic.java $J/Aliases.java 2>"$TMP/basil_javac.log" || { cat "$TMP/basil_javac.log"; exit 1; }
  java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dsun.stdout.encoding=UTF-8 -cp "$TMP/basil_parity:../sdk/android-36.jar" it.banta.basil.Parity .. tests/parity/scenarios.json > "$TMP/basil_java_parity.json"
  SYN=$TMP/basil_syn.js node tests/parity/parity.js "$TMP/basil_java_parity.json"
}
ui() { python3 tests/ui_test.py; }
case "${PART:-all}" in
  logic) logic ;;
  ui) ui ;;
  *) logic & L=$!; ui & U=$!; R=0; wait $L || R=1; wait $U || R=1; exit $R ;;
esac
