# 2.1.7: corrección del cierre inesperado al abrir

## 1. Causa del crash

La 2.1.6 instalaba pero se cerraba inesperadamente al abrir. Revisando el smali nuevo de la 2.1.5
y 2.1.6 se localizó un error de registros en `Tnp.parseVideoFrame`:

- El método guarda la clave P2P (`String`) en `v2`.
- Más adelante, para llamar a `firstNalIsKey`/`isCleanNonKeyNal`, se reutilizaba `v2` para el
  booleano `isH265` (`move/from16 v2, v18`).
- Justo después se llamaba a `invoke-virtual {v2}, Ljava/lang/String;->length()I` y se pasaba
  `v2` a `decryptIFrame([BLjava/lang/String;)`. `v2` ya era un entero, no un `String`.

El verificador de Dalvik lanza un `VerifyError`/fallo de tipo al cargar/ejecutar la ruta de vídeo,
y la app se cierra. En la 2.1.4 esa parte no existía (por eso la 2.1.4 abría).

## 2. Corrección en la 2.1.7

- **`Tnp.parseVideoFrame`:** justo antes de usar la clave se recarga desde el parámetro original:
  `move-object/from16 v2, p3`. Así `String->length()` y `decryptIFrame` reciben siempre el
  `String` de la clave. La detección de keyframe combinada (canal/flag, `flags & 1`, contenido
  NAL H.264/H.265 con prueba AES) se mantiene igual.
- **Defensivo en `Engine`:** `loadSavedVideoChannel()` y `updateSavedVideoChannel()` están
  envueltos en `try/catch` para que cualquier fallo de preferencias no pueda tumbar la app; el
  campo `preferredVideoChannel` tiene valor por defecto `-1`.
- **Defensivo en `MainActivity`:** el bloque "Acerca de / Derechos de autor" de la pestaña API está
  envuelto en `try/catch`; si fallara su construcción, la app sigue abriendo.
- **Límites en `PpppTransport`:** el array de canales sigue siendo de 256 (0..255), y `handleDrw`
  comprueba explícitamente `0 <= canal < 256` antes de indexar (además del byte `& 0xFF`).

Se mantiene todo lo demás de la 2.1.6: canales 0..255, canal guardado por cámara, keyframe
combinado, watchdog, vídeo siempre activo, API local, licencia (`Mario_Ingeniero`, mismo hash con
sal), derechos de autor y firma.

## 3. Verificación

- Recompilado con apktool 2.9.3; `versionName 2.1.7`, `versionCode 227`, `minSdk 23`,
  `targetSdk 23` (Android 6) y `targetSdk 34` (Android 14).
- Firmado con la misma keystore que 2.1.3/2.1.4/2.1.5/2.1.6; v1+v2 en Android 6 y v1+v2+v3 en
  Android 14; `apksigner verify` correcto.
- Recursos, iconos y permisos idénticos byte a byte a la 2.1.2; manifiesto igual salvo versión.
- `dexdump` correcto; APK descompilado de nuevo: se confirma la recarga de `v2` desde `p3` antes de
  `String.length()`/`decryptIFrame`, los `try/catch` nuevos y los límites de canal.
- Hash de licencia y usuario presentes; sin contraseña en claro.
- **No se ha probado** en móvil real ni con cámara física; si aun así cerrara, capturar el error
  con `adb logcat` (ver README).

Diff acumulado: `docs/parche-2.1.2-a-2.1.7.smali.patch`.
