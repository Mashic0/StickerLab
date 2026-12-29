# Plan 004 — Vista previa de GIFs en paquetes

## Alcance del plan

Mostrar en el detalle de un paquete y en «Añadir desde Capturas» las miniaturas animadas como un fotograma fijo con el badge textual «GIF». Reproducir un sticker animado válido únicamente dentro de «Opciones del Sticker» en API 28 o superior, con fallback fijo en API 26–27 y estado «Vista previa no disponible» para archivos inválidos. La vista previa se detendrá antes de cerrar, mover o eliminar. No se modificarán las tarjetas de «Mis Paquetes», el icono del paquete, los formatos, límites, datos persistidos, esquema Room ni dependencias.

## Archivos y responsabilidades

| Archivo | Responsabilidad | RF cubiertos |
|---|---|---|
| `../../../StickerLab/app` | Componente compartido para decodificar en IO el primer fotograma y dibujar el badge textual «GIF» sin autoplay; recibe la semántica accesible del contexto. | RF-1, RF-2, RF-3, RF-10; RNF-3, RNF-4 |
| `../../../StickerLab/app` | Componente compartido de vista previa animada: valida el WebP existente, reproduce solo en API 28+, ofrece el fallback fijo, «Vista previa no disponible», el badge «GIF animado» y una parada síncrona al propietario. | RF-4 a RF-8, RF-10; RNF-3, RNF-4 |
| `../../../StickerLab/app` | Dejar de contener la implementación específica y delegar en la miniatura compartida con la semántica actual «Captura animada». | RNF-5 |
| `../../../StickerLab/app` | Dejar de contener la implementación específica y delegar en la vista previa compartida con la semántica actual «Captura animada». | RNF-5 |
| `../../../StickerLab/app` | Ajustar únicamente las importaciones o llamadas que resulten necesarias para conservar sin cambios su presentación y ciclo de vida actuales. | RNF-5 |
| `../../../StickerLab/app` | Usar los componentes compartidos en la rejilla, el selector y el diálogo; controlar localmente el cierre previo a mover, eliminar o descartar el diálogo. | RF-1 a RF-11; RNF-1, RNF-3, RNF-4 |
| `../../../StickerLab/app` | Se reutiliza sin cambios para determinar si un WebP existente es animado válido. | RF-4 a RF-6 |
| `../../../StickerLab/app` | Se ejecuta como cobertura JVM de la definición estructural de archivo animado válido; no requiere cambios. | RF-4 a RF-6 |
| `../../../StickerLab/app` y `../../../StickerLab/app` | Se inspeccionan sin cambios: las consultas entregan `CapturedSticker`, incluido `isAnimated`, tanto para paquetes como para capturas sin asignar. | RF-1 a RF-3, RF-9 |

## Diseño y flujo

### Reutilización de miniatura y vista previa

Se extraerán los dos componentes ya implementados para «Capturas» a un paquete compartido de componentes de interfaz. La miniatura compartida conservará la decodificación con `BitmapFactory`, el trabajo en IO mediante `produceState`, el muestreo actual y el badge de solo texto; recibirá la descripción accesible. Así «Capturas» seguirá proporcionando exactamente «Captura animada» y las superficies de paquete proporcionarán exactamente «Sticker animado», sin duplicar la decodificación ni el estilo del badge.

La vista previa compartida conservará la comprobación existente con `AnimatedWebpInspector`, el cargador dedicado para API 28+, el fallback de API 26–27, el estado «Vista previa no disponible», el badge «GIF animado» debajo de la vista previa y el contrato `onStopReady`. También recibirá la descripción accesible para que «Capturas» permanezca intacta y «Opciones del Sticker» anuncie «Sticker animado».

La extracción no cambia las reglas ni la presentación de «Capturas»: sus adaptadores conservan los nombres y contratos consumidos por su pantalla, y delegan con los valores actuales. La rejilla y selector de paquetes usarán la miniatura compartida solo cuando `isAnimated` sea verdadero; los estáticos conservarán su `AsyncImage` actual. Esto evita que el cargador por defecto, que puede animar WebP al tener Coil GIF disponible, reproduzca miniaturas involuntariamente.

### Detalle de paquete, selector y diálogo

La rejilla única del detalle mantiene su consulta y orden actuales. Para cada sticker animado se sustituye únicamente la representación de imagen por la miniatura fija compartida; la tarjeta, el menú y los stickers estáticos se mantienen. El estado vacío ya existente no se cambia.

El selector «Añadir desde Capturas» recibe el mismo tratamiento para sus capturas animadas. La consulta existente de no asignadas ya expone `isAnimated`, por lo que la asignación y el cierre del selector permanecen sin cambios. No se alteran las tarjetas de la lista «Mis Paquetes» ni el icono del paquete.

El diálogo de opciones usa la vista previa compartida únicamente para stickers animados. Los estáticos mantienen su preview actual. En API 28 o superior, abrir el diálogo crea una instancia nueva del cargador dedicado y reinicia la animación; en API 26–27 se muestra el primer fotograma fijo; si la inspección o decodificación falla, se muestra «Vista previa no disponible» sin tocar el archivo ni el registro.

### Ciclo de vida de la vista previa

`PackDetailScreen` será el propietario de un estado de parada proporcionado por la vista previa y de una única ruta local de cierre, equivalente a la usada en «Capturas». Esa ruta invoca la parada síncrona, la limpia y retira el diálogo antes de continuar. Las acciones de descartar, «Mover a Sin Asignar» y «Eliminar definitivamente» la usarán siempre; para mover o eliminar, la operación de datos esperará a que el diálogo haya abandonado la composición antes de actuar sobre la asignación o archivo. «Eliminar definitivamente» conservará sus operaciones actuales de borrar archivo y registro sin añadir comprobaciones ni mensajes de error.

No se introducirá un controlador de ciclo de vida compartido entre ambas pantallas: cada pantalla es propietaria de su estado Compose y ya dispone de una única ruta de cierre. Compartir ese controlador añadiría acoplamiento y estado transversal sin reducir la lógica de liberación que ya encapsula el componente de vista previa.

## Funciones puras

No se introducen funciones puras nuevas. Elegir entre miniatura animada, vista previa animada o imagen estática depende directamente de `isAnimated` y del contexto de composición, sin una regla de dominio adicional que justifique un helper. La validez estructural se resuelve reutilizando `inspectAnimatedWebp` e `isAcceptableAnimatedWebp`, ya cubiertos por pruebas JVM. La decodificación de bitmap, la versión de Android, Coil, archivos, Room y Compose son efectos y no se añadirán a reglas puras.

## Decisiones y alternativas descartadas

1. **Extraer componentes compartidos y conservar adaptadores de «Capturas».** Elimina duplicación y permite cambiar solo la semántica entre «Captura animada» y «Sticker animado», manteniendo el comportamiento de la spec 003. **Descartada:** importar directamente componentes desde `ui.screens.captures` y parametrizarlos allí, porque un detalle de paquete quedaría acoplado a otra pantalla y los componentes dejarían de expresar su uso compartido.
2. **Fotograma fijo para rejilla y selector; cargador dedicado solo para el diálogo.** Evita autoplay accidental del cargador por defecto y limita la animación al punto aprobado. **Descartada:** usar `AsyncImage` para stickers animados fuera del diálogo, porque puede reproducir WebP en API compatibles.
3. **Reutilizar el inspector WebP existente sin nueva validación de persistencia.** La funcionalidad solo presenta archivos ya guardados y debe conservar los inválidos. **Descartada:** validar, reparar o reclasificar al abrir, porque modificaría datos existentes y excede la spec.
4. **Ruta local única de cierre en cada pantalla.** Garantiza la parada antes de descartar, mover o eliminar y permite esperar la salida de composición antes de tocar datos. **Descartada:** un gestor común entre pantallas, porque elevaría estado de interfaz sin una necesidad de dominio ni una reducción proporcional de complejidad.
5. **No cambiar DAO, modelo ni tarjetas de «Mis Paquetes».** Las relaciones y la consulta de no asignadas ya incluyen `isAnimated`. **Descartada:** añadir campos, consultas o badges en la lista de paquetes, porque requiere cambios persistentes innecesarios o contradice el alcance aprobado.

## Riesgos y mitigaciones

- **Regresión de la spec 003 al extraer componentes:** los adaptadores conservan las firmas públicas de «Capturas» y pasan sus textos actuales; se verificará visualmente que mantiene «Captura animada» y sus flujos existentes.
- **Autoplay accidental de Coil:** las superficies de paquete usarán bitmap fijo para `isAnimated`; la validación MCP incluirá desplazamiento, recomposición y reapertura de las vistas.
- **Liberación no observable internamente:** la ruta única invoca la parada antes de retirar el diálogo y espera su salida antes de operaciones destructivas; la revisión técnica y las pruebas automatizadas lo complementan. En el dispositivo físico se comprobará la evidencia visible indicada en la spec.
- **API 26–27 sin dispositivo disponible:** se revisará el fallback por código y se mantendrá como riesgo residual; no bloquea la validación MCP en el dispositivo disponible con API 37.
- **Archivo inválido de prueba:** se preparará de forma reversible mediante `adb` y `run-as` sobre el dispositivo físico (build debug, por tanto `run-as` disponible) y se restaurará el archivo al terminar tras comprobar que se conserva el registro y que aparece «Vista previa no disponible».

## Estrategia de pruebas

- No se crearán pruebas JVM nuevas: no se añade lógica pura y el inspector estructural reutilizado ya está cubierto por `AnimatedWebpInspectorTest`.
- Ejecutar `.\gradlew test` y `.\gradlew.bat assembleDebug` desde la raíz; no se afirmará que pasan hasta ejecutarlos.
- Revisar por código que el componente compartido conserva la inspección RIFF/WebP y los fallbacks, que los adaptadores de «Capturas» mantienen «Captura animada», y que el cierre en paquetes precede a mover/eliminar.
- Validar manualmente con MCP de Android en el dispositivo físico `RFCY7248BSJ` (SM-S931B, Android 17 / API 37): detalle de paquete con mezcla de estáticos y animados, badge y fotograma fijo en rejilla y selector, movimiento real e inicio al reabrir el diálogo, archivo inválido preparado con `adb`/`run-as`, mover a «Sin Asignar», eliminar mediante «Eliminar definitivamente», cambio entre stickers y estado vacío. Confirmar que no cambian las tarjetas de «Mis Paquetes» ni el icono del paquete.
- El fallback API 26–27 se verificará mediante revisión de código y se documentará como riesgo residual, al no disponer de un dispositivo de esa versión.

## Aprobaciones necesarias

- Ninguna. El alcance, la reutilización, el ciclo de vida, las restricciones y la estrategia de validación están decididos por la spec aprobada.
