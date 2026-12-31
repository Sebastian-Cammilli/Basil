#!/bin/sh
# The real app on a computer: Robolectric runs Android 8, 14 and 16 framework code on the JVM and draws real screenshots.
#   sh tests/android/run.sh                 everything (one to two minutes, three parts side by side)
#   sh tests/android/run.sh UpgradeTest     one class; ScreensTest:f,fi runs only those screen setups
# Needs JDK 17+, aapt2, Maven once (to download Robolectric into build/robo) and sdk/android-34.jar + android-36.jar.
# Screenshots land in build/robo/shots. This is not a phone: camera, notifications, Health Connect and the widget still need one.
cd "$(dirname "$0")/../.."
T=tests/android; O=build/robo; mkdir -p $O/shots $O/dep $O/stubs $O/tests $O/cfg/com/android/tools build/gen build/classes
if [ ! -f $O/dep/.done ]; then
  mvn -q -f $T/pom.xml dependency:copy-dependencies -DoutputDirectory="$PWD/$O/lib" || exit 1
  for v in 8.0.0_r4-robolectric-r1 14-robolectric-10818077 16-robolectric-13921718-2; do
    mvn -q dependency:copy -Dartifact=org.robolectric:android-all:$v -DoutputDirectory="$PWD/$O/dep" || exit 1
  done
  touch $O/dep/.done
fi
A=$O/dep/android-all-16-robolectric-13921718-2.jar
python3 tools/gen_string_ids.py || exit 1
aapt2 compile --dir res -o $O/res.zip && aapt2 link -I sdk/android-34.jar --manifest AndroidManifest.xml -A assets --java build/gen -o $O/res.apk $O/res.zip || exit 1
javac -encoding UTF-8 -nowarn -Xlint:-options --release 8 -cp sdk/android-36.jar -d build/classes build/gen/it/banta/basil/*.java src/it/banta/basil/*.java 2>$O/javac.log || { cat $O/javac.log; exit 1; }
printf 'android_merged_manifest=%s\nandroid_resource_apk=%s\nandroid_merged_assets=%s\nandroid_custom_package=it.banta.basil\n' "$PWD/AndroidManifest.xml" "$PWD/$O/res.apk" "$PWD/assets" > $O/cfg/com/android/tools/test_config.properties
L=$(ls $O/lib/*.jar | tr '\n' ':')
# small stand-ins for androidx.test (not needed as libraries) and one class older Android jars lack
javac -nowarn -d $O/stubs -cp "$L$A" $(find $T/stubs -name '*.java') 2>$O/javac.log || { cat $O/javac.log; exit 1; }
(cd $O/stubs && jar xf ../dep/android-all-16-robolectric-13921718-2.jar 'android/companion/virtual/VirtualDeviceManager$VirtualDeviceListener.class')
CP="$O/stubs:$O/cfg:${L}build/classes"
javac -nowarn -d $O/tests -cp "$CP:$A" $T/it/banta/basil/*.java 2>$O/javac.log || { cat $O/javac.log; exit 1; }
OPEN=; for m in java.lang java.util java.io java.net java.nio java.lang.reflect sun.nio.ch java.text jdk.internal.access; do OPEN="$OPEN --add-opens java.base/$m=ALL-UNNAMED"; done
export CP A OPEN O
[ $# -gt 0 ] || set -- InteractTest UpgradeTest ScreensTest:f,fi ScreensTest:u,uid ScreensTest:ulb,fb ScreensTest:short StoreShots
printf '%s\n' "$@" | xargs -P 3 -I{} sh -c 'x={}; c=${x%%:*}; o=${x#$c}; o=${o#:}
  java -Xmx3g -XX:TieredStopAtLevel=1 -Donly=$o -Dshots=$O/shots -Drobolectric.offline=true -Drobolectric.usePreinstrumentedJars=false -Drobolectric.dependency.dir=$O/dep $OPEN \
    --add-opens java.desktop/java.awt.font=ALL-UNNAMED -cp "$O/tests:$CP:$A" org.junit.runner.JUnitCore it.banta.basil.$c > "$O/$x.log" 2>&1 && echo "ok      $x" || { echo "FAILED  $x (see $O/$x.log)"; exit 1; }'
