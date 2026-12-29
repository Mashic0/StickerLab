# Tareas 004 — Vista previa de GIFs en paquetes

- [x] **T1. Extraer componentes compartidos de miniatura y vista previa animada sin cambiar «Capturas».** RF-1 a RF-6, RF-10; RNF-3 a RNF-5
  - Validado: código creado y compilado (`gradlew assembleDebug` y `gradlew test` OK); verificación visual de «Capturas» completada en T7 (sin regresión).
  - Objetivo: reutilizar la decodificación de fotograma fijo, el badge, la inspección de WebP, la reproducción controlada y los fallbacks, permitiendo una semántica distinta para paquetes.
  - Archivos: `../../../StickerLab/app`, `../../../StickerLab/app`, `../../../StickerLab/app`, `../../../StickerLab/app`, `../../../StickerLab/app`.
  - Notas técnicas: conservar los adaptadores y textos de «Capturas», especialmente la semántica exacta «Captura animada»; parametrizar solo la semántica necesaria para paquetes. No hay lógica pura nueva que pruebe en JVM; ejecutar la cobertura existente de `AnimatedWebpInspectorTest`.
  - Hecho cuando: «Capturas» conserva miniatura fija, badge, preview, fallback y semántica «Captura animada», y los componentes compartidos permiten solicitar «Sticker animado» sin duplicar la lógica de decodificación, inspección o reproducción.

- [x] **T2. Mostrar badges y fotogramas fijos en la rejilla del detalle del paquete.** RF-1, RF-2, RF-9 a RF-11; RNF-3, RNF-4
  - Validado: 2026-11-14 en `RFCY7248BSJ` (SM-S931B, API 37): en la rejilla de `memes` (4 stickers, 2 animados) cada animado muestra badge «GIF» y fotograma fijo; estáticos sin cambios; una sola rejilla sin secciones y orden intacto; `label="Sticker animado"`; paquete vacío `mmmm` conserva su estado vacío.
  - Objetivo: distinguir exclusivamente los stickers animados de la rejilla única del paquete sin cambiar orden, tarjetas estáticas, acciones ni estado vacío.
  - Archivos: `../../../StickerLab/app`.
  - Notas técnicas: usar la miniatura compartida solo con `isAnimated`; mantener `AsyncImage` para estáticos y el estado vacío actual. La semántica de la miniatura animada será exactamente «Sticker animado».
  - Hecho cuando: cada sticker animado de la rejilla muestra el badge «GIF» del estilo de la spec 003 y un fotograma que no cambia al desplazar, recomponer o volver; los estáticos y el paquete vacío permanecen como antes.

- [x] **T3. Aplicar badges y fotogramas fijos al selector «Añadir desde Capturas».** RF-3, RF-9; RNF-3, RNF-4
  - Validado: 2026-11-14 en `RFCY7248BSJ` (API 37): badges «GIF» en las 3 capturas animadas sin asignar, fotogramas idénticos entre dos capturas separadas en el tiempo (sin autoplay), `label="Sticker animado"`; al pulsar una se añadió al paquete (toast «Sticker añadido») y se cerró el selector. «Mis Paquetes» e icono sin cambios.
  - Objetivo: identificar las capturas animadas seleccionables sin autoplay y conservar la asignación actual.
  - Archivos: `../../../StickerLab/app`.
  - Notas técnicas: la lista de `getUnassignedStickers()` ya contiene `isAnimated`; no cambiar DAO, orden, selección, mensaje vacío ni cierre del selector. No aplicar cambios a las tarjetas de «Mis Paquetes» ni al icono del paquete.
  - Hecho cuando: en el selector, cada captura animada muestra «GIF» y un fotograma fijo; las estáticas permanecen sin badge y pulsar una captura sigue asignándola y cerrando el selector.

- [x] **T4. Integrar la vista previa animada en «Opciones del Sticker».** RF-4 a RF-6, RF-8 a RF-10; RNF-1, RNF-3, RNF-4
  - Validado: 2026-11-14 en `RFCY7248BSJ` (API 37): reproducción real (fotogramas distintos entre capturas) con badge «GIF animado» bajo la vista previa; al cerrar y reabrir reinicia desde el principio; estático sin cambios (160 dp, sin badge ni animación). RF-6: archivo del animado de `memes` truncado a 64 bytes (reversible, con copia) → «Vista previa no disponible» con badge «GIF animado», registro y contador (3 de 30) conservados; restaurado (404188 bytes, `cmp` idéntico, `chmod 600`) y vuelve a animarse. API 26–27 solo por revisión de código (riesgo residual).
  - Correcciones tras QA (2026-11-14): el fallback API <28 muestra «Vista previa no disponible» si el fotograma no decodifica (revisión de código; sin cambiar lo validado en API 37). `.\gradlew.bat test` y `.\gradlew.bat assembleDebug` en verde tras los cambios.
  - Objetivo: reproducir únicamente stickers animados válidos en API 28+, con badge «GIF animado» debajo, fallback fijo en API 26–27 y estado no disponible para archivos inválidos.
  - Archivos: `../../../StickerLab/app`, `../../../StickerLab/app`.
  - Notas técnicas: el preview recibe «Sticker animado» como semántica; los estáticos mantienen la presentación actual. Reutilizar `AnimatedWebpInspector` sin modificar registros ni archivos inválidos.
  - Hecho cuando: en API 28+ un WebP animado válido muestra al menos dos estados y reinicia al reabrir; un archivo inválido muestra «Vista previa no disponible» y conserva archivo/registro; el camino API 26–27 queda revisado por código con fotograma fijo y «GIF animado».

- [x] **T5. Unificar el ciclo de vida del preview antes de descartar, mover o eliminar.** RF-7, RF-8; RNF-1, RNF-3
  - Validado: 2026-11-14 en `RFCY7248BSJ` (API 37): «Mover a Sin Asignar» cerró el diálogo sin reproducción visible (4→3, toast «Sticker devuelto a capturas sin asignar»); «Eliminar definitivamente» cerró y borró (3→2, toast «Sticker eliminado») con el comportamiento actual sin comprobaciones nuevas; la rejilla se recompuso tras cada acción. La liberación interna de recursos se ampara en revisión técnica/tests.
  - Correcciones tras QA (2026-11-14): «Mover a Sin Asignar» espera la salida de composición (previewGone) antes de desasignar. `.\gradlew.bat test` y `.\gradlew.bat assembleDebug` en verde tras los cambios.
  - Objetivo: detener y liberar la vista previa antes de que el diálogo desaparezca o se modifique la asignación o archivo.
  - Archivos: `../../../StickerLab/app`.
  - Notas técnicas: crear una única ruta local de cierre que use la parada expuesta por el componente y espere la salida de composición antes de operaciones de datos. «Eliminar definitivamente» mantiene exactamente el borrado actual de archivo y registro, sin comprobaciones ni mensajes nuevos.
  - Hecho cuando: cerrar, mover, eliminar y abrir otro sticker usan la misma ruta de cierre; no queda reproducción visible tras cada acción y no se cambia el comportamiento actual de eliminación.

- [x] **T6. Ejecutar pruebas JVM y compilar desde la raíz.** RF-1 a RF-11; RNF-1 a RNF-5
  - Validado: `.\gradlew test --rerun-tasks` (51 tareas ejecutadas, 75 tests, 0 fallos) y `.\gradlew.bat assembleDebug` en verde, 2026-11-14.
  - Objetivo: comprobar la cobertura existente de la inspección WebP y la integración compilable antes de validar manualmente.
  - Archivos: `specs/004-vista-previa-gifs-en-paquetes/tasks.md`.
  - Notas técnicas: ejecutar `.\gradlew test` y `.\gradlew.bat assembleDebug` desde la raíz; corregir solo regresiones dentro del alcance.
  - Hecho cuando: ambos comandos finalizan correctamente y sus resultados quedan registrados en esta tarea.

- [x] **T7. Validar manualmente en dispositivo físico `RFCY7248BSJ` (SM-S931B, Android 17 / API 37) mediante MCP de Android.** RF-1 a RF-4, RF-6 a RF-11; RNF-1, RNF-3, RNF-4
  - Validado: 2026-11-14, `RFCY7248BSJ` por USB con MCP de Android, APK debug instalado. Cubierto: rejilla y selector (badge «GIF», fotograma fijo, sin autoplay), «Opciones del Sticker» (animación real, reinicio, estático intacto), archivo inválido RF-6 restaurado, mover/eliminar sin reproducción visible, paquete vacío `mmmm` intacto, «Mis Paquetes» e icono sin badges, semántica «Sticker animado» (paquete/selector) y «Captura animada» (Capturas), sin regresión de «Capturas» (spec 003: secciones, badges, diálogo con animación, botones intactos). Riesgo residual: API 26–27 no validable en dispositivo (solo API 37); queda como revisión de código.
  - Objetivo: comprobar la experiencia visible y las acciones de datos en el dispositivo físico `RFCY7248BSJ`.
  - Archivos: `specs/004-vista-previa-gifs-en-paquetes/tasks.md`.
  - Notas técnicas: instalar el APK con el MCP de Android en ese dispositivo; antes de manipular archivos, localizar el directorio con `adb`/`run-as` (el build debug lo permite) y restaurar el archivo al terminar. Validar en un paquete con stickers animados y estáticos el badge y fotograma fijo de la rejilla y del selector; comprobar movimiento real y reinicio en opciones; preparar temporalmente un archivo inválido con `adb`/`run-as` como en la spec 003 y restaurarlo; mover a «Sin Asignar», eliminar mediante «Eliminar definitivamente», abrir otro sticker y comprobar estado vacío. Confirmar que tarjetas de «Mis Paquetes» e icono no cambian. API 26–27 es revisión de código/riesgo residual, no prueba MCP.
  - Hecho cuando: la validación documenta movimiento real exclusivo del diálogo, badges y miniaturas fijas, archivo inválido conservado con «Vista previa no disponible», mover y eliminar sin reproducción visible restante, y cualquier limitación o riesgo residual.
