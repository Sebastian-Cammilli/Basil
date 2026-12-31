#!/bin/bash
# The Google Play version: out/Basil-<version>-play.aab. Run ./build.sh first (it checks, tests and compiles).
# Same code as the APK. Two differences: no USE_EXACT_ALARM (Play allows it only for alarm and calendar apps; Basil asks
# for "Alarms & reminders" instead), and both languages are always installed so the in-app language switch works.
# Needs bundletool: https://github.com/google/bundletool/releases -> sdk/bundletool.jar (or BUNDLETOOL=/path/to.jar).
# Signs with basil.keystore, or with a separate upload key: BASIL_UPLOAD_KEYSTORE, BASIL_UPLOAD_ALIAS, BASIL_UPLOAD_PASS.
set -e
cd "$(dirname "$0")/.."
BT=${BUNDLETOOL:-sdk/bundletool.jar}; O=build/play
[ -f "$BT" ] || { echo "bundletool not found: $BT"; exit 1; }
[ -f build/apk/classes.dex ] || { echo "run ./build.sh first"; exit 1; }
V=$(grep -o 'VERSION = "[^"]*' src/it/banta/basil/BuildInfo.java | cut -d'"' -f2)
rm -rf $O && mkdir -p $O/base
sed -e '/USE_EXACT_ALARM"/d' -e '/USE_EXACT_ALARM is granted/d' -e 's/\(SCHEDULE_EXACT_ALARM"\) android:maxSdkVersion="32"/\1/' AndroidManifest.xml > $O/AndroidManifest.xml
grep -q '"android.permission.SCHEDULE_EXACT_ALARM" />' $O/AndroidManifest.xml
if grep -q USE_EXACT_ALARM $O/AndroidManifest.xml; then echo "USE_EXACT_ALARM still there"; exit 1; fi
aapt2 compile --dir res -o $O/res.zip
aapt2 link --proto-format -I sdk/android-34.jar --manifest $O/AndroidManifest.xml -A assets -o $O/proto.apk $O/res.zip
(cd $O/base && unzip -q ../proto.apk && mkdir -p manifest dex && mv AndroidManifest.xml manifest/ && cp ../../apk/classes.dex dex/ && zip -qr ../base.zip .)
echo '{"optimizations":{"splitsConfig":{"splitDimension":[{"value":"LANGUAGE","negate":true}]}}}' > $O/config.json
mkdir -p out; A=out/Basil-$V-play.aab; rm -f "$A"
java -jar "$BT" build-bundle --modules=$O/base.zip --config=$O/config.json --output="$A"
java -jar "$BT" validate --bundle="$A" > $O/validate.txt
if [ -z "$BASIL_STORE_PASS" ] && [ -f keystore.properties ]; then BASIL_STORE_PASS=$(grep '^storePass=' keystore.properties | cut -d= -f2-); fi
export KS_PASS="${BASIL_UPLOAD_PASS:-$BASIL_STORE_PASS}"
: "${KS_PASS:?set BASIL_STORE_PASS (or BASIL_UPLOAD_PASS)}"
KS=${BASIL_UPLOAD_KEYSTORE:-basil.keystore}
[ -f "$KS" ] || { echo "no keystore: $KS"; exit 1; }
jarsigner -keystore "$KS" -storepass:env KS_PASS "$A" "${BASIL_UPLOAD_ALIAS:-basil}" > $O/sign.txt
jarsigner -verify "$A" | grep -q "jar verified"
ls -la "$A"
