#!/usr/bin/env bash
# Instalación por ADB en Huawei P10 / Android 7 (evita el instalador EMUI).
# Uso: ./instalar-por-adb.sh [ruta-al-apk]
set -euo pipefail
APK="${1:-CamaraFull-2.0.0.apk}"
if ! command -v adb >/dev/null 2>&1; then
  echo "adb no está en PATH. Instala Android Platform-Tools o usa la instalación manual." >&2
  exit 1
fi
echo "Dispositivos conectados:"
adb devices
echo "Desinstalando versión anterior de com.mym.control (si existe)…"
adb uninstall com.mym.control || true
adb uninstall com.yilocal.control || true
echo "Instalando $APK …"
adb install -r -d "$APK"
echo "Listo. Abre CamaraFull en el teléfono."
