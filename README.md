# CamaraFull 2.1.3 · nuevocamara

Repositorio nuevo de **CamaraFull** (MyM · control local de cámaras YI IoT por PPPP/TNP).

La versión **2.1.3** está construida directamente sobre la app moderna **2.1.2** (misma interfaz,
icono, audio, detección de movimiento, permisos Android 14 y puente WiFi/BLE) corrigiendo solo el
fallo del vídeo: la app local mantiene ahora el vídeo **siempre activo** mientras la cámara esté
conectada, y el ahorro de datos por demanda queda separado solo para la futura app que use la API
local. La API local sigue funcionando.

> **Cómo se hizo:** no existe código fuente de la 2.1.x (solo se recibieron los APK). La corrección
> se aplicó directamente sobre los APK 2.1.2 parcheando su código (`Engine.smali`), manteniendo
> intactos todos los recursos, iconos, interfaz, permisos y licencia. No se publica ninguna
> compilación basada en la fuente antigua 2.0.0.

---

## 1. Descargas

- **Repositorio:** https://github.com/HolaMarioS/nuevocamara
- **Release 2.1.3:** https://github.com/HolaMarioS/nuevocamara/releases/tag/v2.1.3

| Archivo | Qué es | Enlace directo |
|---|---|---|
| `CamaraFull-2.1.3-android14-api34.apk` | **APK principal moderno** (targetSdk 34, minSdk 23). Para Android 7+ y Android 14. **Vídeo corregido.** | [Descargar APK Android 14 / 7+](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.3/CamaraFull-2.1.3-android14-api34.apk) |
| `CamaraFull-2.1.3-android6-api23.apk` | **APK compatibilidad Android 6** (targetSdk 23, minSdk 23), mismo método que la 2.1.2. **Vídeo corregido.** | [Descargar APK Android 6](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.3/CamaraFull-2.1.3-android6-api23.apk) |
| `Instalador-Android14.zip` | Instalador para Android 14: APK 2.1.3 + scripts ADB + instrucciones + guía HTML | [Descargar instalador Android 14](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.3/Instalador-Android14.zip) |
| `SHA256SUMS.txt` | Sumas de verificación de los archivos | [Ver SHA-256](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.3/SHA256SUMS.txt) |

APK 2.1.2 originales, conservados solo como referencia (SIN corregir):

| Archivo | Qué es | Enlace directo |
|---|---|---|
| `CamaraFull-2.1.2-android14-api34.apk` | 2.1.2 original moderno, sin corregir | [Descargar 2.1.2 original Android 14](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.2/CamaraFull-2.1.2-android14-api34.apk) |
| `CamaraFull-2.1.2-android6-api23.apk` | 2.1.2 original compatibilidad Android 6, sin corregir | [Descargar 2.1.2 original Android 6](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.2/CamaraFull-2.1.2-android6-api23.apk) |

---

## 2. Qué se corrigió en la 2.1.3

En la 2.1.2 la cámara se conectaba y llegaban fotogramas, pero el vídeo se quedaba en negro:

```
15:15:05 [OMITIDO] Vídeo bajo demanda: Detenido: sin visor ni cliente API
15:15:05 Stream detenido para ahorrar datos: sin visor ni cliente API
15:15:05 [OK] Vídeo en directo: 1280x720 H.264 · canal 3 · keyframe=false
15:15:05 [WARN] Decodificador de vídeo: Sin imagen; reintentando
```

La causa era la lógica de **vídeo bajo demanda / ahorro de datos** pensada para la app futura de la
API: la app local solo pedía vídeo mientras la pestaña **Visor** estaba abierta, y al cambiar de
pestaña o pasar a segundo plano enviaba `0x02FF` y detenía el stream. Además, si el stream se
cortaba antes del primer I-frame, el decodificador se quedaba sin imagen.

Corrección aplicada en la 2.1.3:

- **App local: vídeo siempre activo.** Se inicia al conectar y no se detiene al cambiar de pestaña
  ni al pasar a segundo plano. La conexión es directa por WiFi local y no gasta datos móviles. Se
  añadió un interruptor interno `localVideoAlwaysOn = true` en `Engine` y se bloqueó la parada por
  "sin visor ni cliente API".
- **API local intacta y separada.** `/api/v1/snapshot.jpg`, `/api/v1/stream.mjpg`, PTZ, luz,
  resolución, audio y el resto de la API siguen funcionando. Los métodos de la API
  (`acquireVideoForApi` / `releaseVideoForApi`) y sus tokens se conservan; el ahorro de datos solo
  se aplicaría en un modo futuro de solo-API (`localVideoAlwaysOn = false`).
- **Keyframe / imagen.** La 2.1.2 ya trae la detección de keyframe por contenido y el reintento
  (`YiVideoKick`, petición `0x2345`) cuando el decodificador no avanza. Como el stream ya no se
  detiene, ese reintento sí puede pedir un I-frame y mostrar imagen.
- **Nada más cambia.** Icono, interfaz, audio AAC/G.711, detección de movimiento, permisos Android
  14, puente WiFi/BLE y licencia quedan exactamente iguales (los recursos son byte a byte idénticos
  a la 2.1.2).
- **Licencia sin cambios.** Mismo esquema de hash SHA-256 con sal y mismo administrador
  `Mario_Ingeniero`; la contraseña privada no está escrita en ningún archivo del repositorio.

Detalle técnico del parche: [docs/PARCHE-APK-2.1.3.md](docs/PARCHE-APK-2.1.3.md).

---

## 3. Instalación

### Android 7+ y Android 14

Usa `CamaraFull-2.1.3-android14-api34.apk` (minSdk 23, targetSdk 34).

1. Descarga el APK con el enlace de arriba o cópialo al teléfono.
2. Activa **Ajustes → Seguridad → Instalar apps desconocidas** para el navegador o el explorador
   de archivos.
3. Abre el APK y pulsa **Instalar**. Si Play Protect avisa, elige **Instalar de todos modos**.
4. Si el instalador del fabricante se queda en "Instalando…", usa ADB:
   ```bash
   adb install -r CamaraFull-2.1.3-android14-api34.apk
   ```
   También puedes usar `instalador/instalar-por-adb.sh` o `instalador/instalar-por-adb.bat`.

### Android 6 (API 23)

Usa `CamaraFull-2.1.3-android6-api23.apk` (minSdk 23, targetSdk 23), el mismo método de
compatibilidad que la 2.1.2:

1. Activa **Fuentes desconocidas** para el navegador o el explorador de archivos.
2. Abre el APK y pulsa **Instalar**.
3. Si falla el instalador del fabricante, instala por ADB:
   ```bash
   adb install -r CamaraFull-2.1.3-android6-api23.apk
   ```

### Android 14: instalador incluido

Incluye `Instalador-Android14.zip` (APK 2.1.3 + scripts ADB + instrucciones + guía HTML).

**Opción A, sin PC:**

1. Abre en el móvil el enlace del APK: https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.3/CamaraFull-2.1.3-android14-api34.apk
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

## 4. Firma: desinstala la versión anterior antes de instalar

- La **2.1.2** estaba firmada con el certificado antiguo **YI Local**
  (`SHA-256 E9:FB:1B:FC:37:F2:D6:6A:C1:8B:09:51:7D:A3:87:AB:5D:14:58:44:50:1D:F9:CF:BF:59:CC:2D:45:93:B0:23`).
- La **2.1.3** está firmada con una **keystore nueva**, certificado **CN=CamaraFull, O=MyM, C=US**
  (`SHA-256 F0:D5:07:A4:63:25:F4:31:12:81:F9:9D:28:D3:BA:CF:A5:C3:E7:32:FD:BD:47:43:89:A6:B1:9A:0B:FA:F2:C5`),
  porque la keystore original no estaba disponible.
- Como la firma cambia, Android **no permite actualizar encima**: hay que **desinstalar primero
  CamaraFull** y después instalar la 2.1.3.
- **Aviso:** desinstalar borra la licencia activada y los ajustes guardados. Tendrás que volver a
  introducir el usuario `Mario_Ingeniero` y la contraseña privada del propietario.

```bash
adb uninstall com.mym.control
adb install CamaraFull-2.1.3-android14-api34.apk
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
  repositorio moderno `marioyinet8-crypto/YCamara` (ambos comparten el mismo `classes.dex`).
- Parche smali: campo `localVideoAlwaysOn = true`, arranque automático del stream en `connectFlow`,
  bloqueo de la parada por inactividad en `schedulerTick`, `releaseVideo` sin programar parada y
  guarda en `stopVideoInternal`. La API y sus tokens no se tocan.
- Recompilado con apktool 2.9.3, alineado y firmado v1+v2 (Android 6) y v1+v2+v3 (Android 14).
- Verificaciones: `versionName 2.1.3`, `versionCode 223`, `minSdk 23`, `targetSdk 23` / `34`;
  recursos e iconos idénticos byte a byte a la 2.1.2; permisos idénticos; hash de licencia y usuario
  presentes; APK descompilado de nuevo para confirmar el parche.
- **No se ha podido probar** con cámara física ni en un móvil Android real en este entorno (no hay
  emulador con aceleración disponible). La prueba definitiva es instalar el APK en el teléfono con
  la cámara.

---

## 7. Estructura del repositorio

```
README.md                              esta guía
INSTALADOR-ANDROID14.md                instrucciones detalladas para Android 14
apk/                                   APK 2.1.3 (Android 14/7+ y Android 6) y 2.1.2 originales
instalador/                            scripts, guía HTML y LEEME del instalador Android 14
docs/PARCHE-APK-2.1.3.md               explicación técnica del parche smali
docs/parche-Engine-2.1.2-a-2.1.3.smali.patch  diff del único archivo smali modificado
SHA256SUMS.txt                         sumas de verificación
```

---

## 8. Seguridad

El token de GitHub usado para publicar **no está guardado en ningún archivo del repositorio**.
Conviene **revocarlo** en GitHub (Settings → Developer settings → Personal access tokens) después
de usarlo.
