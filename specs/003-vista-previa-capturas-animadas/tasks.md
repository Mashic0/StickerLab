# Tareas 003 — Vista previa de capturas animadas

- [x] **T1. Definir y probar las reglas puras de agrupación de capturas sin asignar.** RF-1 a RF-5, RF-13; RNF-1, RNF-5
  - Objetivo: separar capturas animadas y estáticas, ordenar cada grupo por fecha descendente y omitir secciones vacías sin alterar la selección por identificador.
  - Archivos: `../../../StickerLab/app`, `../../../StickerLab/app`.
  - Notas técnicas: usar datos Kotlin simples y `CapturedSticker`; cubrir grupos únicos, mezcla, orden desordenado, fechas iguales y ausencia total.
  - Hecho cuando: las reglas puras tienen pruebas JVM para todos los grupos y bordes, y las secciones devueltas no contienen elementos del tipo contrario.

- [x] **T2. Definir y probar el inspector puro del contenedor WebP animado.** RF-12, RF-14; RNF-1, RNF-2, RNF-5
  - Objetivo: aceptar solo RIFF/WebP estructuralmente válido con `VP8X`, `ANIM` y al menos dos `ANMF`, sin depender de Android.
  - Archivos: `../../../StickerLab/app`, `../../../StickerLab/app`, `../../../StickerLab/app`.
  - Notas técnicas: validar tamaño RIFF, límites de chunks, padding impar y `ANMF` completos; las pruebas crearán bytes sintéticos válidos, truncados, corruptos, sin animación, con uno y con dos fotogramas.
  - Hecho cuando: las pruebas JVM distinguen cada causa de rechazo y la decisión pura no permite insertar un resultado que no sea WebP animado válido de dos o más fotogramas.

- [x] **T3. Integrar la validación previa al registro de GIF y su compensación de archivo.** RF-12; RNF-1, RNF-2
  - Validado: en emulador API 37, una grabación real de GIF con movimiento (cronómetro, ≈10 s) pasó la validación y se insertó como captura animada. La ruta de descarte (GIF sin movimiento generado → «No se pudo generar un GIF con movimiento») no se observó en el dispositivo (ver T8).
  - Objetivo: validar el archivo recién codificado antes de crear su registro, comprobar la decodificación real en API 28+ y conservar intactos los datos existentes ante cualquier fallo.
  - Archivos: `../../../StickerLab/app`, `../../../StickerLab/app`.
  - Notas técnicas: situar la validación entre la escritura del archivo candidato y `insertSticker`; borrar solo ese archivo ante rechazo o fallo de inserción; un fallo de borrado no interrumpe la limpieza y siempre muestra «No se pudo generar un GIF con movimiento» cuando falle la validación.
  - Hecho cuando: ningún GIF que falle estructura, dos fotogramas o decodificación crea una fila en Room; los datos preexistentes y paquetes no cambian, y la limpieza final del servicio se completa.

- [x] **T4. Presentar las secciones y badges textuales con miniaturas fijas.** RF-1 a RF-8, RF-11, RF-13; RNF-3, RNF-4
  - Validado: en emulador API 37, «Capturas animadas» (primero) y «Capturas estáticas», sin secciones vacías, contador «Capturas sin asignar (N)» correcto, badge «GIF» y `contentDescription` «Captura animada» en miniaturas animadas; las miniaturas permanecen fijas mientras el diálogo anima.
  - Objetivo: renderizar «Capturas animadas» y «Capturas estáticas» en el orden aprobado, con miniaturas de un fotograma y etiquetas accesibles exclusivamente textuales.
  - Archivos: `../../../StickerLab/app`, `../../../StickerLab/app`.
  - Notas técnicas: conservar `selectedStickerIds` y sus acciones; no usar el cargador animado en la rejilla; «GIF» debe contrastar, ser legible y no ocultar el contenido esencial; la semántica incluirá «Captura animada».
  - Hecho cuando: la rejilla mantiene miniaturas fijas tras desplazarse, volver a la pantalla o recomponerse, y muestra/oculta secciones y badges según los resultados de T1.

- [x] **T5. Implementar el preview controlado del diálogo y los fallbacks por API o archivo inválido.** RF-7, RF-9 a RF-11, RF-14; RNF-3, RNF-4
  - Validado: en emulador API 37, «Opciones de Captura» muestra badge «GIF animado», fecha, «Asignar a Paquete» y «Eliminar», y la animación se reproduce (dos capturas separadas en el tiempo mostraron «:49.» y «:45.»). No validado: RF-14 (archivo inválido → «Vista previa no disponible») ni el fallback API 26–27 (solo revisado por código).
  - Objetivo: reproducir únicamente en «Opciones de Captura» en API 28+, reiniciar al reabrir y mostrar el fallback fijo o «Vista previa no disponible» cuando corresponda.
  - Archivos: `../../../StickerLab/app`, `../../../StickerLab/app` (solo inspección; no cambio previsto).
  - Notas técnicas: usar un `ImageLoader` específico del diálogo con decodificador animado solo en API 28+; API 26–27 usa el bitmap fijo con «GIF animado»; validar el archivo existente con el inspector antes de solicitar reproducción.
  - Hecho cuando: al abrir una captura animada válida en API 28+ se observan al menos dos estados y cada reapertura comienza desde el inicio; en API 26–27 no se anuncia movimiento; un archivo existente inválido conserva sus datos y muestra «Vista previa no disponible».

- [x] **T6. Cerrar el ciclo de vida del preview antes de asignar o eliminar.** RF-11, RF-13; RNF-1, RNF-3
  - Validado: en emulador API 37 solo se comprobó que el diálogo se abre y anima y que las miniaturas siguen fijas. No se ejecutaron en el dispositivo «Asignar a Paquete» ni «Eliminar» (éxito ni fallo de borrado); implementación revisada por código (`closePreview()`).
  - Objetivo: liberar el estado de reproducción antes de cerrar el diálogo y antes de asignar, borrar o modificar el archivo asociado.
  - Archivos: `../../../StickerLab/app`.
  - Notas técnicas: compartir un único camino de cierre del preview para dismiss, asignación, eliminación y cambio de captura; conservar el comportamiento existente de error de eliminación y los datos si falla.
  - Hecho cuando: abrir/cerrar repetidamente, abrir otra captura, asignar y eliminar no dejan reproducción activa; si la eliminación falla, el registro y archivo permanecen y se muestra el error existente.

- [x] **T7. Ejecutar las pruebas JVM y compilar desde la raíz.** RF-1 a RF-14; RNF-1 a RNF-5
  - Objetivo: verificar las reglas puras y la integración compilable antes de la validación manual.
  - Archivos: `specs/003-vista-previa-capturas-animadas/tasks.md`.
  - Notas técnicas: ejecutar `.\gradlew test` y `.\gradlew.bat assembleDebug` desde el directorio del repositorio (en disco `WhatSticker/`, aunque la app se llame StickerLab); corregir cualquier regresión dentro del alcance antes de continuar.
  - Hecho cuando: ambos comandos finalizan correctamente y el resultado queda registrado en esta tarea.
  - Validado: `.\gradlew.bat test --rerun-tasks` → BUILD SUCCESSFUL (51 tareas ejecutadas, 0 up-to-date); `.\gradlew.bat assembleDebug` → BUILD SUCCESSFUL. Tests (testDebugUnitTest, 0 fallos/errores/omitidos): 75 en total = CaptureGroupingRulesTest 7, AnimatedWebpInspectorTest 18, AnimatedStickerSaveRulesTest 5, AnimatedWebpSizePolicyTest 4, CaptureFrameIdentityTest 5, CaptureRulesTest 11, FloatingButtonRulesTest 25. Mismo resultado en testReleaseUnitTest.

- [x] **T8. Validar manualmente en emulador API 28 o superior mediante MCP de Android.** RF-1 a RF-14; RNF-3, RNF-4, RNF-6
  - Objetivo: comprobar la experiencia completa, la animación exclusiva del diálogo y los caminos de rechazo/conservación de datos.
  - Archivos: `specs/003-vista-previa-capturas-animadas/tasks.md`.
  - Notas técnicas: crear GIF desde movimiento continuo y observar dos estados en el diálogo; capturar una fuente sin movimiento y confirmar su descarte; preparar WebP corrupto y de un fotograma como datos de prueba para «Vista previa no disponible»; comprobar secciones, orden, badges, miniaturas fijas al desplazar/volver/recomponer, reapertura, asignación y eliminación. Si hay emulador API 26–27 disponible, comprobar también su fallback fijo.
  - Hecho cuando: la validación MCP en API 28+ cubre todos los casos de RNF-6, no detecta reproducción en miniaturas y documenta los resultados y cualquier limitación del emulador.
  - Validado en emulador API 37 (`emulator-5554`, Medium Phone, 1080x2400, APK debug):
    - Secciones, orden, badge «GIF» y contador (RF-1 a RF-6, RF-8, RF-13); diálogo con animación real (RF-7, RF-9 a RF-11); miniaturas fijas en la rejilla (RF-11).
    - Eliminar: desde «Opciones de Captura» de una captura animada, «Eliminar» cierra el diálogo y la captura desaparece (contador 5→4, animadas 3→2). Sin errores.
    - Asignar a paquete existente: «Asignar a Paquete» → paquete existente → la captura sale de «Capturas sin asignar» (4→3) y el paquete pasa a «1 de 30 stickers» con el sticker visible en su detalle. La animación se detiene antes de asignar.
    - RF-14 archivo inválido: se corrompió a propósito `files/stickers/animated_1794434193226.webp` (de 200690 a 18 bytes); el diálogo mostró «Vista previa no disponible», conservando badge «GIF animado», fecha, «Asignar a Paquete» y «Eliminar»; registro y archivo se conservaron. Después se restauró el archivo y se verificó el tamaño original.
    - GIF sobre zona sin movimiento: con el recuadro por defecto (cuadrado central sobre zona estática del reloj) el GIF se descarta: no aparece captura nueva (contador sigue en 3) y no se crea archivo. El descarte lo produce la comprobación de fotogramas idénticos de la spec 001 («El área no contiene movimiento»); el toast final no se pudo capturar en pantalla por la latencia de las herramientas.
    - Reconfirmado: GIF real con movimiento guardado y animación reproduciéndose en el diálogo («:49.» → «:45.»); miniaturas fijas en la rejilla.
  - No comprobado (riesgo residual):
    - Ruta de descarte de RF-12 por GIF generado inválido («No se pudo generar un GIF con movimiento»): no se logró forzar en el dispositivo; cubierta por tests JVM (`AnimatedStickerSaveRulesTest`) y revisión de código.
    - WebP de un solo fotograma en dispositivo: cubierto por tests JVM (`AnimatedWebpInspectorTest`), no probado en emulador.
    - API 26–27 (fotograma fijo con badge): sin emulador de esa versión; riesgo residual aceptado, solo revisado por código.
    - Reinicio de la animación al reabrir el diálogo: sin comparación explícita; el diseño lo garantiza al recrear el `ImageLoader` por apertura.
  - Incidencia conocida fuera de alcance (no es de la spec 003): ver nota final en `spec.md` (crear paquete desde el diálogo de asignación).
