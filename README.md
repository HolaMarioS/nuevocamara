# CamaraFull 2.1.10 · nuevocamara

Repositorio nuevo de **CamaraFull** (MyM · control local de cámaras YI IoT por PPPP/TNP).

**© 2026 Mario Lopez Valdes · Teléfono: 52586138 · Todos los derechos reservados.**
Ver [LICENSE.txt](LICENSE.txt). El aviso también aparece dentro de la app en la pestaña API,
apartado **"Acerca de / Derechos de autor"**.

La versión **2.1.10** está construida sobre la app moderna **2.1.2** (misma interfaz, icono, audio,
detección de movimiento, permisos Android 14 y puente WiFi/BLE). Añade:

- **Vídeo por cualquier canal:** el transporte acepta canales DRW 0..255 y ya no filtra el vídeo a
  los canales 2..7. El keyframe se detecta por canal/flag, `flags & 1` y contenido NAL con prueba
  AES, así que el decodificador arranca con el primer keyframe válido venga del canal que venga.
- **Canal guardado por cámara:** al detectar un keyframe se guarda su canal por cámara en los
  ajustes de la app; al reconectar se carga y, si el keyframe llega por otro canal, se actualiza.
- **Watchdog:** si llegan fotogramas y no hay imagen durante 3,5 s reenvía `0x2345` y reintenta el
  decodificador; tras 3 intentos reconecta el stream.
- **Vídeo siempre activo** y **API local intacta**.
- **Derechos de autor** en la pestaña API y en `LICENSE.txt`.
- **Cierre inesperado corregido:** en `Tnp.parseVideoFrame` el registro de la clave se
  sobrescribía con el booleano H.265 antes de usarlo como `String`; se recarga desde el parámetro y
  el código nuevo queda envuelto en `try/catch` para que no pueda tumbar la app.
- **Licencia sin cambios:** administrador `Mario_Ingeniero`, mismo hash SHA-256 con sal; la
  contraseña privada no está escrita en el repositorio.

---

## 1. Descargas

- **Repositorio:** https://github.com/HolaMarioS/nuevocamara
- **Release 2.1.10:** https://github.com/HolaMarioS/nuevocamara/releases/tag/v2.1.10

| Archivo | Qué es | Enlace directo |
|---|---|---|
| `CamaraFull-2.1.10-android14-api34.apk` | **APK principal moderno** (targetSdk 34, minSdk 23). Android 7+ y Android 14. Vídeo corregido e Informe completo. | [Descargar APK Android 14 / 7+](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.10/CamaraFull-2.1.10-android14-api34.apk) |
| `CamaraFull-2.1.10-android6-api23.apk` | **APK compatibilidad Android 6** (targetSdk 23, minSdk 23). Firma v1 solo, máxima compatibilidad API 23. | [Descargar APK Android 6](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.10/CamaraFull-2.1.10-android6-api23.apk) |
| `Instalador-Android14.zip` | Instalador Android 14: APK 2.1.10 + scripts ADB + instrucciones + guía HTML | [Descargar instalador Android 14](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.10/Instalador-Android14.zip) |
| `SHA256SUMS.txt` | Sumas de verificación | [Ver SHA-256](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.10/SHA256SUMS.txt) |

Versiones anteriores, conservadas como referencia:

| Archivo | Qué es | Enlace directo |
|---|---|---|
| `CamaraFull-2.1.6-android14-api34.apk` | 2.1.6 anterior (se cerraba al abrir) | [Descargar 2.1.6 Android 14](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.6/CamaraFull-2.1.6-android14-api34.apk) |
| `CamaraFull-2.1.5-android14-api34.apk` | 2.1.5 anterior (keyframe canal 3) | [Descargar 2.1.5 Android 14](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.5/CamaraFull-2.1.5-android14-api34.apk) |
| `CamaraFull-2.1.4-android14-api34.apk` | 2.1.4 anterior | [Descargar 2.1.4 Android 14](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.4/CamaraFull-2.1.4-android14-api34.apk) |
| `CamaraFull-2.1.2-android14-api34.apk` | 2.1.2 original moderno, sin corregir | [Descargar 2.1.2 original Android 14](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.2/CamaraFull-2.1.2-android14-api34.apk) |
| `CamaraFull-2.1.2-android6-api23.apk` | 2.1.2 original Android 6, sin corregir | [Descargar 2.1.2 original Android 6](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.2/CamaraFull-2.1.2-android6-api23.apk) |

---

## 2. Qué se corrigió en la 2.1.10

La 2.1.9 corrigió el vídeo y añadió el botón "Informe completo", pero su APK Android 6 se quedaba
en el instalador. Se comparó con la 2.1.8 que sí instaló: mismas 31 entradas, `resources.arsc`
idéntico byte a byte, mismos recursos, manifiesto igual salvo versión y misma firma v1; solo
cambiaban `classes.dex` y los archivos de firma. El cuelgue es del instalador EMUI. La 2.1.10 se
reconstruyó partiendo del APK 2.1.8 Android 6 y aplicando solo el smali de la 2.1.9, sin añadir
recursos, strings ni layouts. Se mantienen las correcciones de la 2.1.9:

La prueba de la 2.1.8 mostró el primer fotograma como `canal 3 · keyframe=true` con cabecera
`0000000121e000223fff5955` (`0x21` es un NAL tipo 1, un P-frame, no un IDR). Además el canal
guardado saltaba entre 2 y 3 y el visor marcaba 0 fps / 0 kbps. Se localizaron dos condiciones
invertidas en el smali:

- **`Tnp.parseVideoFrame`:** la comprobación de `flags & 1` entraba en `proto_key` cuando el bit
  era 0, marcando como keyframe cualquier frame del canal 3; además `isCleanNonKeyNal` tenía ramas
  invertidas. Ahora solo entra con `flags & 1 == 1` y el helper reconoce correctamente los
  P-frames limpios.
- **Watchdog de `Engine`:** el contador usaba la comparación invertida y reconectaba en el primer
  fallo en lugar de lanzar el kick `0x2345` hasta 3 intentos. Ahora a los 3,5 s sin imagen lanza
  `0x2345` y reintenta, y solo tras 3 intentos reconecta.

El keyframe sigue siendo combinado: canal/flag de la 1.1.0, `flags & 1` y contenido NAL (H.264
5/7/8; H.265 19/20/32/33/34) con prueba AES y validación de NAL. Se mantiene el decodificador
esperando un keyframe real, los canales DRW 0..255, el canal guardado por cámara, el vídeo siempre
activo, la API local, la licencia y los derechos de autor.

### Novedad: botón "Informe completo"

En la pestaña **API**, dentro de **Diagnóstico y registro**, hay un botón **"Informe completo"**.
Genera `informe-camarafull-<timestamp>.txt` en `Android/data/com.mym.control/files/Download/`,
abre el selector de Android para compartirlo y muestra la ruta guardada. Incluye versión y
versionCode, modelo/API del móvil, diagnóstico y pasos de conexión, estado del motor en JSON,
canal guardado, endpoints y las últimas 300 líneas del registro local (canal, flags, keyframe,
cabeceras, "Decodificador listo…", errores de MediaCodec). Todo va en `try/catch` para no cerrar la
app si fallara. Está disponible siempre en la pestaña API, también después de "Probar diagnóstico
de red" o del escaneo de cámaras.

Detalle técnico: [docs/PARCHE-APK-2.1.10.md](docs/PARCHE-APK-2.1.10.md).

---

## 3. Instalación

### Si el instalador de Android se queda colgado en el "robotito"

El APK 2.1.5 se comparó con el 2.1.4 (que instaló bien): mismo empaquetado, `zipalign`, firma
v1+v2+v3 y entradas; el APK estaba correcto. El cuelgue es del instalador del sistema (EMUI). Si
vuelve a pasar con la 2.1.6:

1. Reinicia el teléfono y libera espacio antes de instalar.
2. Desactiva temporalmente **Verificar aplicaciones** / Play Protect y reintenta.
3. Instala por **ADB**, que evita el instalador EMUI:
   ```bash
   adb install -r CamaraFull-2.1.10-android14-api34.apk
   ```
4. Si sigue fallando: borra los APK antiguos de la carpeta **Descargas** (el instalador EMUI a
   veces se confunde con versiones anteriores), reinicia y vuelve a intentarlo.
5. Si aún se queda: `adb uninstall com.mym.control` (borra licencia y ajustes) e instala de nuevo.
6. La variante **Android 6 (`android6-api23`)** de la 2.1.10 está firmada solo con v1 (la firma más
   compatible con Android 6); la de Android 14 mantiene v1+v2+v3.

### Android 7+ y Android 14

Usa `CamaraFull-2.1.10-android14-api34.apk` (minSdk 23, targetSdk 34).

1. Descarga el APK con el enlace de arriba o cópialo al teléfono.
2. Activa **Ajustes → Seguridad → Instalar apps desconocidas** para el navegador o el explorador
   de archivos.
3. Abre el APK y pulsa **Instalar**. Si Play Protect avisa, elige **Instalar de todos modos**.
4. Si vienes de **2.1.3 a 2.1.9**, la firma es la misma y se instala encima actualizando (no hace
   falta desinstalar). Si vienes de la **2.1.2** o anterior, desinstala antes.
5. Si el instalador se queda en "Instalando…", usa ADB:
   ```bash
   adb install -r CamaraFull-2.1.10-android14-api34.apk
   ```

### Android 6 (API 23)

Usa `CamaraFull-2.1.10-android6-api23.apk` (minSdk 23, targetSdk 23), el mismo método de
compatibilidad que la 2.1.2:

1. Activa **Fuentes desconocidas** para el navegador o el explorador de archivos.
2. Abre el APK y pulsa **Instalar**.
3. Si falla el instalador del fabricante, instala por ADB:
   ```bash
   adb install -r CamaraFull-2.1.10-android6-api23.apk
   ```

### Android 14: instalador incluido

Incluye `Instalador-Android14.zip` (APK 2.1.6 + scripts ADB + instrucciones + guía HTML).

**Opción A, sin PC:**

1. Abre en el móvil el enlace del APK: https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.10/CamaraFull-2.1.10-android14-api34.apk
2. Permite **Instalar apps desconocidas** para el navegador o "Archivos".
3. Abre el APK y pulsa **Instalar**. Si Play Protect avisa, elige **Instalar de todos modos**.

**Opción B, con PC y ADB:**

1. Activa **Opciones de desarrollador → Depuración USB** (Ajustes → Información del teléfono →
   pulsa 7 veces en "Número de compilación").
2. Conecta el móvil, acepta el permiso de depuración y ejecuta:
   ```bash
   cd instalador
   ./instalar-android14.sh
   ```
   En Windows: doble clic en `instalar-android14.bat`.

Guía completa: [INSTALADOR-ANDROID14.md](INSTALADOR-ANDROID14.md) y
`instalador/INSTALADOR-ANDROID14.html`.

---

## 4. Firma

- La **2.1.2 y anteriores** estaban firmadas con el certificado antiguo **YI Local**
  (`SHA-256 E9:FB:1B:FC:37:F2:D6:6A:C1:8B:09:51:7D:A3:87:AB:5D:14:58:44:50:1D:F9:CF:BF:59:CC:2D:45:93:B0:23`).
- Las versiones **2.1.3 a 2.1.10** comparten la keystore nueva, certificado **CN=CamaraFull, O=MyM, C=US**
  (`SHA-256 F0:D5:07:A4:63:25:F4:31:12:81:F9:9D:28:D3:BA:CF:A5:C3:E7:32:FD:BD:47:43:89:A6:B1:9A:0B:FA:F2:C5`).
- La **2.1.10 se instala como actualización sobre cualquier 2.1.3 a 2.1.9 sin desinstalar**. Si
  vienes de la 2.1.2 o de una versión anterior, hay que desinstalar primero.
- **Aviso:** desinstalar borra la licencia activada y los ajustes guardados. Tendrás que volver a
  introducir el usuario `Mario_Ingeniero` y la contraseña privada del propietario.

```bash
# Desde 2.1.3 a 2.1.9 (misma firma): actualizar directamente
adb install -r CamaraFull-2.1.10-android14-api34.apk
# Desde 2.1.2 o anterior (firma distinta): desinstalar y luego instalar
adb uninstall com.mym.control
adb install CamaraFull-2.1.10-android14-api34.apk
```

---

## 5. Licencia de administrador

- Se mantiene el sistema offline de un único administrador: usuario **Mario_Ingeniero** y la
  contraseña privada del propietario.
- En el APK solo se guarda el hash SHA-256 con sal (`CamaraFull-MyM-License-2026|usuario|contraseña`);
  el hash embebido no se ha modificado y la contraseña en claro no aparece en el repositorio,
  README, APK ni informes.
- Una vez activada en el teléfono, la app no vuelve a pedirla. Desinstalar la app borra esa
  activación y hay que volver a introducirla.

---

## 6. Detalles técnicos y verificación

- Base: APK `CamaraFull-2.1.2-android6-api23.apk` y `CamaraFull-2.1.2-android14-api34.apk` del
  repositorio moderno `marioyinet8-crypto/YCamara` (los dos comparten el mismo `classes.dex`).
- Parche smali acumulado: `localVideoAlwaysOn` (2.1.3), espera de keyframe en `VideoDecoder`
  (2.1.4), keyframe combinado + `isCleanNonKeyNal` + watchdog (2.1.5), canales 0..255 en
  `PpppTransport`, canal guardado por cámara en `Engine` y apartado de derechos de autor en
  `MainActivity` (2.1.6).
- Recompilado con apktool 2.9.3, alineado y firmado v1+v2 (Android 6) y v1+v2+v3 (Android 14).
- Verificaciones: `versionName 2.1.10`, `versionCode 230`, `minSdk 23`, `targetSdk 23` / `34`;
  recursos e iconos idénticos byte a byte a la 2.1.2; permisos idénticos; hash de licencia y usuario
  presentes; APK descompilado de nuevo para confirmar los cambios smali; `dexdump` correcto.
- **No se ha podido probar** con cámara física ni en un móvil Android real en este entorno (no hay
  emulador con aceleración disponible). La prueba definitiva es instalar la 2.1.10 en el teléfono.
  No hay que configurar nada nuevo: si vienes de la 2.1.3/2.1.4/2.1.5/2.1.6 solo hay que instalar
  encima y abrir el visor.

### Si aun así la app se cerrara: capturar el error con logcat

No hace falta ser técnico; desde un PC con ADB:

```bash
adb logcat -c
# abre CamaraFull en el teléfono y reproduce el cierre
adb logcat -d | grep -E "AndroidRuntime|FATAL EXCEPTION|com.mym.control" > logcat-camarafull.txt
```

Envía ese archivo `logcat-camarafull.txt` para localizar la línea exacta del fallo.

Datos del log útiles para futuras revisiones (cámara del usuario): Android API 24 (Huawei
WAS-LX1A), cámara `192.168.1.103:21010`, firmware `6.0.24.10_202607130958`, TNP v2, vídeo
`1280x720 H.264`, primer fotograma por **canal 3** con `flags=0` y `keyframe=false`.

---

## 7. Estructura del repositorio

```
README.md                              esta guía
LICENSE.txt                            derechos de autor (Mario Lopez Valdes)
INSTALADOR-ANDROID14.md                instrucciones detalladas para Android 14
apk/                                   APK 2.1.10, 2.1.9, 2.1.8 y 2.1.2 originales
instalador/                            scripts, guía HTML y LEEME del instalador Android 14
docs/PARCHE-APK-2.1.10.md              base 2.1.8 + smali 2.1.9 (instalador Android 6)
docs/PARCHE-APK-2.1.9.md               keyframe corregido e Informe completo
docs/PARCHE-APK-2.1.8.md               empaquetado Android 6 (firma v1 solo)
docs/PARCHE-APK-2.1.7.md               corrección del cierre inesperado (crash)
docs/PARCHE-APK-2.1.6.md               canales 0..255, canal guardado y copyright
docs/PARCHE-APK-2.1.5.md               keyframe canal 3 y watchdog
docs/PARCHE-APK-2.1.4.md               port de la ruta de vídeo de la 1.1.0
docs/PARCHE-APK-2.1.3.md               parche de vídeo siempre activo
docs/parche-2.1.2-a-2.1.10.smali.patch diff acumulado de los smali modificados
SHA256SUMS.txt                         sumas de verificación
```

---

## 8. Seguridad

El token de GitHub usado para publicar **no está guardado en ningún archivo del repositorio**.
Conviene **revocarlo** en GitHub (Settings → Developer settings → Personal access tokens) después
de usarlo.
