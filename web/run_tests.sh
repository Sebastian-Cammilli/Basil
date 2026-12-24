#!/bin/sh
# All checks for Basil for iPhone: core logic, Android parity, and the phone-sized browser run.
set -e
cd "$(dirname "$0")"
python3 build_web.py
python3 -c "import build_web as b, json; s,p=b.importer_data(); open('/tmp/basil_syn.js','w').write('global.BASIL_SYN=%s;global.BASIL_PIECE=%s;'%(json.dumps(s),json.dumps(p)))"
SYN=/tmp/basil_syn.js node tests/core_test.js
mkdir -p /tmp/basil_parity
javac -nowarn -d /tmp/basil_parity -cp ../sdk/android-36.jar ../tests/support/org/json/*.java tests/parity/Parity.java ../build/gen/it/banta/basil/*.java \
  ../src/it/banta/basil/Core.java ../src/it/banta/basil/Kitchen.java ../src/it/banta/basil/Nutrition.java ../src/it/banta/basil/Legacy.java ../src/it/banta/basil/Tr.java \
  ../src/it/banta/basil/Strings.java ../src/it/banta/basil/Pal.java ../src/it/banta/basil/BuildInfo.java ../src/it/banta/basil/Shops.java ../src/it/banta/basil/Importer.java \
  ../src/it/banta/basil/Food.java ../src/it/banta/basil/Barcode.java ../src/it/banta/basil/Migration.java ../src/it/banta/basil/SyncLogic.java ../src/it/banta/basil/Aliases.java 2>/dev/null
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dsun.stdout.encoding=UTF-8 -cp /tmp/basil_parity:../sdk/android-36.jar it.banta.basil.Parity .. tests/parity/scenarios.json > /tmp/basil_java_parity.json 2>/dev/null
SYN=/tmp/basil_syn.js node tests/parity/parity.js /tmp/basil_java_parity.json
python3 tests/ui_test.py
