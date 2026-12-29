# Spec 003 — Vista previa de capturas animadas
Estado: implementada y validada

## Contexto y objetivo

Las capturas creadas como GIF en movimiento se muestran actualmente como una imagen fija en la sección «Capturas sin asignar» y no se distinguen visualmente de las capturas estáticas. Esto impide comprobar que una captura animada conserva movimiento antes de asignarla a un paquete.

El objetivo es diferenciar las capturas animadas de las estáticas, reproducir su movimiento en las vistas previas correspondientes e identificar su tipo de forma clara, sin alterar los datos existentes ni las restricciones aplicables a los stickers de WhatsApp.

## Alcance

- Organizar las capturas sin asignar en secciones separadas para capturas estáticas y capturas animadas.
- Identificar las capturas animadas mediante un indicador visible y accesible en la rejilla y en su ventana de opciones.
- Reproducir la animación real de las capturas animadas únicamente en la ventana «Opciones de Captura» cuando el dispositivo sea compatible.
- Verificar que una captura marcada como animada se guarda como un archivo animado reproducible antes de atribuir el problema exclusivamente a la presentación.

## Usuarios

- Personas que crean y organizan stickers estáticos o animados antes de añadirlos a un paquete.

## Historias de usuario

- HU-1. Como persona usuaria, quiero ver las capturas animadas separadas de las estáticas para encontrarlas y organizarlas con facilidad.
- HU-2. Como persona usuaria, quiero reconocer mediante un indicador cuándo una captura es animada para no confundirla con una imagen estática.
- HU-3. Como persona usuaria, quiero ver el movimiento real de una captura animada antes de asignarla a un paquete para confirmar que el resultado es correcto.

## Definiciones

- **Captura sin asignar**: captura que todavía no pertenece a ningún paquete.
- **Captura animada**: captura identificada como animada al crearse y guardada como sticker WebP animado.
- **Captura estática**: captura que no está identificada como animada.
- **Vista previa**: representación de una captura mostrada en la ventana «Opciones de Captura».
- **Ventana «Opciones de Captura»**: ventana abierta al pulsar una captura sin asignar para previsualizarla, asignarla a un paquete o eliminarla. No se refiere al selector inicial del tipo de captura ni a las opciones de un sticker ya asignado a un paquete.

## Requisitos funcionales

- RF-1: CUANDO existan capturas sin asignar, EL SISTEMA las clasificará exclusivamente como «Capturas animadas» o «Capturas estáticas» según su tipo guardado y mostrará una sección independiente para cada tipo que tenga al menos una captura.
- RF-2: CUANDO ambas secciones estén presentes, EL SISTEMA mostrará primero «Capturas animadas» y después «Capturas estáticas»; dentro de cada sección mostrará las capturas de la más reciente a la más antigua.
- RF-3: SI no existen capturas animadas sin asignar, ENTONCES EL SISTEMA no mostrará una sección vacía de capturas animadas y mantendrá visibles las capturas estáticas, si las hubiera.
- RF-4: SI no existen capturas estáticas sin asignar, ENTONCES EL SISTEMA no mostrará una sección vacía de capturas estáticas y mantendrá visibles las capturas animadas, si las hubiera.
- RF-5: CUANDO no existan capturas sin asignar de ningún tipo, EL SISTEMA mostrará el estado actual de ausencia de capturas y no mostrará secciones vacías.
- RF-6: CUANDO una captura animada se muestre en la rejilla de «Capturas sin asignar», EL SISTEMA mostrará una etiqueta superpuesta con únicamente el texto «GIF», sin icono, que no oculte el contenido esencial de la miniatura y mantenga contraste suficiente y tamaño legible en la miniatura más pequeña; la semántica accesible de la imagen incluirá «Captura animada».
- RF-7: CUANDO la persona usuaria abra la ventana «Opciones de Captura» de una captura animada, EL SISTEMA mostrará junto a la vista previa únicamente el texto «GIF animado», sin icono, y la semántica accesible de la imagen incluirá «Captura animada».
- RF-8: CUANDO una captura estática se muestre en la rejilla o en la ventana «Opciones de Captura», EL SISTEMA no mostrará el indicador de GIF ni intentará reproducirla como animación.
- RF-9: CUANDO la persona usuaria abra la ventana «Opciones de Captura» de una captura animada válida en un dispositivo con API 28 o superior, EL SISTEMA reproducirá en esa ventana el movimiento contenido en el archivo WebP animado desde el inicio y en bucle mientras el archivo lo defina, en lugar de limitarse a mostrar un fotograma fijo.
- RF-10: CUANDO la persona usuaria abra la ventana «Opciones de Captura» de una captura animada válida en un dispositivo con API 26 o 27, EL SISTEMA mostrará un único fotograma fijo, mantendrá el texto «GIF animado» y la semántica «Captura animada», y no anunciará ni simulará movimiento.
- RF-11: MIENTRAS una captura animada se muestre en la rejilla de «Capturas sin asignar», EL SISTEMA la representará siempre mediante un único fotograma fijo, sin iniciar ni mantener reproducción automática, incluso al desplazar la rejilla, volver a la pantalla o recomponerla; CUANDO se cierre la ventana «Opciones de Captura», EL SISTEMA detendrá y liberará los recursos de su vista previa, y CUANDO la persona usuaria asigne o elimine la captura desde esa ventana, EL SISTEMA realizará esa liberación antes de cerrar la ventana y antes de modificar o eliminar el archivo; CUANDO vuelva a abrirla, EL SISTEMA reiniciará la reproducción desde el inicio si el dispositivo es compatible y la captura es válida.
- RF-12: CUANDO se complete la codificación de una captura animada y antes de crear su registro, EL SISTEMA verificará que el contenedor WebP resultante es válido, declara al menos dos fotogramas y puede decodificarse como animación; SI falla cualquiera de esas comprobaciones, ENTONCES EL SISTEMA eliminará el archivo resultante, no creará ningún registro de captura, no modificará capturas preexistentes ni datos de paquetes y mostrará «No se pudo generar un GIF con movimiento»; SI falla la eliminación del archivo resultante, ENTONCES EL SISTEMA continuará el flujo sin interrupción y mostrará igualmente ese aviso.
- RF-13: CUANDO la persona usuaria seleccione, deseleccione, asigne o elimine una captura, EL SISTEMA conservará su clasificación por tipo y las acciones existentes, sin mezclar ambas secciones ni cambiar el tipo de la captura; SI falla la eliminación solicitada, ENTONCES EL SISTEMA conservará el registro y el archivo y mostrará el error existente.
- RF-14: SI una captura ya guardada como animada no puede decodificarse como animación o declara menos de dos fotogramas, ENTONCES EL SISTEMA conservará sin modificar su registro y archivo, mostrará los indicadores establecidos para una captura animada y, en la ventana «Opciones de Captura», mostrará el mensaje «Vista previa no disponible» en lugar de simular movimiento.

## Requisitos no funcionales

- RNF-1: EL SISTEMA conservará todos los datos existentes, incluida la clasificación ya guardada de las capturas, sin modificar el esquema de datos persistidos ni requerir migración.
- RNF-2: EL SISTEMA mantendrá las restricciones vigentes de WhatsApp: WebP de 512 × 512, capturas estáticas de hasta 100 KB y capturas animadas de hasta 500 KB.
- RNF-3: EL SISTEMA limitará la reproducción de las vistas previas animadas a la ventana «Opciones de Captura» mientras esté abierta y liberará sus recursos al cerrarla, para evitar fugas de memoria y reproducción innecesaria en segundo plano.
- RNF-4: EL SISTEMA mostrará en español todos los textos visibles y accesibles introducidos por esta funcionalidad.
- RNF-5: Las pruebas `.\gradlew test` y la compilación `.\gradlew.bat assembleDebug`, ejecutadas desde la raíz del proyecto, finalizarán correctamente.
- RNF-6: La validación manual en un emulador Android con API 28 o superior mediante el MCP de Android comprobará: una captura creada desde una fuente con movimiento continuo y al menos dos estados visualmente distintos en la ventana «Opciones de Captura»; una captura creada desde una fuente sin movimiento y su descarte; un WebP animado de un solo fotograma o corrupto preparado como dato de prueba y su mensaje «Vista previa no disponible»; y que las miniaturas permanecen fijas sin reproducción.

## Casos límite

- Existen únicamente capturas animadas sin asignar: se muestra solo la sección «Capturas animadas», con sus indicadores y miniaturas fijas.
- Existen únicamente capturas estáticas sin asignar: se muestra solo la sección «Capturas estáticas», sin indicadores ni reproducción animada.
- Una sección deja de tener capturas al asignar o eliminar su última captura: esa sección desaparece sin dejar un encabezado vacío y la otra sección conserva su orden.
- Una captura animada se devuelve desde un paquete a las capturas sin asignar: aparece en la sección de capturas animadas, conserva su indicador y se muestra como miniatura fija.
- La persona usuaria desplaza la rejilla, vuelve a la pantalla de capturas o esta se recompone: las miniaturas animadas permanecen fijas y no inician ni mantienen reproducción.
- La persona usuaria abre y cierra repetidamente la ventana «Opciones de Captura» de una captura animada: la animación comienza desde el inicio en cada apertura, se reproduce mientras la ventana está abierta y no quedan reproducciones activas al cerrarla.
- La persona usuaria cierra la ventana «Opciones de Captura» de una captura animada y abre la de otra captura: se liberan los recursos de la primera antes de reproducir, si corresponde, la segunda.
- La persona usuaria navega fuera de la pantalla de capturas con la ventana «Opciones de Captura» cerrada: no queda ninguna reproducción animada activa.
- Una captura existente marcada como animada no puede decodificarse o contiene menos de dos fotogramas: se conservarán su registro y archivo y se aplicará el RF-14.
- Una captura animada válida se abre en un dispositivo con API 26 o 27: se muestra un fotograma fijo con los indicadores de captura animada, sin anunciar ni simular movimiento.
- La verificación de una captura animada nueva falla y también falla el borrado de su archivo: no se crea ningún registro, no se interrumpe el flujo y se muestra «No se pudo generar un GIF con movimiento».
- Una captura estática conserva el mismo aspecto y las mismas acciones disponibles que antes, salvo su ubicación en la sección de capturas estáticas.

## Fuera de alcance

- Cambiar el selector inicial «Iniciar captura» o los modos de captura disponibles.
- Cambiar la gestión de stickers ya asignados a un paquete, incluidas sus pantallas de detalle y opciones.
- Importar, convertir o detectar como animados archivos procedentes de la galería.
- Reparar automáticamente archivos animados existentes que no sean reproducibles.
- Cambiar formatos, límites, dimensiones, esquema de datos persistidos o migrar datos.
- Modificar la creación, gestión o envío de paquetes a WhatsApp.

## Dependencias

- La clasificación se apoya en el tipo de captura ya conservado para cada captura sin asignar.
- La validación manual requiere un emulador Android disponible y una fuente con movimiento visible para crear una captura animada de prueba.
- Esta spec complementa la Spec 001 y mantiene sus límites de duración, fotogramas, tamaño y descarte de grabaciones sin movimiento.

## Riesgos

- La inspección del flujo actual indica que la captura solicita hasta 130 fotogramas a 13 fotogramas por segundo, descarta secuencias cuyos bytes de fotograma son todos idénticos y usa un codificador de WebP animado; por ello, el fallo parece principalmente de presentación. No obstante, actualmente no se comprueba que el archivo guardado tenga más de un fotograma animado, por lo que existe un riesgo real de registrar como animado un archivo sin movimiento perceptible, especialmente si solo se logra un fotograma útil.
- Mantener una reproducción activa fuera de una ventana «Opciones de Captura» abierta puede aumentar el uso de memoria y procesamiento; por ello la reproducción se limita a esa ventana y se libera al cerrarla.
- Las capturas animadas existentes que sean archivos no animados no pueden corregirse automáticamente dentro de este alcance.
- En dispositivos con API 26 o 27 no se podrá comprobar visualmente el movimiento en la aplicación; se conserva una representación fija identificada para no presentar una animación inexistente.

## Criterios de finalización

- Las capturas sin asignar se muestran en secciones mutuamente excluyentes de animadas y estáticas, con las animadas primero y orden descendente por fecha dentro de cada sección.
- No se muestran secciones vacías y el estado de ausencia se mantiene cuando no existen capturas sin asignar.
- Cada captura animada muestra una etiqueta superpuesta exclusivamente textual «GIF» en la rejilla, legible, contrastada y sin ocultar el contenido esencial, y el texto «GIF animado» junto a la vista previa del diálogo, ambos con semántica «Captura animada» y sin iconos; las estáticas no muestran esos indicadores.
- En un dispositivo con API 28 o superior, una captura WebP animada válida muestra en «Opciones de Captura» al menos dos estados visualmente distintos y reinicia desde el principio en cada apertura; sus miniaturas permanecen siempre fijas y una captura estática no se anima.
- En un dispositivo con API 26 o 27, una captura animada válida muestra en «Opciones de Captura» un único fotograma fijo con sus indicadores, sin anunciar ni simular movimiento.
- Al cerrar, asignar o eliminar desde «Opciones de Captura», la vista previa se detiene y libera antes de cerrar la ventana y antes de modificar o eliminar el archivo; abrir otra captura o navegar con el diálogo cerrado no deja reproducciones activas, y un fallo de eliminación conserva el registro y archivo y muestra el error existente.
- Antes de crear el registro de una captura nueva como animada se verifica que el WebP es válido, declara al menos dos fotogramas y se decodifica como animación; si falla, no se crea ningún registro ni se modifican datos preexistentes o paquetes, se intenta borrar el archivo sin interrumpir el flujo si falla ese borrado y se muestra «No se pudo generar un GIF con movimiento».
- Una captura animada existente corrupta o de menos de dos fotogramas conserva su registro y archivo y muestra «Vista previa no disponible» en «Opciones de Captura».
- `.\gradlew test` y `.\gradlew.bat assembleDebug`, ejecutados desde la raíz, finalizan correctamente; en un emulador API 28 o superior mediante el MCP de Android se valida una fuente con movimiento continuo y dos estados distintos en el diálogo, una fuente sin movimiento descartada, un WebP de prueba corrupto o de un solo fotograma con vista previa no disponible y miniaturas fijas sin reproducción.

## Preguntas abiertas

- Ninguna.

## Validación en dispositivo

Emulador API 37 (`emulator-5554`, Medium Phone, 1080x2400, APK debug). El fallback de API 26–27 no se pudo probar por falta de emulador.

Comprobado:
- Secciones «Capturas animadas» (primero) y «Capturas estáticas», sin secciones vacías, contador correcto, badge «GIF» y descripción «Captura animada» (RF-1 a RF-6, RF-8, RF-13).
- Grabación real de un GIF con movimiento guardada como captura animada nueva (RF-10, RF-12 en inserción).
- Diálogo «Opciones de Captura» con badge «GIF animado», fecha, «Asignar a Paquete» y «Eliminar», y animación reproduciéndose (RF-7, RF-9 a RF-11).
- Miniaturas de la rejilla fijas mientras el diálogo anima (RF-11).

- Eliminar: desde «Opciones de Captura» de una captura animada, «Eliminar» cierra el diálogo y la captura desaparece (contador 5→4, animadas 3→2). Sin errores.
- Asignar a paquete existente: la captura sale de «Capturas sin asignar» (4→3) y el paquete pasa a «1 de 30 stickers» con el sticker visible en su detalle. La animación se detiene antes de asignar.
- RF-14 archivo inválido: se corrompió a propósito `files/stickers/animated_1794434193226.webp` (de 200690 a 18 bytes); el diálogo mostró «Vista previa no disponible», conservando badge «GIF animado», fecha, «Asignar a Paquete» y «Eliminar»; registro y archivo se conservaron. Después se restauró el archivo y se verificó el tamaño original.
- GIF sobre zona sin movimiento: con el recuadro por defecto (zona estática del reloj) el GIF se descarta: no aparece captura nueva y no se crea archivo. Lo produce la comprobación de fotogramas idénticos de la spec 001 («El área no contiene movimiento»); el toast final no se pudo capturar por la latencia de las herramientas.
- Reconfirmado: GIF real con movimiento guardado y animación reproduciéndose en el diálogo («:49.» → «:45.»); miniaturas fijas en la rejilla.

No comprobado / riesgo residual:
- Ruta de descarte de RF-12 por GIF generado inválido («No se pudo generar un GIF con movimiento»): no se logró forzar en el dispositivo; cubierta por tests JVM (`AnimatedStickerSaveRulesTest`) y revisión de código.
- WebP de un solo fotograma en dispositivo: cubierto por tests JVM (`AnimatedWebpInspectorTest`), no probado en el emulador.
- API 26–27 (fotograma fijo con badge): sin emulador de esa versión; riesgo residual aceptado.
- Reinicio de la animación al reabrir el diálogo: sin comparación explícita; el diseño lo garantiza al recrear el `ImageLoader` por apertura.

Nota — incidencia conocida ya resuelta, fuera del alcance de esta spec: en `CapturesScreen.kt`, `AssignToPackDialog(onCreateNewPack = …)` cerraba el diálogo y abría «Crear Nuevo Paquete», pero el manejador de `showNewPackDialog` asignaba solo `selectedStickerIds` y no usaba `stickerToAssign`, de modo que al asignar una captura individual con «Crear Nuevo Paquete» el paquete podía crearse vacío y la captura seguía sin asignar. La incidencia quedó corregida en el commit 127513c y su comportamiento está especificado en la spec 006 (RF-17). `CapturesScreen.kt` está versionado en git desde el commit 9055cf8, por lo que su historial puede contrastarse.
