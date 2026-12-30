#!/bin/bash
# Builds "Tama Na Test", a copy with its own name and its own key that installs next to the real one and never replaces it.
#   KEY and KEY_PASS: a throwaway key for test versions. Never the release key.
#   android/test-build.sh "2.3.1 test 1" 1   makes out/TamaNa-Test.apk
set -eo pipefail; cd "$(dirname "$0")"
NAME=${1:?version name}; CODE=${2:?version number}
[ -n "$KEY" ] && [ -n "$KEY_PASS" ] || { echo "Give a throwaway KEY and KEY_PASS."; exit 1; }
rm -rf out/test-app; mkdir -p out/test-app; cp -r src assets res test AndroidManifest.xml build.sh out/test-app/
cd out/test-app
sed -i -E "s/versionCode=\"[0-9]+\"/versionCode=\"$CODE\"/; s/versionName=\"[^\"]*\"/versionName=\"$NAME\"/" AndroidManifest.xml
sed -i 's|<string name="app_name">Tama Na</string>|<string name="app_name">Tama Na Test</string>|' res/values/strings.xml
sed -i 's|Tama Na|Tama Na Test|g' assets/index.html   # So its own screen says which of the two it is.
# The code keeps its place, only the name the phone knows it by changes.
sed -i 's|aapt package -f -m |aapt package -f -m --rename-manifest-package ph.tamana.app.test |' build.sh
grep -q 'ph.tamana.app.test' build.sh; grep -q 'Tama Na Test' res/values/strings.xml
KEY=$KEY ./build.sh | tail -3
cp out/TamaNa.apk ../TamaNa-Test.apk
aapt dump badging ../TamaNa-Test.apk | grep -E "^package|application-label:|launchable"
