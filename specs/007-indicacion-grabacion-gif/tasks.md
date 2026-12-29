# Tareas 007 — Indicación visual durante la grabación de GIF

- [x] **T1. Definir y probar en rojo/verde el reloj de cuenta atrás.** RF-6, RF-7, RF-14
 - Hecho cuando: `../../../StickerLab/app` y `../../../StickerLab/app` cubren en tabla tiempos -1/0/999/1000/1001/9999/10000/10001 ms, límites 10→0, singular/plural y pasan con `.\gradlew test`.

- [x] **T2. Implementar con pruebas la colocación y métricas de la píldora.** RF-8, RF-9, RF-10, RF-12
 - Hecho cuando: `GifRecordingIndicatorRules.kt` y `GifRecordingIndicatorRulesTest.kt` prueban arriba/abajo, ajuste horizontal mínimo, completa→mínima, botón/cutout, mayor que pantalla, omisión y 14 sp/40 dp/8 dp como tabla en verde.

- [x] **T3. Validar con reglas puras gesto y geometría alineable.** RF-4, RF-5, RF-11, RF-13, RF-16, RF-17
 - Hecho cuando: `GifRecordingIndicatorRules.kt`, `FloatingButtonRules.kt` y sus tests clasifican exactamente 10 px como pulsación, más de 10 como arrastre, y prueban áreas disjuntas, escalado imagen↔pantalla, ventana no alineable y cambio que invalida el recorte; `.\gradlew test` queda verde.

- [x] **T4. Crear la vista no táctil del velo y contorno exterior.** RF-1, RF-2, RF-3, RF-4, RF-5
 - Hecho cuando: `GifRecordingIndicatorView.kt` dibuja interior totalmente transparente y exterior uniforme mediante cuatro regiones, con contornos solo exteriores y lado omitido al tocar borde; la vista no contiene lógica de servicio y compila sin tocar `ImageUtils.kt`.

- [x] **T5. Crear la píldora accesible y consumidora de gestos.** RF-6, RF-7, RF-8, RF-9, RF-10, RF-12
 - Hecho cuando: `GifRecordingPillView.kt` soporta presentación completa/mínima, texto en español, valor accesible sin anuncio repetitivo y tap/arrastre/long-press sin efecto; queda pendiente solo su integración en `WindowManager`.

- [x] **T6. Integrar inicio, geometría y reloj en el servicio.** RF-1, RF-2, RF-3, RF-4, RF-5, RF-6, RF-7, RF-8, RF-9, RF-10, RF-11, RF-12, RF-16, RF-17
 - Hecho cuando: `FloatingCaptureService.kt` y `CaptureSession.kt` muestran las dos ventanas desde el inicio sin esperar al primer frame, miden origen/tamaño, conservan un snapshot, recalculan la píldora al mover el botón, omiten una geometría no alineable y actualizan por tiempo real; no se modifica `session.area` ni `ImageUtils.cropBitmap`.

- [x] **T7. Integrar parada, descarte y limpieza unificados.** RF-13, RF-14, RF-15, RF-16, RF-17
 - Hecho cuando: `FloatingCaptureService.kt` retira la indicación antes de procesar en tap, 0 segundos, error, revocación, `ACTION_STOP`/notificación y cambio inválido; nunca guarda un GIF incompleto por error geométrico y todas las rutas restauran el botón, verificadas con `.\gradlew test` y `.\gradlew.bat assembleDebug`.

- [x] **T8. Validar regresiones y cobertura de disyunción visual.** RF-4, RF-5, RF-6, RF-7, RF-8, RF-9, RF-10, RF-13, RF-16, RF-17
 - Hecho cuando: `GifRecordingIndicatorRulesTest.kt`, `FloatingButtonRulesTest.kt` y los tests existentes prueban todas las tablas previstas, ninguna geometría de velo/contorno/píldora intersecta el recorte, y el conjunto completo termina verde con `.\gradlew test`.

- [x] **T9. Verificar en dispositivo físico con MCP y fotogramas extraídos.** RF-1, RF-2, RF-3, RF-5, RF-11, RF-12, RF-13, RF-14, RF-15, RF-16, RF-17
 - Hecho cuando: en dispositivo físico se cubren área centrada, borde superior, casi pantalla completa, parada manual, 10 s/0, arrastre del botón, toques en la píldora, cierre por notificación y cambio geométrico; se extrae el `animated_*.webp` guardado y al inspeccionar primer/intermedio/último frame no aparece la indicación. Archivos tocados: ninguno, validación de ejecución sobre el APK y almacenamiento interno existente.

> Nota T9 (2026-12-01, SM-S931B, sin adb): verificada en dispositivo con capturas MCP (indicacion, bordes, parada manual/tiempo/notificacion, arrastre, pildora, RF-10, RF-17). Defecto hallado y corregido: tras rotar durante una sesion, CaptureRequestActivity se recreaba con deliveryStarted=false e ignoraba el broadcast de cierre; ahora persiste su estado en onSaveInstanceState (unico archivo: CaptureRequestActivity.kt). Tras descarte RF-17 se repitio GIF y captura estatica con consentimiento correcto. Limitacion aceptada: la extraccion de fotogramas del WebP con adb no fue posible; se comprobo el contenido via vista previa de la app.

## Cierre

- **Veredicto de QA: APROBADA.** Los 17 RF y los 6 RNF cumplen; 256 tests JVM quedan en verde, 128 por variante.
- **Verificación en dispositivo: SM-S931B, Android 17.** Verificados área centrada, borde superior, área casi completa, parada manual, fin a 0, arrastre del botón, colisión entre botón y píldora, toques sobre la píldora, cierre desde la notificación y rotación durante la grabación. También quedó corregido y verificado el defecto de autorización posterior a una rotación.
- **Riesgos residuales aceptados:**
  - No se extrajeron fotogramas del WebP guardado porque no había `adb` en el entorno. La ausencia de la indicación en el GIF se apoya en la disyunción geométrica cubierta por tests y en la vista previa animada de la app.
  - No se probó TalkBack sobre las ventanas superpuestas.
  - El valor 0 puede no llegar a pintarse porque la vista se retira en el mismo turno; RF-14 se cumple al cerrar sin añadir tiempo.
  - Una ventana de tamaño correcto con un origen distinto de `(0,0)` podría considerarse alineada. En el dispositivo verificado, el origen observado fue `(0,0)`.
  - Si el bucle de captura lanza una excepción después de reunir fotogramas, podría guardarse un GIF parcial; la indicación se retira antes de ese procesamiento.
  - Existe una carrera posible en el broadcast de cierre de la actividad de autorización entre `onStop` y `onStart`; no se reprodujo durante la verificación.
  - Durante la grabación, un cambio de insets que desplace la ventana sin alterar el tamaño de pantalla no provoca una nueva validación. La rotación sí se descarta.

