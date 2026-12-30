# 2.1.6: todos los canales, canal guardado por cámara y derechos de autor

## 1. Instalación colgada en el "robotito" de Android

Se comparó el APK 2.1.5 con el 2.1.4 (que sí instaló) antes de tocar nada:

- Mismo tamaño de `classes.dex`, mismos 31 archivos, mismas entradas y recursos.
- Misma firma v1+v2+v3, `zipalign` correcto, `versionCode 225` mayor que 224.
- Única diferencia: los archivos de firma `META-INF/*` generados de nuevo.

El APK 2.1.5 está bien empaquetado; el cuelgue en el robot de Android es del instalador del
sistema (EMUI). Para la 2.1.6 se mantiene la misma firma (`CN=CamaraFull`) para instalar encima, y
se documentan alternativas:

- Si el instalador gráfico se cuelga: reiniciar el teléfono, liberar espacio, desactivar
  temporalmente "Verificar aplicaciones" / Play Protect y reintentar.
- Instalar por ADB (evita el instalador EMUI):
  `adb install -r CamaraFull-2.1.6-android14-api34.apk`
- Si aun así se queda: `adb uninstall com.mym.control` (borra licencia y ajustes) e instalar de
  nuevo, o instalar desde el explorador de archivos del sistema.

## 2. Vídeo por cualquier canal

### 2.1. Transporte

En `PpppTransport.smali`:

- El array `channels` pasa de 8 a **256** entradas (0..255); `outgoingSeq` también.
- `handleDrw` ya no descarta paquetes DRW con canal fuera de 0..7; acepta cualquier byte de canal
  (0..255).
- `handleMessage` ya no filtra el vídeo a los canales 2..7: todo mensaje `KIND_VIDEO` se parsea y
  se entrega, venga del canal que venga (0..255).

### 2.2. Keyframe

`Tnp.parseVideoFrame` mantiene la detección combinada de la 2.1.5:

- canal/flag de la 1.1.0, `flags & 1` en cualquier canal,
- contenido NAL: H.264 IDR/SPS/PPS (5/7/8) y H.265 IRAP/VPS/SPS/PPS (19/20/32/33/34),
- prueba de desencriptado AES del I-frame (bytes 4..35) con `isCleanNonKeyNal` para no tocar los
  P-frames en claro; se acepta el descifrado si el resultado es un keyframe/NAL válido.

El decodificador sigue esperando al primer keyframe válido (`awaitingKey`) y después alimenta
todos los frames.

## 3. Canal guardado por cámara

En `Engine.smali`:

- Campo `preferredVideoChannel` (por defecto -1) y métodos `videoChannelPrefKey()`,
  `loadSavedVideoChannel()` y `updateSavedVideoChannel(int)`.
- La clave de preferencias es `video_channel_<activeCameraId>` dentro del mismo
  `SharedPreferences` de ajustes de la app (`mym`), por lo que queda guardada por cámara y
  persiste al reiniciar.
- Al iniciar el stream (`startVideoInternal`) se carga el canal guardado para esa cámara y se
  registra en el log.
- Cada vez que llega un frame marcado como keyframe se guarda su canal si cambió respecto al
  guardado. Si el canal guardado acierta, se mantiene; si el keyframe llega por otro canal, se
  actualiza automáticamente.
- El estado se expone en el log (`Canal de video de la camara: N (guardado por camara)`).

## 4. Derechos de autor

- En la pestaña **API**, dentro del bloque de diagnóstico (no en la pantalla principal), se añadió
  el apartado **"Acerca de / Derechos de autor"** con el texto:
  `CamaraFull — © 2026 Mario Lopez Valdes · Teléfono: 52586138 · Todos los derechos reservados`.
- En el repositorio se añadió `LICENSE.txt` con el aviso completo.
- El nombre e icono de la app no cambian.

## 5. Licencia de administrador

`LicenseManager` no se toca: mismo hash SHA-256 con sal, mismo administrador `Mario_Ingeniero` y
la contraseña privada no está en claro en ningún archivo.

## 6. Verificación realizada (sin móvil)

- Recompilado con apktool 2.9.3; `versionName 2.1.6`, `versionCode 226`, `minSdk 23`,
  `targetSdk 23` (Android 6) y `targetSdk 34` (Android 14).
- Firmado con la misma keystore que 2.1.3/2.1.4/2.1.5: v1+v2 en Android 6 y v1+v2+v3 en Android 14;
  `apksigner verify` correcto.
- Recursos, iconos y permisos idénticos byte a byte a la 2.1.2; manifiesto igual salvo versión.
- `dexdump` correcto; APK descompilado de nuevo y contiene: array de canales 0x100, sin filtros de
  canal, `preferredVideoChannel`, textos de derechos de autor, keyframe combinado y watchdog.
- Hash de licencia sin cambios; sin contraseña en claro.
- **No se ha probado** con cámara física ni en móvil real; falta la prueba definitiva en el
  teléfono del usuario.

Diff completo: `docs/parche-2.1.2-a-2.1.6.smali.patch`.
