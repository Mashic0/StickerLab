# Plan 005 — Recorte de captura desplazado

## Alcance del plan

Convertir una vez el rectángulo que la persona usuaria confirma en la superficie de selección a coordenadas de la imagen obtenida por la proyección de pantalla. El rectángulo convertido, ya intersectado y validado, será el único rectángulo almacenado en la sesión y el único que usarán tanto la captura estática como todos los fotogramas del GIF. No se moverá el recuadro visible, no se modificarán formatos, límites, datos persistidos, dependencias ni el flujo de autorización.

## Diagnóstico

La superficie de selección usa coordenadas locales de su propia ventana, mientras que la imagen de origen se crea con las dimensiones reales de la pantalla e incluye zonas del sistema. Aunque la ventana solicite dibujarse dentro de pantalla, su origen efectivo puede quedar por debajo de una barra o recorte. Al usar directamente la Y local como Y de la imagen completa, el recorte comienza demasiado arriba por exactamente ese origen omitido; el mismo desacople puede afectar X.

La corrección se basará en la geometría efectiva de la vista ya adjunta: su posición con `getLocationOnScreen`, sus dimensiones medidas y las dimensiones físicas de pantalla, comparadas con las dimensiones de la imagen de captura. `getLocationInWindow` se inspeccionará solo como diagnóstico, pues expresa la referencia de la ventana y no sustituye la posición global. Los `WindowInsets` y el recorte de cámara no se sumarán como constantes: quedan incorporados en la posición global realmente medida y sirven para explicar cambios de geometría. La escala horizontal y vertical se derivará entre la referencia física de pantalla y el bitmap de captura cuando sus tamaños difieran.

La medición se hará en `CropOverlaySelectionView.confirmSelection`, después de validar el rectángulo local y antes de invocar el resultado; por tanto la superficie continúa adjunta cuando se lee su posición y tamaño. El servicio recibirá rectángulo local y geometría medida, calculará el rectángulo de captura antes de llamar a `removeCropOverlay()` y conservará solo ese resultado en `CaptureSession`. Así `ImageUtils.cropBitmap` recibe coordenadas ya pertenecientes al bitmap y no aplica ninguna compensación; evita la doble compensación en estática y GIF.

## Archivos y responsabilidades

| Archivo | Responsabilidad | RF cubiertos |
|---|---|---|
| `../../../StickerLab/app` | Añadir los tipos geométricos mínimos y la conversión determinista de rectángulo local a rectángulo de imagen: escala, redondeo, intersección y validación final de 8 × 8 px. | RF-3, RF-4, RF-6, RF-8, RF-10; RNF-5 |
| `../../../StickerLab/app` | Definir tablas de entradas y salidas para la conversión, sin APIs Android ni dependencia de dispositivo. | RF-3, RF-4, RF-6, RF-10; RNF-5 |
| `../../../StickerLab/app` | Conservar el dibujo y los gestos; exponer al confirmar el rectángulo local normalizado y la geometría de la superficie adjunta, medida antes de retirarla. | RF-5, RF-7, RF-8 |
| `../../../StickerLab/app` | Construir la geometría de la imagen de captura, convertir y validar una vez la selección, informar el error de geometría y crear la sesión solo con el rectángulo de captura final; reutilizarlo sin convertir de nuevo. | RF-1 a RF-10; RNF-3, RNF-4, RNF-6 |
| `../../../StickerLab/app` | Mantener `area` como rectángulo final en coordenadas de imagen; aclarar su contrato si resulta necesario, sin alterar persistencia. | RF-1, RF-2, RF-6, RF-8 |
| `../../../StickerLab/app` | Se inspecciona y se reutiliza sin compensación adicional; conserva su protección defensiva para recortes de bitmap. | RF-1, RF-2, RF-6 |
| `specs/005-recorte-captura-desplazado/tasks.md` | Registrar resultados de build, pruebas y validación de emulador durante la ejecución de las tareas. | RNF-5, RNF-6 |

## Diseño y flujo

### Geometría y conversión única

La vista emitirá un resultado de confirmación que contenga el rectángulo local normalizado, el origen de la superficie en píxeles físicos de pantalla y sus dimensiones medidas. La lectura solo se acepta si la vista está adjunta, sus dimensiones son positivas y su posición global puede obtenerse. El servicio completará la geometría con el tamaño físico de pantalla y el tamaño configurado para la imagen de captura; ambos deben ser positivos.

La función pura recibirá el rectángulo local y una geometría explícita, por ejemplo `toCaptureRect(visible: IntRect, surfaceOriginOnScreen: IntPoint, screenSize: IntSize, imageSize: IntSize): SelectionResult`. La implementación calculará para cada eje la posición física del borde (`origen de la superficie + borde local`) y la multiplicará por `imageSize / screenSize`. Si la geometría del sistema indicara una escala de la superficie distinta de uno, se incorporará en esa transformación antes de escalar al bitmap. Cada resultado se redondeará al entero más cercano; los empates de 0,5 se redondearán alejándose de cero. Después se intersectarán los cuatro bordes con `[0, ancho] × [0, alto]` y se aplicará el mínimo vigente de 8 × 8 px sobre esa intersección.

La función devolverá el rectángulo válido o inválido de forma determinista. La distinción entre selección demasiado pequeña y geometría no disponible se hará antes de invocarla: la primera conserva la cancelación de selección existente; la segunda no retira ni inicia una sesión de captura, muestra «No se pudo determinar el área. Inténtalo de nuevo» y deja a la persona usuaria reintentar desde la superficie aún visible. Una confirmación válida produce un único rectángulo de captura, que se guarda en `CaptureSession.area`; los dos caminos de recorte existentes seguirán leyendo exclusivamente ese valor.

### Estática y GIF

En estática, la sesión entrega directamente su área final a un único recorte de la imagen completa. En GIF, la sesión entrega el mismo área final a cada fotograma. Ninguno de los dos caminos consultará la posición de la vista, insets ni escalas, ni invocará otra conversión. El clamp defensivo actual del recorte no será el mecanismo de negocio para la intersección: la conversión ya habrá producido un área válida y dentro de la imagen, con lo que se evita que el clamp oculte una doble compensación.

### Vista e interacción

El recuadro se seguirá dibujando y manipulando con su rectángulo local actual. La nueva geometría se recopila únicamente al confirmar y no modifica `cropRect`, los gestos, el tamaño sugerido central ni la presentación. La vista no determina el tamaño de la imagen ni aplica la conversión de negocio; solo proporciona la observación de su propia geometría antes de ser retirada.

## Funciones puras

| Función | Entrada | Salida y regla |
|---|---|---|
| `toCaptureRect` | Rectángulo local visible, origen/escala efectiva de la superficie, tamaño físico de pantalla y tamaño de la imagen capturada. | `SelectionResult.Valid` con los bordes convertidos, redondeados e intersectados, o `SelectionResult.Invalid` si la imagen o el resultado final no alcanzan 8 × 8 px. Misma entrada, misma salida. |

Pseudocódigo:

1. Rechazar tamaños de pantalla o imagen no positivos, escalas no finitas/no positivas o geometría de superficie inválida.
2. Para cada borde, convertir coordenada local a física usando origen y escala efectiva de la superficie.
3. Escalar la coordenada física al eje correspondiente de la imagen capturada.
4. Redondear cada borde al entero más próximo; en empate de medio píxel, alejarse de cero; preservar el orden de bordes.
5. Intersectar el rectángulo con los límites de la imagen.
6. Validar ancho y alto finales contra 8 px; devolver válido o inválido.

Las tablas de prueba fijarán resultados para identidad, offset positivo y negativo, escala no unitaria, todos los límites, intersección parcial, intersección insuficiente y los empates de redondeo. No se añadirá prueba de integración frágil de coordenadas Android: la interacción se verificará manualmente en emulador y la aritmética se probará en JVM.

## Decisiones y alternativas descartadas

1. **Medir la posición efectiva de la superficie y convertir al confirmar.** Respeta las áreas del sistema reales, permite escala explícita y mantiene la selección visible intacta. **Descartada:** sumar una altura fija de barra de estado o por modelo, porque falla con orientación, navegación por gestos, cutout y distintas políticas de ventanas.
2. **Usar `getLocationOnScreen` como referencia de posición.** Es la referencia compatible con la imagen completa de pantalla; los insets no se convierten en offsets manuales. **Descartada:** `getLocationInWindow` como fuente principal, porque puede seguir una referencia interna de la ventana y no expresa necesariamente el origen físico de la captura.
3. **Convertir en el servicio antes de retirar la superficie y almacenar el resultado en la sesión.** Centraliza el contrato de `CaptureSession.area` en coordenadas de bitmap y garantiza un solo cálculo para estática o GIF. **Descartada:** convertir en cada llamada a `ImageUtils.cropBitmap`, porque no tendría la vista adjunta, duplicaría la lógica en cada fotograma GIF y arriesgaría doble compensación.
4. **Conservar los flags actuales de la ventana.** La corrección trata la geometría observada, no presupone cómo una versión de Android aplicará el layout. **Descartada:** añadir `FLAG_LAYOUT_NO_LIMITS` para forzar origen cero, porque puede cambiar la interacción con barras, cutouts y superposiciones sin demostrar equivalencia con la imagen capturada.
5. **Intersección explícita en la regla pura antes del recorte.** Hace comprobable que se guarda la parte disponible y solo se invalida bajo 8 × 8 px. **Descartada:** depender del clamp de `ImageUtils`, porque permite 1 px, no comunica la invalidez definida y oculta los bordes finales usados por la sesión.

## Riesgos y mitigaciones

- **Geometría transitoria o no adjunta:** se medirá en la confirmación, antes de retirar la vista, y se abortará con mensaje y reintento si no puede verificarse.
- **Doble compensación:** solo la conversión de confirmación produce el área de sesión; el recorte estático y GIF la consumen sin transformar.
- **Desigualdad de tamaños entre vista, pantalla e imagen:** la geometría contiene tamaños y escala por eje; las pruebas cubren escalas y límites, y la validación cubre ambas orientaciones.
- **Referencia visual afectada por el retardo de captura:** la prueba estática usará una referencia inmóvil persistente; la GIF combinará marco inmóvil con elemento interno móvil.
- **Cutout no simulable en el emulador:** se declarará la limitación en el registro manual y la aritmética de origen/escala/límites se cubrirá con tablas JVM.
- **Regresión del flujo de la spec 001:** se comprobará que autorización, selector posterior, botón flotante y captura del área confirmada siguen funcionando.

## Estrategia de pruebas

- Añadir tablas a `CaptureRulesTest` para identidad, offsets positivo y negativo, escala, redondeo de bordes, límites superior/inferior/izquierdo/derecho, intersección parcial y resultado bajo 8 × 8 px.
- Ejecutar `.\gradlew test` y `.\gradlew.bat assembleDebug` desde la raíz; no se afirmará que pasan hasta ejecutarlos.
- Revisar por código que la medida se toma antes de retirar la superficie, que el área almacenada ya es de imagen y que estática/GIF no transforman de nuevo esa área.
- Validar manualmente mediante MCP de Android en `emulator-5554` (API 37), iniciado por el equipo: instalar el APK debug, registrar API, resolución física, densidad, orientación, navegación por gestos y disponibilidad de cutout. Usar una referencia de cuadrícula/regla con líneas y etiquetas; para estática, mantenerla inmóvil durante el retardo; para GIF, usar marco inmóvil y elemento interno móvil. Repetir estática y GIF en retrato y paisaje, junto a los cuatro bordes, con navegación por gestos, y comprobar que las referencias de cada borde aparecen en el borde equivalente de todos los resultados. Declarar la limitación si no se puede simular cutout.

## Aprobaciones necesarias

- Ninguna. La estrategia de conversión, la intersección parcial, el tratamiento de geometría inválida y la validación en emulador están decididos por la spec aprobada.
