#!/usr/bin/env bash
# Instalación por ADB (método clásico para Android 6/7 y también Android 14).
# Uso: ./instalar-por-adb.sh [ruta-al-apk]
set -euo pipefail
cd "$(dirname "$0")"

APK="${1:-}"
if [ -z "$APK" ]; then
  for dir in "." "../apk"; do
    if [ -d "$dir" ]; then
      candidate="$(ls -1 "$dir"/CamaraFull-*.apk 2>/dev/null | sort -V | tail -n 1 || true)"
      if [ -n "$candidate" ]; then APK="$candidate"; break; fi
    fi
  done
fi
if [ -z "$APK" ] || [ ! -f "$APK" ]; then
  echo "Uso: $0 [ruta-al-apk]" >&2
  exit 1
fi
if ! command -v adb >/dev/null 2>&1; then
  echo "adb no está en PATH. Instala Android Platform-Tools o usa la instalación manual." >&2
  exit 1
fi
echo "Dispositivos conectados:"
adb devices
echo "Instalando $APK (actualización sin borrar datos)…"
if adb install -r -d "$APK"; then
  echo "Listo. Abre CamaraFull en el teléfono."
  exit 0
fi
echo
echo "No se pudo actualizar. Si la firma cambió, desinstala primero la versión anterior:"
echo "  adb uninstall com.mym.control"
echo "y vuelve a ejecutar este script (se perderán licencia y ajustes guardados)."
exit 1
