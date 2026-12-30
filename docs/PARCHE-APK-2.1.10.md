# 2.1.10: APK Android 6 reconstruido sobre la base 2.1.8

## 1. Comparación 2.1.8 (instaló) frente a 2.1.9 (se queda en el instalador)

Se compararon los APK Android 6:

| Elemento | 2.1.8 | 2.1.9 |
|---|---|---|
| Entradas | 31 | 31 (misma lista y orden) |
| `resources.arsc` | idéntico | idéntico (mismo SHA-256) |
| Recursos / iconos / layouts | base | sin cambios |
| `AndroidManifest.xml` | minSdk/targetSdk 23 | igual salvo `versionCode`/`versionName` |
| Firma | v1 solo (`jar verified`) | v1 solo |
| `zipalign -c 4` | OK | OK |
| `classes.dex` | 378 096 bytes | 380 104 bytes |
| `META-INF` | MANIFEST.MF, YILOCAL.RSA, YILOCAL.SF | igual |

La única diferencia real era `classes.dex` (botón Informe completo y ramas corregidas) y la
versión. No había recursos nuevos, ni cambios en `resources.arsc`, ni cambios de firma. El APK
2.1.9 estaba bien formado; el cuelgue en el "robotito" es del instalador EMUI.

## 2. Construcción de la 2.1.10

- Se partió del **APK 2.1.8 Android 6** (que instaló), decodificado, y se sustituyó solo el
  contenido smali por el de la 2.1.9 (ramas corregidas de `flags & 1`, `isCleanNonKeyNal`, watchdog
  y botón "Informe completo"). No se añadieron recursos, strings, layouts ni vistas XML: los
  textos del informe y del botón se construyen por código.
- `versionName 2.1.10`, `versionCode 230`, `minSdk 23`, `targetSdk 23`.
- Android 6 firmado solo con v1 (`--v1-signing-enabled true`, v2/v3 false), `zipalign -f 4`.
- Android 14 reconstruido con el mismo smali y firmado v1+v2+v3, `targetSdk 34`.
- Misma keystore `CN=CamaraFull` para actualizar encima.

## 3. Verificación

- Android 6 2.1.10 vs 2.1.8: mismas 31 entradas en el mismo orden; `resources.arsc` idéntico byte a
  byte; únicas diferencias: `classes.dex`, `AndroidManifest.xml` (solo versión) y `META-INF`
  regenerado. `apksigner verify --verbose --min-sdk-version 23`: v1=true, v2=false, v3=false.
  `jarsigner -verify` → `jar verified`. `zipalign -c 4` OK. `dexdump` correcto.
- Android 14 2.1.10: v1+v2+v3 correctos, `zipalign -c 4` OK, recursos idénticos a la 2.1.8.
- Recursos, iconos y permisos idénticos a la 2.1.2; `versionCode 230`, `versionName 2.1.10`;
  licencia y usuario presentes; sin contraseña en claro.
- **No se ha probado** en móvil real; si el instalador EMUI se cuelga, usar `adb install -r
  CamaraFull-2.1.10-android6-api23.apk` o borrar APK antiguos de Descargas y reiniciar.

Diff acumulado: `docs/parche-2.1.2-a-2.1.10.smali.patch`.
