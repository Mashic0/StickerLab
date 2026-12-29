# Spec 002 — Ocultar botón flotante mediante zona de descarte
Estado: implementada y validada

## Contexto y objetivo

El botón flotante de captura puede desplazarse para evitar que oculte contenido de la pantalla, pero actualmente solo puede desactivarse desde la aplicación o desde la notificación persistente. La persona usuaria necesita una forma directa de retirar ese control desde cualquier interfaz sobre la que esté visible.

El objetivo es mostrar una zona de descarte identificada con una «X» en la parte inferior de la pantalla al arrastrar el botón flotante. Al soltar el botón en esa zona, se desactivará el modo de captura de la misma forma que al detenerlo desde los controles existentes. Esto reduce pasos y permite abandonar el modo de captura sin volver a la aplicación.

## Usuarios

- Personas que activan el botón flotante para crear stickers a partir de contenido visible en la pantalla.

## Historias de usuario

- HU-1. Como persona usuaria, quiero ver una zona con una «X» al arrastrar el botón flotante para saber dónde puedo soltarlo y desactivarlo.
- HU-2. Como persona usuaria, quiero que la zona se destaque cuando llevo el botón sobre ella para confirmar que al soltarlo se desactivará.
- HU-3. Como persona usuaria, quiero poder soltar el botón fuera de la zona sin desactivarlo para seguir utilizándolo desde su nueva posición.
- HU-4. Como persona usuaria, quiero que el botón siga siendo alcanzable después de moverlo para no perder el acceso al modo de captura.

## Definiciones

- **Arrastre efectivo**: gesto cuyo desplazamiento desde el punto de contacto inicial supera 10 píxeles en al menos uno de los ejes horizontal o vertical.
- **Zona de descarte**: área visible situada en la parte inferior del área visible utilizable e identificada con una «X», sobre la que se puede soltar el botón flotante para desactivarlo.
- **Dentro de la zona de descarte**: situación en la que el centro geométrico del botón flotante está dentro de los límites de la zona de descarte.
- **Área visible utilizable**: parte de la pantalla en la que puede situarse completamente el botón flotante, excluidas las barras del sistema y la zona de navegación gestual.
- **Arrastre cancelado**: interrupción de un arrastre antes de que la persona usuaria suelte el botón, por ejemplo, porque el sistema cancela el gesto o cambia el estado de la sesión de captura.
- **Captura en curso**: captura estática, solicitud de autorización de captura, selección de área, grabación de GIF o la finalización, procesamiento, guardado o limpieza posterior de un GIF.
- **Grabación de GIF en curso**: periodo entre el inicio de la grabación de un GIF y el inicio de su finalización, ya sea manual o al alcanzar su límite de duración.

## Compatibilidad con la spec 001

Esta spec complementa los RF-5, RF-6, RF-7 y RF-13 de la spec 001. La zona de descarte solo modifica el resultado de un arrastre efectivo cuando el botón flotante está disponible y no hay una captura en curso. Fuera de ese supuesto se mantienen los comportamientos definidos en la spec 001, incluida la posición inicial tras una nueva activación y la pulsación para iniciar o finalizar el flujo correspondiente.

## Requisitos funcionales

- RF-1: CUANDO la persona usuaria realice un arrastre efectivo del botón flotante y no haya una captura en curso, EL SISTEMA mostrará la zona de descarte.
- RF-2: MIENTRAS la zona de descarte esté visible, EL SISTEMA la situará en la parte inferior del área visible utilizable, mostrará una «X» centrada dentro de ella y mantendrá un área de descarte efectiva de al menos 48 dp.
- RF-3: CUANDO el centro del botón flotante arrastrado entre en la zona de descarte, EL SISTEMA resaltará visualmente la zona para indicar que soltar el botón la activará.
- RF-4: CUANDO el centro del botón flotante arrastrado salga de la zona de descarte antes de soltarse, EL SISTEMA retirará el resaltado de la zona.
- RF-5: CUANDO la persona usuaria suelte el botón flotante con su centro dentro de la zona de descarte, EL SISTEMA detendrá completamente el modo de captura, retirará el botón, la zona de descarte y cualquier otra superposición de la sesión, retirará la notificación persistente, cancelará o liberará toda sesión pendiente y actualizará el estado observable a desactivado antes de permitir una nueva activación.
- RF-6: CUANDO la persona usuaria suelte el botón flotante con su centro fuera de la zona de descarte, EL SISTEMA retirará la zona de descarte, mantendrá activado el botón flotante y conservará el botón en la posición de soltado, salvo el ajuste necesario para cumplir el RF-15.
- RF-7: CUANDO se cancele un arrastre del botón flotante, EL SISTEMA retirará la zona de descarte, no desactivará el botón y conservará el botón en su última posición completamente visible.
- RF-8: CUANDO la persona usuaria pulse el botón flotante sin realizar un arrastre efectivo, EL SISTEMA mantendrá el comportamiento de pulsación existente y no mostrará ni activará la zona de descarte.
- RF-9: MIENTRAS la persona usuaria arrastre el botón flotante sin soltarlo dentro de la zona de descarte, EL SISTEMA mantendrá el comportamiento existente de detección de arrastre y no interpretará el gesto como una pulsación.
- RF-10: MIENTRAS haya una grabación de GIF en curso, EL SISTEMA no creará, mostrará, evaluará ni aceptará la zona de descarte; un arrastre solo moverá el botón y mantendrá la grabación, y una pulsación sin arrastre efectivo finalizará la grabación.
- RF-11: MIENTRAS haya una captura en curso, EL SISTEMA no mostrará ni permitirá activar la zona de descarte y no alterará el flujo de captura existente.
- RF-12: CUANDO finalice por completo una grabación de GIF, incluido su procesamiento, guardado o descarte y limpieza, y el botón flotante vuelva a estar disponible, EL SISTEMA permitirá mostrar y utilizar de nuevo la zona de descarte en un arrastre posterior.
- RF-13: CUANDO la persona usuaria desactive el botón mediante la zona de descarte, EL SISTEMA mostrará en la pantalla de capturas el estado «Botón Flotante Detenido» y el control «Activar», y conservará esa representación al volver a la aplicación o recrear su pantalla mientras el modo de captura permanezca detenido.
- RF-14: CUANDO la persona usuaria vuelva a activar el botón flotante después de haberlo desactivado mediante la zona de descarte, EL SISTEMA aplicará el comportamiento existente de activación, incluida su posición inicial centrada verticalmente en el borde derecho.
- RF-15: CUANDO al mover o soltar el botón flotante su posición lo deje total o parcialmente fuera del área visible utilizable, EL SISTEMA lo recolocará en la posición completamente visible más cercana.
- RF-16: SI el estado de una sesión de captura cambia durante un arrastre del botón flotante, ENTONCES EL SISTEMA cancelará el arrastre de descarte, retirará la zona y aplicará el estado resultante de la sesión sin desactivar el modo de captura mediante ese gesto.
- RF-17: MIENTRAS la zona de descarte esté visible, EL SISTEMA la mostrará únicamente por encima del contenido ordinario, no permitirá que intercepte gestos ajenos al arrastre del botón flotante, la retirará antes de iniciar una captura y no la mostrará en el contenido objeto de una captura ni junto al selector de área.
- RF-18: MIENTRAS la zona de descarte esté visible, EL SISTEMA proporcionará la descripción accesible en español «Soltar para desactivar botón flotante» y anunciará accesiblemente cuando la zona se resalte. SI las restricciones del sistema impiden que una superposición sea accionable directamente mediante TalkBack, ENTONCES EL SISTEMA conservará disponibles los controles accesibles existentes para detener el modo de captura desde la aplicación y la notificación.

## Requisitos no funcionales

- RNF-1: EL SISTEMA mostrará en español los textos visibles y accesibles asociados a la zona de descarte.
- RNF-2: EL SISTEMA proporcionará una zona de descarte con un área efectiva no inferior a 48 dp y con el icono «X» centrado, para que pueda identificarse y utilizarse con precisión.
- RNF-3: EL SISTEMA conservará los stickers y paquetes existentes; desactivar el botón mediante la zona de descarte no eliminará ni modificará datos de la persona usuaria.
- RNF-4: EL SISTEMA mantendrá el botón flotante completamente dentro del área visible utilizable al moverlo o soltarlo, sin situarlo sobre las barras del sistema ni la zona de navegación gestual.
- RNF-5: EL SISTEMA permitirá verificar el comportamiento mediante las pruebas disponibles del proyecto con `.\gradlew test`.

## Casos límite

- La persona usuaria toca el botón sin superar 10 píxeles de desplazamiento en ninguno de los ejes: no se deberá mostrar la zona de descarte y se deberá conservar el comportamiento de pulsación existente.
- La persona usuaria inicia un arrastre efectivo y suelta el botón con su centro fuera de la zona de descarte: la zona deberá desaparecer y el botón deberá permanecer disponible en el punto de soltado o, si ese punto no es completamente visible, en la posición visible más cercana.
- La persona usuaria entra y sale repetidamente de la zona de descarte antes de soltar: el resaltado deberá aparecer y retirarse según corresponda, sin desactivar el botón hasta que su centro se suelte dentro.
- El sistema cancela un arrastre o cambia el estado de una sesión de captura durante él: la zona deberá desaparecer, el botón deberá seguir activado en su última posición completamente visible y no se deberá iniciar una captura.
- La persona usuaria mueve o suelta el botón de modo que quede parcial o totalmente fuera del área visible utilizable: el botón deberá recolocarse en la posición completamente visible más cercana, sin invadir las barras del sistema ni la navegación gestual.
- La persona usuaria arrastra el botón durante una grabación de GIF: no deberá aparecer, evaluarse ni aceptarse la zona de descarte; el botón se deberá mover como hasta ahora y la grabación deberá continuar.
- La persona usuaria pulsa para finalizar un GIF y, antes de que termine su procesamiento, guardado o limpieza, intenta arrastrar el botón: no deberá aparecer ni aceptarse la zona de descarte hasta que el botón vuelva a estar disponible.
- La persona usuaria intenta ocultar el botón durante una captura estática, una autorización de captura o una selección de área: no deberá aparecer ni aceptarse la zona de descarte y el flujo de captura deberá continuar sin cambios.
- La persona usuaria desactiva el botón en la zona de descarte y vuelve a la aplicación o se recrea la pantalla: el estado deberá indicar «Botón Flotante Detenido», el control deberá indicar «Activar» y no deberá mantenerse la notificación ni una superposición de la sesión.
- La zona de descarte no puede accionarse directamente con TalkBack por una restricción del sistema: deberá conservarse la descripción y el anuncio accesibles y deberán permanecer disponibles los controles existentes para detener el modo de captura.

## Fuera de alcance

- Modificar el flujo de captura estática, grabación de GIF, autorización de captura de pantalla o selección de área, salvo la indisponibilidad de la zona de descarte durante esos estados.
- Cambiar la creación, gestión o envío de paquetes de stickers a WhatsApp.
- Añadir nuevos modos de desactivación distintos de la zona de descarte y los controles existentes.
- Rediseñar otras pantallas de la aplicación o la notificación, salvo el reflejo del estado ya existente al desactivar el botón.
- Añadir dependencias, cuentas, sincronización remota o almacenamiento en servidores.

## Criterios de finalización

- Al realizar un arrastre que supere 10 píxeles en al menos uno de los ejes, cuando el botón esté disponible, aparece una zona de descarte en la parte inferior del área visible utilizable con una «X» centrada y un área efectiva de al menos 48 dp.
- La zona de descarte se resalta cuando el centro del botón entra en ella y deja de resaltarse cuando su centro sale de ella; soltar con el centro dentro desactiva el modo de captura y soltar con el centro fuera no lo desactiva.
- Al desactivar mediante la zona, se retiran el botón, la zona, las demás superposiciones de sesión y la notificación persistente, se cancelan o liberan las sesiones pendientes y el estado observable queda desactivado antes de que pueda reactivarse el modo de captura.
- Soltar fuera de la zona o cancelar el arrastre retira la zona sin desactivar el botón; al soltar o mover fuera del área visible utilizable, el botón queda en la posición completamente visible más cercana, sin cubrir barras del sistema ni la navegación gestual.
- Una pulsación que no supera el umbral de arrastre conserva el flujo existente, y un arrastre efectivo que no termina dentro de la zona no se interpreta como pulsación.
- Durante una grabación de GIF no se crea, muestra, evalúa ni acepta la zona de descarte; el arrastre mantiene la grabación y, tras finalizar por completo el procesamiento, guardado o descarte y limpieza, la zona vuelve a estar disponible en arrastres posteriores.
- Durante una captura estática, autorización de captura, selección de área o un cambio de estado de sesión durante el gesto, la zona no aparece ni altera el flujo de captura; el arrastre de descarte se cancela cuando corresponde.
- La zona no intercepta gestos ajenos al arrastre, se retira antes de una captura y no aparece en el contenido capturado ni junto al selector de área.
- La zona ofrece la descripción accesible «Soltar para desactivar botón flotante» y anuncia su resaltado; si el sistema no permite accionarla directamente con TalkBack, los controles existentes de la aplicación y la notificación siguen permitiendo detener el modo de captura.
- Tras desactivar mediante la zona, la pantalla de capturas muestra «Botón Flotante Detenido» y «Activar», también al volver a la aplicación o recrear su pantalla; una activación posterior restablece la posición inicial centrada en el borde derecho.
- La desactivación mediante la zona no elimina ni modifica stickers ni paquetes existentes, y todos los textos visibles y accesibles asociados a la zona están en español.
- Las pruebas disponibles del proyecto finalizan correctamente con `.\gradlew test`.

## Dudas abiertas

- No hay dudas abiertas.
