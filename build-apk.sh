#!/usr/bin/env bash
# Compila y firma CamaraFull 2.1.3 (APK Android 7+ y APK compatibilidad Android 6).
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
OUT_DIR="${OUT_DIR:-../apk}"

if [ ! -f "$KS" ]; then
  echo "Falta la keystore $KS (usa KEYSTORE_PATH=/ruta/a/keystore.jks)" >&2
  exit 1
fi

sign_release() {
  local src="$1" out="$2"
  local tmp="build-dist/_tmp-unsigned.apk"
  local aligned="build-dist/_tmp-aligned.apk"
  cp "$src" "$tmp"
  # Elimina metadatos META-INF de AGP para que la firma v1 quede limpia.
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

release_apk() {
  local a="app/build/outputs/apk/release/app-release.apk"
  local b="app/build/outputs/apk/release/app-release-unsigned.apk"
  if [ -f "$a" ]; then echo "$a"; else echo "$b"; fi
}

mkdir -p build-dist "$OUT_DIR"

# Pruebas unitarias + APK principal Android 7+ (minSdk 24, targetSdk 30)
"$GRADLE" --no-daemon testDebugUnitTest assembleRelease
sign_release "$(release_apk)" "$OUT_DIR/CamaraFull-2.1.3.apk"

# APK compatibilidad Android 6+ (minSdk 23)
"$GRADLE" --no-daemon -PcompatApi23=true assembleRelease
sign_release "$(release_apk)" "$OUT_DIR/CamaraFull-2.1.3-android6-api23.apk"

# Restaura la salida principal para pruebas posteriores
"$GRADLE" --no-daemon assembleRelease >/dev/null

cp "$OUT_DIR/CamaraFull-2.1.3.apk" build-dist/
cp "$OUT_DIR/CamaraFull-2.1.3-android6-api23.apk" build-dist/
echo "APKs listos en $OUT_DIR:"
ls -lh "$OUT_DIR"/CamaraFull-2.1.3*.apk
