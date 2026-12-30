# CamaraFull 2.1.3 · nuevocamara

Repositorio nuevo de **CamaraFull** (MyM · control local de cámaras YI IoT por PPPP/TNP).

La versión **2.1.3** ya está publicada y corrige el fallo que dejaba el vídeo en negro/pausa.
La app local mantiene ahora el vídeo **siempre activo** mientras la cámara esté conectada, y el
ahorro de datos por demanda queda separado solo para la futura app que use la API local.

> **Base de esta 2.1.3:** está compilada sobre el código disponible (base **2.0.0**) con el parche
> de corrección de vídeo, porque el código fuente de la 2.1.x no estaba disponible. Conserva la
> interfaz de 4 pestañas, el puente WiFi/BLE, la licencia y la API local de la base, con el vídeo
> corregido. El APK **2.1.2 original** sigue disponible abajo solo como referencia, sin corregir.

---

## 1. Descargas

- **Repositorio:** https://github.com/HolaMarioS/nuevocamara
- **Release 2.1.3:** https://github.com/HolaMarioS/nuevocamara/releases/tag/v2.1.3

| Archivo | Qué es | Enlace directo |
|---|---|---|
| `CamaraFull-2.1.3.apk` | **APK principal Android 7+** (minSdk 24). **Vídeo corregido.** | [Descargar APK Android 7+](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.3/CamaraFull-2.1.3.apk) |
| `CamaraFull-2.1.3-android6-api23.apk` | **APK compatibilidad Android 6+** (minSdk 23). **Vídeo corregido.** | [Descargar APK Android 6+](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.3/CamaraFull-2.1.3-android6-api23.apk) |
| `Instalador-Android14.zip` | Instalador para Android 14: APK 2.1.3 + scripts ADB + instrucciones + guía HTML | [Descargar instalador Android 14](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.3/Instalador-Android14.zip) |
| `SHA256SUMS.txt` | Sumas de verificación de los archivos | [Ver SHA-256](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.3/SHA256SUMS.txt) |

Release anterior, solo como referencia:

| Archivo | Qué es | Enlace directo |
|---|---|---|
| `CamaraFull-2.1.2-android6-api23.apk` | APK **2.1.2 original, SIN corregir** (tenía el vídeo en pausa). No lo uses si quieres el vídeo arreglado. | [Descargar 2.1.2 original](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.2/CamaraFull-2.1.2-android6-api23.apk) |

---

## 2. Qué se corrigió en la 2.1.3

En la 2.1.2 la cámara se conectaba y llegaban fotogramas, pero el vídeo se quedaba en negro:

```
15:15:05 [OMITIDO] Vídeo bajo demanda: Detenido: sin visor ni cliente API
15:15:05 Stream detenido para ahorrar datos: sin visor ni cliente API
15:15:05 [OK] Vídeo en directo: 1280x720 H.264 · canal 3 · keyframe=false
15:15:05 [WARN] Decodificador de vídeo: Sin imagen; reintentando
```

La causa era la lógica de **vídeo bajo demanda / ahorro de datos** añadida pensando en la app futura
de la API: la app local solo pedía vídeo mientras la pestaña **Visor** estaba abierta y lo paraba
al cambiar de pestaña o pasar a segundo plano; además el decodificador esperaba un keyframe que no
llegaba.

Corrección aplicada en la 2.1.3:

- **App local: vídeo siempre activo.** Mientras la cámara esté conectada, el vídeo se mantiene
  activo aunque cambies de pestaña o la app pase a segundo plano. La conexión es directa por WiFi
  local y no gasta datos móviles. Ya no se envía `0x02FF` por "sin visor ni cliente API".
- **API local: intacta y separada.** `/api/v1/snapshot.jpg`, `/api/v1/stream.mjpg`, PTZ, luz,
  resolución y el resto de la API siguen funcionando. El modo de vídeo bajo demanda / ahorro queda
  aislado solo para clientes de la API (la futura app), con `acquireVideoForApi` /
  `releaseVideoForApi` y el interruptor `localVideoAlwaysOn` documentado en el código.
- **Keyframe / imagen.** Al iniciar o reanudar el stream se pide un keyframe a la cámara
  (`0x2345`), hay un vigilante que reintenta si llegan fotogramas pero no hay imagen, y se reconoce
  un I-frame (NAL IDR/IRAP) aunque llegue por un canal sin flag de keyframe.
- **Licencia sin cambios.** Se mantiene el mismo esquema de hash SHA-256 con sal y el usuario
  administrador **Mario_Ingeniero**; la contraseña no se guarda en claro en ningún archivo.
- No se ha tocado nada más: ni la interfaz, ni el puente WiFi/BLE, ni la API salvo desacoplar el
  ahorro de datos.

Detalle técnico: [docs/CORRECCION-VIDEO-SIEMPRE-ACTIVO.md](docs/CORRECCION-VIDEO-SIEMPRE-ACTIVO.md).

---

## 3. Instalación

### Android 7+ (API 24 o superior)

Usa `CamaraFull-2.1.3.apk` (minSdk 24).

1. Descarga el APK con el enlace de arriba o cópialo al teléfono.
2. Activa **Ajustes → Seguridad → Instalar apps desconocidas** para el navegador o el explorador
   de archivos.
3. Abre el APK y pulsa **Instalar**.
4. Si el instalador del fabricante se queda en "Instalando…", usa ADB:
   ```bash
   adb install -r CamaraFull-2.1.3.apk
   ```
   También puedes usar `instalador/instalar-por-adb.sh` o `instalador/instalar-por-adb.bat`.

### Android 6 (API 23)

Usa `CamaraFull-2.1.3-android6-api23.apk` (minSdk 23), el mismo método de compatibilidad que la
2.1.2:

1. Activa **Fuentes desconocidas** para el navegador o el explorador de archivos.
2. Abre el APK y pulsa **Instalar**.
3. Si falla el instalador del fabricante, instala por ADB:
   ```bash
   adb install -r CamaraFull-2.1.3-android6-api23.apk
   ```

### Android 14

Incluye un instalador preparado: `Instalador-Android14.zip` (APK 2.1.3 + scripts + instrucciones +
guía HTML). Dos opciones:

**Opción A, sin PC:**

1. Abre en el móvil el enlace del APK: https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.3/CamaraFull-2.1.3.apk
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
- La **2.1.3** se ha firmado con una **keystore nueva** generada para esta versión, certificado
  **CN=CamaraFull, O=MyM, C=US**
  (`SHA-256 F0:D5:07:A4:63:25:F4:31:12:81:F9:9D:28:D3:BA:CF:A5:C3:E7:32:FD:BD:47:43:89:A6:B1:9A:0B:FA:F2:C5`).
  La keystore original no estaba disponible.
- Como la firma cambia, Android **no permite actualizar encima**: hay que **desinstalar primero
  CamaraFull** y después instalar la 2.1.3.
- **Aviso:** desinstalar borra la licencia activada y los ajustes guardados de la app. Tendrás que
  volver a introducir las credenciales de administrador (usuario `Mario_Ingeniero` y la contraseña
  privada del propietario; no está escrita en el repositorio).

```bash
adb uninstall com.mym.control
adb install CamaraFull-2.1.3.apk
```

---

## 5. Licencia de administrador

- Se mantiene el mismo sistema offline: un único administrador, usuario **Mario_Ingeniero**, y la
  contraseña privada del propietario.
- En el código solo se guarda el hash SHA-256 con sal (`CamaraFull-MyM-License-2026|usuario|contraseña`);
  la contraseña en claro no se escribe en el repositorio, el README, los APK ni los informes.
- Una vez activada en el teléfono, la app no vuelve a pedirla. Desinstalar la app borra esa
  activación y hay que volver a introducirla.

---

## 6. Código fuente y pruebas

- Fuente completa de la 2.1.3: [`camarafull-android/`](camarafull-android/) (base 2.0.0 + parche).
- Parche y archivos modificados: `docs/parche-video-siempre-activo-2.0.0.patch` y
  `docs/parche/archivos-modificados/`.
- Compilación: `KEYSTORE_PATH=/ruta/a/yilocal-release.jks ./build-apk.sh` (JDK 17, Android SDK
  platform 34, build-tools 34.0.0, Gradle 8.7). Genera los dos APK en `apk/`.
- Pruebas automáticas: **23/23 en verde** en la base 2.0.0 con el parche, incluidas dos nuevas que
  comprueban que el vídeo local sigue activo sin visor ni cliente API y que se reconoce un
  I-frame por NAL.
- Lo que **no** se ha podido probar en este entorno: cámara física, móvil real Android 6/7/14 y
  los cambios internos propios de la 2.1.x que no estaban en la fuente disponible.

---

## 7. Estructura del repositorio

```
README.md                              esta guía
INSTALADOR-ANDROID14.md                instrucciones detalladas para Android 14
apk/                                   APK 2.1.3 (Android 7+ y Android 6+) y 2.1.2 original
instalador/                            scripts, guía HTML y LEEME del instalador Android 14
camarafull-android/                    código fuente completo de la 2.1.3
build-apk.sh                           compilación y firma de los dos APK
docs/CORRECCION-VIDEO-SIEMPRE-ACTIVO.md diagnóstico, diseño y validación
docs/parche-video-siempre-activo-2.0.0.patch  parche sobre la base 2.0.0
docs/parche/archivos-modificados/      archivos corregidos de referencia
SHA256SUMS.txt                         sumas de verificación
```

---

## 8. Seguridad

El token de GitHub usado para publicar **no está guardado en ningún archivo del repositorio**.
Conviene **revocarlo** en GitHub (Settings → Developer settings → Personal access tokens) después
de usarlo.
