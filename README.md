# CamaraFull 2.1.4 · nuevocamara

Repositorio nuevo de **CamaraFull** (MyM · control local de cámaras YI IoT por PPPP/TNP).

La versión **2.1.4** está construida sobre la app moderna **2.1.2** (misma interfaz, icono, audio,
detección de movimiento, permisos Android 14 y puente WiFi/BLE) y corrige el vídeo en negro
portando la ruta de vídeo que sí funciona de la **1.1.0**: keyframe por canal/flag, desencriptado
del I-frame y espera de keyframe en el decodificador. Mantiene además el **vídeo siempre activo**
de la 2.1.3.

> **Historial:** la 2.1.3 ya hacía que el stream no se pausara, pero en el teléfono el visor seguía
> en `dec=0` porque la 2.1.2 había cambiado la detección de keyframe y el decodificador. La 2.1.4
> recupera la lógica de vídeo de la 1.1.0 que el usuario confirma que muestra imagen.

---

## 1. Descargas

- **Repositorio:** https://github.com/HolaMarioS/nuevocamara
- **Release 2.1.4:** https://github.com/HolaMarioS/nuevocamara/releases/tag/v2.1.4

| Archivo | Qué es | Enlace directo |
|---|---|---|
| `CamaraFull-2.1.4-android14-api34.apk` | **APK principal moderno** (targetSdk 34, minSdk 23). Para Android 7+ y Android 14. **Vídeo corregido.** | [Descargar APK Android 14 / 7+](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.4/CamaraFull-2.1.4-android14-api34.apk) |
| `CamaraFull-2.1.4-android6-api23.apk` | **APK compatibilidad Android 6** (targetSdk 23, minSdk 23), mismo método que la 2.1.2. **Vídeo corregido.** | [Descargar APK Android 6](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.4/CamaraFull-2.1.4-android6-api23.apk) |
| `Instalador-Android14.zip` | Instalador para Android 14: APK 2.1.4 + scripts ADB + instrucciones + guía HTML | [Descargar instalador Android 14](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.4/Instalador-Android14.zip) |
| `SHA256SUMS.txt` | Sumas de verificación de los archivos | [Ver SHA-256](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.4/SHA256SUMS.txt) |

Versiones anteriores, conservadas como referencia:

| Archivo | Qué es | Enlace directo |
|---|---|---|
| `CamaraFull-2.1.3-android14-api34.apk` | 2.1.3 anterior (vídeo siempre activo, pero seguía en negro en el teléfono) | [Descargar 2.1.3 Android 14](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.3/CamaraFull-2.1.3-android14-api34.apk) |
| `CamaraFull-2.1.3-android6-api23.apk` | 2.1.3 anterior Android 6 | [Descargar 2.1.3 Android 6](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.3/CamaraFull-2.1.3-android6-api23.apk) |
| `CamaraFull-2.1.2-android14-api34.apk` | 2.1.2 original moderno, sin corregir | [Descargar 2.1.2 original Android 14](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.2/CamaraFull-2.1.2-android14-api34.apk) |
| `CamaraFull-2.1.2-android6-api23.apk` | 2.1.2 original Android 6, sin corregir | [Descargar 2.1.2 original Android 6](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.2/CamaraFull-2.1.2-android6-api23.apk) |

---

## 2. Qué se corrigió en la 2.1.4

En la 2.1.2/2.1.3 el visor recibía fotogramas pero se quedaba en negro (`dec=0`). La 2.1.3 ya
evitó que se detuviera el stream, pero la imagen no aparecía. Comparando con la 1.1.0 (que sí
muestra vídeo):

- La **1.1.0** marca keyframe por canal/flag de protocolo (`channel 2/4` o `6/7` con flag),
  desencripta esos I-frames y el decodificador **espera al keyframe** antes de alimentar el códec.
- La **2.1.2** había sustituido esa regla por detección de keyframe solo por contenido y el
  decodificador dejó de esperar keyframe, alimentando P-frames y frames no desencriptados.

La 2.1.4 restaura la lógica de la 1.1.0:

- **Keyframe por canal/flag** y desencriptado del I-frame en `Tnp.parseVideoFrame` (método de la
  1.1.0).
- **Espera de keyframe** en `VideoDecoder`: descarta frames sin keyframe hasta que llega uno,
  manteniendo la caché CSD, el reintento con/sin CSD y el watchdog de la 2.1.2.
- **Vídeo siempre activo** de la 2.1.3 (no se para por "sin visor ni cliente API").
- **API local intacta** (`/api/v1/snapshot.jpg`, `/api/v1/stream.mjpg`, PTZ, luz, resolución,
  audio y resto de endpoints), con su modo de demanda separado para la futura app.
- **Nada más cambia:** icono, interfaz, audio AAC/G.711, detección de movimiento, permisos
  Android 14, puente WiFi/BLE y licencia son idénticos a la 2.1.2 (recursos byte a byte iguales).
- **Licencia sin cambios:** mismo hash SHA-256 con sal y administrador `Mario_Ingeniero`; la
  contraseña privada no está escrita en ningún archivo del repositorio.

Detalle técnico: [docs/PARCHE-APK-2.1.4.md](docs/PARCHE-APK-2.1.4.md).

---

## 3. Instalación

### Android 7+ y Android 14

Usa `CamaraFull-2.1.4-android14-api34.apk` (minSdk 23, targetSdk 34).

1. Descarga el APK con el enlace de arriba o cópialo al teléfono.
2. Activa **Ajustes → Seguridad → Instalar apps desconocidas** para el navegador o el explorador
   de archivos.
3. Abre el APK y pulsa **Instalar**. Si Play Protect avisa, elige **Instalar de todos modos**.
4. Si vienes de la 2.1.3, la firma es la misma y se instala encima actualizando (no hace falta
   desinstalar). Si vienes de la 2.1.2 o anterior, desinstala antes (la firma cambió).
5. Si el instalador del fabricante se queda en "Instalando…", usa ADB:
   ```bash
   adb install -r CamaraFull-2.1.4-android14-api34.apk
   ```

### Android 6 (API 23)

Usa `CamaraFull-2.1.4-android6-api23.apk` (minSdk 23, targetSdk 23), el mismo método de
compatibilidad que la 2.1.2:

1. Activa **Fuentes desconocidas** para el navegador o el explorador de archivos.
2. Abre el APK y pulsa **Instalar**.
3. Si falla el instalador del fabricante, instala por ADB:
   ```bash
   adb install -r CamaraFull-2.1.4-android6-api23.apk
   ```

### Android 14: instalador incluido

Incluye `Instalador-Android14.zip` (APK 2.1.4 + scripts ADB + instrucciones + guía HTML).

**Opción A, sin PC:**

1. Abre en el móvil el enlace del APK: https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.4/CamaraFull-2.1.4-android14-api34.apk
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
- La **2.1.3 y la 2.1.4** usan la misma keystore nueva, certificado **CN=CamaraFull, O=MyM, C=US**
  (`SHA-256 F0:D5:07:A4:63:25:F4:31:12:81:F9:9D:28:D3:BA:CF:A5:C3:E7:32:FD:BD:47:43:89:A6:B1:9A:0B:FA:F2:C5`).
- Por eso la **2.1.4 se instala como actualización sobre la 2.1.3 sin desinstalar**. Si vienes de
  la 2.1.2 o de una versión más antigua, hay que **desinstalar primero CamaraFull** y después
  instalar la 2.1.4.
- **Aviso:** desinstalar borra la licencia activada y los ajustes guardados. Tendrás que volver a
  introducir el usuario `Mario_Ingeniero` y la contraseña privada del propietario.

```bash
# Desde 2.1.3 (misma firma): actualizar directamente
adb install -r CamaraFull-2.1.4-android14-api34.apk
# Desde 2.1.2 o anterior (firma distinta): desinstalar y luego instalar
adb uninstall com.mym.control
adb install CamaraFull-2.1.4-android14-api34.apk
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
- Parche smali: `localVideoAlwaysOn = true` (2.1.3) + `Tnp.parseVideoFrame` de la 1.1.0 (keyframe
  por canal/flag y desencriptado del I-frame) + espera de keyframe en `VideoDecoder` (2.1.4).
- Recompilado con apktool 2.9.3, alineado y firmado v1+v2 (Android 6) y v1+v2+v3 (Android 14).
- Verificaciones: `versionName 2.1.4`, `versionCode 224`, `minSdk 23`, `targetSdk 23` / `34`;
  recursos e iconos idénticos byte a byte a la 2.1.2; permisos idénticos; hash de licencia y usuario
  presentes; APK descompilado de nuevo para confirmar los tres cambios smali.
- **No se ha podido probar** con cámara física ni en un móvil Android real en este entorno (no hay
  emulador con aceleración disponible). La prueba definitiva es instalar la 2.1.4 en el teléfono
  con la cámara.

---

## 7. Estructura del repositorio

```
README.md                              esta guía
INSTALADOR-ANDROID14.md                instrucciones detalladas para Android 14
apk/                                   APK 2.1.4, 2.1.3 y 2.1.2 originales
instalador/                            scripts, guía HTML y LEEME del instalador Android 14
docs/PARCHE-APK-2.1.4.md               qué se portó de la 1.1.0 y verificación
docs/PARCHE-APK-2.1.3.md               parche anterior de vídeo siempre activo
docs/parche-2.1.2-a-2.1.4.smali.patch  diff de Engine, VideoDecoder y Tnp
docs/parche-Engine-2.1.2-a-2.1.3.smali.patch  diff del parche 2.1.3
SHA256SUMS.txt                         sumas de verificación
```

---

## 8. Seguridad

El token de GitHub usado para publicar **no está guardado en ningún archivo del repositorio**.
Conviene **revocarlo** en GitHub (Settings → Developer settings → Personal access tokens) después
de usarlo.
