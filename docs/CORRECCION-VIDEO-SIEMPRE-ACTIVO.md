# Corrección: vídeo siempre activo en la app local y API bajo demanda separada

Estado: **corrección aplicada, compilada y publicada como versión 2.1.3** sobre la base 2.0.0
(`camarafull-android/`), con `versionCode 223` y firmas v1 + v2. El código fuente de la 2.1.x no
estaba disponible (la app 2.1.2 se recibió solo como APK), así que la 2.1.3 se compiló sobre la
fuente 2.0.0 disponible más este parche. No se ha reconstruido el APK 2.1.2 por ingeniería inversa
ni se ha usado la 2.0.0 sin corregir. El APK 2.1.2 original sigue en la release v2.1.2 solo como
referencia.

---

## 1. Evidencia del fallo (APK 2.1.2, Android API 24)

Capturas aportadas por el usuario:

- Cabecera: `MyM · v2.1.0 · Control local YI IoT (PPPP/TNP)`, estado `EN DIRECTO`, cámara `192.168.1.103:10057`.
- Visor: `1280×720 · H.264 · 16 fps · 41 kbps · dec=0` y pantalla negra.
- Diagnóstico: `Estado: STREAMING — Vídeo en directo`, `Vídeo: en pausa`, `API: 0.0.0.0:8080 · resolución: 1`.
- Registro local:

```
15:15:02  [AVISO] Decodificador de vídeo: Sin imagen; reintentando
15:15:05  [OMITIDO] Vídeo bajo demanda: Detenido: sin visor ni cliente API
15:15:05  Stream detenido para ahorrar datos: sin visor ni cliente API
15:15:05  [OK] Vídeo en directo: 1280x720 H.264 · canal 3 · keyframe=false
15:15:05  [STREAMING] Primer fotograma recibido 1280x720 H.264 · canal=3 flags=0 key=false bytes=4753
```

Metadatos del APK aportado:

- `package: com.mym.control`, `versionName: 2.1.2-android6`, `versionCode: 222`
- `minSdk 23`, `targetSdk 23`, firmado v1 + v2 con certificado `CN=YI Local, O=YI Local, C=US`
  (SHA-256 `E9:FB:1B:FC:37:F2:D6:6A:C1:8B:09:51:7D:A3:87:AB:5D:14:58:44:50:1D:F9:CF:BF:59:CC:2D:45:93:B0:23`).

## 2. Causa raíz

### 2.1. El ahorro de datos detiene el stream de la app local

En el código 2.0.0 (misma lógica que heredó la 2.1.x) el vídeo está modelado como "bajo demanda":

- `MainActivity.selectTab()` hace `Engine.acquireVideo("visor")` solo en la pestaña Visor y
  `Engine.releaseVideo("visor")` al salir de ella.
- `MainActivity.onStop()` libera `visor`, `fullscreen` y `ui-snapshot`.
- `Engine.releaseVideo()` programa `videoIdleStopAt = ahora + 7000`.
- `Engine.schedulerTick()` comprueba cada segundo: si `videoActive && videoTokens.isEmpty()`
  y pasó el plazo, llama a `stopVideoInternal("sin visor ni cliente API")`, que envía
  `Tnp.CMD_STOP_VIDEO` (`0x02FF`) a la cámara.

Resultado: con la app en la pestaña **API** (como en las capturas) o en segundo plano, no hay
tokens y a los 7 s se envía `0x02FF`. La cámara deja de enviar vídeo. El registro de las 15:15:05
muestra exactamente esas dos líneas.

### 2.2. El decodificador se queda esperando un keyframe

- `Tnp.parseVideoFrame()` marca `keyframe = true` solo para `channel == 2 || channel == 4` o para
  los canales 6/7 con `flags & 1 == 1`. Los P-frames llegan por el canal 3 (`keyframe=false`).
- `VideoDecoder.decodeLoop()` descarta todo hasta recibir un `frame.keyframe == true` (`awaitingKey`).
- El primer fotograma recibido es un P-frame (`canal 3 · keyframe=false`). Si el stream se detiene
  antes de que llegue el I-frame, el decodificador nunca sale de `awaitingKey` y muestra
  "Sin imagen; reintentando".
- No había una petición explícita de keyframe cuando el decodificador llevaba varios segundos sin
  imagen (el reintento de 7 s solo reaccionaba si no llegaba **ningún** fotograma, y aquí sí llegaban
  P-frames).

## 3. Diseño de la corrección

La política de vídeo queda explícita y separada en `Engine.kt`:

```kotlin
/**
 * POLÍTICA DE VÍDEO (separación app local / API):
 * - App local (esta app): el vídeo debe estar SIEMPRE activo mientras la cámara esté
 *   conectada. La conexión es directa por WiFi local y no gasta datos móviles; no se
 *   pausa al cambiar de pestaña ni al pasar la app a segundo plano.
 * - API (app futura): conserva su activación bajo demanda con acquireVideoForApi /
 *   releaseVideoForApi. El ahorro de datos (parar el stream cuando no hay cliente API)
 *   queda reservado a la API y solo se aplicaría con localVideoAlwaysOn = false en una
 *   futura app que use la cámara únicamente a través de la API.
 */
private val localVideoAlwaysOn = true
```

Reglas resultantes:

1. **App local:** al conectar (`connectFlow`) se solicita el stream automáticamente
   (`startVideoInternal("app local: vídeo siempre activo")`). `schedulerTick()` no programa paradas
   por falta de visor/cliente, y `stopVideoInternal()` tiene un guard que no detiene el vídeo
   mientras `localVideoAlwaysOn` sea `true`.
2. **Interfaz local:** `MainActivity` deja de llamar a `acquireVideo`/`releaseVideo` al cambiar de
   pestaña, abrir/cerrar pantalla completa, hacer fotos, ir a segundo plano o destruir la activity.
   El vídeo sigue activo; solo se suelta la `Surface` del visor al pasar a segundo plano.
3. **API:** `LocalApiServer` mantiene `acquireVideoForApi`/`releaseVideoForApi` para
   `/api/v1/snapshot.jpg` y `/api/v1/stream.mjpg`. Los tokens de API siguen existiendo, pero
   `releaseVideo()` solo programa la parada si `localVideoAlwaysOn == false` (modo futuro
   solo-API). Así la API sigue funcionando y el ahorro de datos queda aislado para la app futura.
4. **Diagnóstico:** `statusJson()` añade `videoPolicy` (`local-always-on` / `api-on-demand`),
   `videoLocalAlwaysOn` y `videoApiDemand`; se mantiene `videoDemand` para compatibilidad.
5. **Keyframe / recuperación de imagen:**
   - `startVideoInternal()` registra `lastKeyframeRequestAt` y `attachDecoder()` fuerza que el
     siguiente ciclo pida keyframe si el vídeo ya estaba activo (al volver a abrir el visor).
   - `schedulerTick()` vigila `VideoDecoder.framesDecoded` / `lastDecodedAt`: si llegan fotogramas
     pero no hay imagen durante 4 s, llama a `requestKeyframeInternal("decodificador sin imagen")`,
     que reenvía `Tnp.CMD_START_VIDEO` (`0x2345`) con `useCount` incrementado para que la cámara
     emita un I-frame, sin detener la sesión.
   - `Tnp.parseVideoFrame()` añade un respaldo: si el primer NAL es un IDR H.264 (tipo 5) o un
     IRAP H.265 (16..21), marca `keyframe = true` aunque el canal/flag no lo indique. El chequeo
     usa el códec del frame (`CODEC_H264` / `CODEC_H265`) para no confundir P-frames con IRAP.
6. **Cierre de transporte:** `transport.onClosed` limpia `videoActive`, `videoIdleStopAt` y tokens;
   al reconectar, `connectFlow` vuelve a arrancar el vídeo automáticamente.

## 4. Archivos modificados (base 2.0.0)

| Archivo | Cambio |
|---|---|
| `app/src/main/java/com/mym/control/Engine.kt` | Política `localVideoAlwaysOn`, arranque automático al conectar, guard en `stopVideoInternal`, `releaseVideo` solo programa parada en modo API, watchdog de keyframe, `requestKeyframeInternal`, campos nuevos en `statusJson`, limpieza en `onClosed`. |
| `app/src/main/java/com/mym/control/MainActivity.kt` | Eliminadas las llamadas locales a `acquireVideo`/`releaseVideo` (pestañas, pantalla completa, foto, `onStart`/`onStop`/`onDestroy`). Textos de estado adaptados. |
| `app/src/main/java/com/mym/control/TnpCore.kt` | Respaldo de detección de keyframe por NAL (IDR H.264 / IRAP H.265). |
| `app/src/test/java/com/mym/control/EngineIntegrationTest.kt` | Nuevo test `localVideoStaysAlwaysOnWithoutViewerOrApi`. |
| `app/src/test/java/com/mym/control/ProtocolTest.kt` | Nuevo test `idrFrameOnAnyChannelIsRecognizedAsKeyframe`. |

Parche unificado: `docs/parche-video-siempre-activo-2.0.0.patch`
(se aplica desde la raíz de `camarafull-android/` con `git apply` o `patch -p1`).
Copia de los archivos ya modificados: `docs/parche/archivos-modificados/`.

## 5. Validación realizada

Entorno: JDK 17 (Temurin), Android SDK platform 34, build-tools 34.0.0, Gradle 8.7.

- `gradle --no-daemon testDebugUnitTest assembleDebug`: **BUILD SUCCESSFUL**.
- **23 tests, 0 fallos** (21 existentes + 2 nuevos):
  - `EngineIntegrationTest.localVideoStaysAlwaysOnWithoutViewerOrApi`: conecta con una cámara LAN
    simulada **sin** `acquireVideo`, llega a `STREAMING`, comprueba `videoLocalAlwaysOn=true` /
    `videoPolicy=local-always-on`, simula una petición API (`acquire` + `release`) y tras 8,2 s
    el vídeo sigue activo y en `STREAMING`.
  - `ProtocolTest.idrFrameOnAnyChannelIsRecognizedAsKeyframe`: un IDR (NAL 0x65) por el canal 3 sin
    flag se detecta como keyframe; un P-frame (0x41) no; el canal 2 sigue siendo keyframe.
- No se ha probado con una cámara física ni en un móvil Android real en este entorno.
- No se ha compilado la 2.1.x porque su código fuente no estaba disponible.

## 6. Cómo portarlo a la fuente 2.1.x

La 2.1.x ya incluye mensajes como `Decodificador de vídeo: Sin imagen; reintentando` y
`Vídeo recibido pero el decodificador sigue sin imagen; reintentando keyframe…`, por lo que puede
tener ya parte del vigilante de keyframe. Al recibir la fuente 2.1.x:

1. Buscar en `Engine.kt` las variables `videoTokens`, `videoActive`, `videoIdleStopAt`,
   `schedulerTick`, `startVideoInternal`, `stopVideoInternal`, `acquireVideo`, `releaseVideo`,
   `connectFlow` y `statusJson`.
2. Añadir `localVideoAlwaysOn = true` y aplicarlo en `connectFlow`, `schedulerTick` y
   `stopVideoInternal` igual que en el parche.
3. En `MainActivity.kt`, quitar `acquireVideo`/`releaseVideo` de `selectTab`, `onStart`, `onStop`,
   `onDestroy`, pantalla completa y foto.
4. Mantener `acquireVideoForApi`/`releaseVideoForApi` en `LocalApiServer` (snapshot y stream.mjpg).
5. Añadir/ajustar la petición de keyframe si no existe: reenviar `0x2345` con `useCount`
   incrementado cuando el decodificador no tenga imagen; añadir el respaldo NAL de `TnpCore.kt`.
6. Cambiar `versionCode`/`versionName` a 2.1.3 (`versionCode 223`,
   `versionName 2.1.3` / `2.1.3-android6`), compilar con `build-apk.sh` y firmar.

En esta entrega ya se aplicó el paso 6 sobre la base 2.0.0: la versión publicada es **2.1.3**,
con `versionCode 223` y los dos APK firmados (principal minSdk 24 y compatibilidad minSdk 23).

## 7. Nota sobre la firma

La keystore original (`yilocal-release.jks`) no está en el repositorio ni en el entorno. La 2.1.3
se ha firmado con una keystore nueva (certificado `CN=CamaraFull, O=MyM, C=US`, SHA-256
`F0:D5:07:A4:63:25:F4:31:12:81:F9:9D:28:D3:BA:CF:A5:C3:E7:32:FD:BD:47:43:89:A6:B1:9A:0B:FA:F2:C5`),
por lo que hay que desinstalar la versión anterior antes de instalarla (se pierden la licencia y
los ajustes guardados). La keystore no se publica en el repositorio por seguridad.
