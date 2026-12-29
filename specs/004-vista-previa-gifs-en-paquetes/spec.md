# Spec 004 — Vista previa de GIFs en paquetes
Estado: implementada y validada

## Contexto y objetivo

Las capturas animadas ya se identifican y pueden previsualizarse en «Capturas», pero al asignarlas a un paquete dejan de diferenciarse visualmente de los stickers estáticos. Al abrir un paquete, su rejilla y la ventana «Opciones del Sticker» no permiten reconocer de forma fiable una captura animada ni comprobar su movimiento.

El objetivo es que las personas usuarias puedan reconocer los stickers animados al abrir un paquete, comprobar su movimiento desde «Opciones del Sticker» y asignar capturas animadas desde el selector del paquete sin reproducción automática en sus rejillas, ni modificaciones de los datos, archivos o reglas de captura existentes.

## Usuarios

- Personas que revisan, organizan o eliminan stickers estáticos y animados dentro de sus paquetes.

## Historias de usuario

- HU-1. Como persona usuaria, quiero distinguir los stickers animados al abrir un paquete para reconocerlos sin abrir sus opciones.
- HU-2. Como persona usuaria, quiero comprobar el movimiento de un sticker animado desde sus opciones para confirmar que el resultado asignado al paquete es correcto.
- HU-3. Como persona usuaria, quiero añadir, mover o eliminar un sticker animado sin que su vista previa deje reproducción visible ni altere otros stickers.

## Definiciones

- **Sticker animado**: sticker ya asignado a un paquete y marcado como animado al crearse.
- **Sticker animado válido**: sticker marcado como animado cuyo archivo WebP es estructuralmente válido, declara animación y contiene al menos dos fotogramas: contenedor RIFF/WebP válido, bloque `VP8X` con indicador de animación, bloque `ANIM` y al menos dos bloques `ANMF`, conforme al criterio existente de `AnimatedWebpInspector`.
- **Sticker estático**: sticker ya asignado a un paquete que no está marcado como animado.
- **Rejilla del paquete**: cuadrícula de stickers mostrada al abrir un paquete desde «Mis Paquetes».
- **Selector «Añadir desde Capturas»**: ventana de un paquete que permite asignar al paquete una captura todavía sin asignar.
- **Ventana «Opciones del Sticker»**: ventana que se abre al seleccionar un sticker ya asignado a un paquete y desde la que se puede mover a «Sin Asignar» o eliminar.
- **Fotograma fijo**: primer fotograma decodificable del archivo, que no cambia mientras la vista permanece en pantalla, incluso al desplazarla, recomponerla o volver a ella.
- **Estilo de badge GIF**: etiqueta superpuesta de solo texto «GIF», sin icono, con el mismo tamaño y contraste que el badge de GIF ya establecido para «Capturas» en la spec 003.

## Requisitos funcionales

- RF-1: CUANDO la persona usuaria abra un paquete que contenga stickers animados, EL SISTEMA mostrará cada sticker animado en la rejilla única actual con un badge de estilo de badge GIF, sin crear secciones, cabeceras ni modificar el orden actual de los stickers.
- RF-2: MIENTRAS un sticker animado se muestre en la rejilla del paquete, EL SISTEMA lo representará mediante un fotograma fijo y no iniciará ni mantendrá reproducción automática.
- RF-3: CUANDO la persona usuaria abra el selector «Añadir desde Capturas» de un paquete, EL SISTEMA mostrará cada captura animada con un badge de estilo de badge GIF y un fotograma fijo, sin reproducción automática, y conservará la acción actual de asignación.
- RF-4: CUANDO la persona usuaria abra la ventana «Opciones del Sticker» de un sticker animado válido en un dispositivo con API 28 o superior, EL SISTEMA reproducirá desde el inicio el movimiento contenido en el archivo mientras la ventana permanezca abierta y mostrará debajo de la vista previa una etiqueta que contenga únicamente el texto «GIF animado», sin icono.
- RF-5: CUANDO la persona usuaria abra la ventana «Opciones del Sticker» de un sticker animado válido en un dispositivo con API 26 o 27, EL SISTEMA mostrará un fotograma fijo con la etiqueta «GIF animado» debajo de la vista previa, sin anunciar ni simular movimiento.
- RF-6: SI un sticker marcado como animado no cumple la definición de sticker animado válido o no puede decodificarse, ENTONCES EL SISTEMA conservará sin modificar su archivo y su registro, mantendrá las etiquetas de GIF correspondientes y mostrará «Vista previa no disponible» en la ventana «Opciones del Sticker» en lugar de simular movimiento.
- RF-7: CUANDO la persona usuaria cierre la ventana «Opciones del Sticker» de un sticker animado, EL SISTEMA detendrá y liberará la reproducción de su vista previa antes de cerrar la ventana; CUANDO la persona usuaria seleccione «Mover a Sin Asignar» o «Eliminar definitivamente», EL SISTEMA realizará esa detención y liberación antes de modificar la asignación o eliminar el archivo y el registro. La acción «Eliminar definitivamente» conservará su comportamiento actual de borrar el archivo y el registro.
- RF-8: CUANDO la persona usuaria vuelva a abrir la ventana «Opciones del Sticker» de un sticker animado válido en un dispositivo con API 28 o superior, EL SISTEMA reiniciará su reproducción desde el inicio.
- RF-9: CUANDO un sticker estático se muestre en la rejilla del paquete, en el selector «Añadir desde Capturas» o en «Opciones del Sticker», EL SISTEMA conservará su aspecto y comportamiento actuales, sin etiqueta de GIF ni intento de reproducción animada.
- RF-10: CUANDO se muestre una miniatura animada en la rejilla del paquete o una vista previa animada en «Opciones del Sticker», EL SISTEMA anunciará exactamente «Sticker animado» mediante su semántica accesible.
- RF-11: CUANDO la persona usuaria abra un paquete sin stickers, EL SISTEMA conservará el estado vacío actual, sin badges ni vistas previas de stickers.

## Requisitos no funcionales

- RNF-1: EL SISTEMA conservará los datos existentes y no modificará el esquema de datos persistidos, los registros, los formatos ni los archivos de stickers salvo por las acciones existentes de mover o eliminar solicitadas por la persona usuaria.
- RNF-2: EL SISTEMA mantendrá las restricciones vigentes de WhatsApp: stickers WebP de 512 × 512, estáticos de hasta 100 KB, animados de hasta 500 KB e iconos de paquete WebP de 96 × 96 y hasta 50 KB.
- RNF-3: EL SISTEMA limitará la reproducción animada a la ventana «Opciones del Sticker» abierta; la rejilla del paquete y el selector «Añadir desde Capturas» mostrarán siempre fotogramas fijos.
- RNF-4: EL SISTEMA mantendrá en español los textos visibles y accesibles introducidos por esta funcionalidad.
- RNF-5: EL SISTEMA no añadirá dependencias y conservará sin cambios las funcionalidades establecidas en las specs 001, 002 y 003, incluida la presentación de «Capturas».

## Casos límite

- Un paquete contiene solo stickers animados: conserva una única rejilla en su orden actual y todos muestran el badge GIF con fotogramas fijos.
- Un paquete contiene stickers animados y estáticos: solo los animados muestran el badge GIF y permanecen fijos en la rejilla.
- La persona usuaria desplaza la rejilla, vuelve al detalle del paquete o se recompone la pantalla: ningún sticker animado inicia o mantiene reproducción automática y su fotograma fijo no cambia.
- El selector «Añadir desde Capturas» contiene capturas animadas y estáticas: solo las animadas muestran el badge GIF y un fotograma fijo; la asignación conserva su comportamiento actual.
- La persona usuaria abre, cierra y vuelve a abrir las opciones de un sticker animado válido: la reproducción se inicia desde el comienzo en cada apertura compatible y no queda reproducción visible después de cada cierre.
- La persona usuaria cierra las opciones de un sticker animado y abre las de otro: la primera ventana desaparece y no se ve reproducción de su sticker antes de que se muestre la segunda.
- La persona usuaria mueve un sticker animado a «Sin Asignar»: la ventana desaparece y no queda reproducción visible antes del cambio; el sticker conserva su tipo animado para la presentación ya definida en «Capturas».
- La persona usuaria elimina un sticker animado mediante «Eliminar definitivamente»: la ventana desaparece y no queda reproducción visible antes de que se ejecute el comportamiento actual de borrar archivo y registro.
- Un sticker animado existente es inválido, está corrupto, contiene menos de dos fotogramas o no puede decodificarse: conserva registro y archivo, presenta sus etiquetas de GIF y muestra «Vista previa no disponible» en sus opciones.
- En API 26 o 27, las opciones de un sticker animado válido muestran un fotograma fijo y «GIF animado» debajo de la vista previa, sin movimiento.
- Un paquete sin stickers conserva su estado vacío actual, sin badges ni vistas previas.

## Fuera de alcance

- Cambiar las tarjetas de la lista «Mis Paquetes» o el icono del paquete.
- Crear, convertir, reparar o volver a validar archivos animados durante esta funcionalidad.
- Modificar el flujo de captura, la clasificación, las secciones o las vistas previas de «Capturas» definidas por la spec 003.
- Añadir secciones o cabeceras para separar stickers estáticos y animados dentro de un paquete.
- Cambiar la creación, gestión o envío de paquetes a WhatsApp.
- Cambiar formatos, límites, dimensiones, esquema de datos persistidos, migraciones o dependencias.

## Riesgos

- La reproducción automática fuera de la ventana de opciones podría aumentar el consumo de recursos y confundir la revisión visual; por ello la rejilla del paquete y el selector «Añadir desde Capturas» se limitan a un fotograma fijo.
- Un archivo existente marcado como animado puede estar corrupto o no contener movimiento; debe poder identificarse sin que la vista previa altere ni elimine datos de la persona usuaria.
- El dispositivo de validación disponible usa API 37 y no se dispone de un dispositivo con API 26 o 27; el comportamiento de RF-5 se comprobará mediante revisión de código y quedará como riesgo residual, no como validación obligatoria mediante el MCP de Android.
- La detención y liberación interna de la vista previa no es directamente observable mediante el MCP de Android. La evidencia observable será que, al cerrar, mover o eliminar, la ventana desaparece y no queda reproducción visible, y que al abrir otro sticker no se ve la reproducción anterior; la garantía interna se comprobará mediante revisión técnica y pruebas automatizadas.

## Criterios de finalización

- En la rejilla única de un paquete, cada sticker animado muestra el badge GIF con el estilo de la spec 003 y un fotograma fijo, sin secciones nuevas ni reproducción automática; los stickers estáticos no cambian.
- En el selector «Añadir desde Capturas», cada captura animada muestra el badge GIF con el estilo de la spec 003 y un fotograma fijo, sin reproducción automática; las capturas estáticas y la acción de asignación no cambian.
- En un dispositivo físico con API 28 o superior conectado por USB, mediante el MCP de Android, «Opciones del Sticker» muestra «GIF animado» debajo de la vista previa y al menos dos estados visualmente distintos de un sticker animado válido, reiniciando desde el inicio al reabrirse.
- En un dispositivo físico con API 28 o superior conectado por USB, mediante el MCP de Android, un sticker animado inválido, corrupto, de menos de dos fotogramas o no decodificable conserva su archivo y registro, mantiene sus etiquetas y muestra «Vista previa no disponible» en las opciones.
- En un dispositivo físico con API 28 o superior conectado por USB, mediante el MCP de Android, cerrar, mover a «Sin Asignar» o eliminar mediante «Eliminar definitivamente» hace desaparecer la ventana sin dejar reproducción visible; al abrir otro sticker no se ve la reproducción anterior, y mover conserva el tipo animado.
- Un paquete sin stickers conserva su estado vacío actual, sin badges ni vistas previas.
- Las pruebas `.\gradlew test` y la compilación `.\gradlew.bat assembleDebug`, ejecutadas desde la raíz del proyecto en Windows, finalizan correctamente.

## Preguntas abiertas

- Ninguna.
