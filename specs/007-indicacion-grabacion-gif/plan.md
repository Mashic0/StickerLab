# Plan 007 — Indicación visual durante la grabación de GIF

## Objetivo y alcance

Añadir una indicación no modal durante la grabación: interior sin alterar, exterior oscurecido, contorno exterior y cuenta atrás. La implementación conservará el encuadre, 10 segundos, 13 fps, 130 fotogramas, validaciones y formato del GIF vigentes. No se modifica la selección ni el botón flotante, y no se añaden dependencias.

Cobertura por parte:
- Reglas puras de tiempo: RF-6, RF-7, RF-14.
- Reglas puras de colocación y métricas de la píldora: RF-8, RF-9, RF-10, RF-12; RNF-4.
- Regla pura del gesto del botón: RF-10, RF-11, RF-13.
- Regla pura de geometría alineable: RF-4, RF-5, RF-16, RF-17; RNF-1, RNF-2, RNF-3.
- Vistas superpuestas y ciclo del servicio: RF-1 a RF-5, RF-11, RF-12, RF-15.
- Integración de grabación, parada y limpieza: RF-6, RF-13, RF-14, RF-15, RF-17; RNF-6.
- Pruebas JVM y verificación en dispositivo: RNF-5 y criterios de finalización de la spec.

## Archivos y responsabilidades

### Archivos nuevos

- `../../../StickerLab/app`: tipos y funciones puras para cuenta atrás, etiqueta, colocación, métricas, geometría visual y continuación/abandono de la grabación. Cubre RF-4 a RF-10 y RF-16/RF-17 sin depender de Android.
- `../../../StickerLab/app`: `View` de pantalla completa que dibuja únicamente cuatro regiones de velo exterior y trazos exteriores; transparente sobre el interior. Cubre RF-1 a RF-5 y RNF-2/RNF-3. Se aloja con `WindowManager`.
- `../../../StickerLab/app`: `View` pequeña para la píldora completa/mínima, accesibilidad y consumo no operativo de toques. Cubre RF-6 a RF-10, RF-12 y RNF-4.
- `../../../StickerLab/app`: tablas JUnit 4 para tiempo, colocación, métricas y geometría. Cubre RF-6 a RF-10, RF-16/RF-17 y RNF-5.

### Archivos existentes modificados

- `../../../StickerLab/app`: añade la clasificación pura de gesto Tap/Drag delegando al umbral estricto vigente. Cubre RF-11 y RF-13.
- `../../../StickerLab/app`: amplía las tablas con el umbral exacto, subpíxel y ambos signos. Cubre RF-13.
- `../../../StickerLab/app`: conserva junto al rectángulo final inmutable los tamaños de pantalla e imagen de la captura en el momento de confirmar. No cambia el rectángulo ni lo persiste. Cubre RF-16/RF-17.
- `../../../StickerLab/app`: muestra/actualiza/retira las dos ventanas, controla el tick por tiempo real, integra movimiento del botón, descarta sesiones inválidas y unifica cada ruta de cierre. Cubre RF-1 a RF-17.

### Archivos estudiados pero sin cambios previstos

- `CropOverlaySelectionView.kt`: sigue midiendo y devolviendo la geometría una vez al confirmar.
- `CaptureRules.kt`: se conserva `toCaptureRect`; no se invoca de nuevo durante la grabación.
- `ImageUtils.kt`: sigue recortando directamente con `CaptureSession.area`; no recibe offsets ni la indicación.
- `FloatingDiscardZoneView.kt`: sirve solo como patrón de ciclo de vida y `WindowManager`; no participa durante la grabación.

## Funciones puras y contratos

Todo lo de esta sección es Kotlin JVM puro; no recibe `Context`, `View`, `WindowManager`, `Handler` ni `Canvas`.

### Tiempo restante y etiqueta

Firma:

`fun remainingRecordingTime(elapsedMs: Long, maxDurationMs: Long = 10_000L): RecordingTime`

Entrada: tiempo monotónico transcurrido. Salida: `RecordingTime(secondsRemaining: Int, completeLabel: String)`. La implementación limita el intervalo a `[0,10]` y redondea hacia arriba los segundos pendientes: `(duración restante en ms + 999) / 1000`. `completeLabel` usa `"1 segundo"` solo para 1 y `"N segundos"` para los demás; el valor 0 también existe. Sin depender del número de fotogramas capturados.

### Colocación de la píldora

Firma concreta:

`fun decideGifPillPlacement(
    selectedArea: IntRect,
    completePillSize: IntSize,
    compactPillSize: IntSize,
    screenSize: IntSize,
    floatingButtonBounds: IntRect,
    cutoutExclusions: List<IntRect> = emptyList(),
    outsideGapPx: Int = 0
): GifPillPlacement`

Salida sellada: `GifPillPlacement.Complete(bounds: IntRect, edge: PillEdge)`, `Compact(...)` u `Omitted`. Se prueba primero completa arriba, luego completa abajo; si ambas fallan, mínima arriba y mínima abajo. Cada candidato se centra respecto del área y se desplaza horizontalmente solo lo imprescindible para estar dentro de pantalla. Es válido solo si está entero fuera del área, dentro de pantalla, sin intersección con el botón ni con un recorte excluido. `outsideGapPx` separa la píldora del área.

Pura y complementaria para las métricas mínimas:

`fun validCompactPillMetrics(
    textSizeSp: Float,
    visibleHeightDp: Float,
    internalPaddingDp: Float
): Boolean`

Comprueba 14 sp, 40 dp y 8 dp como mínimos; el código de vista aportará valores que superen la comprobación.

### Clasificación del gesto

Firma en `FloatingButtonRules.kt`:

`fun classifyFloatingButtonGesture(deltaX: Float, deltaY: Float, thresholdPx: Int = 10): ButtonGesture`

Salida: `ButtonGesture.Tap` si ninguno de los ejes supera estrictamente 10 px, o `ButtonGesture.Drag` en caso contrario. `isEffectiveDrag` se conserva como interfaz vigente y delega en el mismo criterio para no duplicar reglas.

### Geometría alineable y correspondencia del recorte

Firma concreta:

`fun validateGifIndicatorGeometry(
    areaInCaptureImage: IntRect,
    captureImageSizeAtStart: IntSize,
    captureImageSizeNow: IntSize,
    screenSizeAtStart: IntSize,
    screenSizeNow: IntSize,
    indicatorWindowOriginOnScreen: IntPoint?,
    indicatorWindowSize: IntSize?,
    contourWidthPx: Int,
    contourGapPx: Int
): GifIndicatorGeometry`

Salida: `Aligned(localArea: IntRect, veilRects: List<IntRect>, contourRects: List<IntRect>)`, `IndicatorUnavailable` o `CropInvalid`. Cambios en pantalla/imagen que alteran la relación capturada invalidan `CropInvalid`; ventana ausente, tamaño/origen no medible o no capaz de cubrir exactamente la pantalla producen `IndicatorUnavailable`. `Aligned` calcula el área local restando el origen de su ventana al área convertida de imagen a pantalla, y genera velo/contornos estrictamente fuera de ella. Si el origen o tamaño de la ventana no son la geometría completa, no se aproxima ni se compensan insets: se omite la indicación.

La validación final es pura; obtener `getLocationOnScreen`, `WindowManager.currentWindowMetrics`, recortes de pantalla, `Image.width/height` y límites de botón es Android y permanece en `FloatingCaptureService`/Views.

## Geometría: correspondencia sin doble compensación

La selección vigente se conserva sin variación:

1. `CropOverlaySelectionView` mide `getLocationOnScreen` al confirmar.
2. `FloatingCaptureService` ejecuta `toCaptureRect` una sola vez y obtiene `session.area` en coordenadas de la imagen de MediaProjection.
3. Cada fotograma llama a `ImageUtils.cropBitmap(full, area...)` directamente. No se convierte otra vez ni se aplican barra de estado, cutout o márgenes.
4. Para **dibujar**, no para recortar, `validateGifIndicatorGeometry` convierte `session.area` de imagen a coordenadas físicas de pantalla con la relación pantalla/imagen de inicio y después resta el origen medido de la ventana de indicación. Esta resta no es un offset de sistema adicional: es la conversión View-local necesaria para `Canvas`.
5. La ventana se crea con tamaño físico completo, `FLAG_LAYOUT_IN_SCREEN | FLAG_LAYOUT_NO_LIMITS` y modo short edges cuando exista; tras adjuntarse se verifica `getLocationOnScreen + width/height`. Solo se considera alineada si cubre exactamente la pantalla completa. Si no puede, se retira la indicación y la grabación continúa (`IndicatorUnavailable`, RF-16).
6. Al inicio y antes de recortar cada fotograma se comparan el tamaño de pantalla y el tamaño real de imagen. Si cambia su relación respecto del snapshot o el área deja de ser válida, devuelve `CropInvalid`: se retira, se descarta el GIF, se informa «No se pudo determinar el área» y se limpia la sesión manteniendo el botón (RF-17).

## Superposiciones, flags y no modalidad

Se usarán dos ventanas de servicio, gobernadas por una sola instancia lógica de indicación:

1. **Velo/contorno**: `GifRecordingIndicatorView` con `TYPE_APPLICATION_OVERLAY`, `FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE | FLAG_LAYOUT_IN_SCREEN | FLAG_LAYOUT_NO_LIMITS`, `PixelFormat.TRANSLUCENT` y `layoutInDisplayCutoutMode=SHORT_EDGES` desde API 28. `FLAG_NOT_TOUCHABLE` hace pasar todos los eventos al contenido o al botón flotante, incluidas pulsación y arrastre (RF-11).
2. **Píldora**: ventana del tamaño exacto de `GifRecordingPillView`, misma tipología de overlay, pero sin `FLAG_NOT_TOUCHABLE`. Su listener devuelve `true` para DOWN/MOVE/UP/CANCEL y su long-press no hace nada; solo esos píxeles consumen el gesto. La ventana no contiene el botón y la regla de colocación excluye su rectángulo, de modo que el botón sigue recibiendo sus toques (RF-12).

El botón flotante conserva su ventana, posición y listener actuales. En cada cambio de posición durante grabación se recalcula la píldora; si no queda una posición válida, solo desaparece la píldora, no el resto de la indicación. El aviso inicial «Grabando GIF...» se elimina: evitamos un `Toast` capaz de caer sobre el área recortada. Los avisos de finalización se emiten después de retirar la indicación.

## Algoritmo en pseudocódigo

### Pintado al iniciar y al cambiar geometría

```text
al confirmar GIF:
    session.area ya es el rectángulo final en imagen; no reconvertir
    snapshot = tamaños reales pantalla/imagen y rectángulo final
    retirar overlay selector y crear indicación en la cola principal
    adjuntar ventana de velo de pantalla completa y medirla
    decisión = validateGifIndicatorGeometry(...)
    si decisión == Aligned:
        configurar velo, regiones y contornos; invalidar solo si han cambiado
        medir botón, excluir cutouts y colocar píldora
    si decisión == IndicatorUnavailable:
        retirar únicamente las ventanas de indicación; continuar grabación
    si decisión == CropInvalid:
        retirar, marcar descarte, finalizar como error y conservar botón
    iniciar cuenta atrás inmediata con remainingRecordingTime(0) == 10
```

El `onDraw` pinta el exterior con cuatro rectángulos opacos uniformes. No dibuja sobre `localArea`. Cada contorno es una franja con separación positiva situada fuera del lado correspondiente; si no hay espacio exterior se omite ese lado. El interior queda exactamente transparente; no se aplica máscara de color, borde centrado ni controles.

### Cuenta atrás por tick

```text
mostrar 10 al arrancar
programar el siguiente tick exactamente en inicio + N segundos con Handler
al tickear:
    estado = remainingRecordingTime(reloj real - inicio)
    si la etiqueta cambió, actualizar píldora y accesibilidad
    si segundos == 0:
        mostrar valor 0 si la píldora existe
        retirar completamente la indicación
        solicitar parada por tiempo sin esperar otro fotograma
    si no: programar el siguiente tick con el mismo origen temporal
```

No se incrementa por fotograma. La única causa de redibujado continuo del pico de trabajo es un cambio de segundo o un cambio geométrico/táctil del botón; no se invalida por cada fotograma.

### Retirada en todas las rutas

```text
stopPorPulsación:
    remover indicación
    isRecording = false

límiteDeTiempo:
    actualizar a 0; remover indicación; isRecording = false; sin tiempo extra

error/captura de fotograma:
    remover indicación; marcar descarte; isRecording = false

revocación MediaProjection:
    en callback principal: remover indicación; marcar descarte; parar recursos

desactivar/acción de notificación:
    remover indicación antes de stopSelf; onDestroy repite idempotentemente

cambio geométrico CropInvalid:
    remover indicación; marcar descarte; Toast del error; finalizar sesión y mostrar botón

IndicatorUnavailable o píldora Omitted:
    remover solo lo no alineable/no colocable; mantener grabación y recorte

toda entrada a finish/cleanup:
    remover indicación como primer paso antes de codificar, validar, guardar o mostrar resultado
```

`removeGifRecordingIndicator()` debe ser idempotente: cancelar runnable, poner referencias a null y después retirar cada vista capturando `IllegalArgumentException` si ya fue separada. `onDestroy` y `cleanupAfterGif` vuelven a llamarla de forma segura.

## Riesgo de que el overlay contamine MediaProjection

La ventana completa sí puede formar parte de la composición capturada; el diseño no depende de que Android excluya overlays. La seguridad proviene de que todas sus operaciones visuales son exteriores al área final: las cuatro zonas del velo no intersectan `selectedArea`, los contornos tienen una separación positiva fuera de cada lado y la píldora solo se crea fuera del área. El interior de la ventana no pinta nada ni se limpia con `CLEAR`, por lo que conserva los píxeles originales de debajo. Al aplicar `ImageUtils.cropBitmap`, todo lo dibujado fuera del rectángulo queda excluido. El botón sí puede contaminar si se solapa, pero el RF-5 y la spec lo permiten y se verifica de manera separada.

La mitigación se valida en JVM con tablas que prueban disyunción de rectángulos y en dispositivo inspeccionando primer, intermedio y último fotograma del WebP, además de áreas junto a bordes. Si aparece velo/contorno/píldora, la validación se considera fallida aunque la indicación se vea alineada en pantalla.

## Decisiones justificadas y alternativas descartadas

1. **Dos ventanas especializadas con un solo estado lógico**, no una única ventana completa táctil. Una sola ventana con `FLAG_NOT_TOUCHABLE` no puede consumir RF-12; sin ese flag, una ventana de pantalla completa bloquea o sustituye eventos del botón/contenido y viola RF-11. Separar velo y píldora deja el primero no táctil y limita el consumo al rectángulo pequeño de la segunda. Alternativa descartada: tocar selectivamente mediante un `onTouchEvent` de pantalla completa, porque el fallback de hit-test no atraviesa de forma fiable al `WindowManager` subyacente.
2. **Tiempo real monotónico**, no contar fotogramas. El conteo puede tardarse por coste de captura/codificación y mostrar segundos incorrectos. Ambos usos (tick y límite) comparten `recordingStartMs`. Alternativa descartada: incrementar 1 cada 13 fotogramas.
3. **Botón visible y movible**, no ocultarlo. La spec conserva expresamente su visibilidad aunque solape; además ofrece la parada manual y el gesto vigente. Alternativa descartada: ocultar o reemplazar el botón por una acción en la píldora, fuera de alcance.
4. **Redibujar al cambiar de segundo o geometría**, no por fotograma. El velo/contorno son invariantes mientras no cambie la ventana o el botón, y el texto solo varía una vez por segundo. Alternativa descartada: `invalidate` dentro del bucle de 13 fps, que añade trabajo sin beneficio y puede competir con el encuadre.
5. **Una conversión previa única para recorte y una proyección visual separada**, no reutilizar `toCaptureRect`. Alternativa descartada: recalcular offsets en cada fotograma o en la vista, que reintroduce la doble compensación corregida por la spec 005.

## Estrategia de pruebas JUnit 4 / JVM

Comando obligatorio: `.\gradlew test` desde la raíz del proyecto. No se usa `node --test`.

Casos puros:
- Tiempo→etiqueta: tabla con -1, 0, 1, 999, 1000, 1001, 1999, 2000, 8999, 9000, 9999, 10000 y 10001 ms; limita a 0/10, plural y singular.
- Colocación: ambas posiciones, solo abajo, ajuste mínimo a bordes izquierdo/derecho, completa demasiado ancha/alta, reducción completa→mínima arriba, reducción→mínima abajo, solape del botón arriba/abajo, cutout, píldora exactamente en pantalla, mayor que pantalla y omisión.
- Métricas mínimas: 14 sp/40 dp/8 dp, uno justo por debajo de cada umbral y valores superiores.
- Gesto: 0, 9.9, 10 exacto, 10.1, ambos ejes y valores negativos. 10 exacto es Tap; más de 10 en cualquier eje es Drag.
- Geometría: identidad, escala imagen↔pantalla, origen de ventana válido, ventana ausente/desalineada, pantalla/imagen cambiadas, área fuera o vacía, lado superior/lateral en borde, contorno con separación y ausencia de intersección con el área; exactitud de que velo/píldora se mantienen disjuntos.
- Regresiones existentes: `CaptureRulesTest`, `FloatingButtonRulesTest`, identidad de fotogramas y validación del WebP deben seguir verdes.

No es verificable de forma fiable en JVM: composición/captura real de MediaProjection, exclusión visual por cutout, hit-testing de las dos ventanas, `WindowManager`, `FLAG_LAYOUT_NO_LIMITS`, TalkBack, rotación, revocación del sistema, Toast y aparición real del overlay en el WebP. Esos casos requieren dispositivo físico.

## Plan de verificación en dispositivo físico con MCP de Android

1. Usar el dispositivo físico ya autorizado; desbloquearlo y ejecutar desde PC `adb.exe shell svc power stayon usb`. Recordar que el MCP devuelve coordenadas de dispositivo (por ejemplo 1080×2340), aunque la captura visible esté escalada; usar `list_elements` para localizar la UI y coordenadas físicas para taps/gestos.
2. Instalar `.\gradlew.bat assembleDebug` y abrir un contenido en movimiento de referencia con marcas de borde de alto contraste. Activar captura, elegir GIF y comprobar un área centrada: desde el primer instante aparecen exterior uniforme, interior intacto y píldora 10; el contorno solo queda fuera.
3. Repetir con el área pegada al borde superior: no aparece contorno superior y se prueba si la píldora completa cae abajo o se reduce/omite según espacio. Repetir con área casi a pantalla completa para forzar reducción u omisión; confirmar que velo y contornos exteriores sobreviven donde haya espacio.
4. Detención manual: pulsar una vez el botón y comprobar desaparición antes del mensaje/guardado. Grabación por límite: esperar hasta 0 y confirmar que termina sin tiempo extra visible.
5. Durante una grabación arrastrar el botón más de 10 px: se mueve, la grabación continúa y la píldora se recoloca u omite si la nueva posición del botón colisiona. Luego pulsar sin arrastre: finaliza. Sobre la píldora, pulsación, arrastre y pulsación mantenida no cambian el estado ni atraviesan al contenido.
6. Probar también parada desde notificación, denegación/revocación y, cuando sea seguro, cambio de orientación/tamaño: nunca queda una indicación durante procesamiento; con `CropInvalid` no se guarda GIF y el botón vuelve disponible.
7. En cada caso, localizar el último `animated_*.webp` dentro de `files/stickers` mediante `adb exec-out run-as com.whatsticker.app ls -t files/stickers`, y extraerlo desde `cmd.exe` con redirección binaria: `adb.exe exec-out run-as com.whatsticker.app cat files/stickers/NOMBRE.webp > C:\Temp\latest.webp`. Usar la ruta completa del ADB (`%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe`), pues no está en PATH.
8. Descomponer el WebP en el PC con `magick C:\Temp\latest.webp -coalesce C:\Temp\frame-%03d.png` (herramienta de QA, no dependencia del proyecto). Inspeccionar visualmente al menos primer, medio y último fotograma con la pantalla ampliada: el interior conserva el contenido/luminosidad, y no aparecen velo, contorno, texto/píldora. Revisar también los bordes del rectángulo procesado, donde el antialiasing o un trazo centrado se detectaría.
9. Registrar modelo, API, resolución física/densidad, orientación, cutout/navegación, coordenadas usadas y resultado. Repetir si el dispositivo llega a bloquearse con PIN; mantenerlo despierto por USB y no interpretar capturas MCP como coordenadas lógicas escaladas.

## Criterios de salida del plan

- Todas las pruebas nuevas y existentes terminan en verde con `.\gradlew test`.
- La compilación de depuración termina correctamente con `.\gradlew.bat assembleDebug`.
- No se crean dependencias ni persistencia nueva; `CaptureSession.area` sigue siendo la única referencia de recorte.
- El recorrido de dispositivo cubre inicio, extremos, reducción/omisión, gestos, límite, cierre, cambio geométrico y ausencia de indicación en fotogramas extraídos.
