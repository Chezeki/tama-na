#!/bin/bash
# Tests the rules and builds out/TamaNa.apk on Ubuntu 24.04:
#   sudo apt install aapt apksigner dalvik-exchange zipalign libandroid-23-java android-framework-res
# Signing needs two variables: KEY (path to the keystore) and KEY_PASS. Without them you get an unsigned build.
set -eo pipefail; cd "$(dirname "$0")"
RES=/usr/share/android-framework-res/framework-res.apk
SDK=/usr/lib/android-sdk/platforms/android-23/android.jar
[ -f "$SDK" ] || SDK=$(dpkg -L libandroid-23-java | grep 'android.*\.jar$' | head -1)
mkdir -p out/gen out/classes out/test
javac -encoding UTF-8 -nowarn -d out/test src/ph/tamana/app/Rules.java src/ph/tamana/app/ScreenMap.java src/ph/tamana/app/ScrollTime.java test/*.java
java -cp out/test RulesTest > out/test.txt || { grep WRONG out/test.txt; tail -1 out/test.txt; exit 1; }
tail -1 out/test.txt
java -cp out/test ScrollTimeTest > out/clock.txt || { grep WRONG out/clock.txt; exit 1; }
tail -1 out/clock.txt
java -cp out/test ReportTest > out/report.txt || { grep WRONG out/report.txt; exit 1; }
tail -1 out/report.txt
java -cp out/test FuzzTest
[ "$1" = test ] && exit 0
rm -rf out/classes out/raw.apk; mkdir -p out/classes
aapt package -f -m -J out/gen -M AndroidManifest.xml -S res -A assets -I "$RES" -F out/raw.apk
javac -encoding UTF-8 -nowarn -source 8 -target 8 -bootclasspath "$SDK" -d out/classes $(find src out/gen -name '*.java') 2> out/javac.txt || { cat out/javac.txt; exit 1; }
dalvik-exchange --dex --min-sdk-version=26 --output=out/classes.dex out/classes
(cd out && aapt add raw.apk classes.dex > /dev/null)
zipalign -f 4 out/raw.apk out/aligned.apk
if [ -z "$KEY" ] || [ -z "$KEY_PASS" ]; then echo "No signing key given: out/aligned.apk is unsigned and won't install."; exit 0; fi
apksigner sign --ks "$KEY" --ks-pass env:KEY_PASS --out out/TamaNa.apk out/aligned.apk
apksigner verify out/TamaNa.apk && ls -l out/TamaNa.apk
