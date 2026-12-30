# Instalador para Android 14 · CamaraFull

Este documento explica cómo instalar CamaraFull en un teléfono con **Android 14**.
Incluye dos métodos: sin PC (desde el propio móvil) y con PC usando ADB.

> **Aviso:** el APK incluido en este instalador es la **2.1.2 original sin corregir**. El vídeo
> puede quedarse en negro por el fallo de "vídeo bajo demanda" que se está corrigiendo para la
> 2.1.3. El instalador ya está preparado para que, cuando se publique la 2.1.3, solo haya que
> sustituir el APK por el nuevo y volver a ejecutarlo.

## Archivos del instalador

- `CamaraFull-2.1.2-android6-api23.apk`: APK para Android 6+, compatible con Android 14.
- `instalar-android14.sh`: instalador para Linux, macOS o Termux (Android).
- `instalar-android14.bat`: instalador para Windows.
- `INSTALADOR-ANDROID14.html`: guía visual que se puede abrir en el móvil.
- `instalar-por-adb.sh` / `instalar-por-adb.bat`: método clásico Android 6/7.

---

## Opción A: instalar sin PC (recomendada)

1. En el móvil, abre el enlace de descarga del APK:
   https://github.com/HolaMarioS/nuevocamara/releases/download/v2.1.2/CamaraFull-2.1.2-android6-api23.apk
2. El navegador pedirá permiso para instalar apps desconocidas. Acepta:
   - **Ajustes → Apps → Acceso especial → Instalar apps desconocidas**
   - Elige el navegador (Chrome, Firefox) o "Archivos" y activa el permiso.
3. Pulsa **Descargar** y después abre el archivo descargado.
4. Pulsa **Instalar**. Si Play Protect muestra un aviso, pulsa **Instalar de todos modos**.
5. Si aparece **"Aplicación no instalada"**:
   - Puede que ya tengas CamaraFull instalada con otra firma. Desinstálala primero en
     **Ajustes → Apps → CamaraFull → Desinstalar** y repite la instalación.
   - O puede que falte espacio libre.
6. Al abrir la app por primera vez, introduce la licencia de administrador (usuario y contraseña).

> Algunos fabricantes (Xiaomi/HyperOS, Samsung One UI, etc.) añaden un paso más de confirmación:
> acepta "Instalar de todos modos" o desactiva temporalmente "Enviar apps a revisión".

---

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
2. Prueba a instalar con `adb install -r` (actualiza sin borrar datos).
3. Si falla por cambio de firma, te dice exactamente qué ejecutar:
   ```bash
   adb uninstall com.mym.control
   ./instalar-android14.sh
   ```
   **Importante:** desinstalar borra la licencia y los ajustes guardados de la app.
4. Al terminar, abre CamaraFull en el móvil.

### Comandos manuales (si prefieres hacerlo a mano)

```bash
adb devices
adb install -r CamaraFull-2.1.2-android6-api23.apk
# Si falla por firma distinta:
adb uninstall com.mym.control
adb install CamaraFull-2.1.2-android6-api23.apk
adb shell am start -n com.mym.control/.MainActivity
```

---

## Notas sobre Android 14

- La app tiene `targetSdk 23`. Android 14 permite instalar apps con targetSdk 23 o superior, así
  que no hay bloqueo por versión. Android puede mostrar un aviso de que la app se creó para una
  versión anterior de Android; es normal y se puede instalar igualmente.
- La app no usa librerías nativas, por lo que funciona también en Android 14 de 64 bits.
- Permisos que pedirá al usarla: ubicación (para escanear el WiFi de la cámara), WiFi, Bluetooth
  (puente BLE) y notificaciones (servicio en primer plano).

## Desinstalar una versión anterior

Si la firma cambia (por ejemplo al instalar la futura 2.1.3 compilada con una keystore nueva):

1. **Ajustes → Apps → CamaraFull → Desinstalar**.
2. Instala el APK nuevo.
3. Vuelve a introducir la licencia y configura la cámara.

También por ADB:

```bash
adb uninstall com.mym.control
```

## Verificar la instalación

```bash
adb shell dumpsys package com.mym.control | grep -E "versionName|versionCode"
```

Debe mostrar `versionName=2.1.2-android6` y `versionCode=222` para el APK incluido.
