# Parche de la app moderna 2.1.2 para publicar la 2.1.3

## 1. Punto de partida

No existe código fuente de la versión 2.1.x. El usuario aportó la app moderna como APK desde el
repositorio `marioyinet8-crypto/YCamara`:

| Archivo original | SHA-256 | minSdk | targetSdk | versionName | versionCode |
|---|---|---|---|---|---|
| `CamaraFull-2.1.2-android6-api23.apk` | `f09a5726321ca3961275a48fbbd21de27b8e09029af61b09607d73f8dd6909c2` | 23 | 23 | 2.1.2-android6 | 222 |
| `CamaraFull-2.1.2-android14-api34.apk` | `5df5ec4e24819b3508114ce8d9e8a4e9b655b7d73f6cdb74737fe437b29af8e7` | 23 | 34 | 2.1.2-android14 | 223 |

Ambos APK comparten exactamente el mismo `classes.dex` (SHA-256
`fb8c324f4c72de1e5774c3253f871c410d2f61c0a48a7341db8294f49f9c5cd3`); solo cambian el manifiesto
(targetSdk, versión) y la firma. Por eso el parche smali es idéntico para las dos variantes.

La 2.1.2 ya incluía mejoras del decodificador (keyframe por contenido, CSD, reintento `YiVideoKick`
que reenvía `0x2345`), pero el vídeo seguía quedando en negro porque la lógica de **vídeo bajo
demanda** detenía el stream de la app local:

```
15:15:05 [OMITIDO] Vídeo bajo demanda: Detenido: sin visor ni cliente API
15:15:05 Stream detenido para ahorrar datos: sin visor ni cliente API
15:15:05 [OK] Vídeo en directo: 1280x720 H.264 · canal 3 · keyframe=false
15:15:05 [WARN] Decodificador de vídeo: Sin imagen; reintentando
```

El stream se iniciaba solo si había tokens de visor/API, y al cambiar de pestaña o pasar a segundo
plano se enviaba `0x02FF` y se detenía. El decodificador nunca llegaba a recibir un I-frame.

## 2. Cambios en `Engine.smali`

Se añadió un interruptor estático `localVideoAlwaysOn` inicializado a `true` en `<clinit>`:

```smali
.field private static final localVideoAlwaysOn:Z
...
const/4 v1, 0x1
sput-boolean v1, Lcom/mym/control/Engine;->localVideoAlwaysOn:Z
```

Con ese interruptor se hicieron cinco ajustes mínimos:

1. **`connectFlow`**: el stream se arranca siempre al conectar, sin depender de que haya tokens de
   visor o de API.
2. **`schedulerTick`, rama de parada**: la parada por inactividad (`YiVideoStop` →
   `stopVideoInternal("sin visor ni cliente API")`, que envía `0x02FF`) solo se permite si
   `localVideoAlwaysOn` es `false`.
3. **`schedulerTick`, rama de arranque**: el stream se arranca si está parado y `localVideoAlwaysOn`
   es `true`, sin exigir tokens.
4. **`releaseVideo`**: al vaciarse los tokens no se programa `videoIdleStopAt` mientras
   `localVideoAlwaysOn` sea `true`.
5. **`stopVideoInternal`**: guarda defensiva al inicio; con `localVideoAlwaysOn = true` retorna sin
   enviar `0x02FF` ni detener audio.

No se modificó ningún otro archivo smali, recurso, icono, layout, manifiesto (salvo
`versionCode`/`versionName`), permiso, ni la licencia. La API local (`LocalApiServer.smali`),
`acquireVideoForApi`/`releaseVideoForApi`, `acquireVideo`, los tokens y todos los endpoints quedan
intactos. El modo de ahorro para la futura app de solo-API sigue presente en el código: bastaría
poner `localVideoAlwaysOn = false` en una compilación futura para reactivarlo.

Diff completo: `docs/parche-Engine-2.1.2-a-2.1.3.smali.patch`.

## 3. Licencia

`LicenseManager.smali` no se tocó. Se comprobó en el `classes.dex` resultante:

- El hash SHA-256 con sal embebido sigue siendo
  `619d326845980566c0b46fface5ccfd85d01d27d9740042a105b075acc976c85`.
- El usuario administrador `Mario_Ingeniero` sigue presente.
- Las credenciales del propietario validadas contra ese hash coinciden.
- La contraseña en claro no aparece en el `classes.dex` ni en ningún archivo del repositorio.

## 4. Recompilación y firma

- Descompilado con apktool 2.9.3.
- `apktool.yml`: `versionCode 223`, `versionName 2.1.3` en las dos variantes (se mantienen
  `targetSdk 23` y `targetSdk 34`, y `minSdk 23`).
- Recompilado con apktool, alineado con `zipalign -f 4`.
- Firmado con keystore nueva (`CN=CamaraFull, O=MyM, C=US`, SHA-256
  `F0:D5:07:A4:63:25:F4:31:12:81:F9:9D:28:D3:BA:CF:A5:C3:E7:32:FD:BD:47:43:89:A6:B1:9A:0B:FA:F2:C5`):
  - Android 6: v1 + v2.
  - Android 14: v1 + v2 + v3.

## 5. Verificación realizada

- `apksigner verify --verbose`: v1+v2 correctos en el APK Android 6; v1+v2+v3 en el Android 14.
- Metadatos: `versionName 2.1.3`, `versionCode 223`, `minSdk 23`, `targetSdk 23` / `34`.
- Manifiesto: idéntico a la 2.1.2 salvo `versionCode`/`versionName` (comparado con `aapt2 dump
  xmltree`); permisos idénticos.
- Recursos, iconos y demás entradas distintas de `classes.dex`/`AndroidManifest.xml`: **0
  diferencias** byte a byte frente al APK 2.1.2 original.
- APK descompilado de nuevo con apktool: el campo `localVideoAlwaysOn` y los cinco cambios están
  presentes en el `classes.dex` final.
- No se ha probado en cámara física ni en un móvil Android real; el entorno no dispone de
  emulador con aceleración. La prueba definitiva es instalarlo en el teléfono con la cámara.
