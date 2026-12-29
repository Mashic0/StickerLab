# Spec 007 — Indicación visual durante la grabación de GIF
Estado: implementada

## Contexto y objetivo

La grabación de un GIF comienza después de confirmar un área, pero la referencia visual del encuadre desaparece durante los segundos de grabación. La cuenta atrás solo se comunica mediante un aviso breve, por lo que no permite consultar de forma continua el tiempo restante.

La grabación se obtiene recortando el rectángulo confirmado de una captura completa de la pantalla. Por ello, todo elemento visual superpuesto que comparta píxeles con ese rectángulo puede quedar incorporado al GIF. El objetivo es mantener visible el encuadre sin alterar los píxeles capturados, mostrar el tiempo restante cuando sea posible y retirar toda la indicación al terminar la sesión de grabación.

## Usuarios

- Personas que graban GIFs en movimiento desde una porción de la pantalla.
- Personas que necesitan identificar de forma continua qué contenido quedará dentro del sticker animado.

## Historias de usuario

- HU-1. Como persona usuaria, quiero distinguir durante la grabación el área incluida de la zona exterior para confirmar que el encuadre sigue siendo el esperado.
- HU-2. Como persona usuaria, quiero ver cuánto tiempo queda antes del final de la grabación para decidir si la detengo antes.
- HU-3. Como persona usuaria, quiero que la indicación quede fuera del contenido grabado para que no aparezca en el GIF resultante.
- HU-4. Como persona usuaria, quiero que la indicación desaparezca al terminar la grabación para distinguir ese estado del procesamiento posterior.

## Definiciones

- **Área seleccionada**: rectángulo confirmado por la persona usuaria, expresado en la geometría vigente de la imagen que se recorta.
- **Indicación de grabación**: conjunto formado por el interior sin velo, el exterior oscurecido de forma uniforme, el contorno exterior disponible y, solo cuando cabe completamente fuera del área seleccionada, una píldora de tiempo.
- **Contorno exterior**: marca situada estrictamente fuera del área seleccionada que identifica cada uno de sus límites. No se dibuja en un lado si no existe espacio exterior para ese lado.
- **Píldora de tiempo**: indicación informativa que presenta los segundos restantes; no es un control de la grabación.
- **Píldora completa**: presentación que muestra el número entero y la unidad de tiempo de forma legible.
- **Píldora mínima**: presentación reducida que muestra únicamente el número entero, con texto de al menos 12 sp, una altura visible de al menos 40 dp y un margen interno mínimo de 8 dp para que el número no toque los bordes.
- **Posición válida de la píldora**: posición completa en la pantalla, totalmente fuera del área seleccionada y no solapada por el botón flotante ni por un recorte de pantalla.
- **Arrastre efectivo**: gesto cuyo desplazamiento desde el punto de contacto inicial supera 10 píxeles en al menos uno de los ejes horizontal o vertical.
- **Geometría alineable**: geometría disponible que permite situar cada elemento visual respecto del rectángulo que se recorta, sin aplicar una segunda compensación por barras, recortes o márgenes del sistema, independientemente de si la ventana de la indicación cubre la pantalla completa o una superficie menor que ella.
- **Indicación no disponible**: condición en la que la ventana de la indicación carece de tamaño positivo o no tiene ninguna porción representable en común con el área seleccionada (intersección vacía), lo que impide mostrar el velo, el contorno o la píldora, pero permite continuar la grabación si el recorte sigue siendo válido.

## Requisitos funcionales

- RF-1: CUANDO comience una grabación de GIF después de confirmar un área válida, EL SISTEMA mostrará la indicación de grabación de inmediato, sin esperar a que llegue el primer fotograma.
- RF-2: MIENTRAS haya una grabación en curso, EL SISTEMA diferenciará el área seleccionada con su interior sin velo y el exterior oscurecido de forma uniforme; esta diferenciación no incluirá controles, texto de ayuda ni marcas de esquina de la selección.
- RF-3: MIENTRAS haya una grabación en curso, EL SISTEMA oscurecerá toda la pantalla exterior al área seleccionada, incluidas la barra de estado y la zona de navegación del sistema, y conservará el interior completo sin oscurecer.
- RF-4: MIENTRAS haya una grabación en curso y exista espacio exterior para alguno de los lados del área seleccionada, EL SISTEMA mostrará en ese lado un contorno estrictamente exterior que no comparta píxeles con el rectángulo recortado; en cada lado sin espacio exterior no mostrará contorno.
- RF-5: MIENTRAS haya una grabación en curso, EL SISTEMA evitará que el velo, el contorno y la píldora compartan cualquier píxel con el rectángulo recortado; el botón flotante podrá aparecer si solapa esa área, porque ocultarlo queda fuera del alcance, y ningún aviso breve conservado se situará sobre el rectángulo.
- RF-6: MIENTRAS haya una grabación en curso, EL SISTEMA mostrará como tiempo restante el número entero redondeado hacia arriba de los segundos que faltan, limitado entre 0 y 10: comenzará en 10, pasará a 9 al cumplirse 1 segundo, a 8 al cumplirse 2 segundos y así sucesivamente; al alcanzar 10 segundos mostrará 0 sin décimas y sin añadir tiempo.
- RF-7: MIENTRAS la píldora completa esté visible, EL SISTEMA presentará «N s» para todos los valores (incluido «1 s»); la píldora mínima presentará únicamente el número y ambas conservarán una representación accesible del valor y la unidad sin necesidad de anunciar cada segundo.
- RF-8: CUANDO exista una posición válida para la píldora completa, EL SISTEMA la centrará horizontalmente respecto del área seleccionada, aunque sea más ancha que ella; SI al centrarla quedara parcialmente fuera de la pantalla, ENTONCES la desplazará lo mínimo necesario para que quede completa; SI aun así no queda completa, ENTONCES esa posición no será válida. EL SISTEMA preferirá arriba si caben tanto arriba como abajo y usará abajo si solo es válida abajo, considerando el espacio hasta los bordes de la pantalla, incluidas las barras, únicamente cuando la píldora quede completa y no oculta por un recorte.
- RF-9: SI la píldora completa no tiene una posición válida ni arriba ni abajo, ENTONCES EL SISTEMA la reducirá a la píldora mínima y aplicará el mismo orden: primero arriba si es válida, después abajo. SI la píldora mínima tampoco tiene una posición válida completa fuera del área, ENTONCES no se mostrará ninguna píldora.
- RF-10: CUANDO una posición de la píldora se solape con el botón flotante, EL SISTEMA la considerará no válida y usará la otra posición válida disponible; SI solo la posición que se solapa con el botón es válida, ENTONCES no mostrará la píldora.
- RF-11: MIENTRAS la indicación esté visible, EL SISTEMA no impedirá que el botón flotante reciba la pulsación y el arrastre; el velo no será una superficie modal, no capturará esos gestos ni bloqueará el uso del contenido situado bajo él.
- RF-12: MIENTRAS la píldora esté visible, EL SISTEMA consumirá sin efecto la pulsación, el arrastre y la pulsación mantenida sobre ella, sin transmitirlos al contenido inferior ni al botón flotante, y no modificará la grabación.
- RF-13: CUANDO la persona usuaria pulse el botón flotante sin realizar un arrastre efectivo durante la grabación, EL SISTEMA retirará la indicación y finalizará la grabación; CUANDO realice un arrastre efectivo, EL SISTEMA moverá únicamente el botón y mantendrá la grabación y su indicación.
- RF-14: CUANDO la grabación alcance exactamente los 10 segundos, EL SISTEMA mostrará 0 si la píldora está visible, retirará toda la indicación y finalizará la grabación en ese mismo cierre, sin tiempo adicional.
- RF-15: CUANDO termine la sesión por detención manual, tiempo, error, revocación de la proyección o desactivación del modo de captura, incluida la realizada desde la notificación, EL SISTEMA retirará la indicación antes de iniciar cualquier procesamiento posterior; no mostrará elementos de la indicación durante ese procesamiento.
- RF-16: SI al iniciar o durante la grabación la ventana de la indicación tiene dimensiones positivas y el área seleccionada es representable al menos parcialmente dentro de ella con geometría alineable, ENTONCES EL SISTEMA mostrará la indicación de grabación dibujando el velo y el contorno únicamente en la parte representable dentro de dicha ventana, omitirá los lados del contorno que queden fuera de la ventana y mostrará la píldora de tiempo siempre que disponga de una posición válida; SI la ventana de la indicación no tiene dimensiones positivas o la intersección con el área seleccionada es vacía (indicación no disponible), ENTONCES EL SISTEMA continuará la grabación sin indicación mientras el recorte continúe siendo válido; SI el recorte deja de ser válido por no estar disponible la geometría del área confirmada o por falta de correspondencia con la imagen capturada, ENTONCES EL SISTEMA no guardará el GIF, retirará la indicación e informará de que no se pudo determinar el área.
- RF-17: SI durante la grabación cambian la orientación, el tamaño de la pantalla, los márgenes o recortes del sistema o la geometría de la imagen capturada y, como consecuencia, el rectángulo confirmado deja de corresponder al recorte, ENTONCES EL SISTEMA retirará la indicación, no guardará el GIF, informará a la persona usuaria, mantendrá disponible el botón flotante y terminará la sesión como cuando deja de estar disponible la proyección.

## Requisitos no funcionales

- RNF-1: EL SISTEMA mantendrá sin cambios el encuadre, la resolución, la frecuencia de fotogramas, la duración máxima y las restricciones vigentes del GIF.
- RNF-2: EL SISTEMA conservará el contenido y la luminosidad originales del interior; el exterior oscurecido, el contorno y la píldora no alterarán los píxeles que se recortan ni aparecerán en el GIF guardado.
- RNF-3: EL SISTEMA mostrará el oscurecimiento exterior con una intensidad uniforme en toda la pantalla situada fuera del área seleccionada, incluidas las barras del sistema.
- RNF-4: EL SISTEMA mostrará todos los textos y valores visibles de la indicación en español y ofrecerá una representación accesible equivalente del tiempo, independientemente del color y sin necesidad de anunciar necesariamente cada segundo.
- RNF-5: EL SISTEMA permitirá verificar la ausencia de la indicación en el GIF mediante inspección de varios fotogramas y conservará la cuenta atrás, la colocación y la retirada con pruebas que puedan ejecutarse junto a `.\gradlew test`.
- RNF-6: EL SISTEMA conservará las reglas vigentes de captura, validación de movimiento, dimensiones y peso de los stickers animados, sin perder ni modificar capturas existentes.

## Casos límite

- Al iniciar la grabación, el interior queda claro, toda la pantalla exterior queda oscurecida y el contorno visible, si existe, no comparte píxeles con el rectángulo recortado.
- El área toca un borde de la pantalla: no se dibuja contorno en ese lado; en los demás lados solo se dibuja el tramo estrictamente exterior que exista.
- El velo, el contorno o la píldora no pueden compartir píxeles con el rectángulo recortado porque esos píxeles formarían parte del GIF; el botón flotante que lo solape puede seguir apareciendo, y ningún aviso breve se coloca sobre ese rectángulo.
- La cuenta atrás inicia en 10; al cumplirse 1, 2 y 10 segundos muestra respectivamente 9, 8 y 0, con finalización inmediata al llegar a 0.
- Hay posiciones válidas completas tanto arriba como abajo: se elige arriba; si solo abajo es válida, se elige abajo.
- Al centrar la píldora respecto de un área situada junto a un borde, la píldora sobresale de la pantalla: se desplaza lo mínimo; si sigue sobresaliendo, esa posición no es válida.
- La píldora completa no cabe, pero la mínima sí: se usa la mínima arriba por preferencia o abajo si solo abajo es válido, con 8 dp de margen interno.
- Ni la completa ni la mínima caben sin solaparse con el área, ocultarse por un recorte o tapar el botón: no se muestra píldora; continúan el interior claro, el exterior oscurecido y el contorno disponible.
- La persona usuaria pulsa, arrastra o mantiene pulsada la píldora: no se modifica ni finaliza la grabación y el gesto no llega al contenido inferior ni al botón.
- La persona usuaria mueve hasta 10 píxeles inclusive o pulsa el botón sin un arrastre efectivo: se retira la indicación y finaliza la grabación conforme a los RF-13 y RF-15.
- La persona usuaria mueve más de 10 píxeles en cualquier eje sobre el botón: se mueve el botón y la grabación continúa con la indicación vigente, conforme al RF-13.
- Ventana menor que la pantalla (por ejemplo por la barra de estado) con el área totalmente dentro: indicación visible con el velo y el contorno dibujados en el espacio de la ventana y la píldora visible si dispone de posición válida.
- Área parcialmente fuera de la ventana: indicación visible con el velo y el contorno dibujados únicamente en la parte representable dentro de la ventana, omitiendo los lados del contorno que quedan fuera y conservando la píldora si tiene posición válida.
- Área totalmente fuera de la ventana o ventana sin tamaño positivo: indicación no disponible y la grabación continúa sin indicación mientras el recorte siga siendo válido conforme al RF-16.
- La geometría o una condición de pantalla cambia y el rectángulo confirmado ya no corresponde al recorte: se retira la indicación, no se guarda el GIF, se informa a la persona usuaria y el botón sigue disponible conforme al RF-17.
- La grabación termina por un error, la proyección deja de estar disponible o se desactiva el modo de captura desde la notificación: se retira la indicación antes del procesamiento posterior y no se guarda un GIF incompleto.

## Fuera de alcance

- Ocultar o rediseñar el botón flotante cuando se solape con el área recortada; su visibilidad y su uso durante la grabación se conservan.
- Cambiar el proceso de selección, las reglas para mover o confirmar el área, o la conversión geométrica vigente del recorte.
- Modificar el límite de 10 segundos, la frecuencia de 13 fotogramas por segundo o las validaciones actuales de movimiento y tamaño del GIF.
- Añadir pausa, reanudación, reinicio o edición de la grabación desde la píldora.
- Incorporar a la selección grabada controles, texto de ayuda, marcas de esquina o avisos breves.
- Añadir controles alternativos de cancelación o finalización distintos del botón flotante o de los controles vigentes para detener el modo de captura.

## Criterios de finalización

- Desde el inicio hasta el fin de una grabación, el interior del área permanece sin oscurecer, el exterior queda oscurecido de forma uniforme hasta las barras del sistema y solo existen contornos estrictamente exteriores en los lados que tienen espacio, conforme a los RF-1 a RF-4.
- Ningún elemento de la indicación comparte píxeles con el rectángulo que se recorta; la inspección de varios fotogramas confirma que el velo, el contorno, la píldora y cualquier aviso no aparecen en el GIF, mientras el botón puede seguir visible si lo solapa conforme al RF-5.
- La cuenta atrás muestra enteros entre 10 y 0, con las transiciones en los segundos indicados y «N s» para todos los valores (incluido «1 s»); a los 10 segundos muestra 0 y finaliza en el mismo cierre conforme a los RF-6, RF-7 y RF-14.
- Pruebas de colocación verifican: preferencia arriba cuando caben ambas posiciones, uso de abajo si arriba no cabe, ajuste horizontal mínimo, reducción de la completa a la mínima, margen interno mínimo de 8 dp y omisión cuando no existe una posición válida conforme a los RF-8 a RF-10.
- Una pulsación, un arrastre o una pulsación mantenida sobre la píldora no llegan al contenido inferior ni al botón ni modifican la grabación; el velo no bloquea la pulsación y el arrastre efectivo del botón conforme a los RF-11 y RF-12.
- Una pulsación del botón sin superar los 10 píxeles en ambos ejes retira la indicación y finaliza; un desplazamiento superior a 10 píxeles en algún eje solo mueve el botón y mantiene la grabación conforme al RF-13.
- La indicación se retira antes de cualquier procesamiento posterior al terminar por pulsación, tiempo, error, revocación de la proyección o desactivación, incluida la notificación, conforme al RF-15.
- Con una ventana de indicación menor que la pantalla y el área dentro o parcialmente dentro, la indicación permanece visible con velo y contorno en la porción representable y omisión de los lados exteriores fuera de la ventana; si la ventana carece de tamaño positivo o el área queda totalmente fuera (indicación no disponible), la grabación continúa sin indicación mientras el recorte siga siendo válido; si el recorte no es válido, no se guarda el GIF y se informa de que no se pudo determinar el área conforme al RF-16.
- Si cambia la orientación, el tamaño, los márgenes o la geometría de la imagen y el rectángulo deja de corresponder al recorte, no se guarda el GIF, se informa y el botón continúa disponible conforme al RF-17.
- Las reglas de captura de GIF existentes conservan su comportamiento, y las pruebas disponibles finalizan correctamente con `.\gradlew test`.

## Cambios posteriores

- El texto completo de la píldora se ajustó tras la validación al formato «N s» para todos los valores (incluido «1 s»), mientras que la píldora mínima muestra exclusivamente el número entero; el tamaño mínimo de texto de la píldora mínima se ajustó a 12 sp manteniendo los 40 dp de altura visible y 8 dp de margen interno. Al alcanzar los 10 segundos, el número 0 puede no llegar a pintarse si la indicación se retira en el mismo cierre inmediato.
- Las expectativas de las tareas y pruebas automáticas de la spec 007 deben actualizarse a «N s» y 12 sp para quedar alineadas con el código; este ajuste se ejecutará durante la implementación de la spec 008 sin alterar el estado implementado de la spec 007.
- Tanto la frecuencia de captura de pantalla durante la sesión como la del archivo final WebP generado continúan fijadas estrictamente en 13 fotogramas por segundo, sin degradación de fluidez ni reducción de fotogramas por segundo, preservando íntegramente el RNF-1 de esta spec y lo dispuesto en la spec 001.
- El comportamiento de cierre inmediato de la compartición de pantalla al terminar la grabación, la ventana temporal estricta de captura, la preservación de la captura ante paradas propias, el estado «Guardando…» del botón flotante y el guardado garantizado del GIF se especifican y regulan en la spec 008.
- Tras la validación en dispositivo y emulador, se relajó la validación de geometría para aceptar ventanas de indicación que no cubren la pantalla completa (por ejemplo por la exclusión de la barra de estado): la indicación se muestra siempre que la ventana tenga tamaño positivo y el área seleccionada sea representable al menos parcialmente dentro de ella, dibujando el velo y el contorno en la parte representable y omitiendo los lados exteriores que quedan fuera; solo se considera no disponible si la ventana carece de tamaño positivo o la intersección con el área es vacía. El cierre inmediato y el guardado garantizado del GIF se especifican y regulan en la spec 008.

## Dudas abiertas

- Ninguna.
