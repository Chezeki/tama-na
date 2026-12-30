#!/bin/bash
# Builds the stand-in apps, and Tama Na itself with a throwaway key. For test phones only.
set -eo pipefail; cd "$(dirname "$0")"
RES=/usr/share/android-framework-res/framework-res.apk
SDK=/usr/lib/android-sdk/platforms/android-23/android.jar; [ -f "$SDK" ] || SDK=$(dpkg -L libandroid-23-java | grep 'android.*\.jar$' | head -1)
mkdir -p out; export KEY_PASS=benchbench KEY=$PWD/out/bench.jks
[ -f "$KEY" ] || keytool -genkeypair -keystore "$KEY" -storepass $KEY_PASS -keypass $KEY_PASS -alias b -keyalg RSA -validity 999 -dname CN=bench 2>/dev/null
rm -rf out/classes; mkdir -p out/classes
javac -nowarn -source 8 -target 8 -bootclasspath "$SDK" -d out/classes $(find src -name '*.java') 2> out/javac.txt || { cat out/javac.txt; exit 1; }
dalvik-exchange --dex --min-sdk-version=26 --output=out/classes.dex out/classes
for pkg in com.instagram.android com.twitter.android com.brave.browser com.opera.browser; do
  sed "s/PKG/$pkg/g" manifest.xml > out/AndroidManifest.xml
  rm -f out/raw.apk; aapt package -f -M out/AndroidManifest.xml -S res -I "$RES" -F out/raw.apk
  (cd out && aapt add raw.apk classes.dex > /dev/null); zipalign -f 4 out/raw.apk out/al.apk
  apksigner sign --ks "$KEY" --ks-pass env:KEY_PASS --out out/$pkg.apk out/al.apk
done
# A copy that also writes its own notes to the log, so a leak can be explained.
rm -rf out/app; mkdir -p out/app; cp -r ../src ../assets ../res ../test ../AndroidManifest.xml ../build.sh out/app/
sed -i 's|    private void note(String what) {|&\n        android.util.Log.i("WHY", SystemClock.uptimeMillis() - lastTouch + " ms after touch, on " + place + ": " + what);|' out/app/src/ph/tamana/app/GuardService.java
# And what every look saw: each window with its number, kind, app and whether it is in use.
sed -i 's|        typing = keys;   // Set once|        { StringBuilder b = new StringBuilder(); for (AccessibilityWindowInfo w : all) { AccessibilityNodeInfo r = w.getRoot(); b.append(" ").append(w.getId()).append("/").append(w.getType()).append("/").append(r == null ? "?" : r.getPackageName()).append(w.isFocused() ? "*" : ""); } android.util.Log.i("LOOK", "full " + full + " unanswered " + unanswered + " root " + (root == null ? "?" : root.getPackageName()) + b); }\n&|' out/app/src/ph/tamana/app/GuardService.java
sed -i 's/            checks++; busy += took;/            if (took > 1000) android.util.Log.i("LOOK", "a look took " + took);\n&/' out/app/src/ph/tamana/app/GuardService.java
[ "$VARIANT" != nowatch ] || sed -i 's|if (on == (watcher != null)) return;|if (true) return;|' out/app/src/ph/tamana/app/Shield.java
[ "$VARIANT" != nopre ] || sed -i 's|    private void preLock(final long touch, String why) {|&\n        if (touch > 0) return;|' out/app/src/ph/tamana/app/GuardService.java
out/app/build.sh | tail -3; cp out/app/out/TamaNa.apk out/tamana.apk; ls out/*.apk
