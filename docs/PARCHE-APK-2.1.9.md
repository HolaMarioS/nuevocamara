# 2.1.9: keyframe correcto y "Informe completo"

## 1. Diagnóstico de la 2.1.8

La prueba real en el Huawei mostró:

```
Stream solicitado bajo demanda (useCount=2, HD) · visor/API ya activos
[OK] Vídeo en directo: 1280x720 H.264 · canal 3 · keyframe=true
[STREAMING] Primer fotograma recibido 1280x720 H.264 · canal=3 flags=0 key=true bytes=230 head=0000000121e000223fff5955
Canal de video de la camara: 2 (guardado por camara)
Canal de video de la camara: 3 (guardado por camara)
```

`0x21` en la cabecera es un NAL H.264 de tipo 1 (P-frame), no un IDR/SPS/PPS. Estaba marcado
como `keyframe=true`, y el canal guardado saltaba entre 2 y 3. Se encontraron dos condiciones
invertidas en el smali:

1. **`Tnp.parseVideoFrame`**: la comprobación de `flags & 1` usaba `if-eqz` y saltaba a
   `proto_key` cuando el resultado era **cero**. Resultado: cualquier frame de canal 3 con
   `flags=0` se marcaba keyframe; además se intentaba desencriptar y se enviaba al decodificador
   un P-frame descifrado como si fuera I-frame. `isCleanNonKeyNal` también tenía varias ramas
   invertidas (longitud, bytes de start code y H.264/H.265), por lo que nunca reconocía un P-frame
   limpio.
2. **`Engine.schedulerTick` (watchdog)**: el contador de intentos usaba `if-ge` en lugar de
   `if-lt`, así que reconectaba en el primer intento en vez de lanzar el kick `0x2345` y esperar
   hasta 3. Eso reiniciaba el stream continuamente y dejaba fps/kbps en 0.

## 2. Cambios de la 2.1.9

- **`Tnp.parseVideoFrame`**:
  - `flags & 1` ahora se comprueba con `if-nez` (entra en `proto_key` solo si el bit es 1).
  - `isCleanNonKeyNal` corregida: longitud < 5 → false; bytes de start code deben ser 0/0/1 o
    0/0/0/1; bit 0x80 debe ser 0; H.264 acepta tipos 1/6/9; H.265 acepta 0..9 y 39.
  - El keyframe sigue siendo combinado: canal/flag de la 1.1.0, `flags & 1`, o contenido NAL
    (H.264 5/7/8; H.265 19/20/32/33/34) con prueba de desencriptado AES y validación de NAL.
- **`Engine.schedulerTick`**: watchdog corregido; a los 3,5 s sin imagen lanza kick `0x2345`
  (`useCount++`, `resetStream`) hasta 3 intentos; al cuarto estilo (intentos >= 3) reconecta.
- **`VideoDecoder`**: sigue esperando un keyframe real (`awaitingKey`) y luego alimenta todos los
  frames; "Decodificador listo…" y errores de MediaCodec ya se registran en el log local.
- Se mantiene todo lo demás: canales DRW 0..255 con límites, canal guardado por cámara, vídeo
  siempre activo, API local, licencia (`Mario_Ingeniero`, mismo hash con sal) y derechos de autor.

## 3. "Informe completo"

En la pestaña **API**, dentro de **Diagnóstico y registro**, hay un botón nuevo **"Informe
completo"**. Al pulsarlo:

- Genera `informe-camarafull-<timestamp>.txt` en
  `Android/data/com.mym.control/files/Download/` (o en el almacenamiento privado si no hay
  almacenamiento externo).
- Abre el selector de Android para **compartir** el informe como texto (WhatsApp, correo, Drive,
  etc.).
- Muestra un aviso con la ruta del archivo guardado.
- Si algo falla (por ejemplo, sin permiso o sin espacio), muestra un aviso y no cierra la app
  (todo el método está en `try/catch`).

Contenido del informe:

- Versión `2.1.9` y `versionCode 229`, modelo y API de Android.
- Texto de diagnóstico (`Diagnóstico y registro`) y pasos de la última conexión (claves
  enmascaradas).
- Estado del motor en JSON (`Engine.statusJson()`): estado, cámara, firmware, UID, IP, puerto,
  WiFi, vídeo, fps, kbps, frames del decodificador y API.
- Canal de vídeo guardado para la cámara.
- Lista de endpoints de la API local.
- Últimas 300 líneas del registro local (incluye canal, flags, keyframe, cabeceras, "Decodificador
  listo…" y errores de MediaCodec).

Está disponible en cualquier momento en la pestaña API; tras pulsar **"Probar diagnóstico de red"**
o tras el escaneo de cámaras, basta con ir a la pestaña API y pulsar **"Informe completo"**.

## 4. Verificación realizada (sin móvil)

- Recompilado con apktool 2.9.3; `versionName 2.1.9`, `versionCode 229`, `minSdk 23`,
  `targetSdk 23` (Android 6) y `targetSdk 34` (Android 14).
- Android 6 firmado solo con v1 (`jarsigner -verify` → `jar verified`; `apksigner` v1=true,
  v2=false, v3=false); Android 14 v1+v2+v3. `zipalign -c 4` correcto en ambos.
- Recursos, iconos y permisos idénticos a la 2.1.2; manifiesto igual salvo versión; `dexdump`
  correcto; APK descompilado de nuevo: se confirman las ramas corregidas (`if-nez` en
  `flags & 1`, `if-lt` en watchdog, helper de P-frame limpio), el botón "Informe completo" y el
  método `exportFullReport`.
- Licencia y usuario presentes; sin contraseña en claro.
- **No se ha probado** en móvil real ni con cámara física; la prueba definitiva es instalar la
  2.1.9 en el teléfono, abrir el visor y, si hiciera falta, generar el Informe completo desde la
  pestaña API.

Diff acumulado: `docs/parche-2.1.2-a-2.1.9.smali.patch`.
