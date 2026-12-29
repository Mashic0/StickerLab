# Spec 001 — Captura mediante botón flotante
Estado: aprobada

## Contexto y objetivo
La activación actual de la opción de captura puede cerrarse inesperadamente al aceptar el permiso de captura. Además, comienza el flujo de captura antes de que la persona usuaria indique que desea capturar y qué tipo de resultado necesita.

El objetivo es que activar la opción deje disponible un botón flotante real sobre la interfaz, sin iniciar una captura. Desde ese botón, la persona usuaria podrá confirmar el inicio de una captura, elegir entre una imagen estática o un GIF en movimiento y delimitar un área rectangular de la pantalla. Así se reduce el riesgo de cierres inesperados y se da control explícito sobre cada captura.

## Usuarios
- Personas que crean stickers a partir de contenido visible en la pantalla de otras aplicaciones.

## Historias de usuario
- HU-1. Como persona usuaria, quiero activar un botón flotante sin que se inicie una captura para poder decidir cuándo capturar contenido.
- HU-2. Como persona usuaria, quiero que el botón flotante aparezca centrado en el borde derecho y poder moverlo durante su uso para no ocultar el contenido que deseo capturar.
- HU-3. Como persona usuaria, quiero confirmar el inicio, elegir entre imagen estática o GIF en movimiento y conceder la autorización de captura antes de delimitar el área, para obtener el tipo de captura que necesito.
- HU-4. Como persona usuaria, quiero seleccionar un área rectangular de la pantalla después de conceder la autorización de captura, para capturar solo el contenido relevante y, si elijo GIF, controlar manualmente el final de la grabación.
- HU-5. Como persona usuaria, quiero cancelar el flujo de captura sin generar contenido para poder volver a intentarlo después.

## Definiciones
- **Activación**: acción desde la aplicación que habilita el botón flotante.
- **Botón flotante**: control visible sobre la interfaz del dispositivo, situado inicialmente en el centro del borde derecho, que puede desplazarse durante su uso y desde el que se inicia o finaliza un flujo de captura.
- **Captura estática**: resultado obtenido de una única imagen de la pantalla.
- **GIF en movimiento**: resultado animado obtenido del área seleccionada de la pantalla, con una duración máxima de 10 segundos y 13 fotogramas por segundo.
- **Área de captura**: región rectangular delimitada por la persona usuaria dentro de la pantalla.
- **Selector de tipo de captura**: capa superpuesta a pantalla completa que, tras pulsar el botón flotante, permite a la persona usuaria iniciar una captura estática, iniciar un GIF en movimiento o cancelar sin iniciar ninguna captura.

## Requisitos funcionales
- RF-1: CUANDO la persona usuaria active la opción del botón flotante y tenga concedido el permiso para mostrarse sobre otras aplicaciones, EL SISTEMA mostrará el botón flotante centrado verticalmente en el borde derecho, sin iniciar una captura ni solicitar autorización para capturar la pantalla en ese momento.
- RF-2: CUANDO la persona usuaria active la opción del botón flotante, EL SISTEMA completará la activación sin cerrarse inesperadamente.
- RF-3: SI la persona usuaria activa la opción del botón flotante sin tener concedido el permiso para mostrarse sobre otras aplicaciones, ENTONCES EL SISTEMA abrirá la pantalla del sistema para concederlo y mostrará el botón flotante después de que se conceda el permiso.
- RF-4: SI la persona usuaria rechaza o cancela el permiso para mostrarse sobre otras aplicaciones, ENTONCES EL SISTEMA no mostrará el botón flotante, informará a la persona usuaria y dejará desactivada la opción para que pueda reintentarlo.
- RF-5: MIENTRAS el botón flotante esté activado, EL SISTEMA lo mostrará sobre la interfaz y permitirá a la persona usuaria arrastrarlo a otra posición de la pantalla.
- RF-6: CUANDO se active el botón flotante después de haber sido detenido, EL SISTEMA lo mostrará de nuevo centrado verticalmente en el borde derecho, sin conservar la posición a la que se hubiera arrastrado anteriormente.
- RF-7: CUANDO la persona usuaria pulse el botón flotante sin arrastrarlo y no haya una grabación de GIF en curso, EL SISTEMA mostrará el selector de tipo de captura como una capa superpuesta a pantalla completa con un velo oscuro semitransparente y una tarjeta central con el título «Iniciar captura», la opción «Imagen estática» con su icono, la opción «GIF en movimiento» con su icono y la acción «Cancelar», aplicando el tema y el color de acento configurados por la persona usuaria en la aplicación.
- RF-8: CUANDO la persona usuaria confirme el inicio y seleccione un tipo de captura, EL SISTEMA solicitará la autorización de captura de pantalla para que la persona usuaria elija qué aplicación o contenido compartir antes de delimitar y confirmar un área rectangular de la pantalla.
- RF-9: CUANDO la persona usuaria conceda la autorización de captura de pantalla, EL SISTEMA permitirá delimitar y confirmar un área rectangular de la pantalla antes de iniciar la captura estática o la grabación del GIF.
- RF-10: CUANDO la persona usuaria haya concedido la autorización necesaria y confirmado el área, EL SISTEMA capturará únicamente el contenido comprendido dentro de esa área si se ha elegido captura estática.
- RF-11: CUANDO la persona usuaria haya concedido la autorización necesaria y confirmado el área, EL SISTEMA iniciará la grabación únicamente del contenido comprendido dentro de esa área si se ha elegido GIF en movimiento.
- RF-12: MIENTRAS haya una grabación de GIF en curso, EL SISTEMA la mantendrá a 13 fotogramas por segundo y limitará su duración a un máximo de 10 segundos.
- RF-13: CUANDO la persona usuaria pulse el botón flotante sin arrastrarlo durante una grabación de GIF en curso, EL SISTEMA finalizará la grabación.
- RF-14: CUANDO la persona usuaria arrastre el botón flotante durante una grabación de GIF en curso, EL SISTEMA moverá el botón y mantendrá la grabación en curso.
- RF-15: CUANDO una grabación de GIF alcance los 10 segundos, EL SISTEMA la finalizará y validará si contiene movimiento.
- RF-16: CUANDO la persona usuaria cancele el selector de tipo de captura, mediante la acción «Cancelar» o tocando fuera de su tarjeta, EL SISTEMA no iniciará la captura ni generará una captura nueva y mantendrá disponible el botón flotante.
- RF-17: CUANDO la persona usuaria cancele la selección del área después de conceder la autorización de captura de pantalla, EL SISTEMA no iniciará ni guardará una captura, liberará los recursos de captura y mantendrá disponible el botón flotante.
- RF-18: SI la persona usuaria rechaza o cancela la autorización de captura de pantalla después de seleccionar un tipo de captura, ENTONCES EL SISTEMA no mostrará la selección de área, no iniciará ni guardará una captura y mantendrá disponible el botón flotante.
- RF-19: SI todos los fotogramas de un GIF capturado son idénticos entre sí, ENTONCES EL SISTEMA no guardará la captura e informará a la persona usuaria de que el área no contiene movimiento.
- RF-20: SI no se puede completar la captura después de haberse concedido la autorización y confirmado el área, ENTONCES EL SISTEMA informará a la persona usuaria de que no se generó una captura, no guardará una captura nueva y mantendrá disponible el botón flotante.
- RF-21: CUANDO se cancele la sesión pendiente, se solicite la autorización de captura de pantalla o se destruya el servicio mientras el selector de tipo de captura está visible, EL SISTEMA retirará el selector de la pantalla de modo que no quede ninguna de sus vistas superpuestas sobre otras aplicaciones; la retirada será idempotente y no producirá errores aunque el selector ya se hubiera retirado.

## Requisitos no funcionales
- RNF-1: El flujo deberá conservar los datos existentes de la persona usuaria; una activación, cancelación o error de captura no eliminará stickers ni paquetes existentes.
- RNF-2: Todos los textos visibles para la persona usuaria deberán estar en español.
- RNF-3: El resultado guardado deberá respetar las restricciones vigentes aplicables a stickers estáticos o animados.
- RNF-4: El comportamiento deberá poder verificarse mediante las pruebas disponibles del proyecto con `.\gradlew test`.
- RNF-5: Al destruirse el servicio no quedarán tareas ni suscripciones activas que sigan observando las preferencias de la persona usuaria.

## Casos límite
- La persona usuaria activa el botón flotante sin el permiso para mostrarse sobre otras aplicaciones: se deberá abrir la pantalla del sistema correspondiente y no se deberá iniciar ninguna captura.
- La persona usuaria rechaza o cancela el permiso para mostrarse sobre otras aplicaciones: no deberá aparecer el botón flotante, se deberá informar a la persona usuaria y la opción deberá quedar desactivada para poder reintentarlo.
- La persona usuaria activa el botón flotante y no lo pulsa: no se deberá iniciar ninguna captura ni solicitar autorización de captura de pantalla.
- La persona usuaria arrastra el botón flotante: el gesto no deberá abrir el selector de tipo de captura.
- La persona usuaria vuelve a activar el botón tras haberlo detenido: el botón deberá aparecer centrado verticalmente en el borde derecho, sin recuperar la posición de una activación anterior.
- La persona usuaria pulsa el botón flotante repetidamente: no se deberán superponer selectores de tipo de captura ni flujos de captura; durante una grabación de GIF, una pulsación sin arrastre deberá finalizar esa grabación.
- La persona usuaria arrastra el botón flotante durante una grabación de GIF: el botón se deberá mover sin detener la grabación.
- La persona usuaria cancela el selector de tipo de captura, con «Cancelar» o tocando fuera de la tarjeta: no se deberá crear una captura parcial ni una entrada nueva de sticker y el botón flotante deberá seguir disponible.
- La persona usuaria rechaza o cancela la autorización de captura de pantalla después de elegir el tipo: no se deberá mostrar la selección de área, capturar ni guardar nada y el botón flotante deberá seguir disponible.
- La persona usuaria cancela la selección de área después de conceder la autorización de captura de pantalla: no se deberá capturar ni guardar nada, se deberán liberar los recursos de captura y el botón flotante deberá seguir disponible.
- El área delimitada es demasiado pequeña o queda fuera de los límites visibles: no se deberá guardar un resultado inválido y la persona usuaria deberá poder volver a intentarlo.
- La autorización de captura de pantalla se concede, pero la captura no puede completarse: se deberá informar a la persona usuaria, no se deberá guardar ningún resultado y el botón flotante deberá seguir disponible.
- La persona usuaria no vuelve a pulsar el botón durante una grabación de GIF: la grabación deberá finalizar al llegar a los 10 segundos.
- La persona usuaria elige GIF en movimiento y todos los fotogramas capturados son idénticos: no se deberá guardar la captura y se deberá informar a la persona usuaria de que el área no contiene movimiento.
- La persona usuaria elige GIF en movimiento y el contenido de pantalla deja de estar disponible durante el proceso: no se deberá guardar un resultado incompleto y se deberá informar a la persona usuaria.
- La persona usuaria ha elegido un tema o un color de acento en la aplicación: el selector de tipo de captura se mostrará con ese tema y ese color de acento.
- La persona usuaria tiene el selector de tipo de captura visible y la sesión pendiente se cancela, se solicita la autorización de captura de pantalla o el servicio se destruye: el selector deberá desaparecer de la pantalla, no deberá quedar ninguna de sus vistas superpuestas sobre otras aplicaciones y no se deberá iniciar ninguna captura.

## Fuera de alcance
- Cambiar la creación, gestión o envío de paquetes de stickers a WhatsApp.
- Modificar las capturas o la importación desde la galería.
- Añadir cuentas, sincronización remota o almacenamiento en servidores.
- Rediseñar otras pantallas de la aplicación que no participen en la activación o uso del botón flotante.

## Criterios de finalización
- La activación solicita el permiso para mostrarse sobre otras aplicaciones cuando falta y, después de concederlo, muestra un botón flotante real sin iniciar una captura ni provocar un cierre inesperado; si se rechaza o cancela, informa a la persona usuaria y deja desactivada la opción para reintentar.
- El botón flotante se muestra centrado verticalmente en el borde derecho en cada activación, se puede arrastrar durante su uso y pulsar para abrir el selector de tipo de captura.
- El selector de tipo de captura es una capa superpuesta a pantalla completa con velo oscuro semitransparente y una tarjeta central con el título «Iniciar captura», las opciones «Imagen estática» y «GIF en movimiento» con su icono y la acción «Cancelar», aplica el tema y el color de acento configurados por la persona usuaria, permite iniciar una captura estática o un GIF en movimiento y se cancela tanto con «Cancelar» como tocando fuera de la tarjeta.
- Si la sesión pendiente se cancela, se solicita la autorización de captura de pantalla o el servicio se destruye con el selector de tipo de captura visible, el selector desaparece y no queda ninguna de sus vistas superpuestas sobre otras aplicaciones; la retirada no produce errores aunque se repita, y al destruirse el servicio no quedan tareas ni suscripciones observando las preferencias de la persona usuaria.
- Tras confirmar el tipo, el flujo solicita la autorización de captura de pantalla para que la persona usuaria elija qué aplicación o contenido compartir; solo después de concederla permite seleccionar y confirmar un área rectangular.
- Tras concederse la autorización y confirmarse el área, el flujo solo captura o graba el contenido de esa área.
- Un GIF empieza tras concederse la autorización y confirmar el área, finaliza al pulsar el botón flotante sin arrastrarlo o al alcanzar 10 segundos, y se registra a 13 fotogramas por segundo; arrastrar el botón no detiene la grabación.
- Un GIF cuyos fotogramas capturados sean todos idénticos no se guarda e informa a la persona usuaria de que el área no contiene movimiento.
- Si se rechaza o cancela la autorización tras elegir el tipo, no se muestra la selección de área, no se genera ni guarda contenido y el botón flotante sigue disponible; si se cancela el área tras concederse la autorización, tampoco se genera ni guarda contenido, se liberan los recursos de captura y el botón flotante sigue disponible.
- Si la autorización se concede pero la captura no puede completarse, se informa a la persona usuaria, no se guarda contenido y el botón flotante sigue disponible.
- Las pruebas disponibles del proyecto finalizan correctamente con `.\gradlew test`.

## Cambios posteriores

- 2026-12-27 — Selector de tipo de captura: la confirmación de inicio deja de mostrarse como diálogo de la aplicación y pasa a mostrarse como capa superpuesta a pantalla completa con velo oscuro, tarjeta central con el título «Iniciar captura», las opciones «Imagen estática» y «GIF en movimiento» con su icono y la acción «Cancelar», tema y color de acento de las preferencias de la persona usuaria y cancelación también al tocar fuera de la tarjeta (RF-7 y RF-16). Se añade la retirada garantizada del selector al cancelar la sesión pendiente, solicitar la autorización de captura o destruirse el servicio, sin dejar vistas superpuestas, y que la destrucción del servicio no deje tareas ni suscripciones activas (RF-21 y RNF-5). Motivo: alinear el selector con el tema y el acento de la aplicación y corregir que el selector podía permanecer en pantalla si el servicio se detenía o se destruía con él abierto. El selector pertenece a esta spec; el cambio no altera el alcance de la spec 003 sobre la vista previa de capturas animadas.

## Excepción de conservación de datos aceptada (2026-12-27)

Con motivo del cambio de nombre de la aplicación a StickerLab y por decisión explícita de la persona usuaria («Renombrar y aceptar pérdida»), la base de datos local pasa a llamarse `stickerlab_db` en lugar de `whatsticker_db` y mantiene la recreación de la base de datos cuando no reconoce su esquema, en lugar de migrar los datos.

Consecuencia aceptada: al actualizar una instalación existente, sus stickers, paquetes y capturas previos dejan de leerse y no se migran ni se recuperan. Esta excepción se aparta del principio 5 de la constitución («compatibilidad hacia atrás; nunca se pierden stickers ni paquetes») y se registra como riesgo asumido, no como cumplimiento de los RNF de conservación de datos de las specs 001 (RNF-1), 003 (RNF-1), 008 (RNF-5) y 009 (RNF-1), que siguen vigentes para el resto de operaciones. Queda pendiente trasladar esta excepción a `docs/constitution.md` y a `AGENTS.md`.

## Dudas abiertas
- No hay dudas abiertas.
