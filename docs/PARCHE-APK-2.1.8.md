# 2.1.8: empaquetado Android 6 (instalador) revisado

## 1. Diagnóstico del APK Android 6 de la 2.1.7

Se compararon las variantes Android 6 de 2.1.4 (instalaba), 2.1.6 (instaló) y 2.1.7 (se queda en
el instalador):

| Comprobación | 2.1.4 | 2.1.6 | 2.1.7 |
|---|---|---|---|
| `apksigner verify` v1 | OK | OK | OK |
| `apksigner verify` v2 | OK | OK | OK |
| `apksigner verify` v3 | false | false | false |
| `jarsigner -verify` | jar verified | jar verified | jar verified |
| `zipalign -c 4` | OK | OK | OK |
| `resources.arsc` sin comprimir | 0 | 0 | 0 |
| Entradas | 31 | 31 | 31 |
| `META-INF` (v1) | MANIFEST.MF, YILOCAL.RSA, YILOCAL.SF | igual | igual |
| minSdk / targetSdk | 23 / 23 | 23 / 23 | 23 / 23 |
| Firma | CN=CamaraFull | igual | igual |

El APK 2.1.7 no tenía ningún defecto de firma v1 ni de empaquetado. El cuelgue en el "robotito"
del Huawei es del instalador EMUI; aun así, para la 2.1.8 se endurece la compatibilidad Android 6.

## 2. Cambios de empaquetado en la 2.1.8

- **Variante Android 6 (`android6-api23`): firmada solo con v1 (JAR signing)**, sin bloque APK
  Signing Block v2/v3. Es el esquema que usa el instalador de Android 6/API 23 y el más compatible
  con instaladores de fabricante antiguos. Comprobado con `jarsigner -verify` ("jar verified") y
  `apksigner verify --min-sdk-version 23` (v1=true, v2=false, v3=false), `zipalign -c 4` correcto y
  sin bloque `APK Sig Block 42`.
- **Variante Android 14 (`android14-api34`):** se mantiene v1 + v2 + v3, 4-byte zipalign y
  `resources.arsc` sin comprimir.
- **Contenido funcional:** el mismo de la 2.1.7 corregido: canales DRW 0..255 con límites,
  keyframe combinado (canal/flag, `flags & 1`, contenido NAL H.264/H.265 con prueba AES), canal
  guardado por cámara, watchdog de 3,5 s y reconexión, vídeo siempre activo, API local, licencia
  (`Mario_Ingeniero`, mismo hash con sal) y derechos de autor.
- Se mantiene la misma keystore (`CN=CamaraFull`) para actualizar encima sin desinstalar.

## 3. Verificación realizada (sin móvil)

- Recompilado con apktool 2.9.3; `versionName 2.1.8`, `versionCode 228`, `minSdk 23`,
  `targetSdk 23` (Android 6) y `targetSdk 34` (Android 14).
- Android 6: `apksigner verify --verbose --min-sdk-version 23` → v1 true, v2 false, v3 false;
  `jarsigner -verify` → `jar verified`; `zipalign -c 4` → OK; `resources.arsc` compress_type 0;
  31 entradas; `META-INF/MANIFEST.MF`, `YILOCAL.RSA`, `YILOCAL.SF`.
- Android 14: v1+v2+v3 correctos; `zipalign -c 4` OK.
- Ambos: `dexdump` correcto; recursos, iconos y permisos idénticos a la 2.1.2; manifiesto igual
  salvo versión; hash de licencia y usuario presentes; sin contraseña en claro.
- **No se ha probado** en móvil real; si el instalador EMUI se cuelga, usar `adb install -r` y
  borrar el APK antiguo de la carpeta de descargas antes de reintentar.

Diff acumulado: `docs/parche-2.1.2-a-2.1.8.smali.patch`.
