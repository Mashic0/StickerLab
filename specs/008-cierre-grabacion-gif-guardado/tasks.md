# Tareas 008 — Cierre de grabación GIF y guardado garantizado

- [x] **T1. Diagnóstico de reproducción en emulador sin tocar producción.** RF-1, RF-2, RF-5, RF-12, RF-13, RF-14
  - Reproducir el flujo de grabación de GIF de 10 s en un emulador Android utilizando el MCP de Android. Medir número de fotogramas capturados, timestamps de inicio/fin, duración de codificación por nivel de calidad en `AnimatedWebpEncoder`, tiempo de liberación de la proyección y comportamiento de `onStop`. Recoger evidencia (`logcat`, capturas y tamaños) y determinar con certeza si el fallo responde a fotogramas fuera de ventana, lentitud de la codificación multinivel o revocación espuria en `onStop`.
  - Archivos involucrados: ninguno modificado (solo instrumentación/logs temporales o diagnóstico MCP).
  - Hecho cuando: se complete el informe de diagnóstico con las métricas medidas en emulador y la confirmación explícita de la causa raíz (confirmado: causa (b) por proyección retenida 52,2 s durante codificación multinivel de 116 fotogramas en 52,1 s; fotogramas marginales fuera de ventana a 10.002 ms y 27 ms tras parada manual; causa (c) descartada porque a calidad 40 cupo en 457.848 B).

- [x] **T2. Alinear la suite de pruebas de la spec 007 a «N s» y 12 sp.** RF-7, RNF-4, RNF-6 (spec 007)
  - Actualizar `GifRecordingIndicatorRulesTest.kt` para adaptar las aserciones de cuenta atrás al formato «N s» (ej. «10 s», «1 s», «0 s») y el umbral de tamaño de texto mínimo a 12 sp, alineando los tests con el código de producción y los cambios posteriores aprobados de la spec 007.
  - Archivos involucrados: `../../../StickerLab/app`.
  - Hecho cuando: `.\gradlew test` ejecute con éxito los 256 tests existentes de la spec 007 sin ningún fallo en rojo.

- [x] **T3. Reglas puras y tests para la ventana temporal estricta de grabación.** RF-1, RF-2, RF-3
  - Crear `RecordingWindowRules.kt` y su suite `RecordingWindowRulesTest.kt` con funciones puras para validar fotogramas individuales y secuencias dentro de `[startMs, startMs + maxDurationMs]` o parada voluntaria, rechazando cualquier fotograma posterior al instante de parada o superior a 10 s.
  - Archivos involucrados: `../../../StickerLab/app`, `../../../StickerLab/app`.
  - Hecho cuando: las pruebas unitarias verifiquen en verde la inclusión estricta de fotogramas dentro de la ventana temporal y el descarte de cualquier fotograma tardío.

- [x] **T4. Reglas puras y tests para la precedencia de parada propia y resolución de cierre.** RF-6, RF-7, RF-15, RF-16
  - Crear `RecordingCloseRules.kt` y su suite `RecordingCloseRulesTest.kt` con funciones puras para resolver la disposición de cierre: discriminar parada propia de revocación externa de la proyección (asegurando que la parada propia nunca descarte la captura), y verificar condiciones de descarte por falta de movimiento o fallo geométrico con los textos exactos.
  - Archivos involucrados: `../../../StickerLab/app`, `../../../StickerLab/app`.
  - Hecho cuando: las pruebas unitarias validen en verde que una parada propia deliberada no es descartada por `onStop`, mientras que una revocación externa involuntaria previa sí se descarta con «No se pudo completar la captura».

- [x] **T5. Reglas puras y tests para la escalera de calidad optimizada con presupuesto de tiempo.** RF-12, RF-13, RF-14, RF-21
  - Actualizar `AnimatedWebpSizePolicy.kt` e implementar `AnimatedWebpSizePolicyTest.kt` con funciones puras para la escalera de calidad optimizada a 13 fps fijos: evaluar primero calidad 60; si ≤400 KB (holgura del 20 %) intentar 90 adoptándolo si ≤500 KB o reteniendo 60 en caso contrario; si entre 400 y 500 KB adoptar directamente 60; si >500 KB descender por 50 → 40 → 30 adoptando el primero que quepa ≤500 KB; omitir siempre 80 y 70 en cualquier circunstancia. Separar la lógica pura de decisión sin codificar de la evaluación ejecutable con presupuesto de tiempo global y aviso «No se pudo generar el GIF (máximo 500 KB)» si calidad 30 aún supera 500 KB.
  - Archivos involucrados: `../../../StickerLab/app`, `../../../StickerLab/app`.
  - Hecho cuando: las pruebas unitarias verifiquen en verde la lógica pura de la escalera optimizada (decisión por tamaños medidos), la adopción de 90 o retención de 60 ante holgura ≤400 KB, adopción directa de 60, descenso 50→40→30, omisión estricta de 80 y 70 en todo escenario, el descarte cuando calidad 30 excede el límite y el corte por presupuesto de tiempo sin degradar fps.

- [x] **T6. Reglas puras y tests para la presentación y gestos del botón flotante («Guardando…»).** RF-8, RF-9, RF-10, RF-22
  - Actualizar `FloatingButtonRules.kt` e incorporar pruebas en `FloatingButtonRulesTest.kt` para clasificar la presentación visual y las restricciones táctiles en estado `GifFinishing` (indicador de carga, sin icono de cámara, toques de nueva captura ignorados, arrastre >10 px permitido, zona de descarte inactiva).
  - Archivos involucrados: `../../../StickerLab/app`, `../../../StickerLab/app`.
  - Hecho cuando: las pruebas unitarias validen en verde que el estado `GifFinishing` configura correctamente su presentación (indicador de carga activo y solo en ese estado, según la enmienda T12), ignora pulsaciones y permite arrastrar el botón sin activar la zona de descarte.

- [x] **T7. Integración en el servicio: parada propia ordenada, cese estricto y liberación inmediata de proyección.** RF-1, RF-2, RF-4, RF-5, RF-6, RF-7
  - Modificar `FloatingCaptureService.kt` para: (1) comprobar el tiempo antes y después de cada captura en el bucle sincronizado de 13 fps y descartar cualquier fotograma que supere el tiempo límite; (2) marcar `isSelfStopping = true` y retirar la indicación en <200 ms; (3) invocar `releaseProjectionResources()` en <1 s inmediatamente al finalizar la grabación antes de codificar; (4) ignorar el descarte en `MediaProjection.Callback.onStop` cuando `isSelfStopping` sea verdadero.
  - Archivos involucrados: `../../../StickerLab/app`.
  - Hecho cuando: la compartición de pantalla se libere en <1 s tras terminar la grabación, el bucle no adquiera fotogramas fuera de ventana y el callback `onStop` no marque descarte ante una parada deliberada.

- [x] **T8. Integración en el servicio: botón «Guardando…», guardado transaccional y límite de 30 s.** RF-8, RF-9, RF-10, RF-11, RF-17, RF-18, RF-19, RF-20, RF-21
  - Modificar `FloatingCaptureService.kt` para: (1) actualizar el botón flotante al estado «Guardando…» con indicador de carga durante `GifFinishing` (enmienda T12) e ignorar clics permitiendo el arrastre; (2) envolver la codificación y persistencia con `withTimeoutOrNull(30_000L)` para cancelar por exceso de tiempo; (3) aplicar persistencia transaccional (si falla la inserción en Room, eliminar el archivo físico recién escrito); (4) cancelar de inmediato si el usuario desactiva el servicio; (5) restablecer el botón flotante al estado disponible habitual en <500 ms tras completar.
  - Archivos involucrados: `../../../StickerLab/app`.
  - Hecho cuando: el botón muestre su indicador de carga («Guardando…») durante la codificación, no queden archivos huérfanos ante fallos de persistencia, se aborte con aviso ante timeout de 30 s y el botón retorne a disponible en <500 ms.

- [x] **T9. Verificación de extremo a extremo en emulador con MCP de Android.** RF-1 a RF-23, RNF-1 a RNF-6
  - Depende de T10 (conservar la duración real en la codificación) y de T11 (aceptar ventanas de indicación menores que la pantalla). Ejecutar la suite completa `.\gradlew test` (todos los tests en verde). Desplegar en el emulador Android mediante el MCP. Grabar un GIF de 10 s y uno de duración reducida (~2-3 s): comprobar liberación de proyección <1 s, botón con indicador de carga «Guardando…», arrastre del botón durante el guardado, archivo resultante en «Capturas» a 13 fps nominales y ≤500 KB, duración real coincidente con el tiempo grabado sin deriva de redondeo ni aceleración, cancelación desde la notificación y ausencia de errores falsos de tamaño.
  - Archivos involucrados: ninguno modificado (solo validación y reporte).
  - Hecho cuando: la verificación en emulador confirme el guardado exitoso a 13 fps nominales ≤500 KB con duración exacta grabada, la liberación inmediata de la proyección y el cumplimiento de los 23 RFs sin regresiones. Verificado en emulador (Android 17, 1080×2400): parada manual a ~4 s con «UserStopClick», 7 fotogramas, 4391 ms y 22 930 B; grabación de 10 s con 10 000 ms exactos, 63/51 fotogramas y 485 542/472 506 B (≤500 KB); liberación de proyección en 159–368 ms (<1 s); «Guardando…» cancelado desde la notificación sin registro ni archivo huérfano (BD 61 capturas/45 animadas, máx. id 66 antes y después; 61 archivos sin cambios); 322 ejecuciones JVM en verde y `assembleDebug` correcto.

- [x] **T10. Conservar la duración real en la codificación.** RF-1, RF-2, RF-3, RF-12, RF-13
  - Guardar el instante real de cada fotograma y usarlo para los tiempos del archivo final. Implementar una función pura que calcule las duraciones por fotograma a partir de los instantes y la duración total, garantizando suma exacta y sin deriva por redondeo. Crear tests unitarios. Codificar la animación usando los tiempos reales sin duplicar fotogramas, sin cambiar las dimensiones de 512×512 ni el límite de 500 KB de la escalera de calidad optimizada.
  - Archivos involucrados: `../../../StickerLab/app`, `../../../StickerLab/app`, `../../../StickerLab/app`, `../../../StickerLab/app`.
  - Hecho cuando: un archivo de una grabación detenida a ~4 s dura 4 s ± 1 fotograma; una de 10 s dura 10 s ± 1 fotograma; la suma de duraciones por fotograma es exactamente la duración total, sin deriva de 120 ms en 130 fotogramas. Implementada con `FrameDurationRules.kt` / `calculateFrameDurationsMs`, captura de `bytes + captureElapsedMs`, `GIF_CAPTURE_FPS` nominal, duraciones reales al encoder y eliminación de `GIF_FRAME_DURATION_MS`; 316 ejecuciones JVM en verde.

- [x] **T11. Aceptar ventanas de indicación menores que la pantalla.** RF-1, RF-2, RF-4, RF-6, RF-16 (spec 007); RF-4, RF-5 (spec 008)
  - Relajar la regla pura de geometría para aceptar ventanas de tamaño positivo distintas del tamaño de pantalla; recortar el área a la intersección con la ventana; dibujar velo y contorno solo en la parte representable y omitir los lados del contorno que quedan fuera; mantener la invalidación del recorte cuando cambian los tamaños. Tests de la regla pura: ventana menor con área dentro, ventana con origen desplazado, área parcialmente fuera, área totalmente fuera, y los casos ya existentes de cambio de tamaño.
  - Archivos involucrados: `../../../StickerLab/app`, `../../../StickerLab/app`.
  - Hecho cuando: con una ventana de 1080×2337 en una pantalla de 1080×2400 y un área de 540×540 centrada, la regla devuelve indicación visible con velo y contorno correctos (y no «no disponible»), verificado por test unitario. Implementada: `validateGifIndicatorGeometry` acepta ventanas menores que la pantalla, recorta a la intersección y omite lados no representables; 322 ejecuciones JVM en verde y confirmación visual en emulador.

- [x] **T12. Sustituir el texto «Guardando…» por un indicador de carga en el botón flotante (enmienda).** RF-8, RF-23, RNF-4
  - Reemplazar `FloatingButtonPresentation.visibleText` por `showLoader` en `FloatingButtonRules.kt`; en `FloatingCaptureService.kt` sustituir el `TextView` por un `ProgressBar` indeterminado de 28 dp blanco, centrado sobre el círculo verde del botón y dibujado a elevación 13f (el icono que pinta el círculo está a 12f); ocultar el icono de cámara durante `GifFinishing` y exponer `contentDescription` «Guardando…». Actualizar `FloatingButtonRulesTest.kt` a `showLoader`, incluido que el indicador solo aparece en `GifFinishing`.
  - Archivos involucrados: `../../../StickerLab/app`, `../../../StickerLab/app`, `../../../StickerLab/app`.
  - Hecho cuando: el botón muestra un indicador de carga animado y visible durante el guardado, el icono de cámara queda oculto, la descripción accesible es «Guardando…», el indicador solo se activa en `GifFinishing` y `.\gradlew test` queda en verde.
  - Verificado en emulador (2026-12-12, Android 17, 1080×2400): tras la parada manual el botón oculta la cámara y muestra el spinner circular blanco animado durante ~2,5 s (par de capturas del círculo con diferencia media 28,72; frames en ángulo distinto) y luego recupera el icono de cámara; el GIF se guarda correctamente. 336 ejecuciones JVM en verde.

## Cierre

- **Fecha y veredicto: 2026-12-08, APROBADA por el revisor en la segunda vuelta.**
- **Resumen de lo implementado:**
  - **Ventana temporal:** `RecordingWindowRules` filtra cada fotograma contra `[inicio, inicio + 10 s]` o el instante de parada propia; el bucle de captura comprueba el tiempo antes y después de cada captura y recicla el fotograma tardío.
  - **Precedencia parada/revocación:** `RecordingCloseRules` clasifica `ownStop` y `onStop`; la parada propia nunca descarta la captura y la liberación de la proyección es idempotente.
  - **Duraciones reales:** `FrameDurationRules.calculateFrameDurationsMs` deriva los tiempos por fotograma de los instantes reales de captura, con suma exacta; se eliminó el `1000/13` fijo y `GIF_FRAME_DURATION_MS`.
  - **Escalera optimizada:** 60 → (90 solo si a 60 resulta ≤400 KB) → 50 → 40 → 30, omitiendo siempre 80 y 70, con presupuesto de tiempo y sin degradar fps.
  - **Botón «Guardando…»:** `FloatingButtonRules` define la presentación `GifFinishing` (indicador de carga en lugar del icono, clics ignorados, arrastre permitido, sin zona de descarte); desde la enmienda T12 el botón muestra un `ProgressBar` indeterminado visible sobre el círculo verde, con descripción accesible «Guardando…».
  - **Guardado transaccional:** si falla la inserción en Room se borra el WebP recién escrito; no quedan archivos huérfanos ni registros rotos.
  - **Timeout:** `withTimeout(30_000)` sobre codificación y persistencia, con aviso «Tiempo de procesamiento excedido» y rollback.
  - **Geometría tolerante:** la indicación se muestra con ventanas menores que la pantalla, recortando área, velo y contorno a la intersección.
  - **Limpieza posterior:** se eliminó el texto de respaldo duplicado e inalcanzable de la rama de fallo de codificación; el aviso procede siempre de `optimizedEncodingFailureMessage`.
- **Verificación:** 336 ejecuciones JVM en verde (168 por variante) y `assembleDebug` en verde. En emulador (Android 17, 1080×2400): proyección liberada en 2-50 ms; GIF de 10 s con 10.000 ms exactos; parada manual de 3,7-4,4 s con 7-9 fotogramas; indicador de carga animado durante el guardado (enmienda T12); cancelación desde la notificación sin archivo huérfano ni registro en Room; indicación visual visible; captura estática correcta.
- **Pendientes y riesgos aceptados:**
  - ✅ **Reconfirmado en dispositivo físico el 2026-12-09** (Samsung SM-S931B, Android 17): reciclado por fotograma del camino por intento OK — auto 10 s: 310.200 B (302,9 KB), 512×512, 85 ANMF, 49 payloads distintos, 10.000 ms exactos; manual ~4,09 s: 250.536 B (244,7 KB), 34 ANMF, 34/34 distintos, 4.103 ms (+13 ms); sin payloads <40 B, runs idénticos ni std<2.
    Indicación retirada +14/+22 ms y +4 ms (<200 ms) y proyección liberada +65/+96 ms (<1 s), sin crash ni ANR. Observaciones aceptadas (no bloqueantes): 8,5 fps efectivos frente a 13 nominales (la duración total es exacta; es la tasa de captura del dispositivo) y ventana de `CaptureRequestActivity` +197/+229 ms en retirarse.
    Residual no bloqueante: sin log por nivel de calidad (el nivel se infiere por tamaño) y rama 50→40→30 no ejercitada porque ambos GIF caen en 60→90. Geometría ya validada antes en emulador: velo [0,103][1080,2340] no tapa la barra de estado y las ventanas flotantes son menores que la pantalla.
    Evidencias: `%Temp%\opencode\whatsticker-qa\reconfirm-008\` (esc1-2.webp, esc2-2.webp, timeline-esc1-2.json, timeline-esc2-2.json, logcat-esc1-2-full.txt, logcat-esc2-2-full.txt, esc1-crop.xml, esc2-crop.xml, esc1-crop-windows.txt, esc2-crop-windows.txt, run2.py).
  - Posible carrera entre el toque de parada y un `onStop` externo simultáneo; en emulador no se reprodujo.

## Cambios posteriores

- 2026-12-27 — Rebranding a StickerLab (spec 008, «Cambios posteriores»): el aviso de éxito de RF-17 que verifican estas tareas pasa a ser «¡GIF capturado y guardado en StickerLab!» y la base de datos local es `stickerlab_db` (`StickerLabDatabase`), con la recreación destructiva aceptada y registrada en la spec 001. Ninguna otra comprobación de estas tareas cambia.
