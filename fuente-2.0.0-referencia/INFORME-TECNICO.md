# Informe técnico — CamaraFull 2.0.0 (MyM)

## 1. Resumen

CamaraFull 2.0.0 corrige el fallo del puente WiFi que dejó la cámara sin AP tras el primer intento, añade recuperación/activación de WiFi por Bluetooth BLE, separa el visor en una pestaña propia con controles tipo juego, incorpora licencia offline de administrador, cambia el icono y renombra el interior a MyM (`com.mym.control`). El nombre visible sigue siendo **CamaraFull**.

- `versionCode 200`, `versionName 2.0.0`; APK principal `minSdk 24` / `targetSdk 30`; compat `minSdk 23` / `targetSdk 30`.
- Firma v1 + v2, zipalign, sin `META-INF` sin firmar. Iconos PNG (cuadrado, redondo, foreground adaptativo) desde `Icono.jpg`.
- 21 pruebas automáticas en verde.

## 2. Causa del fallo del puente WiFi y corrección

En 1.1.0, al pulsar “Vincular” se enviaba el WiFi por TNP `0x1400` con dos variantes: primero texto `ssid\npass\nbind` y, si no llegaba respuesta en 5 s (o si la cámara cambiaba de red antes de responder), se enviaba una segunda variante con byte inicial `0x01`. El firmware interpreta el payload como texto; ese byte convertía el SSID en `\x01<ssid>`, la cámara no lograba asociarse al router y desactivaba su AP. Tras reiniciar quedaba sólo BLE.

Correcciones en 2.0.0:

1. **Validación previa del router**: antes de tocar la cámara, el móvil se conecta al SSID de casa con la contraseña indicada. Si falla o la red está en 5 GHz, se aborta sin enviar nada; el AP de la cámara queda intacto. También se comprueba la frecuencia (`WifiInfo.frequency`, 2.4 GHz) y se avisa de espacios en el SSID.
2. **BLE como mecanismo principal**: se implementa el perfil oficial de la app YI IoT extraído del APK (`com.yunyi.smartcamera` 5.2.1):
   - anuncio/scan: `0000A201-0000-1000-8000-00805F9B34FB`;
   - servicio GATT: `0000AE00-…`; escritura `0000AE01-…`; notificación `0000AE02-…`; CCCD `2902`;
   - JSON UTF-8: `{"type":"getInfo"}` y `{"ssid":"…","pwd":"…","encry":1|0}`;
   - respuesta: `{"type":"wifi","state":"success"}`.
   La app conecta GATT, negocia MTU 512, habilita notificación, envía getInfo y después el WiFi; sólo considera éxito si llega `state=success`.
3. **TNP 0x1400 sólo como respaldo desactivado por defecto**: si el usuario marca la casilla experimental y BLE falla, se envía una sola vez el payload de texto; un timeout se interpreta como “puede estar cambiando de red” y **no se reenvía ninguna variante**. Se eliminó por completo el byte `0x01`.
4. **Recuperación de cámaras BLE-only**: nueva tarjeta “Despertar WiFi por Bluetooth BLE”. Escanea el servicio `0000a201`, lista `CAM_…` con MAC/RSSI, valida el router y envía el JSON WiFi. Es el mismo camino que usa la app oficial para onboarding Bluetooth+WiFi.
5. **Verificación posterior**: tras el envío se suelta el AP, se vuelve al WiFi de casa y se sondea UDP 32108 hasta 22–24 s para confirmar que la cámara aparece; se actualiza IP/UID/estado en la lista.

## 3. Visor separado y controles

La interfaz pasa a 4 pestañas: **Visor**, **Conexiones**, **Puente**, **API**.

- **Visor**: cámara activa con miniatura (snapshot JPEG bajo demanda cada ~2 s) y lista de cámaras vinculadas con Usar/Quitar. El visor no comparte pantalla con la configuración.
- **Pantalla completa**: `SurfaceView` a pantalla completa + inmersión.
  - Joystick izquierdo (`JoystickView`): zona muerta 24 %, 8 direcciones; al cambiar de dirección envía `0x4012` continuo; al soltar/centrar envía `0x4013`.
  - Joystick derecho (`ZoomJoystickView`): zoom digital 1.0×–3.0× escalando el `SurfaceView` con recorte; doble toque reinicia.
  - X superior derecha: detiene PTZ, cierra visor, restaura barras y vuelve a la lista.
  - Foto: instantánea JPEG.
- **Vídeo bajo demanda**: el stream no arranca al conectar. Se usan tokens (`visor`, `fullscreen`, `api-snapshot`, `api-mjpeg`, `ui-snapshot`). Al haber al menos un token se envía `0x2345`; al quedarse sin tokens se espera 7 s y se envía `0x02FF` (stop). En segundo plano se liberan los tokens del visor. La API `snapshot.jpg`/`stream.mjpg` adquieren su propio token mientras el cliente está conectado. `statusJson` expone `videoActive`/`videoDemand`.

## 4. Licencia offline de administrador

`LicenseManager`:
- usuario `Mario_Ingeniero` y contraseña definida por el propietario (no se incluye en el README público);
- comparación en tiempo constante;
- se guarda `SHA-256(sal | usuario | contraseña)` en `mym_license_v1` + flag `active`; no se guarda usuario ni contraseña en claro;
- pantalla de licencia a pantalla completa antes de construir la UI principal; tras activarla no se vuelve a pedir y funciona sin Internet;
- botón atrás en licencia cierra la app (no se puede saltar).

## 5. Renombrado interno MyM e icono

- Paquete/namespace `com.mym.control`; `MyMApp`; tema `Theme.MyM`; prefs `mym`, `mym_cameras_v1`, `mym_license_v1`; etiqueta de log `MyM`; servicio API `mym-camarafull-api` v2.0.0. El nombre visible (`app_name`) sigue siendo **CamaraFull**.
- Icono generado desde `Icono.jpg` (recorte 196–828 px): `ic_launcher.png` con esquinas redondeadas transparentes, `ic_launcher_round.png` circular y `ic_launcher_foreground.png` para `mipmap-anydpi-v26` con fondo `#F4F5F6`.

## 6. Correcciones de conexión mantenidas de 1.1.0

- `bindProcessToNetwork` + enlace de sockets a la WiFi; reintento de descubrimiento con ruta por proceso.
- Transporte PPPP sin `socket.connect()`; envío con dirección explícita y filtro de origen.
- `PunchPkt` con UID, payload completo o eco del paquete de descubrimiento.
- Negociación TNP v1/v2, reintento de nonce (result 3), reapertura de sesión en result 4.
- Modo AP/factory: detección de SSID `CAM_…` y `decryptMedia=false`; heurística NAL como respaldo.
- FTP configurable con credenciales/rutas extra; `ap_preview` TCP 6000.

## 7. API local y ahorro de datos

Se mantienen los endpoints y se añaden `POST /api/v1/ptz/start`, `POST /api/v1/ptz/stop`, `GET /api/v1/cameras`, `GET /api/v1/diagnostics`, `POST /api/v1/scan`. La API key puede ser generada o personalizada (≥16 ASCII). Los clientes de snapshot/MJPEG activan el vídeo sólo durante su petición; el resto de endpoints no consumen vídeo. `GET /api/v1/status` incluye `videoActive`, `videoDemand`, `tnpVersion`, estado de red.

## 8. Pruebas y verificación

**21 pruebas en verde:**

- `ProtocolTest` 9: HMAC, TNP, reensamblado, orden I/P, AES de I-frames, INI/FTP, PPPP/ACK, JSON.
- `PpppTransportTest` 6: flujo loopback, retransmisión, auth, TNP v1, punch bruto, helpers TCP 6000.
- `LocalApiServerTest` 1.
- `ActivitySmokeTest` 1 (API 24, con licencia activada).
- `EngineIntegrationTest` 3: conexión+vídeo bajo demanda, provisión rechaza WiFi vacío sin tocar cámara, JSON BLE/UUIDs oficiales.
- `LicenseTest` 1: rechazo de credenciales incorrectas, activación, hash sin texto plano.

Verificación de APK: `apksigner verify --min-sdk-version 23` → v1 + v2; `aapt2 dump badging` → package `com.mym.control`, versionCode 200, versionName 2.0.0 / 2.0.0-compat, minSdk 24/23, targetSdk 30, label CamaraFull.

No probado en hardware físico: cámara real, P10 real, aceptación del JSON BLE por el firmware concreto. El diagnóstico y el registro muestran cada paso (validación router, BLE scan, GATT, estado WiFi, retorno y descubrimiento).

## 9. Publicación

- Repositorio: https://github.com/HolaMarioS/Camara00
- Release: https://github.com/HolaMarioS/Camara00/releases/tag/v2.0.0
- APK: `CamaraFull-2.0.0.apk` y `CamaraFull-2.0.0-compat-api23.apk`.
- Se eliminan las releases/APKs anteriores del repositorio (v1.0.0 y v1.1.0), conservando el código y el historial de Git.
