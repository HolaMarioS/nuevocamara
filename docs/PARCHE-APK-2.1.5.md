# 2.1.5: keyframe robusto (canal 3) y watchdog de reconexión

## 1. Evidencia del teléfono (2.1.4)

Prueba real del usuario en un Huawei WAS-LX1A (Android API 24), cámara por WiFi
`Star_La_Mejor_Red`, IP `192.168.1.103:21010`:

- Conexión PPPP/TNP correcta, clave de 15 caracteres guardada, firmware
  `6.0.24.10_202607130958`, TNP v2.
- Log: `[OK] Vídeo en directo: 1280x720 H.264 · canal 3 · keyframe=false`.
- Log: `[WARN] Decodificador de vídeo: Sin imagen; reintentando`.
- Visor en negro, miniatura `Conectada · Cargando miniatura…`, estadísticas `1280×720 · H.264 · 8 fps · 710 kbps`.
- Estado: `Vídeo: activo (bajo demanda)` (la app no se para; el stream llega).

Conclusión: esta cámara entrega el vídeo por el **canal 3** y la regla restaurada de la 1.1.0
(`channel == 2 || channel == 4 || ((channel == 6 || channel == 7) && flags & 1)`) nunca marca
keyframe en el canal 3. El decodificador espera un keyframe que nunca llega y se queda en `dec=0`.
La detección solo por contenido de la 2.1.2 tampoco acertó sola.

## 2. Cambios en la 2.1.5

### 2.1. `Tnp.parseVideoFrame` con keyframe combinado

Se considera keyframe si se cumple **cualquiera** de estas vías:

1. Regla de canal/flag de la 1.1.0: `channel == 2 || channel == 4 || ((channel == 6 || channel == 7) && (flags & 1) != 0)`.
2. `flags & 1 != 0` en cualquier canal (incluido el canal 3).
3. Por **contenido**: el primer NAL es IDR/SPS/PPS en H.264 (tipos 5, 7 u 8) o IRAP/VPS/SPS/PPS
   en H.265 (tipos 19, 20, 32, 33 o 34), comprobado con `firstNalIsKey` y `hasKeyNal`.

Desencriptado del I-frame (AES-ECB en bytes 4..35):

- Se intenta cuando el frame es keyframe por canal/flag, o cuando no es un P-frame limpio
  (`isCleanNonKeyNal`: H.264 tipo 1/6/9 o H.265 0..9/39 con bit prohibido a 0).
- Se acepta el resultado desencriptado si el primer NAL es keyframe (`firstNalIsKey`); si no,
  se mantiene el frame original (los P-frames en claro no se tocan). También se acepta si es
  keyframe por canal/flag y el resultado parece un NAL válido (`looksLikeNal`).
- El campo `keyframe` que se muestra en el log es el resultado de la detección combinada.

### 2.2. Decodificador

Se mantiene la espera de keyframe de la 2.1.4 (`awaitingKey`): descarta frames sin keyframe hasta
recibir uno válido y luego alimenta todos los siguientes. La caché CSD, el reintento con/sin CSD y
el watchdog de la 2.1.2 siguen igual.

### 2.3. Watchdog de keyframe / reconexión

En `schedulerTick` (con el vídeo siempre activo de la 2.1.3):

- Si llegan fotogramas (`lastVideoAt` reciente) pero `framesDecoded` no avanza durante **3,5 s**
  (`0x0DAC`), se registra `Vídeo recibido pero el decodificador sigue sin imagen; reintentando
  keyframe…`, se incrementa `videoKickAttempts` y se lanza `YiVideoKick`: `useCount++`,
  `decoder.resetStream()` y reenvío de `0x2345`.
- Tras **3 intentos** sin imagen (`videoKickAttempts >= 3`) se resetea el contador, se registra
  `Sin imagen tras 3 intentos; reconectando el stream…` y se llama a `reconnect()` para rehacer la
  conexión PPPP/TNP y volver a pedir el stream/keyframe.
- Cuando `framesDecoded` avanza, el contador vuelve a 0.

## 3. Archivos smali modificados (respecto a la 2.1.2 original)

- `Engine.smali`: `localVideoAlwaysOn` (2.1.3), watchdog con contador y reconexión (2.1.5).
- `VideoDecoder.smali`: espera de keyframe (`awaitingKey`) (2.1.4).
- `Tnp.smali`: `parseVideoFrame` combinado + `isCleanNonKeyNal` (2.1.5).

Diff completo: `docs/parche-2.1.2-a-2.1.5.smali.patch`.

## 4. Verificación realizada (sin móvil)

- Recompilado con apktool 2.9.3; `versionName 2.1.5`, `versionCode 225`, `minSdk 23`,
  `targetSdk 23` (Android 6) y `targetSdk 34` (Android 14).
- Firmado con la misma keystore que 2.1.3/2.1.4 (`CN=CamaraFull, O=MyM, C=US`), v1+v2 en Android 6
  y v1+v2+v3 en Android 14; `apksigner verify` correcto. Instala como actualización sobre 2.1.4.
- Recursos, iconos y permisos idénticos byte a byte a la 2.1.2; manifiesto igual salvo versión.
- `dexdump` correcto; APK descompilado de nuevo: contiene `localVideoAlwaysOn`,
  `videoKickAttempts`, la espera de keyframe y `isCleanNonKeyNal`/regla combinada.
- Licencia sin cambios: mismo hash con sal, mismo usuario `Mario_Ingeniero`, sin contraseña en claro.
- **No se ha probado** con cámara física ni móvil real; la prueba definitiva es instalarlo en el
  teléfono del usuario y abrir el visor. Si sigue sin imagen, el log mostrará el canal, `flags`,
  `keyframe` y el watchdog de reconexión para seguir diagnosticando.
