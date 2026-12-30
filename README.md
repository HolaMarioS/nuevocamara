# CamaraFull 2.1.5 · nuevocamara

Repositorio nuevo de **CamaraFull** (MyM · control local de cámaras YI IoT por PPPP/TNP).

La versión **2.1.5** está construida sobre la app moderna **2.1.2** (misma interfaz, icono, audio,
detección de movimiento, permisos Android 14 y puente WiFi/BLE). Mantiene el vídeo siempre activo
de la 2.1.3 y la espera de keyframe de la 2.1.4, y añade **detección de keyframe combinada** para
la cámara que entrega vídeo por el **canal 3** (la 1.1.0 solo aceptaba canales 2/4/6/7). El log de
la prueba real mostraba `1280x720 H.264 · canal 3 · keyframe=false` y `Sin imagen; reintentando`.

> **Historial:** la 2.1.3 evitó que el stream se pausara; la 2.1.4 portó la ruta de la 1.1.0 pero
> esta cámara usa el canal 3, que la regla de la 1.1.0 no considera keyframe. La 2.1.5 combina
> canal/flag, `flags & 1` y contenido NAL (con prueba AES) y añade watchdog de reconexión.

---

## 1. Descargas

- **Repositorio:** https://github.com/HolaMarioS/nuevocamara
- **Release 2.1.5:** https://github.com/HolaMarioS/nuevocamara/releases/tag/v2.1.5

| Archivo | Qué es | Enlace directo |
|---|---|---|
| `CamaraFull-2.1.5-android14-api34.apk` | **APK principal moderno** (targetSdk 34, minSdk 23). Para Android 7+ y Android 14. **Corrección de keyframe canal 3.** | [Descargar APK Android 14 / 7+](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.5/CamaraFull-2.1.5-android14-api34.apk) |
| `CamaraFull-2.1.5-android6-api23.apk` | **APK compatibilidad Android 6** (targetSdk 23, minSdk 23), mismo método que la 2.1.2. | [Descargar APK Android 6](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.5/CamaraFull-2.1.5-android6-api23.apk) |
| `Instalador-Android14.zip` | Instalador para Android 14: APK 2.1.5 + scripts ADB + instrucciones + guía HTML | [Descargar instalador Android 14](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.5/Instalador-Android14.zip) |
| `SHA256SUMS.txt` | Sumas de verificación de los archivos | [Ver SHA-256](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.5/SHA256SUMS.txt) |

Versiones anteriores, conservadas como referencia:

| Archivo | Qué es | Enlace directo |
|---|---|---|
| `CamaraFull-2.1.4-android14-api34.apk` | 2.1.4 anterior (ruta 1.1.0; esta cámara seguía en negro por canal 3) | [Descargar 2.1.4 Android 14](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.4/CamaraFull-2.1.4-android14-api34.apk) |
| `CamaraFull-2.1.4-android6-api23.apk` | 2.1.4 anterior Android 6 | [Descargar 2.1.4 Android 6](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.4/CamaraFull-2.1.4-android6-api23.apk) |
| `CamaraFull-2.1.3-android14-api34.apk` | 2.1.3 anterior (vídeo siempre activo) | [Descargar 2.1.3 Android 14](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.3/CamaraFull-2.1.3-android14-api34.apk) |
| `CamaraFull-2.1.2-android14-api34.apk` | 2.1.2 original moderno, sin corregir | [Descargar 2.1.2 original Android 14](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.2/CamaraFull-2.1.2-android14-api34.apk) |
| `CamaraFull-2.1.2-android6-api23.apk` | 2.1.2 original Android 6, sin corregir | [Descargar 2.1.2 original Android 6](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.2/CamaraFull-2.1.2-android6-api23.apk) |

---

## 2. Qué se corrigió en la 2.1.5

Prueba real de la 2.1.4 (Huawei WAS-LX1A, Android API 24, cámara `192.168.1.103:21010`):

```
[OK] Vídeo en directo: 1280x720 H.264 · canal 3 · keyframe=false
[WARN] Decodificador de vídeo: Sin imagen; reintentando
```

La cámara entrega el vídeo por el **canal 3**. La regla de la 1.1.0 (y de la 2.1.4) solo marcaba
keyframe en `channel 2/4` o `6/7` con flag, así que el decodificador esperaba un keyframe que
nunca llegaba. La 2.1.2 había intentado detección solo por contenido, pero tampoco acertó y además
había quitado la espera de keyframe.

La 2.1.5 implementa detección robusta:

- **Keyframe combinado:** se acepta si (a) canal/flag de la 1.1.0 (`channel 2/4` o `6/7` con flag),
  (b) `flags & 1` en cualquier canal, o (c) por contenido el primer NAL es IDR/SPS/PPS
  (H.264 tipos 5, 7, 8; H.265 19, 20, 32, 33, 34).
- **Desencriptado AES del I-frame (bytes 4..35):** se prueba cuando el frame es keyframe por
  canal/flag o cuando no es un P-frame limpio; se acepta si el resultado es keyframe/NAL válido y
  los P-frames en claro quedan intactos. El campo `keyframe` del log refleja la detección nueva.
- **Decodificador:** sigue esperando un keyframe (`awaitingKey`) y después alimenta todos los
  frames; se conservan caché CSD, reintento con/sin CSD y watchdog de la 2.1.2.
- **Watchdog:** si llegan fotogramas pero no hay imagen durante **3,5 s**, reenvía `0x2345` y
  reintenta el decodificador; tras **3 intentos** sin imagen reconecta el stream
  (`reconnect()`) y vuelve a pedir keyframe.
- **Vídeo siempre activo** de la 2.1.3 y **API local intacta** (snapshot, stream.mjpg, PTZ, luz,
  resolución, audio…). La licencia mantiene el mismo hash SHA-256 con sal y el administrador
  `Mario_Ingeniero`; la contraseña privada no está escrita en ningún archivo.

Detalle técnico: [docs/PARCHE-APK-2.1.5.md](docs/PARCHE-APK-2.1.5.md).

---

## 3. Instalación

### Android 7+ y Android 14

Usa `CamaraFull-2.1.5-android14-api34.apk` (minSdk 23, targetSdk 34).

1. Descarga el APK con el enlace de arriba o cópialo al teléfono.
2. Activa **Ajustes → Seguridad → Instalar apps desconocidas** para el navegador o el explorador
   de archivos.
3. Abre el APK y pulsa **Instalar**. Si Play Protect avisa, elige **Instalar de todos modos**.
4. Si vienes de la **2.1.3 o 2.1.4**, la firma es la misma y se instala encima actualizando (no
   hace falta desinstalar). Si vienes de la **2.1.2** o anterior, desinstala antes.
5. Si el instalador del fabricante se queda en "Instalando…", usa ADB:
   ```bash
   adb install -r CamaraFull-2.1.5-android14-api34.apk
   ```

### Android 6 (API 23)

Usa `CamaraFull-2.1.5-android6-api23.apk` (minSdk 23, targetSdk 23), el mismo método de
compatibilidad que la 2.1.2:

1. Activa **Fuentes desconocidas** para el navegador o el explorador de archivos.
2. Abre el APK y pulsa **Instalar**.
3. Si falla el instalador del fabricante, instala por ADB:
   ```bash
   adb install -r CamaraFull-2.1.5-android6-api23.apk
   ```

### Android 14: instalador incluido

Incluye `Instalador-Android14.zip` (APK 2.1.5 + scripts ADB + instrucciones + guía HTML).

**Opción A, sin PC:**

1. Abre en el móvil el enlace del APK: https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.5/CamaraFull-2.1.5-android14-api34.apk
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
- La **2.1.3, 2.1.4 y 2.1.5** comparten la keystore nueva, certificado **CN=CamaraFull, O=MyM, C=US**
  (`SHA-256 F0:D5:07:A4:63:25:F4:31:12:81:F9:9D:28:D3:BA:CF:A5:C3:E7:32:FD:BD:47:43:89:A6:B1:9A:0B:FA:F2:C5`).
- La **2.1.5 se instala como actualización sobre la 2.1.4 o la 2.1.3 sin desinstalar**. Si vienes
  de la 2.1.2 o de una versión anterior, hay que desinstalar primero.
- **Aviso:** desinstalar borra la licencia activada y los ajustes guardados. Tendrás que volver a
  introducir el usuario `Mario_Ingeniero` y la contraseña privada del propietario.

```bash
# Desde 2.1.4 o 2.1.3 (misma firma): actualizar directamente
adb install -r CamaraFull-2.1.5-android14-api34.apk
# Desde 2.1.2 o anterior (firma distinta): desinstalar y luego instalar
adb uninstall com.mym.control
adb install CamaraFull-2.1.5-android14-api34.apk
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
- Parche smali: `localVideoAlwaysOn = true` (2.1.3), espera de keyframe en `VideoDecoder` (2.1.4),
  `Tnp.parseVideoFrame` combinado + `isCleanNonKeyNal` y watchdog con reconexión (2.1.5).
- Recompilado con apktool 2.9.3, alineado y firmado v1+v2 (Android 6) y v1+v2+v3 (Android 14).
- Verificaciones: `versionName 2.1.5`, `versionCode 225`, `minSdk 23`, `targetSdk 23` / `34`;
  recursos e iconos idénticos byte a byte a la 2.1.2; permisos idénticos; hash de licencia y usuario
  presentes; APK descompilado de nuevo para confirmar los cambios smali; `dexdump` correcto.
- **No se ha podido probar** con cámara física ni en un móvil Android real en este entorno (no hay
  emulador con aceleración disponible). La prueba definitiva es instalar la 2.1.5 en el teléfono
  con la cámara. No hay que configurar nada nuevo en la app: si vienes de la 2.1.4 solo hay que
  instalar encima y abrir el visor.

Datos del log útiles para futuras revisiones (cámara del usuario): Android API 24 (Huawei
WAS-LX1A), cámara `192.168.1.103:21010`, firmware `6.0.24.10_202607130958`, TNP v2, vídeo
`1280x720 H.264`, primer fotograma por **canal 3** con `flags=0` y `keyframe=false`.

---

## 7. Estructura del repositorio

```
README.md                              esta guía
INSTALADOR-ANDROID14.md                instrucciones detalladas para Android 14
apk/                                   APK 2.1.5, 2.1.4, 2.1.3 y 2.1.2 originales
instalador/                            scripts, guía HTML y LEEME del instalador Android 14
docs/PARCHE-APK-2.1.5.md               keyframe canal 3 y watchdog
docs/PARCHE-APK-2.1.4.md               port de la ruta de vídeo de la 1.1.0
docs/PARCHE-APK-2.1.3.md               parche de vídeo siempre activo
docs/parche-2.1.2-a-2.1.5.smali.patch  diff acumulado de Engine, VideoDecoder y Tnp
SHA256SUMS.txt                         sumas de verificación
```

---

## 8. Seguridad

El token de GitHub usado para publicar **no está guardado en ningún archivo del repositorio**.
Conviene **revocarlo** en GitHub (Settings → Developer settings → Personal access tokens) después
de usarlo.
