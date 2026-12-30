# ATENCIÓN: esto es la fuente 2.0.0, NO la 2.1.x

Esta carpeta contiene el código fuente de **CamaraFull 2.0.0** copiado del repositorio
`HolaMarioS/Camara00`. Se incluye solo como referencia y para aplicar el parche de la corrección
de vídeo, porque es la única fuente disponible en este momento.

- El APK que usa el usuario es **2.1.2** y es más moderno que esta fuente.
- La fuente **2.1.x no está disponible**; sin ella no se puede compilar la 2.1.3 corregida.
- **No uses esta fuente para sustituir la 2.1.2**: le faltan los cambios de la 2.1.x.
- El parche preparado para esta base está en `../docs/parche-video-siempre-activo-2.0.0.patch`
  y la explicación en `../docs/CORRECCION-VIDEO-SIEMPRE-ACTIVO.md`.

Cuando se disponga de la fuente 2.1.x, se aplicará la misma lógica (vídeo local siempre activo,
API bajo demanda separada, petición de keyframe) y se compilará la 2.1.3 con `build-apk.sh`.
