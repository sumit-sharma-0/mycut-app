#!/usr/bin/env bash
# Manual lightweight APK build (no Gradle): aapt2 + javac + d8 + zipalign + apksigner.
# Requires toolchain at ~/workspace/android-toolchain (JDK17 + platform-35 + build-tools 35).
set -euo pipefail
cd "$(dirname "$0")"

TC="$HOME/workspace/android-toolchain"
export JAVA_HOME="$TC/jdk17"
export PATH="$JAVA_HOME/bin:$PATH"
BT="$TC/sdk/build-tools/35.0.0"
ANDROID_JAR="$TC/sdk/platforms/android-35/android.jar"
APP=app/src/main
OUT=build
rm -rf "$OUT"
mkdir -p "$OUT/gen" "$OUT/classes" "$OUT/apk"

python3 tools/prepare_assets.py
python3 tools/make_icons.py

echo "== aapt2 compile =="
"$BT/aapt2" compile --dir "$APP/res" -o "$OUT/res.zip"

echo "== aapt2 link =="
"$BT/aapt2" link \
  -o "$OUT/apk/unsigned.apk" \
  -I "$ANDROID_JAR" \
  --manifest "$APP/AndroidManifest.xml" \
  -A "$APP/assets" \
  --java "$OUT/gen" \
  --min-sdk-version 29 --target-sdk-version 35 \
  --version-code 2 --version-name 1.1-test \
  "$OUT/res.zip"

echo "== javac =="
find "$APP/java" "$OUT/gen" -name '*.java' > "$OUT/sources.txt"
"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 17 -target 17 \
  -cp "$ANDROID_JAR" -d "$OUT/classes" @"$OUT/sources.txt"

echo "== d8 =="
"$BT/d8" --release --min-api 29 --lib "$ANDROID_JAR" \
  --output "$OUT/apk" $(find "$OUT/classes" -name '*.class')

echo "== package =="
cd "$OUT/apk"
zip -q unsigned.apk classes.dex
cd - >/dev/null
"$BT/zipalign" -f -p 4 "$OUT/apk/unsigned.apk" "$OUT/apk/aligned.apk"

KEYSTORE="$HOME/workspace/android-toolchain/debug.keystore"
if [ ! -f "$KEYSTORE" ]; then
  "$JAVA_HOME/bin/keytool" -genkeypair -keystore "$KEYSTORE" \
    -storepass android -keypass android -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=MyCut Test,O=MyCut,C=IN"
fi

echo "== sign (debug) =="
"$BT/apksigner" sign --ks "$KEYSTORE" --ks-pass pass:android \
  --key-pass pass:android --out "$OUT/MyCut-test.apk" "$OUT/apk/aligned.apk"
"$BT/apksigner" verify --verbose "$OUT/MyCut-test.apk"
ls -lh "$OUT/MyCut-test.apk"
