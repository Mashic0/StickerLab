# Plan 008 — Cierre de grabación GIF y guardado garantizado

## Objetivo y alcance

Corregir el flujo de finalización de la grabación de stickers animados (GIFs) para:
1. Ceñir la captura estrictamente a la ventana temporal de grabación (máximo 10 s a 13 fps o parada propia temprana), impidiendo fotogramas fuera de ventana.
2. Liberar la compartición de pantalla (`MediaProjection`) en menos de 1 segundo de forma inmediata al finalizar la grabación, retirando la indicación visual en <200 ms y cambiando el botón al estado «Guardando…» con indicador de carga antes de codificar.
3. Discriminar la parada propia de la revocación externa para que el callback `onStop` del sistema no descarte indebidamente grabaciones legítimas.
4. Garantizar el guardado a 13 fps fijos y 512×512 píxeles evaluando la escalera de calidad optimizada (primer intento a calidad 60; si ≤400 KB se intenta 90 y se adopta si ≤500 KB, reteniendo 60 en caso contrario; si está entre 400 y 500 KB se adopta 60; si supera 500 KB se desciende 50 → 40 → 30 adoptando el primero que quepa; omitiendo siempre 80 y 70) sin degradar fluidez ni reducir fps, fallando por tamaño únicamente si en calidad 30 aún supera 500 KB (aviso «No se pudo generar el GIF (máximo 500 KB)») o si expira el límite de 30 s.
5. Implementar consistencia transaccional (sin archivos huérfanos ni registros rotos en BD).

### Matriz de cobertura de requisitos

| Componente / Capa | Requisitos funcionales | Requisitos no funcionales |
| :--- | :--- | :--- |
| **Diagnóstico en emulador (T1)** | Contexto de RF-1, RF-2, RF-5, RF-12, RF-13, RF-14 | RNF-2 |
| **Alineación de tests 007** | Corrección suite existente (espec 007 «Cambios posteriores») | RNF-6 |
| **Reglas de ventana temporal (`RecordingWindowRules`)** | RF-1, RF-2, RF-3 | RNF-1, RNF-6 |
| **Reglas de cierre y precedencia (`RecordingCloseRules`)** | RF-6, RF-7, RF-15, RF-16 | RNF-6 |
| **Escalera de calidad y presupuesto (`AnimatedWebpSizePolicy`)** | RF-12, RF-13, RF-14, RF-21 | RNF-1, RNF-6 |
| **Reglas del botón flotante (`FloatingButtonRules`)** | RF-8, RF-9, RF-10, RF-22 | RNF-4 |
| **Integración en servicio (`FloatingCaptureService`)** | RF-1 a RF-11, RF-15 a RF-23 | RNF-1 a RNF-5 |
| **Persistencia transaccional y timeout (`FloatingCaptureService`)** | RF-17, RF-18, RF-19, RF-20, RF-21 | RNF-5 |
| **Verificación final en emulador (T9)** | RF-1 a RF-23 integrados | RNF-1 a RNF-6 |

---

## Diagnóstico en emulador primero (Contexto y procedimiento T1)

### Diagnóstico previo conocido
- El usuario reportó que antes de la spec 007 una grabación de 10 s guardaba normalmente; tras la spec 007, la compartición de pantalla permanece activa mucho tiempo después de que la cuenta atrás llega a 0 y con frecuencia aparece el error «No se pudo generar el GIF (máximo 500 KB)».
- Causa identificada en el código:
  1. `FloatingCaptureService` invoca `releaseProjectionResources()` dentro de `cleanupAfterGif(...)`, que se ejecuta *después* de codificar.
  2. `AnimatedWebpEncoder` prueba secuencialmente hasta 7 calidades (90 a 30) re-codificando 130 fotogramas completos con `WebPAnimEncoder.assemble`. Esto tarda entre 15 y 30 segundos.
  3. Durante esa codificación, la proyección sigue abierta; si el sistema o el usuario la interrumpen, `MediaProjection.Callback.onStop` pone `discardGifOnFinish = true`, o si la codificación supera el tiempo/memoria, falla.
  4. El bucle de captura evalúa la condición de tiempo al inicio del `while`, pero una captura lenta en el segundo 9.9s añade un fotograma en el segundo 10.2s, acumulando fotogramas fuera de ventana que engordan el WebP.
  5. La suite de pruebas de la spec 007 (`GifRecordingIndicatorRulesTest`) tiene tests que esperan «10 segundos» y 14 sp cuando el código ya usa «10 s» y 12 sp, manteniendo la suite en rojo.

### Procedimiento de reproducción con el MCP de Android (Tarea 1)
1. **Configuración**: Asegurar emulador Android en ejecución mediante el MCP (`android_list_devices` / `android_connect_wifi`).
2. **Despliegue y permisos**: Compilar e instalar la app debug en el emulador (`.\gradlew.bat assembleDebug`). Otorgar permiso de superposición (`SYSTEM_ALERT_WINDOW`) por adb y abrir StickerLab.
3. **Escenario de prueba**:
   - Iniciar interactuador flotante.
   - Pulsar botón -> GIF en movimiento -> autorizar proyección en diálogo del sistema.
   - Definir área de recorte estándar (ej. 300x300 px sobre pantalla con animación fluida o vídeo corto en bucle).
   - Dejar correr la grabación durante los 10 segundos completos hasta que la píldora marque 0.
4. **Qué medir exactamente**:
   - `framesCaptured`: tamaño de `recordingFrames` al salir del bucle.
   - `firstFrameElapsedMs` y `lastFrameElapsedMs`: marca de tiempo relativa del primer y último fotograma respecto a `recordingStartMs`.
   - `projectionReleaseElapsedMs`: tiempo transcurrido desde el fin del bucle hasta la llamada a `releaseProjectionResources()`.
   - `qualityAttempts`: qué niveles de calidad se evalúan (90, 80, ...), tamaño en bytes obtenido en cada nivel y tiempo invertido en cada llamada a `encodeCompressed`.
   - `totalEncodingTimeMs`: tiempo total de la codificación WebP.
   - `onStopTriggered`: si el callback `onStop` de `MediaProjection` fue invocado, en qué instante y qué valor tenía `discardGifOnFinish`.
5. **Evidencia a recolectar**:
   - Volcado de `logcat` filtrado por `FloatingCaptureService`, `AnimatedWebpEncoder` y `MediaProjection`.
   - Capturas de pantalla durante la supuesta fase de «guardado» (para verificar si el icono de proyección de pantalla sigue en la barra de estado).
   - Tamaño del archivo WebP resultante o registro del motivo exacto del Toast de error.
6. **Criterios de discriminación**:
   - **(a) Fotogramas fuera de ventana**: Si `lastFrameElapsedMs > 10_000` o si `framesCaptured > 130`.
   - **(b) Codificación multinivel demasiado lenta**: Si `projectionReleaseElapsedMs > 1000` y el tiempo de codificación supera 10 segundos antes de liberar la proyección.
   - **(c) Contenido que realmente no cabe**: Si la calidad 30 genera un archivo > 512.000 bytes habiendo respetado exactamente los 10 s a 13 fps.

### Datos de diagnóstico medidos en T1 y conclusión
- **Grabación automática de 10 s**:
  - `framesCaptured`: 116 fotogramas.
  - `projectionReleaseElapsedMs`: Proyección liberada 52,2 s después del fin de la grabación.
  - `totalEncodingTimeMs`: Codificación total de 52,1 s.
  - Tamaños medidos en la escalera:
    - Calidad 90 → 979.450 B (>500 KB)
    - Calidad 80 → 753.472 B (>500 KB)
    - Calidad 70 → 617.164 B (>500 KB)
    - Calidad 60 → 563.978 B (>500 KB)
    - Calidad 50 → 518.868 B (>500 KB)
    - Calidad 40 → 457.848 B (≤500 KB, elegida).
- **Grabación manual de ~4,3 s**:
  - `framesCaptured`: 18 fotogramas.
  - Calidad 90 → 169.970 B codificado en 3,7 s.
- **Conclusión de causas**:
  - **Causa (b) confirmada como causa raíz**: La proyección se mantenía activa durante la codificación multinivel completa (52,2 s de retención frente a 52,1 s de codificación).
  - **Hipótesis (a) marginal**: Entraban fotogramas a 10.002 ms en la grabación de 10 s y 27 ms después de la parada manual.
  - **Hipótesis (c) descartada**: No se trataba de contenido imposible de almacenar en ≤500 KB, ya que a calidad 40 cupo (457.848 B, por debajo de 512.000 B).
- **Estimación de tiempo de guardado actualizada**:
  - En la escalera anterior se ejecutaron 6 intentos consecutivos (90, 80, 70, 60, 50, 40) sumando 52,1 s (~8,7 s por intento).
  - Con la escalera optimizada, el caso medido de 10 s evaluará únicamente 3 niveles (60 → 50 → 40, omitiendo siempre 80 y 70), requiriendo ~18 s.
  - Para grabaciones más breves o secuencias con menor complejidad (donde calidad 60 resulte ≤400 KB y se pruebe 90, o 60 quepa directamente), el tiempo será de ~8-16 s.
  - En conclusión, con la escalera optimizada el caso medido queda en ~8-18 s, por debajo del límite de 30 s (RF-21).

---

## Archivos y responsabilidades

### Archivos nuevos
- `../../../StickerLab/app`: Reglas puras para validar timestamps de fotogramas, límites de duración y filtrado estricto dentro de la ventana temporal.
- `../../../StickerLab/app`: Pruebas unitarias JUnit 4 para la ventana temporal de grabación (RF-1, RF-2, RF-3).
- `../../../StickerLab/app`: Reglas puras para clasificar la causa de fin de grabación, precedencia de parada propia frente a `onStop` y descarte/guardado.
- `../../../StickerLab/app`: Pruebas unitarias JUnit 4 para parada propia vs revocación externa (RF-6, RF-7, RF-15, RF-16).
- `../../../StickerLab/app`: Pruebas unitarias JUnit 4 para la escalera de calidad, límites de tamaño y presupuesto de tiempo (RF-12, RF-13, RF-14, RF-21).

### Archivos existentes modificados
- `../../../StickerLab/app`: Actualizar expectativas a formato «N s» y mínimo 12 sp para alinear con la spec 007 actualizada y devolver la suite al verde.
- `../../../StickerLab/app`: Incorporar la escalera de calidad optimizada (60 primero; 90 si ≤400 KB; 60 si 400-500 KB; descenso 50 → 40 → 30 si >500 KB; 80 y 70 omitidas), separando la lógica de decisión pura sin codificar de la evaluación ejecutable con presupuesto de tiempo, sin alterar fps.
- `../../../StickerLab/app`: Añadir reglas de presentación visual y permisos táctiles para el estado `GifFinishing` (`showLoader` en lugar de `visibleText`; estado «Guardando…»).
- `../../../StickerLab/app`: Pruebas unitarias para las acciones y presentación del botón en estado `GifFinishing`.
- `../../../StickerLab/app`: Reordenar cierre (liberar proyección <1 s antes de codificar), comprobación de ventana estricta en el bucle, gestión de `isSelfStopping` en `onStop`, botón «Guardando…» con indicador de carga, guardado transaccional y timeout de 30 s.

---

## Funciones puras nuevas y contratos

Todas las funciones puras se implementan en Kotlin puro JVM, sin dependencias de Android (`Context`, `View`, `WindowManager`, `MediaProjection`).

### 1. Escalera de calidad optimizada con presupuesto (`AnimatedWebpSizePolicy.kt`)
```kotlin
sealed class QualitySelectionResult {
    data class Success(val quality: Int, val sizeBytes: Int) : QualitySelectionResult()
    data class ExceedsLimit(val minQuality: Int, val lastSizeBytes: Int) : QualitySelectionResult()
    data object Timeout : QualitySelectionResult()
    data object Failure : QualitySelectionResult()
}

/**
 * Lógica pura de decisión (sin codificar):
 * Evalúa la escalera de calidad optimizada a partir de un proveedor o mapa de tamaños medidos,
 * sin realizar operaciones de codificación real, E/S ni llamadas al sistema operativo.
 */
fun resolveOptimizedQuality(
    sizeAtQuality: (quality: Int) -> Int?,
    maxSizeBytes: Int = 500 * 1024,          // 512.000 bytes
    headroomThresholdBytes: Int = 400 * 1024  // 409.600 bytes (holgura del 20 %)
): QualitySelectionResult

/**
 * Sobrecarga utilitaria pura sobre mapa de tamaños medidos:
 * Permite resolver directamente a partir de un Map<Int, Int> (calidad -> tamaño en bytes) sin codificar.
 */
fun resolveOptimizedQualityFromMeasuredSizes(
    measuredSizes: Map<Int, Int>,
    maxSizeBytes: Int = 500 * 1024,
    headroomThresholdBytes: Int = 400 * 1024
): QualitySelectionResult = resolveOptimizedQuality(
    sizeAtQuality = { quality -> measuredSizes[quality] },
    maxSizeBytes = maxSizeBytes,
    headroomThresholdBytes = headroomThresholdBytes
)

/**
 * Evaluación ejecutable con presupuesto de tiempo y codificación real:
 * Ejecuta la escalera de calidad optimizada invocando encodeAtQuality solo en las calidades requeridas,
 * verificando el presupuesto de tiempo antes de cada intento.
 */
fun evaluateOptimizedQualityWithBudget(
    maxSizeBytes: Int = 500 * 1024,
    headroomThresholdBytes: Int = 400 * 1024,
    timeBudgetMs: Long = 25_000L,
    currentTimeMs: () -> Long,
    encodeAtQuality: (quality: Int) -> Int?
): QualitySelectionResult
```
- **Entradas**:
  - `sizeAtQuality` / `encodeAtQuality`: función proveedora de tamaño en bytes para un nivel de calidad dado, o lambda de codificación que devuelve el tamaño resultante en bytes (o `null` en caso de error).
  - `measuredSizes`: `Map<Int, Int>` con tamaños medidos previamente por nivel de calidad (permite decidir sin codificar).
  - `maxSizeBytes`: límite máximo permitido (500 * 1024 = 512.000 bytes).
  - `headroomThresholdBytes`: umbral de holgura del 20 % respecto al máximo (400 * 1024 = 409.600 bytes).
  - `timeBudgetMs`: presupuesto máximo de tiempo en ms (por defecto 25.000 ms).
  - `currentTimeMs`: función proveedora de tiempo monotónico (para control determinista en pruebas con timeout).
- **Salida**: `QualitySelectionResult`:
  - `Success(quality, sizeBytes)`: nivel de calidad seleccionado y su tamaño en bytes.
  - `ExceedsLimit(minQuality = 30, lastSizeBytes)`: la calidad mínima (30) aún supera `maxSizeBytes`. Dispara el aviso «No se pudo generar el GIF (máximo 500 KB)».
  - `Timeout`: presupuesto de tiempo agotado antes de finalizar los intentos. Dispara el aviso «Tiempo de procesamiento excedido».
  - `Failure`: la codificación devolvió `null`. Dispara el aviso «No se pudo generar el GIF (máximo 500 KB)».
- **Comportamiento explícito de la escalera optimizada**:
  1. **Primer intento en calidad 60**:
     - Si `size(60) <= headroomThresholdBytes` (≤400 KB): se evalúa calidad 90. Si `size(90) <= maxSizeBytes` (≤500 KB), se adopta **90** (`Success(90, size90)`); si supera 500 KB, se descarta 90 y se conserva/adopta **60** (`Success(60, size60)`).
     - Si `headroomThresholdBytes < size(60) <= maxSizeBytes` (entre 400 KB y 500 KB): se adopta directamente **60** (`Success(60, size60)`) sin evaluar 90 ni descender.
     - Si `size(60) > maxSizeBytes` (>500 KB): se desciende en orden por **50 → 40 → 30**, adoptando el primer nivel cuyo tamaño sea `<= maxSizeBytes`.
     - Si en calidad 30 aún supera `maxSizeBytes`: devuelve `ExceedsLimit(minQuality = 30, lastSizeBytes = size(30))`.
  2. **Omisión estricta de 80 y 70**: Los niveles de calidad 80 y 70 no se evalúan en ninguna circunstancia dentro de esta escalera.
- **Pureza y desacoplamiento**: `resolveOptimizedQuality` y `resolveOptimizedQualityFromMeasuredSizes` contienen toda la lógica algorítmica de decisión sin realizar ninguna codificación real ni invocar librerías nativas, permitiendo pruebas unitarias exhaustivas e instantáneas.

### 2. Ventana temporal de grabación (`RecordingWindowRules.kt`)
```kotlin
data class FrameCaptureRecord(val frameIndex: Int, val timestampMs: Long)

fun isFrameWithinRecordingWindow(
    frameTimestampMs: Long,
    recordingStartMs: Long,
    maxDurationMs: Long = 10_000L,
    stopRequestedMs: Long? = null
): Boolean {
    val elapsed = frameTimestampMs - recordingStartMs
    if (elapsed < 0L) return false
    val effectiveDeadline = if (stopRequestedMs != null) {
        minOf(maxDurationMs, stopRequestedMs - recordingStartMs)
    } else {
        maxDurationMs
    }
    return elapsed <= effectiveDeadline
}

fun filterFramesInWindow(
    frames: List<FrameCaptureRecord>,
    recordingStartMs: Long,
    stopRequestedMs: Long?,
    maxDurationMs: Long = 10_000L
): List<FrameCaptureRecord>
```
- **Entradas**: Marca de tiempo del fotograma, inicio de grabación, duración máxima y marca de tiempo de detención voluntaria (si la hubo).
- **Salida**: Booleano o lista filtrada con fotogramas estrictamente válidos.
- **Pureza**: Función matemática simple sobre enteros `Long`.

### 3. Precedencia de parada propia y resolución de cierre (`RecordingCloseRules.kt`)
```kotlin
enum class OwnStopReason {
    DurationLimit,
    UserStopClick
}

sealed interface RecordingStopState {
    data object Idle : RecordingStopState
    data object Recording : RecordingStopState
    data class OwnStopRequested(val reason: OwnStopReason) : RecordingStopState
}

enum class ProjectionStopClassification {
    Consequence,
    ExternalRevocation
}

enum class RecordingCloseReason {
    DurationLimit,
    UserStopClick,
    ProjectionStopped
}

sealed interface RecordingCloseDisposition {
    data object Save : RecordingCloseDisposition

    /** Todo descarte muestra un texto propio; el servicio nunca lo sobrescribe. */
    sealed interface Discard : RecordingCloseDisposition

    data object DiscardExternalRevocation : Discard

    data object DiscardNoFrames : Discard

    /** RF-16: el recorte quedó invalidado por un cambio geométrico (spec 007 RF-17). */
    data object DiscardGeometryChanged : Discard

    data object DiscardNoMotion : Discard
}

/** Única fuente de verdad del texto que se muestra al descartar una grabación. */
fun recordingDiscardMessage(disposition: RecordingCloseDisposition.Discard): String =
    when (disposition) {
        RecordingCloseDisposition.DiscardExternalRevocation -> "No se pudo completar la captura"
        RecordingCloseDisposition.DiscardNoFrames -> "No se pudo grabar el GIF"
        RecordingCloseDisposition.DiscardGeometryChanged -> "No se pudo determinar el área"
        RecordingCloseDisposition.DiscardNoMotion -> "El área no contiene movimiento"
    }

fun requestOwnStop(
    state: RecordingStopState,
    reason: OwnStopReason
): RecordingStopState = when (state) {
    RecordingStopState.Recording -> RecordingStopState.OwnStopRequested(reason)
    RecordingStopState.Idle,
    is RecordingStopState.OwnStopRequested -> state
}

fun classifyProjectionStop(state: RecordingStopState): ProjectionStopClassification = when (state) {
    is RecordingStopState.OwnStopRequested -> ProjectionStopClassification.Consequence
    RecordingStopState.Idle,
    RecordingStopState.Recording -> ProjectionStopClassification.ExternalRevocation
}

fun resolveRecordingCloseDisposition(
    stopState: RecordingStopState,
    closeReason: RecordingCloseReason,
    framesCount: Int,
    allFramesIdentical: Boolean,
    geometryValid: Boolean
): RecordingCloseDisposition {
    // 1. Revocación externa: evento de proyección sin parada propia previa.
    if (closeReason == RecordingCloseReason.ProjectionStopped &&
        classifyProjectionStop(stopState) == ProjectionStopClassification.ExternalRevocation
    ) {
        return RecordingCloseDisposition.DiscardExternalRevocation
    }
    // 2. Cambio geométrico que invalidó el recorte (prevalece sobre la secuencia vacía).
    if (!geometryValid) {
        return RecordingCloseDisposition.DiscardGeometryChanged
    }
    // 3. Secuencia vacía (o cierre sin grabación registrada como activa).
    if (framesCount <= 0 || stopState == RecordingStopState.Idle) {
        return RecordingCloseDisposition.DiscardNoFrames
    }
    // 4. Falta de movimiento: un único fotograma o todos idénticos.
    if (framesCount == 1 || allFramesIdentical) {
        return RecordingCloseDisposition.DiscardNoMotion
    }
    // 5. Guardar.
    return RecordingCloseDisposition.Save
}
```
- **Entradas**: Estado de parada (inactiva, grabando o parada propia solicitada), motivo de cierre, recuento de fotogramas, si todos son idénticos y si la geometría del recorte sigue siendo válida.
- **Salida**: `Save` o una de las variantes selladas de `Discard` (`DiscardExternalRevocation`, `DiscardNoFrames`, `DiscardGeometryChanged`, `DiscardNoMotion`), ninguna con texto embebido.
- **Texto del aviso**: se obtiene siempre con la función única `recordingDiscardMessage` a partir de la variante de descarte, de modo que el servicio no compone ni sobrescribe mensajes.
- **Orden de resolución**: revocación externa → cambio geométrico → secuencia vacía → falta de movimiento → guardar.
- **Pureza**: Lógica declarativa pura, sin dependencias de Android.

### 4. Presentación y gestos del botón flotante (`FloatingButtonRules.kt`)
```kotlin
data class FloatingButtonPresentation(
    val showLoader: Boolean,
    val showCameraIcon: Boolean,
    val canInitiateCapture: Boolean,
    val canStopRecording: Boolean,
    val allowDrag: Boolean,
    val allowDiscardZone: Boolean
)

fun resolveFloatingButtonPresentation(state: FloatingButtonState): FloatingButtonPresentation = when (state) {
    FloatingButtonState.GifFinishing -> FloatingButtonPresentation(
        showLoader = true,
        showCameraIcon = false,
        canInitiateCapture = false,
        canStopRecording = false,
        allowDrag = true,
        allowDiscardZone = false
    )
    FloatingButtonState.GifRecording -> FloatingButtonPresentation(
        showLoader = false,
        showCameraIcon = true,
        canInitiateCapture = false,
        canStopRecording = true,
        allowDrag = true,
        allowDiscardZone = false
    )
    FloatingButtonState.Available -> FloatingButtonPresentation(
        showLoader = false,
        showCameraIcon = true,
        canInitiateCapture = true,
        canStopRecording = false,
        allowDrag = true,
        allowDiscardZone = true
    )
    else -> FloatingButtonPresentation(
        showLoader = false,
        showCameraIcon = true,
        canInitiateCapture = false,
        canStopRecording = false,
        allowDrag = false,
        allowDiscardZone = false
    )
}
```
- **Pureza**: Mapeo determinista estado -> presentación/gesto.
- **Integración visual (RF-8, RF-23)**: durante `GifFinishing` el servicio oculta el icono de cámara y muestra un `ProgressBar` indeterminado de 28 dp tintado en blanco y centrado sobre el círculo verde del botón. Como el icono pinta ese círculo opaco con elevación 12f, el indicador debe dibujarse a 13f para quedar visible por encima. La descripción accesible del contenedor pasa a «Guardando…» mientras `showLoader` es verdadero.

---

## Algoritmos en pseudocódigo

### 1. Parada propia ordenada (tiempo cumplido o pulsación de usuario)
```
ALGORITMO EjecutarParadaPropia(origen: UserStopClick | DurationLimit):
    // 1. Marcar de inmediato parada propia para precedencia frente a onStop
    isSelfStopping = true
    isRecording = false
    stopTimestampMs = SystemClock.elapsedRealtime()

    // 2. En el hilo principal (en <200 ms):
    ejecutarEnMain {
        removeGifRecordingIndicator() // retira velo, contorno y píldora
        actualizarBotonAEstado(GifFinishing) // Muestra "Guardando…", deshabilita clics, mantiene arrastre
    }

    // 3. Liberar compartición de pantalla en <1 segundo:
    ejecutarEnMain {
        releaseProjectionResources() // virtualDisplay.release(), imageReader.close(), mediaProjection.stop()
        revertToSpecialUse()
    }
    // NOTA: mediaProjection.stop() disparará onStop() del callback.
    // En onStop(): como isSelfStopping == true, NO se activa discardGifOnFinish.

    // 4. Lanzar procesamiento en corrutina con timeout de 30 segundos (Dispatchers.Default/IO):
    scope.launch {
        try {
            withTimeout(30_000L) {
                // Sanitizar fotogramas: excluir los que hayan llegado después de stopTimestampMs o >10s
                val framesValidos = filterFramesInWindow(recordingFrames, recordingStartMs, stopTimestampMs)
                
                val disposicion = resolveRecordingCloseDisposition(
                    stopState = recordingStopState,
                    closeReason = closeReason,
                    framesCount = framesValidos.size,
                    allFramesIdentical = framesValidos.isNotEmpty() && sonIdenticos(framesValidos),
                    geometryValid = geometriaValida
                )
                if (disposicion is RecordingCloseDisposition.Discard) {
                    finalizarConMensaje(recordingDiscardMessage(disposicion))
                    return@withTimeout
                }

                // Escalera de calidad optimizada (60 primero, 90 si holgura ≤400 KB, o descenso 50→40→30; 80/70 omitidas) con presupuesto
                val resultado = evaluateOptimizedQualityWithBudget(
                    maxSizeBytes = 500 * 1024,
                    headroomThresholdBytes = 400 * 1024,
                    timeBudgetMs = tiempoRestante(),
                    currentTimeMs = { SystemClock.elapsedRealtime() }
                ) { q -> encoder.encodeCompressed(framesValidos, GIF_FRAME_DURATION_MS, q) }

                when (resultado) {
                    is Success -> {
                        // Persistencia transaccional
                        guardarArchivoEInsertarEnBD(resultado.bytes)
                    }
                    is ExceedsLimit -> {
                        finalizarConMensaje("No se pudo generar el GIF (máximo 500 KB)")
                    }
                    is Timeout -> {
                        finalizarConMensaje("Tiempo de procesamiento excedido")
                    }
                    is Failure -> {
                        finalizarConMensaje("No se pudo generar el GIF (máximo 500 KB)")
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            finalizarConMensaje("Tiempo de procesamiento excedido")
        } finally {
            isSelfStopping = false
            restablecerBotonHabitualEnMenosDe500ms()
        }
    }
```

### 2. Revocación externa de la proyección
```
CALLBACK MediaProjection.Callback.onStop():
    if (isSelfStopping) {
        // Cierre deliberado como consecuencia de nuestra parada: IGNORAR evento de descarte
        return
    }
    if (isRecording) {
        // Revocación externa involuntaria antes de iniciar parada propia
        isRecording = false
        discardGifOnFinish = true
        removeGifRecordingIndicator()
        releaseProjectionResources()
        cancelarJobGrabacion()
        limpiarTemporales()
        mostrarAviso("No se pudo completar la captura")
        restablecerBotonHabitual()
    }
```

### 3. Guardado transaccional
```
ALGORITMO GuardarTransaccional(bytes: ByteArray):
    var archivoGuardado: File? = null
    try {
        // Paso 1: Escribir archivo físico
        archivoGuardado = ImageUtils.saveStickerToFile(context, bytes, "animated")
        if (archivoGuardado == null || !archivoGuardado.exists()) {
            throw IOException("Fallo al escribir archivo")
        }

        // Paso 2: Insertar en base de datos Room
        val db = StickerLabDatabase.getInstance(context)
        db.stickerDao().insertSticker(
            CapturedSticker(filePath = archivoGuardado.absolutePath, isAnimated = true, ...)
        )

        // Éxito confirmado
        mostrarAviso("¡GIF capturado y guardado en StickerLab!")
    } catch (e: Exception) {
        // En caso de fallo en BD o escritura: no dejar archivos huérfanos
        archivoGuardado?.let { f ->
            try { if (f.exists()) f.delete() } catch (_: Exception) {}
        }
        mostrarAviso("No se pudo guardar el GIF")
    } finally {
        borrarTemporalesResidualesSeguro() // Fallos de borrado residual no propagan excepción
    }
```

---

## Cómo se evitan las trampas conocidas

1. **Evitar descarte falso por `onStop`**:
   - Se introduce el booleano `isSelfStopping` que se activa estrictamente *antes* de detener la proyección (`mediaProjection.stop()`).
   - El `Callback.onStop` verifica `if (isSelfStopping) return`. Así, la detención ordenada nunca activa `discardGifOnFinish = true`.
2. **Evitar capturar fuera de ventana temporal**:
   - En el bucle de captura de `FloatingCaptureService`:
     - Se verifica el tiempo antes de llamar a `captureScreenBitmapSync()`.
     - Inmediatamente después de capturar el bitmap, se vuelve a verificar `SystemClock.elapsedRealtime() - recordingStartMs <= 10_000L`. Si ya transcurrió más de 10 s (o si se solicitó parada), el bitmap capturado se recicla inmediatamente y no se añade a `recordingFrames`.
     - Además, antes de codificar, `filterFramesInWindow` descarta cualquier fotograma fuera del rango permitido.
3. **Liberación de la proyección en <1 s**:
   - En lugar de esperar a que termine la codificación y persistencia en `cleanupAfterGif`, `releaseProjectionResources()` se ejecuta inmediatamente en el momento en que se detiene la captura.
   - La codificación y persistencia ocurren después, como tarea en segundo plano sin recursos de proyección abiertos.

---

## Decisiones justificadas con alternativas descartadas

1. **Liberar la proyección antes de codificar vs después**:
   - **Decisión**: Liberar `mediaProjection`, `virtualDisplay` e `imageReader` inmediatamente al detener la grabación (<1 s), antes de iniciar la codificación WebP.
   - **Alternativa descartada**: Mantener la proyección activa hasta guardar en base de datos.
   - **Justificación**: Mantiene activa innecesariamente la notificación/icono del sistema de compartición de pantalla durante 15-30 s, consume recursos de hardware y expone la grabación a desconexiones del sistema mientras el usuario espera. Cumple estrictamente RF-5 y RNF-2.
2. **Conservar los fotogramas en memoria vs escribirlos a disco**:
   - **Decisión**: Almacenar los fotogramas comprimidos (ByteArrays procesados a 512x512) en la lista `recordingFrames` en memoria.
   - **Alternativa descartada**: Escribir cada frame en disco como archivo temporal.
   - **Justificación**: 130 fotogramas comprimidos ocupan apenas 2 a 4 MB de memoria RAM. Escribir 130 archivos intermedios generaría contención de E/S de almacenamiento flash, ralentizaría la tasa de 13 fps y complicaría la limpieza transaccional ante cancelaciones o caídas.
3. **Escalera de calidad optimizada (60 primero, 90 si holgura ≤400 KB, descenso 50 → 40 → 30) vs evaluar las 7 calidades secuencialmente**:
   - **Decisión**: Iniciar siempre en calidad 60. Si resulta ≤400 KB (holgura del 20 %), evaluar 90 y adoptarlo si cabe en ≤500 KB (reteniendo 60 si supera); si resulta entre 400 y 500 KB, adoptar directamente 60; si excede 500 KB, descender en orden por 50 → 40 → 30 adoptando el primero que quepa en ≤500 KB. Las calidades 80 y 70 se omiten en cualquier circunstancia. Si en calidad 30 no cabe, abortar con aviso «No se pudo generar el GIF (máximo 500 KB)».
   - **Alternativa descartada**: Probar secuencialmente 90 → 80 → 70 → 60 → 50 → 40 → 30.
   - **Justificación**: El diagnóstico medido en T1 demostró que evaluar desde 90 hasta 40 ejecutó 6 codificaciones completas que sumaron 52,1 s, superando el límite de 30 s. Con la escalera optimizada, el mismo caso evalúa únicamente 3 calidades (60 → 50 → 40), reduciendo el tiempo a ~18 s (y a ~8-16 s en casos con holgura o adopción directa de 60), manteniéndose siempre dentro de los 8-18 s estimados y por debajo de los 30 s (RF-21), garantizando máxima calidad visual factible sin demoras excesivas.
4. **Indicador de carga en el botón vs texto «Guardando…» o un aviso**:
   - **Decisión**: Transformar visualmente el botón flotante existente para mostrar un indicador de carga indeterminado (28 dp, blanco, centrado sobre el círculo verde, no modal, permitiendo arrastre), ocultando el icono de cámara y con descripción accesible «Guardando…».
   - **Alternativa descartada**: Mantener el texto visible «Guardando…» o mostrar un diálogo modal o un overlay de pantalla completa.
   - **Justificación**: RF-8 y RF-9 exigen que el botón muestre de forma visible que el procesamiento sigue en curso sin velos modales, sin bloquear el resto de la pantalla, permitiendo arrastrarlo si obstruye (RF-10) y evitando pulsar para nuevas capturas hasta que finalice. El indicador de carga comunica mejor la actividad continua y libera al botón de una tipografía que debía encogerse para caber; RF-23 conserva la retroalimentación para lectores de pantalla mediante la descripción accesible.
5. **Por qué NO se baja fps**:
   - **Decisión**: Mantener estrictamente 13 fps tanto en la captura como en la animación final WebP.
   - **Alternativa descartada**: Reducir la tasa de fotogramas (por ejemplo a 10 o 8 fps) si el archivo supera los 500 KB en calidad 30.
   - **Justificación**: La spec 008 (RF-3, RF-12, RNF-1) y la Constitución prohíben explícitamente degradar la fluidez o recortar fotogramas por debajo de 13 fps; si a 13 fps y calidad 30 no cabe en 500 KB, el comportamiento especificado es no guardar e informar «No se pudo generar el GIF (máximo 500 KB)» (RF-14).

---

## Estrategia de tests

- **Herramienta**: JUnit 4 ejecutado mediante `.\gradlew test` (sin instrumentación Android pesada para las reglas de negocio).
- **Alineación previa de la spec 007**:
  - `GifRecordingIndicatorRulesTest`: actualizar casos de prueba para verificar formato «N s» (ej. «10 s», «1 s», «0 s») y tamaño de texto mínimo 12 sp, resolviendo la discrepancia que actualmente dejaba la suite en rojo.
- **Nuevas suites de pruebas**:
  1. `RecordingWindowRulesTest`:
     - Fotogramas dentro del intervalo `[0, 10_000] ms` son aceptados.
     - Fotograma en `10_001 ms` es rechazado.
     - Parada temprana a los `2_500 ms`: fotograma a `2_400 ms` aceptado, a `2_501 ms` rechazado.
     - Secuencia con hueco o fotogramas tardíos: se recortan estrictamente al límite.
  2. `RecordingCloseRulesTest`:
     - Parada propia con movimiento y geometría válida: `Save`.
     - Evento de parada de proyección con parada propia solicitada: se clasifica como consecuencia, no como revocación, y no descarta.
     - Revocación externa sin parada propia previa: descarte `DiscardExternalRevocation` con «No se pudo completar la captura».
     - Secuencia vacía: descarte `DiscardNoFrames` con «No se pudo grabar el GIF».
     - Falta de movimiento (fotogramas idénticos o 1 fotograma): descarte `DiscardNoMotion` con «El área no contiene movimiento».
     - Fallo geométrico: descarte `DiscardGeometryChanged` con «No se pudo determinar el área», incluso con la secuencia vacía.
  3. `AnimatedWebpSizePolicyTest`:
     - Decisión pura sin codificar: `resolveOptimizedQuality` y `resolveOptimizedQualityFromMeasuredSizes` resuelven correctamente todos los caminos de la escalera a partir de tamaños medidos.
     - Caso holgura: calidad 60 ≤ 400 KB y 90 ≤ 500 KB → adopta 90.
     - Caso holgura con descarte de 90: calidad 60 ≤ 400 KB pero 90 > 500 KB → adopta 60.
     - Caso adopción directa: calidad 60 entre 400 KB y 500 KB → adopta 60 directamente sin evaluar 90 ni descender.
     - Caso descenso: calidad 60 > 500 KB → evalúa 50; si cabe adopta 50; si no, evalúa 40; si cabe adopta 40; si no, evalúa 30.
     - Omisión estricta de 80 y 70: comprobar que 80 y 70 nunca son consultadas bajo ninguna circunstancia.
     - Exceso en calidad mínima: calidad 30 supera 500 KB → devuelve `ExceedsLimit(minQuality = 30)`.
     - Presupuesto de tiempo agotado durante la evaluación: devuelve `Timeout`.
     - Error de codificación (retorno null): devuelve `Failure`.
     - Frecuencia de 13 fps, duración y resolución invariables.
  4. `FloatingButtonRulesTest`:
     - Estado `GifFinishing`: indicador de carga activo (`showLoader`), icono oculto, pulsación ignorada, arrastre >10 px permitido, zona de descarte inactiva.
     - El indicador de carga solo se activa en `GifFinishing`; en el resto de estados `showLoader` es falso.
     - Transición a `Available`: indicador oculto, icono visible, pulsación permitida, zona de descarte activa.

---

## Verificación en emulador con el MCP de Android (Tarea 9)

Pasos detallados de validación en emulador Android una vez implementado el código:
1. **Verificación de suite JVM**: Ejecutar `.\gradlew test` y comprobar que el 100% de los tests pasan.
2. **Compilación y despliegue**: `.\gradlew.bat assembleDebug` e instalación en el emulador.
3. **Prueba de grabación completa (10 s)**:
   - Iniciar interactuador flotante, abrir una fuente con movimiento continuo (ej. animación en navegador o app de reloj con segundero).
   - Iniciar grabación GIF. Observar cuenta atrás en píldora de 10 a 0.
   - En el instante en que llega a 0 s:
     - Comprobar que velo, contorno y píldora desaparecen de inmediato (<200 ms).
     - Comprobar que el botón flotante muestra de inmediato su indicador de carga («Guardando…») y que este se dibuja por encima del círculo verde.
     - Comprobar en la barra de estado de Android que el icono de compartición de pantalla desaparece en <1 s.
     - Durante el estado «Guardando…», pulsar el botón flotante: verificar que no ocurre nada (no se abre diálogo ni nueva captura).
     - Arrastrar el botón flotante >10 px: verificar que se desplaza libremente y que NO aparece la zona de descarte «X».
     - Esperar resultado: comprobar Toast «¡GIF capturado y guardado en StickerLab!».
     - Comprobar que el botón flotante vuelve a su aspecto circular verde habitual en <500 ms.
     - Abrir la app StickerLab en «Capturas»: verificar que el sticker aparece en la lista con badge «GIF», 512×512 píxeles, duración de 10 s fluida a 13 fps y peso menor o igual a 500 KB.
4. **Prueba de detención voluntaria anticipada (~2-3 s)**:
   - Iniciar grabación GIF, esperar a que la píldora marque ~7 s (unos 3 s transcurridos) y pulsar el botón flotante.
   - Verificar cese inmediato de proyección (<1 s), botón con indicador de carga, persistencia exitosa del GIF con duración de ~3 s exactos a 13 fps y ≤500 KB.
5. **Prueba de cancelación**:
   - Iniciar grabación GIF y, mientras el botón muestra el indicador de carga, desplegar la barra de notificaciones y pulsar «Detener captura» del servicio.
   - Verificar cancelación inmediata, aviso «Captura cancelada», ausencia de archivo residual en almacenamiento y ausencia de registro en Room.
6. **Prueba de área sin movimiento**:
   - Grabar un área con imagen estática: verificar notificación «El área no contiene movimiento» y botón restaurado a disponible sin guardar archivo.

---

## Cambios posteriores (2026-12-27)

- Rebranding a StickerLab: el aviso de éxito de RF-17 pasa a ser «¡GIF capturado y guardado en StickerLab!» y la base de datos local es `stickerlab_db` (`StickerLabDatabase`), con la recreación destructiva aceptada y registrada en la spec 001. El resto de este plan no cambia.
