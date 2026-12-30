# CamaraFull 2.1.3 · código fuente Android

Proyecto Android completo (Kotlin) de **CamaraFull 2.1.3** (`com.mym.control`).

Esta versión está compilada sobre la base 2.0.0 con el parche de corrección de vídeo
(`../docs/parche-video-siempre-activo-2.0.0.patch`), porque el código fuente de la 2.1.x no
estaba disponible. Incluye:

- Vídeo local siempre activo mientras la cámara está conectada.
- Modo de vídeo bajo demanda / ahorro separado solo para clientes de la API local.
- Recuperación de keyframe (petición `0x2345` y detección NAL IDR/IRAP).
- Licencia offline de administrador con hash SHA-256 con sal (sin contraseña en claro).
- Interfaz de 4 pestañas, puente WiFi/BLE y API local de la base 2.0.0.

Compilación (desde la raíz del repositorio):

```bash
KEYSTORE_PATH=/ruta/a/yilocal-release.jks ./build-apk.sh
```

Genera `apk/CamaraFull-2.1.3.apk` (Android 7+, minSdk 24) y
`apk/CamaraFull-2.1.3-android6-api23.apk` (Android 6+, minSdk 23).

Versiones: `versionCode 223`, `versionName 2.1.3` / `2.1.3-android6`.
