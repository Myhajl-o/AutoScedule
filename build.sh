#!/usr/bin/env bash
#
# Full AutoSchedule build: compile/test → package → alignment → signing → verification.
#
# Result: app-signed.apk in the project root.
#
# Usage:
#   ./build.sh
#
set -euo pipefail

cd "$(dirname "$0")"

BUILD_TOOLS="$ANDROID_HOME/build-tools/36.0.0"
PLATFORM_JAR="$ANDROID_HOME/platforms/android-36/android.jar"
AAPT="$BUILD_TOOLS/aapt"
D8="$BUILD_TOOLS/d8"
ZIPALIGN="$BUILD_TOOLS/zipalign"
APKSIGNER="$BUILD_TOOLS/apksigner"
KEYTOOL="keytool"

OUTPUT_APK="app-signed.apk"
UNSIGNED_APK="target/autoschedule-unsigned.apk"
ALIGNED_APK="target/autoschedule-aligned.apk"
DEX_DIR="target/dex"

# debug.keystore лежить у репозиторії; якщо його немає — створюємо локальний.
if [ ! -f debug.keystore ]; then
  echo "== 0/5 Creating debug.keystore"
  "$KEYTOOL" -genkeypair -v \
    -keystore debug.keystore \
    -storepass android -keypass android \
    -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=Android Debug,O=Android,C=US" >/dev/null
fi

echo "== 1/5 Compile and test"
mvn -B clean test

echo "== 2/5 Packaging resources and DEX"
mkdir -p "$DEX_DIR"
"$AAPT" package -f --no-crunch \
  -M src/main/AndroidManifest.xml \
  -S src/main/res \
  -I "$PLATFORM_JAR" \
  -F "$UNSIGNED_APK"
jar cf target/classes.jar -C target/classes .
"$D8" --release \
  --lib "$PLATFORM_JAR" \
  --min-api 26 \
  --output "$DEX_DIR" \
  target/classes.jar
(
  cd "$DEX_DIR"
  "$AAPT" add "../$(basename "$UNSIGNED_APK")" classes.dex
)

echo "== 3/5 Alignment"
"$ZIPALIGN" -f -p 4 "$UNSIGNED_APK" "$ALIGNED_APK"
"$ZIPALIGN" -c 4 "$ALIGNED_APK" >/dev/null
echo "   alignment OK"

echo "== 4/5 Signing"
"$APKSIGNER" sign \
  --ks debug.keystore \
  --ks-pass pass:android \
  --key-pass pass:android \
  --out "$OUTPUT_APK" \
  "$ALIGNED_APK"

echo "== 5/5 Verification"
"$APKSIGNER" verify "$OUTPUT_APK"
"$ZIPALIGN" -c 4 "$OUTPUT_APK" >/dev/null

echo
echo "Done: $OUTPUT_APK ($(du -h "$OUTPUT_APK" | cut -f1))"
sha256sum "$OUTPUT_APK"
