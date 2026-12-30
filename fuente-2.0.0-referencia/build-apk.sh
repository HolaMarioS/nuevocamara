#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/camarafull-android"
export JAVA_HOME="${JAVA_HOME:-/home/user/jdk17}"
export ANDROID_HOME="${ANDROID_HOME:-/home/user/android-sdk}"
GRADLE="${GRADLE:-/home/user/gradle-8.7/bin/gradle}"
BT="$ANDROID_HOME/build-tools/34.0.0"
KS="${KEYSTORE_PATH:-yilocal-release.jks}"
KS_PASS="${KEYSTORE_PASSWORD:-yilocal2026}"
KEY_ALIAS="${KEY_ALIAS:-yilocal}"
KEY_PASS="${KEY_PASSWORD:-yilocal2026}"

if [ ! -f "$KS" ]; then
  echo "Falta la keystore $KS (usa KEYSTORE_PATH=/ruta/a/keystore.jks)" >&2
  exit 1
fi

sign_release() {
  local src="$1" out="$2"
  local tmp="build-dist/_tmp-unsigned.apk"
  local aligned="build-dist/_tmp-aligned.apk"
  cp "$src" "$tmp"
  # Remove AGP's unsigned META-INF metadata so the v1 JAR signature is clean.
  zip -q -d "$tmp" 'META-INF/*' >/dev/null 2>&1 || true
  "$BT/zipalign" -f 4 "$tmp" "$aligned"
  "$BT/apksigner" sign \
    --min-sdk-version 23 \
    --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled false \
    --ks "$KS" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KEY_PASS" --ks-key-alias "$KEY_ALIAS" \
    --out "$out" "$aligned"
  "$BT/apksigner" verify --verbose --min-sdk-version 23 "$out"
  rm -f "$tmp" "$aligned"
}

mkdir -p build-dist

# Main APK: Android 7+ (minSdk 24, target 30)
"$GRADLE" --no-daemon testDebugUnitTest assembleRelease
sign_release app/build/outputs/apk/release/app-release.apk build-dist/CamaraFull-2.0.0.apk

# Compatibility APK: minSdk 23 for a Huawei P10 reporting API 23 / Android 6
"$GRADLE" --no-daemon -PcompatApi23=true assembleRelease
sign_release app/build/outputs/apk/release/app-release.apk build-dist/CamaraFull-2.0.0-compat-api23.apk

# Restore main build outputs for later debug/test runs
"$GRADLE" --no-daemon assembleRelease >/dev/null

cp build-dist/CamaraFull-2.0.0.apk ../CamaraFull-2.0.0.apk
cp build-dist/CamaraFull-2.0.0-compat-api23.apk ../CamaraFull-2.0.0-compat-api23.apk
echo "APKs listos: ../CamaraFull-2.0.0.apk y ../CamaraFull-2.0.0-compat-api23.apk"
