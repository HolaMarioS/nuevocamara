#!/usr/bin/env bash
# Instalador de CamaraFull para Android 14 (y Android 7+) mediante ADB.
# Uso: ./instalar-android14.sh [ruta-al-apk]
set -euo pipefail

cd "$(dirname "$0")"

ADB="$(command -v adb || true)"
if [ -z "$ADB" ] && [ -n "${ANDROID_HOME:-}" ] && [ -x "$ANDROID_HOME/platform-tools/adb" ]; then
  ADB="$ANDROID_HOME/platform-tools/adb"
fi
if [ -z "$ADB" ]; then
  echo "ERROR: adb no está instalado o no está en el PATH." >&2
  echo "Instala Android Platform-Tools: https://developer.android.com/tools/releases/platform-tools" >&2
  echo "O usa la instalación manual desde el móvil (ver INSTALADOR-ANDROID14.md)." >&2
  exit 1
fi

APK="${1:-}"
if [ -z "$APK" ]; then
  # Busca el APK más reciente en esta carpeta o en ../apk
  for dir in "." "../apk"; do
    if [ -d "$dir" ]; then
      candidate="$(ls -1 "$dir"/CamaraFull-*.apk 2>/dev/null | sort -V | tail -n 1 || true)"
      if [ -n "$candidate" ]; then
        APK="$candidate"
        break
      fi
    fi
  done
fi
if [ -z "$APK" ] || [ ! -f "$APK" ]; then
  echo "ERROR: no se encontró ningún APK CamaraFull-*.apk." >&2
  echo "Uso: $0 [ruta-al-apk]" >&2
  exit 1
fi
echo "APK a instalar: $APK"

"$ADB" start-server >/dev/null 2>&1 || true
mapfile -t DEVICES < <("$ADB" devices | awk 'NR>1 && $2=="device" {print $1}')
if [ "${#DEVICES[@]}" -eq 0 ]; then
  echo "ERROR: no hay ningún móvil autorizado conectado por USB." >&2
  echo "Activa Opciones de desarrollador → Depuración USB y acepta el aviso en el móvil." >&2
  exit 1
fi
if [ "${#DEVICES[@]}" -gt 1 ] && [ -z "${ANDROID_SERIAL:-}" ]; then
  echo "Hay varios dispositivos conectados: ${DEVICES[*]}"
  echo "Indica cuál usar con ANDROID_SERIAL=<serie> y vuelve a ejecutar." >&2
  exit 1
fi

echo "Instalando (actualización sin borrar datos)…"
if "$ADB" install -r "$APK"; then
  echo "Instalación correcta."
  "$ADB" shell am start -n com.mym.control/.MainActivity >/dev/null 2>&1 || true
  echo "Listo. Se ha abierto CamaraFull en el teléfono."
  exit 0
fi

echo
echo "No se pudo actualizar sin borrar datos."
echo "Lo más habitual es que la versión instalada tenga otra firma (o sea una versión anterior distinta)."
echo "Si aceptas perder la licencia y los ajustes guardados, ejecuta:"
echo "  adb uninstall com.mym.control"
echo "y vuelve a ejecutar este instalador."
exit 1
