#!/bin/bash
# Tests the rules and builds out/TamaNa.apk on Ubuntu 24.04:
#   sudo apt install aapt apksigner dalvik-exchange zipalign libandroid-23-java android-framework-res
# Signing needs two variables: KEY (path to the keystore) and KEY_PASS. Without them you get an unsigned build.
set -eo pipefail; cd "$(dirname "$0")"
RES=/usr/share/android-framework-res/framework-res.apk
SDK=/usr/lib/android-sdk/platforms/android-23/android.jar
[ -f "$SDK" ] || SDK=$(dpkg -L libandroid-23-java | grep 'android.*\.jar$' | head -1)
mkdir -p out/gen out/classes out/test
javac -nowarn -d out/test src/ph/tamana/app/Rules.java src/ph/tamana/app/ScrollTime.java test/RulesTest.java test/ScrollTimeTest.java
java -cp out/test RulesTest > out/test.txt || { grep WRONG out/test.txt; tail -1 out/test.txt; exit 1; }
tail -1 out/test.txt
java -cp out/test ScrollTimeTest > out/clock.txt || { grep WRONG out/clock.txt; exit 1; }
tail -1 out/clock.txt
[ "$1" = test ] && exit 0
# MINE=1 builds the maker's own version, which can also earn scroll time from the other app. Only the version name tells them apart.
MAN=AndroidManifest.xml; NAME=TamaNa
if [ -n "$MINE" ]; then MAN=out/mine/AndroidManifest.xml; NAME=TamaNa-the other app; mkdir -p out/mine; sed -E 's/(versionName="[^"]*)"/\1-other"/' AndroidManifest.xml > $MAN; fi
rm -rf out/classes out/raw.apk; mkdir -p out/classes
aapt package -f -m -J out/gen -M $MAN -S res -A assets -I "$RES" -F out/raw.apk
javac -nowarn -source 8 -target 8 -bootclasspath "$SDK" -d out/classes $(find src out/gen -name '*.java') 2> out/javac.txt || { cat out/javac.txt; exit 1; }
dalvik-exchange --dex --min-sdk-version=26 --output=out/classes.dex out/classes
(cd out && aapt add raw.apk classes.dex > /dev/null)
zipalign -f 4 out/raw.apk out/aligned.apk
if [ -z "$KEY" ] || [ -z "$KEY_PASS" ]; then echo "No signing key given: out/aligned.apk is unsigned and won't install."; exit 0; fi
apksigner sign --ks "$KEY" --ks-pass env:KEY_PASS --out out/$NAME.apk out/aligned.apk
apksigner verify out/$NAME.apk && ls -l out/$NAME.apk
