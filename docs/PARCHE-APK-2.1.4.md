# 2.1.4: portar la ruta de vídeo que sí funciona de la 1.1.0

## 1. Situación

La 2.1.3 (APK 2.1.2 moderno + parche de vídeo siempre activo) se instaló bien, pero el visor
seguía en negro con `dec=0`. El usuario aportó `CamaraFull-1.1.0-compat-api23.apk`, que **sí**
muestra vídeo con la misma cámara, y el código fuente de la 1.1.0 está en el historial de
`HolaMarioS/Camara00` (commit `156f3f9`).

## 2. Comparación 1.1.0 (funciona) frente a 2.1.2 (negro)

La ruta de vídeo de la 1.1.0 es la siguiente:

- `Tnp.parseVideoFrame` marca `keyframe = true` por **canal/flag de protocolo**:
  `channel == 2 || channel == 4 || ((channel == 6 || channel == 7) && (flags & 1) == 1)`.
- Solo cuando el frame es keyframe se desencripta el I-frame (AES-ECB sobre los bloques
  4..19 y 20..35) y se acepta el resultado si parece un NAL válido.
- `VideoDecoder.decodeLoop` espera un keyframe (`awaitingKey`): descarta los P-frames hasta
  recibir uno con `keyframe == true`; después ya alimenta el códec.
- `Engine.onVideoFrame` ordena los frames con `FrameOrder` por número de secuencia.

En la 2.1.2 moderna el camino cambió:

- `Tnp.parseVideoFrame` sustituyó la regla de canal por detección de keyframe **solo por
  contenido** (`firstNalIsKey` / `hasKeyNal`), intentando desencriptar todos los frames.
- `VideoDecoder.decodeLoop` dejó de esperar keyframe: pone `awaitingKey = false` y alimenta
  todos los frames, incluidos los P-frames iniciales y cualquier I-frame que no haya quedado
  marcado/desencriptado.

Con la cámara del usuario, la 2.1.2 seguía recibiendo el primer fotograma por el canal 3 con
`keyframe=false` y el decodificador se quedaba en `dec=0`; el parche de la 2.1.3 solo evitó que
se parara el stream, pero no recuperó la imagen.

## 3. Cambios de la 2.1.4

Se parte de la 2.1.3 (2.1.2 moderno + `localVideoAlwaysOn` siempre activo) y se porta la lógica
de vídeo de la 1.1.0:

1. **`Tnp.parseVideoFrame`**: se restaura el método de la 1.1.0 (adaptado al paquete
   `com.mym.control` y a los helpers del APK): keyframe por canal/flag y desencriptado del
   I-frame solo cuando es keyframe. Es exactamente la lógica con la que la 1.1.0 muestra vídeo.
2. **`VideoDecoder.decodeLoop`**: se vuelve a activar la espera de keyframe. Si
   `awaitingKey` es `true`, los frames con `keyframe=false` se descartan hasta que llega un
   keyframe; entonces se pone `awaitingKey=false`, se actualiza la caché CSD y se configura el
   códec. Se conservan la caché CSD, el reintento con/sin CSD y el watchdog de la 2.1.2.
3. Se mantiene todo lo demás de la 2.1.3: vídeo siempre activo, API intacta y su modo bajo
   demanda separado.

No se toca nada más: ni recursos, ni iconos, ni interfaz, ni audio, ni detección de movimiento,
ni permisos, ni puente WiFi/BLE, ni licencia.

## 4. Verificación realizada

- Recompilado con apktool 2.9.3; `versionName 2.1.4`, `versionCode 224`, `minSdk 23`,
  `targetSdk 23` (Android 6) y `targetSdk 34` (Android 14).
- Firmado con la misma keystore que la 2.1.3 (`CN=CamaraFull, O=MyM, C=US`, SHA-256
  `F0:D5:07:A4:63:25:F4:31:12:81:F9:9D:28:D3:BA:CF:A5:C3:E7:32:FD:BD:47:43:89:A6:B1:9A:0B:FA:F2:C5`),
  por lo que la 2.1.4 instala como actualización sobre la 2.1.3 sin desinstalar.
- `apksigner verify`: v1+v2 en Android 6 y v1+v2+v3 en Android 14.
- Recursos, iconos y permisos: idénticos byte a byte a la 2.1.2 original (0 diferencias);
  manifiesto igual salvo versión.
- APK descompilado de nuevo: contiene `localVideoAlwaysOn`, la espera de keyframe en
  `VideoDecoder` y la regla de canal/flag de la 1.1.0 en `Tnp.parseVideoFrame`.
- Licencia sin cambios: mismo hash con sal, mismo usuario `Mario_Ingeniero`, sin contraseña en
  claro.
- **No se ha probado** en cámara física ni en móvil real (el entorno no tiene emulador con
  aceleración). La prueba definitiva es instalarlo en el teléfono con la cámara.

Diff completo de los tres smali: `docs/parche-2.1.2-a-2.1.4.smali.patch`.
