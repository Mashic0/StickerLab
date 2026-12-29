# Spec 005 — Recorte de captura desplazado
Estado: implementada y validada

## Contexto y objetivo

Al confirmar un área para una captura estática o animada, el contenido guardado puede aparecer por encima de la zona marcada en pantalla. El desfase se produce al relacionar las coordenadas locales de la superficie de selección con las coordenadas de la imagen completa capturada, que puede incluir áreas del sistema no incluidas en el origen local de la selección.

El objetivo es que la región de origen del sticker coincida con exactitud práctica con el rectángulo visible que la persona usuaria confirmó, sin desplazar el recuadro mostrado ni introducir compensaciones fijas dependientes de un modelo de dispositivo.

## Usuarios

- Personas que crean stickers estáticos mediante la selección de un área de pantalla.
- Personas que graban stickers animados mediante la selección de un área de pantalla.

## Historias de usuario

- HU-1. Como persona usuaria, quiero que una captura estática contenga exactamente el área que marqué para no obtener contenido situado por encima o por debajo de mi selección.
- HU-2. Como persona usuaria, quiero que todos los fotogramas de una captura animada correspondan al área marcada para que el sticker animado conserve el encuadre elegido.
- HU-3. Como persona usuaria, quiero seleccionar cerca de los bordes de la pantalla en cualquier orientación para obtener el mismo encuadre que veo al confirmar.

## Definiciones

- **Superficie de selección**: superficie interactiva en la que se dibuja el borde de selección y se reciben los gestos de la persona usuaria.
- **Coordenadas locales de la selección**: coordenadas medidas dentro de la superficie de selección; son la referencia del rectángulo visible de la selección.
- **Coordenadas físicas de pantalla**: coordenadas de píxeles físicos respecto del origen de la pantalla visible completa.
- **Imagen capturada**: imagen de origen completa obtenida antes de procesar el sticker.
- **Coordenadas de la imagen capturada**: coordenadas de píxeles de la imagen capturada, cuyo origen es su esquina superior izquierda.
- **Límites de la imagen capturada**: rectángulo `[0, ancho] × [0, alto]` de la imagen de origen, no del sticker WebP final.
- **Rectángulo visible**: área delimitada por el borde de selección que la persona usuaria ve y confirma, expresada inicialmente en coordenadas locales de la selección.
- **Rectángulo de captura**: área de la imagen capturada utilizada como origen antes de procesar el sticker, expresada en coordenadas de la imagen capturada.
- **Conversión geométrica**: transformación de cada borde del rectángulo visible desde las coordenadas locales de la selección a las coordenadas de la imagen capturada mediante la geometría efectiva medida al confirmar: origen y escala de la superficie de selección y de la imagen capturada cuando difieran.
- **Desfase de coordenadas**: diferencia horizontal o vertical entre referencias de coordenadas que, si no se convierte, desplaza el rectángulo de captura respecto del rectángulo visible.
- **Correspondencia exacta práctica**: para una selección contenida en los límites de la imagen capturada, cada borde del rectángulo de captura se desvía como máximo 2 píxeles físicos del borde teórico convertido en el sistema de píxeles de la imagen completa, antes de procesar el sticker. Cada borde convertido se redondea al píxel entero más cercano; si queda exactamente a medio píxel, se redondea alejándose de cero, sin invertir los bordes. La tolerancia admite redondeo y rasterizado, y el sticker WebP final no se usa para medirla.
- **Tamaño mínimo de selección vigente**: ancho y alto mínimos de 8 píxeles cada uno. Se evalúa sobre el rectángulo de captura final, después de convertirlo e intersectarlo con los límites de la imagen capturada.

## Requisitos funcionales

- RF-1: CUANDO la persona usuaria confirme un rectángulo visible contenido en los límites de la imagen capturada para una captura estática, EL SISTEMA obtendrá el contenido delimitado por el rectángulo de captura equivalente, con correspondencia exacta práctica en los ejes horizontal y vertical.
- RF-2: CUANDO la persona usuaria confirme un rectángulo visible contenido en los límites de la imagen capturada para una captura animada, EL SISTEMA aplicará el mismo rectángulo de captura equivalente a cada fotograma y conservará la correspondencia exacta práctica en los ejes horizontal y vertical durante toda la grabación.
- RF-3: CUANDO se confirme una selección, EL SISTEMA convertirá cada borde del rectángulo visible desde las coordenadas locales de la selección a las coordenadas de la imagen capturada, usando la geometría efectiva medida para esa selección, incluidos origen y escala cuando sean distintos.
- RF-4: CUANDO las coordenadas locales de la selección y las coordenadas de la imagen capturada tengan el mismo origen y escala en una misma referencia, EL SISTEMA conservará los mismos bordes para el rectángulo de captura tras aplicar la regla de redondeo definida.
- RF-5: CUANDO la persona usuaria arrastre, toque o confirme una selección, EL SISTEMA mantendrá el borde visible en la zona elegida sin modificar su posición ni sus dimensiones como consecuencia de la conversión de coordenadas.
- RF-6: CUANDO cualquier parte del rectángulo de captura convertido quede fuera de los límites de la imagen capturada, EL SISTEMA guardará el contenido delimitado exactamente por la intersección del rectángulo convertido y dichos límites, sin contenido exterior ni desplazamiento; SI esa intersección no alcanza el tamaño mínimo de selección vigente, ENTONCES EL SISTEMA rechazará la selección como inválida.
- RF-7: SI la geometría necesaria de la superficie de selección o de la imagen capturada no está disponible, no es válida o no puede verificarse al confirmar, ENTONCES EL SISTEMA no iniciará ni guardará la captura, informará de que no se pudo determinar el área y permitirá reintentar. EL SISTEMA medirá y conservará dicha geometría al confirmar, antes de retirar la superficie de selección.
- RF-8: CUANDO se confirme una selección válida, EL SISTEMA calculará la conversión una sola vez y conservará el rectángulo de captura resultante para la captura estática o para todos los fotogramas de ese GIF. CUANDO se confirme una nueva selección, EL SISTEMA calculará una nueva conversión.
- RF-9: CUANDO se inicie una nueva selección después de que cambien los márgenes del sistema, la navegación por gestos, la orientación, el recorte de cámara o la posición efectiva de la superficie de selección, EL SISTEMA usará la geometría vigente para esa nueva selección y no una compensación fija por modelo, densidad, orientación ni versión del sistema.
- RF-10: EL SISTEMA aplicará una conversión determinista del rectángulo visible al rectángulo de captura: la misma geometría de entrada produce el mismo resultado.

## Requisitos no funcionales

- RNF-1: EL SISTEMA conservará los formatos, dimensiones, pesos y límites vigentes de WhatsApp: stickers WebP de 512 × 512, estáticos de hasta 100 KB, animados de hasta 500 KB e iconos de paquete WebP de 96 × 96 y hasta 50 KB.
- RNF-2: EL SISTEMA no modificará el esquema de datos persistidos, los registros existentes ni los archivos de stickers fuera del flujo actual de creación de una captura.
- RNF-3: EL SISTEMA no añadirá dependencias y conservará las funcionalidades definidas por las specs 001, 002, 003 y 004, incluido el inicio de captura mediante el botón flotante.
- RNF-4: EL SISTEMA mantendrá los textos visibles en español y los identificadores y comentarios nuevos en inglés.
- RNF-5: EL SISTEMA cubrirá mediante pruebas unitarias de JVM la conversión con tablas de entradas y salidas esperadas para desplazamiento nulo, positivo y negativo; límites superior, inferior, izquierdo y derecho; intersección parcial; y área resultante inferior al tamaño mínimo de selección vigente.
- RNF-6: EL SISTEMA conservará un flujo de captura validable en emuladores con API 34 o superior, en retrato y paisaje cuando el dispositivo y la aplicación los soporten, incluida la navegación por gestos.

## Casos límite

- La superficie de selección y la imagen capturada tienen el mismo origen y escala: tras el redondeo definido, el rectángulo de captura conserva los mismos bordes en la misma referencia.
- La superficie de selección comienza por debajo o a la derecha del origen de la imagen capturada, o usa una escala distinta: cada borde se convierte con la geometría medida, en ambos ejes y una sola vez.
- Una selección cercana al borde superior conserva las referencias visuales situadas junto a ese borde y no muestra una franja situada por encima de lo seleccionado.
- Una selección cercana al borde inferior conserva sus referencias visuales y, si cruza el límite, guarda exactamente la parte que intersecta con la imagen capturada.
- Una selección cercana a los bordes izquierdo o derecho usa el mismo mecanismo de correspondencia horizontal, aunque el defecto observado inicialmente sea vertical.
- La selección incluye una zona afectada por barra de estado, recorte de cámara, navegación por gestos u otros márgenes del sistema: el rectángulo de captura continúa correspondiendo a la posición visible realmente seleccionable.
- Al rotar entre retrato y paisaje, cuando el dispositivo y la aplicación los soporten, antes de iniciar una nueva selección, la nueva captura usa la geometría efectiva de esa selección y conserva la correspondencia exacta práctica.
- En una captura animada, todos los fotogramas usan el mismo encuadre; la eliminación del desfase no altera la detección actual de contenido sin movimiento.
- Alguna parte del rectángulo convertido queda fuera de la imagen capturada: se guarda la intersección disponible; solo se rechaza como selección inválida si esa intersección queda por debajo del tamaño mínimo de selección vigente.
- La geometría de la superficie de selección o de la imagen capturada no puede obtenerse o verificarse al confirmar: no se inicia ni guarda una captura, se informa de que no se pudo determinar el área y se puede reintentar.

## Fuera de alcance

- Cambiar la interfaz, el tamaño, el comportamiento de toque o la posición visual del recuadro de selección.
- Cambiar el flujo de permisos, la autorización de captura o la elección de compartir pantalla.
- Modificar el procesamiento, la compresión, los formatos o las restricciones de los stickers resultantes.
- Crear compensaciones fijas específicas por fabricante, modelo, densidad o versión del sistema.
- Cambiar datos persistidos, migraciones, dependencias o el envío de paquetes a WhatsApp.

## Riesgos

- Las áreas del sistema y la geometría efectiva de una ventana pueden variar entre dispositivos, orientaciones y versiones; una compensación constante corregiría un caso concreto y podría introducir el desfase contrario en otro.
- Forzar que la superficie de selección ocupe áreas adicionales de pantalla puede tener efectos variables ante recortes, barras del sistema y políticas de superposición; por ello la corrección se basa en medir la posición real de la superficie que la persona usuaria ve.
- Una comparación visual del sticker procesado no permite medir por sí sola píxeles de la imagen original; la tolerancia se protege con pruebas deterministas de la conversión geométrica y se evidencia en emulador usando referencias visuales de alto contraste.
- Aplicar la corrección tanto al convertir la selección como al recortar la imagen produciría una doble compensación y el desfase contrario; el rectángulo de captura conservado debe ser la única referencia de recorte de cada captura.
- La corrección debe respetar el contrato de la spec 001: conservar el flujo de autorización, mostrar la selección después de autorizar y capturar únicamente el área confirmada, salvo la intersección explícita con los límites de la imagen capturada.

## Criterios de finalización

- El equipo de desarrollo inicia un emulador con API 34 o superior e instala el APK de depuración mediante el MCP de Android. El registro de validación documenta API, resolución física, densidad, orientación, modo de navegación y si el emulador permite simular un recorte de cámara.
- Antes de cada comprobación se muestra una referencia inmóvil persistente con cuadrícula o regla de píxeles, líneas horizontales y verticales y etiquetas de posición. Para cada captura estática, las líneas y etiquetas esperadas en los cuatro bordes del rectángulo confirmado aparecen en los cuatro bordes correspondientes del sticker resultante.
- En retrato y paisaje, cuando el dispositivo y la aplicación los soporten, y con navegación por gestos, se realiza la comprobación estática junto a los cuatro bordes de la pantalla. Las referencias de cada borde seleccionado aparecen en el borde equivalente del resultado, sin referencias de fuera de la selección.
- Para cada captura animada se usa una referencia con marco o cuadrícula inmóvil en los bordes y un elemento móvil interno. En retrato y paisaje, cuando el dispositivo y la aplicación los soporten, y con navegación por gestos, se graba junto a los cuatro bordes de la pantalla; el marco y las etiquetas esperadas aparecen en los mismos cuatro bordes de todos los fotogramas y el elemento interno muestra movimiento.
- Si el emulador no permite simular un recorte de cámara, el registro de validación declarará esa limitación; no se exigirá un recorte real en emulador y su conversión se cubrirá mediante las pruebas geométricas de RNF-5.
- Las pruebas unitarias de la conversión cubren las tablas indicadas en RNF-5 y finalizan correctamente con `.\gradlew test` en el entorno de desarrollo correspondiente.
- La compilación de depuración finaliza correctamente y las funcionalidades de las specs 001 a 004, incluido el botón flotante, conservan su comportamiento.

## Dudas abiertas

- Ninguna.
