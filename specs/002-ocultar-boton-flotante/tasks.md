# Tareas 002 — Ocultar botón flotante mediante zona de descarte

- [x] **T1. Definir y probar las reglas puras de arrastre, zona y límites visibles.** RF-1 a RF-4, RF-6 a RF-9, RF-15, RF-16; RNF-2, RNF-4, RNF-5
  - Objetivo: expresar fuera de Android el umbral de más de 10 px, el centro del botón, la pertenencia a la zona, la disponibilidad por estado y el recolocado más cercano.
  - Archivos: `../../../StickerLab/app`, `../../../StickerLab/app`.
  - Notas técnicas: usar datos Kotlin simples; cubrir exactamente 10 px, más de 10 px en cada eje, bordes de la zona y clamping en los cuatro extremos con insets.
  - Hecho cuando: todas las reglas puras tienen pruebas JVM de camino válido y bordes, y `.\gradlew test` finaliza correctamente.

- [x] **T2. Crear la vista no táctil de zona de descarte con estados visuales y accesibles.** RF-2 a RF-4, RF-17, RF-18; RNF-1, RNF-2
  - Objetivo: mostrar una X centrada, el estado resaltado y la información accesible sin recibir el gesto que pertenece al botón.
  - Archivos: `../../../StickerLab/app`.
  - Notas técnicas: seguir el patrón de vista custom de `CropOverlaySelectionView`; usar textos en español, descripción «Soltar para desactivar botón flotante», anuncio de resaltado y configuración no táctil.
  - Hecho cuando: la vista representa los estados normal y resaltado, dispone de área efectiva de al menos 48 dp y no consume toques ajenos.

- [x] **T3. Integrar el arrastre, la zona y el recolocado en el botón flotante disponible.** RF-1 a RF-4, RF-6 a RF-9, RF-15; RNF-2, RNF-4
  - Objetivo: conservar pulsación frente a arrastre, mostrar/actualizar/retirar la zona y limitar el botón al área visible utilizable.
  - Archivos: `../../../StickerLab/app`.
  - Notas técnicas: obtener límites e insets actuales por gesto; aplicar los helpers de T1 al mover y soltar; evaluar exclusivamente el centro; tratar `ACTION_CANCEL` como cancelación de arrastre.
  - Hecho cuando: el botón se recoloca en límites utilizables, solo muestra la zona tras superar el umbral y una soltada fuera conserva el botón sin iniciar captura.
  - Validado: en SM-S931B, soltar fuera de la zona conserva el botón donde se soltó con el servicio activo; arrastrar al extremo inferior derecho lo recoloca totalmente visible sobre la barra de gestos; el usuario confirmó que la zona «X» aparece y se resalta durante el arrastre.

- [x] **T4. Conectar el descarte al ciclo de parada completa y a la limpieza de superposiciones.** RF-5, RF-7, RF-13, RF-14, RF-16, RF-17; RNF-3
  - Objetivo: hacer que una soltada dentro ejecute la misma parada completa que los controles existentes y que toda limpieza retire la zona de forma idempotente.
  - Archivos: `../../../StickerLab/app`.
  - Notas técnicas: reutilizar `ACTION_STOP`; retirar zona antes de detener, al destruir, al cancelar y al cambiar sesión; mantener `_isRunning` como fuente de la representación existente y no modificar datos persistidos.
  - Hecho cuando: descartar retira botón, zona, notificación y sesión; el servicio queda detenido y al volver o recrear la pantalla se muestran «Botón Flotante Detenido» y «Activar».
  - Validado: soltar dentro de la zona «X» (repetido varias veces) detiene el servicio y desaparecen notificación y overlay; la app muestra «Botón Flotante Detenido» con «Activar».

- [x] **T5. Bloquear la zona durante captura, GIF y finalización transitoria.** RF-10 a RF-12, RF-16, RF-17
  - Objetivo: proteger el flujo aprobado de la spec 001 y evitar que el procesamiento o limpieza de GIF habilite el descarte antes de tiempo.
  - Archivos: `../../../StickerLab/app`.
  - Notas técnicas: usar una condición única de disponibilidad que abarque autorización, selector, estática, grabación, procesamiento y limpieza; durante GIF, el arrastre solo desplaza el botón y no evalúa la zona.
  - Hecho cuando: estática, autorización, selector, GIF y su limpieza no muestran ni aceptan la zona; tras la limpieza completa vuelve a habilitarse y no aparece junto al selector ni en una captura.
  - Validado: durante un GIF en grabación («Grabando GIF…») soltar el botón en el centro de la zona no detiene el servicio; justo tras terminar ese GIF (descartado por no tener movimiento, nada guardado) la misma suelta sí lo detiene, así que la zona no queda bloqueada.

- [x] **T6. Verificar la integración de estado de la pantalla de capturas sin alterar los controles existentes.** RF-5, RF-13, RF-14, RF-18
  - Objetivo: confirmar que el estado observable del servicio conserva el texto y control exigidos, y ajustar únicamente si la representación no se actualiza al volver o recrear.
  - Archivos: `../../../StickerLab/app` (solo si es necesario), `../../../StickerLab/app` (solo si es necesario).
  - Notas técnicas: no duplicar estado local ni añadir persistencia; mantener disponibles el control de aplicación y la acción «Detener» de notificación como alternativa accesible.
  - Hecho cuando: después del descarte la pantalla muestra «Botón Flotante Detenido» y «Activar» al abrirse o recrearse, y una nueva activación coloca el botón en su posición inicial.
  - Validado: sin cambios de código (la pantalla observa `FloatingCaptureService.isRunning`); tras el descarte se observa «Botón Flotante Detenido» con «Activar».

- [x] **T7. Ejecutar verificaciones y validar manualmente la zona de descarte en el dispositivo físico.** RF-1 a RF-18; RNF-1 a RNF-5
  - Objetivo: comprobar regresiones del flujo de captura, accesibilidad y geometría en el dispositivo objetivo.
  - Archivos: `specs/002-ocultar-boton-flotante/tasks.md`.
  - Notas técnicas: ejecutar `.\gradlew test` y `.\gradlew.bat assembleDebug`; en `RFCY7248BSJ` (Samsung SM-S931B, Android 17/API 37) comprobar descarte, soltada fuera, cancelación, bordes e insets, estática, autorización, selector, GIF, limpieza, captura sin X y TalkBack/controles alternativos.
  - Hecho cuando: las verificaciones ejecutadas quedan registradas con su resultado, no se detectan regresiones del flujo de captura y la validación manual cubre todos los criterios de finalización aplicables.
  - Validado: `.\gradlew test` → BUILD SUCCESSFUL (tareas de test UP-TO-DATE, sin cambios de código); `.\gradlew.bat assembleDebug` → BUILD SUCCESSFUL. Validación manual en SM-S931B (Android 17) según T3–T6; la zona «X» no sale en capturas ADB (Samsung fuerza alpha 0.80 en ventanas no táctiles), confirmada visualmente por el usuario.
