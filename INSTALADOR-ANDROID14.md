# Instalador para Android 14 · CamaraFull 2.1.9

Este documento explica cómo instalar **CamaraFull 2.1.9** (vídeo corregido: keyframe por canal/flag/contenido; botón Informe completo; Android 6 firmado solo v1)
en un teléfono con **Android 14**. Incluye dos métodos: sin PC (desde el propio móvil) y con PC
usando ADB.

## Archivos del instalador

- `CamaraFull-2.1.9-android14-api34.apk`: APK principal moderno (minSdk 23, targetSdk 34), válido
  para Android 7+ y Android 14. Vídeo corregido.
- `instalar-android14.sh`: instalador para Linux, macOS o Termux (Android).
- `instalar-android14.bat`: instalador para Windows.
- `INSTALADOR-ANDROID14.html`: guía visual que se puede abrir en el móvil.
- `instalar-por-adb.sh` / `instalar-por-adb.bat`: método clásico Android 6/7.

Si el teléfono es Android 6, usa `CamaraFull-2.1.9-android6-api23.apk` del repositorio.

---

## Opción A: instalar sin PC (recomendada)

1. En el móvil, abre el enlace de descarga del APK:
   https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.9/CamaraFull-2.1.9-android14-api34.apk
2. El navegador pedirá permiso para instalar apps desconocidas. Acepta:
   - **Ajustes → Apps → Acceso especial → Instalar apps desconocidas**
   - Elige el navegador (Chrome, Firefox) o "Archivos" y activa el permiso.
3. Pulsa **Descargar** y después abre el archivo descargado.
4. Pulsa **Instalar**. Si Play Protect muestra un aviso, pulsa **Instalar de todos modos**.
5. Si aparece **"Aplicación no instalada"**:
   - Si venías de la **2.1.2 o anterior**, la firma es distinta: desinstala antes CamaraFull en
     **Ajustes → Apps → CamaraFull → Desinstalar** y repite la instalación.
   - Si venías de la **2.1.3**, la firma es la misma y debe actualizar encima sin desinstalar.
   - O puede que falte espacio libre.
6. Al abrir la app por primera vez, introduce la licencia de administrador (usuario
   `Mario_Ingeniero` y la contraseña privada del propietario).

> Al desinstalar la versión anterior se borran la licencia activada y los ajustes guardados.
> Algunos fabricantes (Xiaomi/HyperOS, Samsung One UI, etc.) añaden un paso más de confirmación:
> acepta "Instalar de todos modos" o desactiva temporalmente "Enviar apps a revisión".

---

## Si el instalador de Android se queda colgado en el "robotito"

El APK está verificado (misma firma y empaquetado que la 2.1.4 que sí instaló; el cuelgue es del
instalador del sistema EMUI). Si ocurre:

1. Reinicia el teléfono y libera espacio.
2. Desactiva temporalmente **Verificar aplicaciones** / Play Protect y reintenta.
3. Instala por **ADB** (evita el instalador EMUI):
   ```bash
   adb install -r CamaraFull-2.1.9-android14-api34.apk
   ```
4. Borra los APK antiguos de la carpeta **Descargas**, reinicia y reintenta.
5. Si sigue fallando: `adb uninstall com.mym.control` (borra licencia y ajustes) e instala de
   nuevo, o abre el APK desde el explorador de archivos del sistema.
6. La variante Android 6 (`android6-api23`) de la 2.1.9 está firmada solo con v1, lo más
   compatible con API 23; la de Android 14 mantiene v1+v2+v3.

## Opción B: instalar con PC y ADB

### Preparar el móvil

1. **Ajustes → Información del teléfono** y pulsa 7 veces en **Número de compilación**.
2. **Ajustes → Opciones de desarrollador** y activa **Depuración USB**.
3. Conecta el móvil al PC con un cable de datos y acepta "Permitir depuración USB".

### Instalar el ADB (solo si no lo tienes)

- Windows: descarga **SDK Platform-Tools** de Android y descomprímelo.
  https://developer.android.com/tools/releases/platform-tools
- Linux: `sudo apt install android-tools-adb`
- macOS: `brew install android-platform-tools`

### Ejecutar el instalador

- **Windows:** doble clic en `instalar-android14.bat`.
- **Linux / macOS / Termux:**
  ```bash
  chmod +x instalar-android14.sh instalar-por-adb.sh
  ./instalar-android14.sh
  ```

El script:

1. Comprueba que ADB detecta el móvil.
2. Prueba a instalar con `adb install -r` (actualiza sin borrar datos; funciona desde la 2.1.3
   porque comparte firma).
3. Si falla porque vienes de la 2.1.2 o anterior (firma distinta), te indica qué ejecutar:
   ```bash
   adb uninstall com.mym.control
   ./instalar-android14.sh
   ```
   **Importante:** desinstalar borra la licencia y los ajustes guardados de la app.
4. Al terminar, abre CamaraFull en el móvil.

### Comandos manuales (si prefieres hacerlo a mano)

```bash
adb devices
adb install -r CamaraFull-2.1.9-android14-api34.apk
# Si falla por firma distinta (venías de 2.1.2 o anterior):
adb uninstall com.mym.control
adb install CamaraFull-2.1.9-android14-api34.apk
adb shell am start -n com.mym.control/.MainActivity
```

---

## Notas sobre Android 14

- La app funciona en Android 14 (64 bits, sin librerías nativas).
- Si Android muestra un aviso de que la app se creó para una versión anterior de Android, es
  normal y se puede instalar igualmente.
- Permisos que pedirá al usarla: ubicación (para escanear el WiFi de la cámara), WiFi, Bluetooth
  (puente BLE) y notificaciones (servicio en primer plano).

## Desinstalar una versión anterior (solo si la firma cambió)

La 2.1.3, 2.1.4, 2.1.5, 2.1.6, 2.1.7, 2.1.8 y 2.1.9 comparten la keystore nueva (`CN=CamaraFull`),
así que desde la 2.1.3, 2.1.4, 2.1.5, 2.1.6, 2.1.7 o 2.1.8 no hace falta desinstalar. Solo hay que desinstalar si venías de la 2.1.2 o de una versión anterior
(firmadas por `CN=YI Local`):

1. **Ajustes → Apps → CamaraFull → Desinstalar**.
2. Instala el APK 2.1.9.
3. Vuelve a introducir la licencia y configura la cámara.

También por ADB:

```bash
adb uninstall com.mym.control
```

## Verificar la instalación

```bash
adb shell dumpsys package com.mym.control | grep -E "versionName|versionCode"
```

Debe mostrar `versionName=2.1.9` y `versionCode=229`.
