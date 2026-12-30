# CamaraFull 2.0.0 — MyM · control local de cámaras YI IoT (Android 7+)

Repositorio: https://github.com/HolaMarioS/Camara00

## Descarga

- **Release oficial:** [CamaraFull 2.0.0](https://github.com/HolaMarioS/Camara00/releases/tag/v2.0.0)
- **APK principal (Android 7+, minSdk 24):** [CamaraFull-2.0.0.apk](https://github.com/HolaMarioS/Camara00/releases/download/v2.0.0/CamaraFull-2.0.0.apk)
- **APK compatibilidad (Android 6+, minSdk 23):** [CamaraFull-2.0.0-compat-api23.apk](https://github.com/HolaMarioS/Camara00/releases/download/v2.0.0/CamaraFull-2.0.0-compat-api23.apk)
- **Última release:** https://github.com/HolaMarioS/Camara00/releases/latest

No hace falta clonar ni compilar: descarga el APK, instálalo en el Huawei P10 (Android 7) y activa la licencia de administrador que te entrega el propietario.

> **Identidad:** el nombre visible es **CamaraFull**; el nombre interno es **MyM** y el paquete es `com.mym.control` (antes `com.yilocal.control`). `versionCode 200`, `versionName 2.0.0`. `minSdk 24` / `targetSdk 30` en el principal; `minSdk 23` en el compat. Es una instalación nueva: puedes desinstalar la app antigua `com.yilocal.control`.

---

## Novedades de la versión 2.0.0

- **Licencia offline de administrador:** al instalar por primera vez se pide usuario y contraseña de administrador. Se guarda sólo un hash SHA-256 con sal en preferencias; una vez activada no se vuelve a pedir y desbloquea todas las funciones sin Internet.
- **Icono nuevo:** icono de la imagen del propietario en todas las densidades (cuadrado redondeado + redondo + foreground adaptativo).
- **Nombre interno MyM:** paquete `com.mym.control`, clases y textos internos MyM; el nombre visible sigue siendo **CamaraFull**.
- **Interfaz reorganizada en 4 pestañas:** **Visor**, **Conexiones**, **Puente** y **API**. El visor ya no está mezclado con la configuración.
- **Visor profesional:** lista de cámaras con miniatura; al tocar el vídeo se abre a pantalla completa con:
  - **joystick izquierdo** para movimiento PTZ continuo (8 direcciones);
  - **joystick derecho inferior** para zoom digital 1×–3× (doble toque reinicia);
  - **X arriba a la derecha** para salir y volver a elegir cámara;
  - barra superior con nombre/estado/fps y botón de foto.
- **Puente WiFi seguro (corrige el fallo que dejó la cámara sin WiFi):**
  - **Valida primero las credenciales del router** conectando el móvil a esa red y comprobando que es 2.4 GHz (no 5 GHz). Si falla, **no se envía nada a la cámara y su AP queda intacto**.
  - Envía el WiFi por el **protocolo BLE oficial** de la cámara (`0000A201` anuncio, servicio GATT `0000AE00`, escritura `0000AE01`, notificación `0000AE02`, JSON `{"ssid","pwd","encry"}`), que es el mismo que usa la app oficial.
  - **Eliminada la variante TNP 0x1400 con byte 0x01** que podía corromper el SSID; TNP 0x1400 sólo se usa como respaldo si se marca la casilla experimental, con payload de texto y sin reenvíos.
  - Si la cámara ya no tiene WiFi/AP y sólo anuncia BLE, la pestaña **Puente → Despertar WiFi por Bluetooth BLE** la escanea, valida el router y le envía las credenciales por BLE para recuperarla.
- **Vídeo bajo demanda (ahorro de datos móviles):** al conectar no se pide vídeo. Se activa sólo mientras el **Visor** está abierto o un cliente de la **API** pide snapshot/stream; al cerrar el visor o terminar el cliente, se envía `0x02FF` y se detiene el stream.
- **API local ampliada:** `/api/v1/ptz/start`, `/api/v1/ptz/stop`, `/api/v1/cameras`, `/api/v1/diagnostics`, `/api/v1/scan`; clave personalizable.
- **Correcciones de conexión heredadas de 1.1.0:** enlace del proceso a la WiFi, reintento de descubrimiento, punch con payload completo/eco, transporte sin `socket.connect()`, negociación TNP v1/v2, reintento de nonce/sesión, detección de modo AP sin cifrado de vídeo.

---

## 1. Instalación en Huawei P10 / Android 7

1. Si tenías instalada la versión anterior, desinstala la app antigua (`com.yilocal.control`) y cualquier CamaraFull reparada.
2. Copia `CamaraFull-2.0.0.apk` al teléfono, activa “Fuentes desconocidas” y desactiva temporalmente “Verificar aplicaciones”.
3. Instala. Si el instalador EMUI se queda en “Instalando…”, usa ADB:
   ```bash
   adb uninstall com.mym.control
   adb uninstall com.yilocal.control
   adb install -r -d CamaraFull-2.0.0.apk
   ```
   También están `instalar-por-adb.sh` y `instalar-por-adb.bat`.
4. Si el APK principal da `INSTALL_FAILED_OLDER_SDK`, el teléfono es API 23: usa `CamaraFull-2.0.0-compat-api23.apk`.
5. Al abrir la app, introduce la **licencia de administrador** una sola vez (usuario y contraseña entregados por el propietario). Después no se vuelve a pedir.

Firma: v1 + v2 verificadas, zipalign, sin `META-INF` sin firmar, iconos PNG en todas las densidades y adaptativos, sin librerías nativas.

---

## 2. Pestaña Visor

- Muestra la **cámara activa** con miniatura en vivo (se actualiza cada ~2 s sólo con esta pestaña visible), estado y estadísticas.
- Debajo, la lista de **cámaras vinculadas** con botones **Usar** (conecta esa cámara) y **Quitar**.
- Al tocar la miniatura o **Abrir visor** se entra a pantalla completa:
  - vídeo H.264/H.265 en `SurfaceView`;
  - **joystick izquierdo**: PTZ continuo; al soltar o volver al centro se envía la parada;
  - **joystick derecho**: zoom digital 1×–3×; doble toque vuelve a 1×;
  - **X** arriba a la derecha: detiene PTZ, sale de pantalla completa y vuelve a la lista;
  - **Foto**: guarda un JPEG en `Android/data/com.mym.control/files/Pictures/`.
- El vídeo se pide al abrir esta pestaña o el visor y se corta al salir (botón atrás o pestaña distinta). Si la app pasa a segundo plano, se libera el vídeo para no gastar datos móviles.

---

## 3. Pestaña Conexiones

- IP de la cámara, SSID y contraseña del AP o del WiFi de casa, checkbox “Conectar a esta WiFi” y “Reconexión automática”.
- **Conectar automáticamente**: enlaza proceso y sockets a la WiFi, descubre por UDP 32108, prueba claves y autentica. No inicia vídeo hasta que el Visor o la API lo piden.
- **Autenticación**: clave P2P manual, contraseña de etiqueta, user key, device key/clave guardada. Orden de prueba: manual → FTP → guardada por UID → device key → user key → etiqueta → 12345678.
- **FTP**: activar/desactivar, credenciales comunes, host/puerto/usuario/contraseña propios, ruta extra. Sólo lectura (`lastP2pPwd`, `p2pid`, `dev_id`, `bindkey`, WiFi).
- **Servicio y API**: puerto local.
- En modo AP/factory la cámara acepta cualquier auth y el vídeo va sin cifrar; la app lo detecta.

---

## 4. Pestaña Puente

### 4.1 Vincular una cámara al WiFi de casa (seguro)

1. Escribe el **SSID** y **contraseña** de tu WiFi de casa (2.4 GHz) y pulsa **Validar WiFi y vincular**.
2. La app **valida primero** conectando el móvil a tu router:
   - si la contraseña es incorrecta, la red no existe o está en 5 GHz → **aborta sin enviar nada a la cámara**; su AP sigue disponible;
   - si es correcta, guarda la IP y continúa.
3. Se conecta al AP de la cámara (si está disponible), obtiene UID/clave por PPPP y busca la cámara por BLE.
4. Envía el WiFi por **BLE oficial** (`AE00/AE01/AE02`, JSON `{"ssid","pwd","encry":1}`). La cámara responde `{"type":"wifi","state":"success"}`.
5. Si BLE no confirma y marcaste la casilla experimental, prueba TNP `0x1400` **sólo texto**; nunca envía la variante con `0x01` y no reenvía si hay timeout.
6. Vuelve al WiFi de casa, espera hasta 22 s y busca la cámara por UDP 32108; actualiza la lista con IP/estado.

### 4.2 Despertar WiFi por Bluetooth BLE (recuperación)

Para cámaras que se quedaron **sólo con Bluetooth** (sin AP/WiFi):

1. Pulsa **Escanear cámaras BLE** (servicio `0000a201`). Aparecerán las `CAM_…` con su MAC y RSSI.
2. Selecciona la cámara.
3. Con el mismo SSID/contraseña de casa arriba, pulsa **Activar WiFi de la cámara**.
4. La app valida el router, conecta GATT, envía `getInfo` y el JSON de WiFi; la cámara vuelve a WiFi y se guarda en la lista.

El perfil BLE es el de la app oficial: anuncio `0000a201-0000-1000-8000-00805f9b34fb`; servicio `0000AE00-…`; escritura `0000AE01-…`; notificación `0000AE02-…`; CCCD `2902`.

---

## 5. Pestaña API

- URL base `http://<IP-del-móvil>:8080`, API key de 128 bits (mostrar/copiar/regenerar) o **API key personalizada** (mín. 16 caracteres ASCII).
- Autenticación: `X-API-Key: <clave>` o `Authorization: Bearer <clave>`; `/api/v1/health` es público.
- **Vídeo bajo demanda:** `/snapshot.jpg` y `/stream.mjpg` adquieren un token temporal, inician el stream si estaba parado y lo liberan al terminar; el visor usa otro token. Sin visor ni cliente API no hay tráfico de vídeo.
- Diagnóstico con pasos, claves probadas (enmascaradas), botón de prueba TCP/UDP/FTP/TCP6000 y registro.

### Endpoints

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/v1/health` | Público: servicio, versión, conectado |
| GET | `/api/v1/status` | Estado, vídeo bajo demanda, red, API |
| GET | `/api/v1/camera` | Cámara activa |
| GET | `/api/v1/cameras` | Cámaras vinculadas |
| GET | `/api/v1/diagnostics` | Pasos, claves, FTP, BLE/TCP6000, provisión |
| POST | `/api/v1/scan` | Escanea cámaras PPPP en la WiFi actual |
| GET | `/api/v1/snapshot.jpg` | JPEG (activa vídeo bajo demanda) |
| GET | `/api/v1/stream.mjpg?fps=1` | MJPEG 1–4 fps (mantiene vídeo mientras el cliente esté conectado) |
| GET | `/api/v1/logs?limit=80` | Registro |
| POST | `/api/v1/ptz` | `{"direction":"up|down|left|right|stop","duration_ms":250}` |
| POST | `/api/v1/ptz/start` | Movimiento continuo: `{"direction":"up|…|left_up|right_down|…"}` |
| POST | `/api/v1/ptz/stop` | Parada |
| POST | `/api/v1/light` | `{"mode":"ir|color|auto"}` |
| POST | `/api/v1/led` | `{"on":true}` |
| POST | `/api/v1/rotation` | `{"enabled":true}` |
| POST | `/api/v1/tracking` | `{"enabled":true}` |
| POST | `/api/v1/resolution` | `{"mode":"hd|sd|auto"}` |
| POST | `/api/v1/reboot` | Reinicia cámara |
| POST | `/api/v1/reconnect` | Reconexión local |

Ejemplos:

```bash
IP=192.168.10.20
KEY=tu_api_key
curl -s http://$IP:8080/api/v1/health
curl -s -H "X-API-Key: $KEY" http://$IP:8080/api/v1/status
curl -s -H "X-API-Key: $KEY" http://$IP:8080/api/v1/cameras
curl -s -H "Authorization: Bearer $KEY" -o foto.jpg http://$IP:8080/api/v1/snapshot.jpg
curl -s -X POST -H "X-API-Key: $KEY" -H "Content-Type: application/json" -d '{"direction":"left"}' http://$IP:8080/api/v1/ptz/start
curl -s -X POST -H "X-API-Key: $KEY" http://$IP:8080/api/v1/ptz/stop
```

Cliente Python incluido: `api-cliente-ejemplo.py` (`CAMARAFULL_API_KEY=... python3 api-cliente-ejemplo.py status`).

---

## 6. Limitaciones y seguridad

- No se pudo probar contra la cámara física ni el P10 reales; 21 pruebas automáticas cubren protocolo, transporte PPPP, API, Activity API 24, fusión de vídeo y licencia.
- El puente BLE depende de que la cámara anuncio el servicio `0000a201` y acepte el JSON oficial; si el firmware está dañado, usa la recuperación BLE.
- La clave de cámara stock puede rotar si la cámara está en la nube; se relee por FTP o se escribe en “Clave P2P manual”.
- No hay audio en tiempo real/talkback ni grabación MP4/microSD; sí JPEG y MJPEG.
- API HTTP en claro sólo para LAN; para acceso remoto hace falta VPN/relé. La API key se guarda localmente y no se registra.
- La licencia es offline y se guarda como hash; no protege el APK frente a ingeniería inversa, sólo evita el uso casual por terceros.
- La keystore de firma no se publica en el repositorio.

---

## 7. Compilación y estructura

Requisitos: JDK 17, Android SDK Platform 34, Build-Tools 34.0.0, Gradle 8.7.

```bash
cd camarafull-android
export JAVA_HOME=/ruta/jdk17
export ANDROID_HOME=/ruta/android-sdk
./build-apk.sh    # pruebas + APK principal y compat firmados v1+v2
```

Genera `CamaraFull-2.0.0.apk` y `CamaraFull-2.0.0-compat-api23.apk` en la carpeta padre. La keystore se pasa con `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.

**Pruebas: 21 en verde** (`ProtocolTest` 9, `PpppTransportTest` 6, `LocalApiServerTest` 1, `ActivitySmokeTest` 1, `EngineIntegrationTest` 3, `LicenseTest` 1).

Estructura principal (`app/src/main/java/com/mym/control/`): `Engine.kt`, `TnpCore.kt`, `PpppTransport.kt`, `BleProvisioner.kt`, `KeyRecovery.kt`, `Port6000.kt`, `WifiAssistant.kt`, `WifiModern.kt`, `CameraStore.kt`, `VideoDecoder.kt`, `ViewerControls.kt`, `LocalApiServer.kt`, `LicenseManager.kt`, `MainActivity.kt`, `LocalService.kt`, `Ui.kt`.

Referencias públicas: `mmethodz/YI-Cam`, `devbis/aiopppp`, `inartin/365cam-stream`, `palant.info` (PPPP), `lr-m/Yihaw`, `bonuxq/YiClean`, `Paul771/YiCamAlt`, `frankzhangshcn/p2p_tnp` y el APK oficial `com.yunyi.smartcamera` (perfil BLE AE00/AE01/AE02 y JSON WiFi).
