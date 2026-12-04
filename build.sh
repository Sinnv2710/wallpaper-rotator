#!/bin/sh
# Build, sign (debug key) and install the app.  Needs the Android SDK (build-tools + platform) and adb.
#   ANDROID_HOME=~/Library/Android/sdk ./build.sh [adb-device-serial]
set -e
cd "$(dirname "$0")"
SDK="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
BT=$(ls -d "$SDK"/build-tools/* | sort -V | tail -1)
AJ=$(ls -d "$SDK"/platforms/android-* | sort -V | tail -1)/android.jar
rm -rf out; mkdir -p out/cls out/gen
"$BT/aapt2" compile --dir res -o out/res.zip
"$BT/aapt2" link -o out/base.apk -I "$AJ" --manifest AndroidManifest.xml --java out/gen --min-sdk-version 26 --target-sdk-version 35 --version-name "${VERSION_NAME:-1.1.1}" --version-code "${VERSION_CODE:-10101}" out/res.zip
javac -source 8 -target 8 -cp "$AJ" -d out/cls $(find src out/gen -name '*.java')
"$BT/d8" --lib "$AJ" --min-api 26 --output out out/cls/dev/local/wallrot/*.class
mkdir out/pk && (cd out/pk && unzip -q ../base.apk && cp ../classes.dex . && zip -q -r -X ../unsigned.apk . -x resources.arsc && zip -q -0 -X ../unsigned.apk resources.arsc)
"$BT/zipalign" -f -p 4 out/unsigned.apk out/aligned.apk
KS="${KEYSTORE:-$HOME/.android/debug.keystore}"
[ -f "$KS" ] || keytool -genkey -keystore "$KS" -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
"$BT/apksigner" sign --ks "$KS" --ks-pass pass:android --key-pass pass:android --out out/wallrot.apk out/aligned.apk
echo "Built out/wallrot.apk"
if [ -n "$1" ]; then adb -s "$1" install -r out/wallrot.apk; elif [ -z "$CI" ]; then adb install -r out/wallrot.apk; fi
