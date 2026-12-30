#!/bin/bash
# Basil build without Gradle: validate assets & strings -> unit tests -> aapt -> javac -> dx -> sign.
# Needs: aapt2, javac (JDK 17+), dalvik-exchange (dx), zipalign, apksigner, python3.
# Java compiles against sdk/android-36.jar (compileSdk = targetSdk = 36), so API 35/36 changes show up at build time.
# Resources link against sdk/android-34.jar: this aapt2 can't read the newer platform resource table, and Basil uses no
# framework resources newer than API 33. d8 isn't available offline here, so dx stays (Java 8 bytecode, no lambdas).
set -e
cd "$(dirname "$0")"
AJ=sdk/android-36.jar
RJ=sdk/android-34.jar
SRC=src/it/banta/basil

echo "== checks"
python3 tools/validate_assets.py
python3 tools/check_strings.py

rm -rf build && mkdir -p build/gen build/classes build/apk build/test
python3 tools/gen_string_ids.py
aapt2 compile --dir res -o build/res.zip
aapt2 link -I $RJ --manifest AndroidManifest.xml -A assets --java build/gen -o build/apk/unsigned.apk build/res.zip

echo "== unit tests"
# Domain classes are Android-free; tests use a small JVM org.json (tests/support) instead of the android.jar stub.
TEST_SRC=$(ls $SRC/{Core,Kitchen,Nutrition,Importer,Shops,Legacy,Pal,Tr,Strings,Units,Barcode,Food,BuildInfo,SyncLogic,SyncMerge,BackupCrypto,Migration,Aliases,Planner2}.java 2>/dev/null || true)
javac -encoding UTF-8 -nowarn -Xlint:-options -Xlint:-deprecation -d build/test -cp $AJ \
  tests/support/org/json/*.java tests/java/it/banta/basil/*.java $TEST_SRC build/gen/it/banta/basil/R.java build/gen/it/banta/basil/StringIds.java
java -cp build/test it.banta.basil.Tests assets

echo "== compile"
# A platform jar without java.* (e.g. Robolectric's android-all from Maven Central) takes those from the JDK's own Java 8 API list.
if unzip -l $AJ java/lang/Object.class >/dev/null 2>&1; then BOOT="-source 8 -target 8 -bootclasspath $AJ"; else BOOT="--release 8 -cp $AJ"; fi
javac -encoding UTF-8 -nowarn -Xlint:-options $BOOT -d build/classes build/gen/it/banta/basil/R.java build/gen/it/banta/basil/StringIds.java $SRC/*.java
dalvik-exchange --dex --min-sdk-version=26 --output=build/apk/classes.dex build/classes
cd build/apk && aapt add unsigned.apk classes.dex >/dev/null && cd ../..
zipalign -f 4 build/apk/unsigned.apk build/apk/aligned.apk

echo "== sign"
# Signing passwords come from the environment or keystore.properties (never committed / never in the source zip).
if [ -z "$BASIL_STORE_PASS" ] && [ -f keystore.properties ]; then
  BASIL_STORE_PASS=$(grep '^storePass=' keystore.properties | cut -d= -f2-)
  BASIL_KEY_PASS=$(grep '^keyPass=' keystore.properties | cut -d= -f2-)
fi
: "${BASIL_STORE_PASS:?set BASIL_STORE_PASS or create keystore.properties}"
BASIL_KEY_PASS=${BASIL_KEY_PASS:-$BASIL_STORE_PASS}
[ -f basil.keystore ] || keytool -genkeypair -keystore basil.keystore -alias basil -keyalg RSA -keysize 2048 -validity 10000 \
  -storepass "$BASIL_STORE_PASS" -keypass "$BASIL_KEY_PASS" -dname "CN=Banta, O=Basil, C=IT" 2>/dev/null
V=$(grep -o 'VERSION = "[^"]*' $SRC/BuildInfo.java | cut -d'"' -f2)
mkdir -p out
apksigner sign --ks basil.keystore --ks-pass "pass:$BASIL_STORE_PASS" --key-pass "pass:$BASIL_KEY_PASS" --out out/Basil-$V.apk build/apk/aligned.apk
apksigner verify --print-certs out/Basil-$V.apk | head -1
ls -la out/Basil-$V.apk

echo "== iPhone version"
# Same recipes, strings and rules: rebuilt from the same assets every time, so the two never drift apart.
if [ "${SKIP_WEB:-0}" != "1" ] && command -v node >/dev/null; then python3 web/build_web.py | tail -1; fi
