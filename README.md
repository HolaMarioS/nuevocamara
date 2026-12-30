# CamaraFull · nuevocamara

Repositorio nuevo de **CamaraFull** (MyM · control local de cámaras YI IoT por PPPP/TNP).

> **Estado importante (30/12/2026):** el APK **2.1.2 original** está disponible para descargar, pero
> **la versión 2.1.3 corregida todavía no está generada**. El código fuente de la 2.1.x no estaba
> disponible en el entorno de trabajo (solo existe el código 2.0.0 en el repositorio anterior
> `HolaMarioS/Camara00`, que ya tenía el mismo fallo de vídeo). Para compilar la 2.1.3 corregida
> hace falta subir aquí el código fuente de la 2.1.x. La corrección ya está preparada, documentada
> y probada sobre la base 2.0.0 (ver [docs/CORRECCION-VIDEO-SIEMPRE-ACTIVO.md](docs/CORRECCION-VIDEO-SIEMPRE-ACTIVO.md)).

---

## 1. Descargas

- **Repositorio:** https://github.com/HolaMarioS/nuevocamara
- **Release disponible:** https://github.com/HolaMarioS/nuevocamara/releases/tag/v2.1.2

| Archivo | Qué es | Enlace directo |
|---|---|---|
| `CamaraFull-2.1.2-android6-api23.apk` | APK **2.1.2 original** (Android 6+, minSdk 23). Sirve también en Android 7+ y Android 14. **Tiene el fallo conocido de vídeo en pausa.** | [Descargar APK](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.2/CamaraFull-2.1.2-android6-api23.apk) |
| `Instalador-Android14.zip` | Paquete para Android 14: APK 2.1.2 original + scripts de instalación + instrucciones + guía HTML | [Descargar instalador](https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.2/Instalador-Android14.zip) |

**Pendiente:** `CamaraFull-2.1.3.apk` (Android 7+) y `CamaraFull-2.1.3-android6-api23.apk` (Android 6)
con el vídeo siempre activo. No se han publicado porque falta el código fuente de la 2.1.x; no se
ha usado la 2.0.0 antigua para sustituir la 2.1.2.

---

## 2. Qué falla en la 2.1.2 y qué se corrige en la 2.1.3

En las capturas se ve la cámara conectada y recibiendo vídeo (`1280x720 H.264 · canal 3 · keyframe=false`),
pero la imagen queda en negro con el aviso `Decodificador de vídeo: Sin imagen; reintentando`.
En el registro local aparece:

```
15:15:05 [OMITIDO] Vídeo bajo demanda: Detenido: sin visor ni cliente API
15:15:05 Stream detenido para ahorrar datos: sin visor ni cliente API
15:15:05 [OK] Vídeo en directo: 1280x720 H.264 · canal 3 · keyframe=false
15:15:05 [WARN] Decodificador de vídeo: Sin imagen; reintentando
```

La causa es la lógica de **vídeo bajo demanda / ahorro de datos** añadida pensando en la app futura
que usará la API local: la app local solo pide vídeo mientras la pestaña **Visor** está abierta y
suelta el vídeo al cambiar de pestaña o al pasar a segundo plano; a los 7 segundos sin visor ni
cliente API envía `0x02FF` y detiene el stream. El primer fotograma que llega es un P-frame
(`keyframe=false`) y el decodificador se queda esperando un I-frame que nunca llega.

La corrección deja separado el vídeo local de la API:

- **App local (esta app):** el vídeo de la cámara se mantiene **siempre activo** mientras la cámara
  esté conectada. La conexión es directa por WiFi local y no gasta datos móviles. No se pausa al
  cambiar de pestaña ni al estar en segundo plano.
- **API local (app futura):** sigue funcionando igual (`/api/v1/snapshot.jpg`, `/api/v1/stream.mjpg`,
  PTZ, luz, resolución, etc.) y conserva la activación bajo demanda con `acquireVideoForApi` /
  `releaseVideoForApi`. El ahorro de datos queda reservado al modo API (`localVideoAlwaysOn = false`),
  que será el que use la app futura.
- **Decodificador:** al iniciar o reanudar el stream se solicita un keyframe (`0x2345`) a la cámara,
  hay un vigilante que reintenta si llegan fotogramas pero no hay imagen, y se reconoce un I-frame
  (NAL IDR/IRAP) aunque la cámara lo entregue por un canal distinto sin marcar el flag.

Detalle técnico completo y parche: [docs/CORRECCION-VIDEO-SIEMPRE-ACTIVO.md](docs/CORRECCION-VIDEO-SIEMPRE-ACTIVO.md).

---

## 3. Instalación

### Android 6 (API 23)

Usa el APK de compatibilidad (`minSdk 23`): `CamaraFull-2.1.2-android6-api23.apk`.

1. Copia el APK al teléfono o descárgalo con el enlace de arriba.
2. Activa **Ajustes → Seguridad → Fuentes desconocidas** (o "Instalar apps desconocidas") para el
   navegador o el explorador de archivos.
3. Abre el APK y pulsa **Instalar**.
4. Si el instalador del fabricante se queda en "Instalando…", instala por ADB desde un PC:
   ```bash
   adb install -r CamaraFull-2.1.2-android6-api23.apk
   ```
   También puedes usar `instalador/instalar-por-adb.sh` (Linux/macOS) o
   `instalador/instalar-por-adb.bat` (Windows).

### Android 7+ (API 24 o superior)

Mientras no esté la 2.1.3, el APK `CamaraFull-2.1.2-android6-api23.apk` funciona también en
Android 7+ (su `minSdk` es 23). Cuando se publique la 2.1.3 se subirán dos APK: el principal
Android 7+ y el de compatibilidad Android 6, con el mismo método de instalación.

### Android 14

Android 14 permite instalar esta app (targetSdk 23 es el mínimo que admite). Tienes dos opciones:

**Opción A, sin PC (recomendada):**

1. Abre en el móvil el enlace del APK: https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.2/CamaraFull-2.1.2-android6-api23.apk
2. Cuando el navegador pregunte, permite **Instalar apps desconocidas** para ese navegador
   (Ajustes → Apps → Acceso especial → Instalar apps desconocidas).
3. Pulsa **Descargar** y después **Instalar**. Si Play Protect avisa, elige **Instalar de todos modos**.
4. Si aparece "Aplicación no instalada" porque ya tienes una versión con otra firma, desinstala
   antes CamaraFull y vuelve a instalar (ojo: desinstalar borra la licencia y los datos guardados).

**Opción B, con PC y ADB:**

1. En el móvil: Ajustes → Información del teléfono → pulsa 7 veces en "Número de compilación".
2. Ajustes → Opciones de desarrollador → activa **Depuración USB**.
3. Conecta el móvil al PC, acepta el permiso de depuración y ejecuta el instalador:
   ```bash
   cd instalador
   ./instalar-android14.sh
   ```
   En Windows: doble clic en `instalar-android14.bat`.
4. El script intenta actualizar sin borrar datos. Si falla por cambio de firma, te indicará cómo
   desinstalar la versión anterior y volver a ejecutarlo.

Guía completa: [INSTALADOR-ANDROID14.md](INSTALADOR-ANDROID14.md). También hay una página
autocontenida en `instalador/INSTALADOR-ANDROID14.html` y todo el paquete en
`Instalador-Android14.zip`.

---

## 4. Firma de los APK (muy importante)

- El APK 2.1.2 está firmado con el certificado **YI Local** (`CN=YI Local, O=YI Local, C=US`),
  SHA-256 `E9:FB:1B:FC:37:F2:D6:6A:C1:8B:09:51:7D:A3:87:AB:5D:14:58:44:50:1D:F9:CF:BF:59:CC:2D:45:93:B0:23`.
- **No se dispone de la keystore original** (`yilocal-release.jks`) ni del código fuente 2.1.x.
- Al compilar la 2.1.3 se generará una **keystore nueva**, por lo que la firma cambiará. Android
  no permite actualizar una app con distinta firma: **habrá que desinstalar la versión anterior
  antes de instalar la 2.1.3**. Desinstalar elimina la licencia y los ajustes guardados de la app.
- Si conservas la keystore original, súbela o indícala para firmar con ella y evitar la
  desinstalación.

---

## 5. Código fuente

- **Fuente 2.1.x:** no disponible en este momento. Súbela al repositorio (por ejemplo en
  `fuente/` o como ZIP) o envíala para poder compilar la 2.1.3 corregida.
- **Fuente 2.0.0 de referencia:** incluida en `fuente-2.0.0-referencia/`. Es la que había en
  `HolaMarioS/Camara00`; ya tiene el mismo fallo de vídeo bajo demanda. Se incluye solo como
  referencia y para aplicar el parche, **no sustituye a la 2.1.2**.
- **Parche preparado (base 2.0.0):** `docs/parche-video-siempre-activo-2.0.0.patch` y los archivos
  modificados en `docs/parche/archivos-modificados/`. La misma lógica se aplicará sobre la
  fuente 2.1.x cuando esté disponible.

### Compilación (para cuando esté la fuente 2.1.x)

```bash
# Requiere JDK 17, Android SDK (platform 34, build-tools 34.0.0) y Gradle 8.7
cd fuente
./build-apk.sh
```

El script `build-apk.sh` genera el APK principal (minSdk 24, Android 7+) y el de compatibilidad
(`-PcompatApi23=true`, minSdk 23, Android 6), igual que en la 2.1.2.

---

## 6. Estructura del repositorio

```
README.md                              esta guía
INSTALADOR-ANDROID14.md                instrucciones detalladas para Android 14
apk/                                   APK 2.1.2 original
instalador/                            scripts y guía HTML del instalador Android 14
docs/CORRECCION-VIDEO-SIEMPRE-ACTIVO.md diagnóstico, diseño y validación de la corrección
docs/parche-video-siempre-activo-2.0.0.patch  parche unificado sobre la base 2.0.0
docs/parche/archivos-modificados/      copia de los archivos ya corregidos (base 2.0.0)
fuente-2.0.0-referencia/               código fuente 2.0.0 (referencia, no es la 2.1.x)
```

---

## 7. Seguridad

El token de GitHub usado para crear y publicar este repositorio **no está guardado en ningún
archivo del repo**. Conviene **revocarlo** en GitHub (Settings → Developer settings → Personal
access tokens) después de usarlo.
