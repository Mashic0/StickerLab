# Spec 006 — Tipos de stickers por paquete
Estado: implementada

## Contexto y objetivo

Actualmente una misma selección de «Capturas sin asignar» y un mismo paquete pueden admitir stickers animados y estáticos sin una restricción común. Esto puede crear paquetes incompatibles con las expectativas de WhatsApp, mostrar un tipo de paquete incorrecto y permitir acciones de importación o asignación que no corresponden al contenido aceptado.

El objetivo es fijar un único tipo —animado o estático— para cada paquete, mantener homogéneas todas las selecciones destinadas a un paquete y hacer que ese tipo sea visible y respetado en los flujos de creación, organización, importación y transferencia a WhatsApp, sin perder stickers ni paquetes durante las operaciones normales.

## Usuarios

- Personas que crean paquetes nuevos a partir de capturas sin asignar o imágenes de la galería.
- Personas que asignan capturas individuales o múltiples a paquetes compatibles.
- Personas que revisan, amplían o transfieren paquetes de stickers a WhatsApp.

## Historias de usuario

- HU-1. Como persona usuaria, quiero crear una selección de capturas de un solo tipo para que no pueda formar accidentalmente un paquete mixto.
- HU-2. Como persona usuaria, quiero elegir el tipo al crear un paquete vacío, o que se deduzca cuando ya elegí capturas, para que cada paquete tenga una clasificación clara.
- HU-3. Como persona usuaria, quiero identificar con texto el tipo de cada paquete en su tarjeta y en su detalle para reconocer qué contenido acepta.
- HU-4. Como persona usuaria, quiero que «De Capturas» y «Asignar a un Paquete» solo ofrezcan contenido compatible para evitar asignaciones de un tipo incorrecto.
- HU-5. Como persona usuaria, quiero importar desde la galería solo en paquetes estáticos para no mezclar imágenes estáticas con paquetes animados.
- HU-6. Como persona usuaria, quiero que «+ Crear Nuevo» reutilice las capturas que estoy asignando para no obtener un paquete vacío ni perder el origen de la acción.

## Definiciones

- **Tipo de sticker**: clasificación exclusiva «Animado» o «Estático» de una captura o sticker.
- **Tipo de paquete**: clasificación fija de un paquete que determina el único tipo de stickers que admite.
- **Selección activa**: conjunto no vacío de capturas seleccionadas mediante pulsación larga o mediante clic simple durante una selección existente.
- **Paquete compatible**: paquete cuyo tipo coincide con el tipo de todas las capturas que se intenta asignar.
- **Importación desde galería**: incorporación de una imagen obtenida con el selector de galería; se considera siempre estática, aunque el archivo de origen tenga movimiento.
- **Estado vacío compatible**: estado que indica que no existen elementos del tipo requerido, aunque sí puedan existir elementos del tipo opuesto.

## Requisitos funcionales

- RF-1: CUANDO una persona usuaria inicie por pulsación larga una selección sobre una captura sin asignar, EL SISTEMA fijará como tipo de la selección el tipo de esa primera captura y marcará la captura como seleccionada.
- RF-2: MIENTRAS exista una selección activa de un tipo, EL SISTEMA mostrará atenuadas y deshabilitadas las capturas sin asignar del tipo opuesto y solo permitirá añadir, mediante clic simple o pulsación larga, capturas del mismo tipo.
- RF-3: CUANDO se pulse una captura atenuada del tipo opuesto mientras haya una selección activa, EL SISTEMA no modificará el tipo ni el conjunto de capturas seleccionadas, no abrirá la vista previa individual, no iniciará una asignación y no mostrará ningún aviso ni mensaje; la atenuación será la única retroalimentación.
- RF-4: CUANDO la selección activa quede sin capturas, EL SISTEMA dejará de fijar un tipo, restaurará el comportamiento ordinario de pulsación simple y ocultará las acciones exclusivas de selección.
- RF-5: CUANDO la persona usuaria pulse el FAB con 0 capturas seleccionadas, EL SISTEMA mostrará botones segmentados para elegir «Animado» o «Estático», comenzará sin ninguna opción seleccionada y mantendrá «Crear Paquete» deshabilitado hasta que la persona elija exactamente uno de los dos tipos.
- RF-6: CUANDO la persona usuaria pulse el FAB con una o más capturas seleccionadas, EL SISTEMA deducirá el tipo del paquete del tipo común de esas capturas, no mostrará los botones segmentados y, al confirmar, creará el paquete de ese tipo y le asignará todas las capturas seleccionadas.
- RF-7: EL SISTEMA mantendrá para cada paquete un tipo fijo «Animado» o «Estático» y rechazará cualquier operación que intente añadir al paquete un sticker del tipo opuesto.
- RF-8: SI una asignación de una o varias capturas incluye un tipo incompatible con el paquete de destino, ENTONCES EL SISTEMA no modificará la asignación de ninguna de las capturas del intento y mostrará un aviso comprensible de incompatibilidad.
- RF-9: CUANDO se muestre un paquete en «Mis paquetes», EL SISTEMA presentará un badge textual «Animado» o «Estático» que identifique inequívocamente su tipo; el color podrá reforzar esa distinción, pero el texto será suficiente sin depender del color.
- RF-10: CUANDO se muestre el interior de un paquete, EL SISTEMA presentará el mismo badge textual de tipo junto a la identificación del paquete, con una indicación semánticamente equivalente para tecnologías de asistencia.
- RF-11: CUANDO se abra «De Capturas» desde un paquete, EL SISTEMA mostrará únicamente capturas sin asignar cuyo tipo coincida con el tipo del paquete, manteniendo sin cambios la presentación, las secciones y la disposición existentes del selector; el único cambio será el filtrado del contenido.
- RF-12: SI no existen capturas sin asignar compatibles al abrir «De Capturas», ENTONCES EL SISTEMA mostrará el estado vacío existente del selector y no mostrará capturas del tipo opuesto, sin introducir cambios de presentación, secciones o disposición; la ausencia de capturas compatibles se aplicará aunque existan capturas sin asignar del otro tipo.
- RF-13: MIENTRAS un paquete sea animado, EL SISTEMA no mostrará «De Galería» y no ofrecerá desde ese paquete el selector ni la importación de imágenes de galería.
- RF-14: MIENTRAS un paquete sea estático, EL SISTEMA mostrará «De Galería» habilitada y operativa, tratará cualquier importación de galería como sticker estático y permitirá añadirla solamente a ese paquete estático.
- RF-15: CUANDO la persona usuaria solicite «Asignar a un Paquete» para una selección de capturas o para una captura individual, EL SISTEMA filtrará la lista para mostrar únicamente paquetes compatibles con el tipo común de las capturas que se van a asignar.
- RF-16: SI no existe ningún paquete compatible en «Asignar a un Paquete», ENTONCES EL SISTEMA mostrará un estado vacío específico por tipo, ocultará paquetes incompatibles y mantendrá disponible la opción de crear un paquete compatible.
- RF-17: CUANDO la persona usuaria elija «+ Crear Nuevo» desde «Asignar a un Paquete», EL SISTEMA abrirá el flujo de creación con todas las capturas de origen como selección, deducirá el tipo común de esas capturas, no mostrará los botones segmentados y, al confirmar, creará el paquete con esas mismas capturas ya asignadas.
- RF-18: CUANDO la persona usuaria cancele la creación iniciada desde «+ Crear Nuevo», EL SISTEMA dejará las capturas de origen sin asignar y conservará intacta la selección desde la que se abrió el diálogo.
- RF-19: MIENTRAS haya al menos una captura seleccionada en «Capturas», EL SISTEMA mostrará la acción «Asignar» correspondiente a la selección y ocultará «Importar Imagen»; «Importar Imagen» solo será visible cuando la selección esté vacía.
- RF-20: CUANDO la persona usuaria quite manualmente la última captura de una selección, EL SISTEMA ocultará «Asignar», volverá a mostrar «Importar Imagen» y restablecerá la posibilidad de iniciar una selección de cualquier tipo.
- RF-21: CUANDO un paquete se exponga para su uso en WhatsApp, EL SISTEMA declarará el paquete como animado si y solo si su tipo es «Animado» y todos sus stickers son animados; lo declarará como estático si y solo si su tipo es «Estático» y todos sus stickers son estáticos.
- RF-22: SI al intentar transferir un paquete a WhatsApp se detecta una mezcla o una incoherencia entre el tipo del paquete y alguno de sus stickers, ENTONCES EL SISTEMA impedirá la transferencia, conservará todos los datos y explicará que el contenido del paquete debe ser de un único tipo.

## Requisitos no funcionales

- RNF-1: EL SISTEMA no perderá ni alterará stickers, paquetes o archivos durante operaciones normales de selección, creación, asignación, cancelación, filtrado o transferencia; solo las eliminaciones solicitadas expresamente por la persona usuaria podrán retirarlos.
- RNF-2: EL SISTEMA conservará el tipo fijo de cada paquete durante toda su vida útil, incluso cuando el paquete esté vacío, y lo reflejará de forma coherente en sus controles y en su badge.
- RNF-3: EL SISTEMA mantendrá las restricciones vigentes de WhatsApp: WebP de 512 × 512, stickers estáticos de hasta 100 KB, stickers animados de hasta 500 KB, icono WebP de 96 × 96 y hasta 50 KB, y de 3 a 30 stickers por paquete.
- RNF-4: EL SISTEMA mostrará en español todos los textos, avisos, badges y estados vacíos introducidos por esta funcionalidad.
- RNF-5: EL SISTEMA permitirá distinguir el tipo de cada paquete por texto y mediante una semántica accesible equivalente, sin depender exclusivamente del color.
- RNF-6: EL SISTEMA realizará las comprobaciones de tipo antes de modificar la asignación de los stickers, de forma que un intento incompatible no deje asignaciones parciales.

## Casos límite

- Se inicia una selección con una captura animada: todas las capturas estáticas quedan atenuadas y deshabilitadas; ocurre lo mismo en sentido inverso.
- Durante una selección animada se toca una captura estática atenuada con clic simple o pulsación larga: el conjunto y el tipo de la selección no cambian, no se abre una vista previa ni se inicia otra acción, y no aparece ningún aviso; la atenuación es la única retroalimentación.
- Se deselecciona la última captura mediante clic: desaparece el modo de selección, se muestran de nuevo con apariencia normal las capturas de ambos tipos, se muestra «Importar Imagen» y se oculta «Asignar».
- Se crea un paquete desde el FAB sin capturas seleccionadas: los botones segmentados empiezan sin selección y «Crear Paquete» permanece deshabilitado hasta elegir «Animado» o «Estático».
- Se crea un paquete desde el FAB o desde «+ Crear Nuevo» con capturas seleccionadas: no se muestran botones segmentados, el paquete adopta el tipo común y todas las capturas quedan asignadas al confirmar.
- La acción de crear desde «+ Crear Nuevo» se cancela: no aparece un paquete nuevo, las capturas continúan sin asignar y se conserva intacta la selección de origen.
- Un paquete nuevo queda vacío al crearse: conserva obligatoriamente el tipo elegido y su badge lo muestra desde «Mis paquetes» y desde el interior del paquete.
- Existen capturas sin asignar de ambos tipos, pero el paquete solo es de uno: «De Capturas» ofrece exclusivamente el tipo compatible y conserva la presentación, las secciones y la disposición actuales del selector.
- Existen capturas sin asignar, pero ninguna del tipo del paquete: «De Capturas» muestra su estado vacío existente, sin una rejilla con el otro tipo ni cambios de presentación.
- Existen paquetes, pero ninguno compatible con la selección: «Asignar a un Paquete» muestra el estado vacío compatible y la opción «+ Crear Nuevo».
- Al abrir un paquete animado, «De Galería» no aparece y no existe desde ese paquete la posibilidad de iniciar un selector o una importación desde galería.
- Una imagen de galería con movimiento se importa en un paquete estático: se incorpora únicamente como sticker estático.
- Al transferir se detecta que el tipo declarado del paquete no coincide con alguno de sus stickers: se bloquea la transferencia sin modificar ni eliminar datos y se explica la incoherencia como comprobación defensiva.
- Se intenta asignar varias capturas y el paquete cambia de disponibilidad o resulta incompatible antes de confirmar: no se realiza una asignación parcial.

## Fuera de alcance

- Cambiar los formatos, tamaños, límites o reglas de captura de stickers ya definidos.
- Convertir automáticamente un GIF animado en estático o una imagen estática en animada.
- Importar o reconocer contenido animado procedente de la galería; toda importación de galería es estática.
- Reparar o volver a codificar archivos de stickers durante esta funcionalidad.
- Dividir, fusionar o reorganizar paquetes con contenido mixto.
- Soportar paquetes heredados, mixtos o sin tipo procedentes de una versión anterior, porque la app no está en producción y no existen datos previos que migrar; sí se conserva la comprobación defensiva de coherencia antes de transferir a WhatsApp.
- Modificar la navegación posterior a la creación de un paquete desde el FAB o desde «+ Crear Nuevo»; se mantiene el comportamiento vigente.
- Añadir tipos de paquete distintos de «Animado» y «Estático».
- Cambiar la cantidad máxima de 30 stickers, el mínimo de 3 para WhatsApp o el comportamiento de edición o eliminación no relacionado con el tipo.

## Criterios de finalización

- Una selección iniciada por pulsación larga es homogénea; las capturas del tipo opuesto se muestran atenuadas y sus toques simple o largo no producen cambios, vista previa, asignación ni mensajes.
- El flujo del FAB sin selección empieza sin tipo elegido y mantiene «Crear Paquete» deshabilitado; con selección deduce el tipo, oculta los botones segmentados y asigna todas las capturas al confirmar.
- Todo paquete nace con tipo, incluso si está vacío, y «Mis paquetes» y su detalle muestran un badge textual inequívoco.
- «De Capturas» filtra por el tipo del paquete; conserva la presentación, las secciones y la disposición existentes, y muestra el estado vacío existente cuando no hay contenido compatible.
- «De Galería» aparece y permite importar contenido solo en paquetes estáticos; no se muestra ni permite importación en paquetes animados.
- «Asignar a un Paquete» solo muestra destinos compatibles y «+ Crear Nuevo» crea un paquete del tipo correcto con todas las capturas de origen, incluido el caso de una captura individual; la navegación posterior a esa creación se mantiene sin cambios.
- En «Capturas», «Asignar» e «Importar Imagen» se muestran de forma excluyente según exista o no una selección; al vaciarla, las capturas recuperan su apariencia normal.
- Ninguna operación normal permite mezclar tipos en un paquete, y una incoherencia detectada impide su transferencia a WhatsApp sin eliminar ni modificar datos.
- No se requiere ni se valida compatibilidad con paquetes heredados o mixtos de una versión anterior.

## Dudas abiertas

- Ninguna.
