# Plan 001 — Captura mediante botón flotante

## Alcance del plan

Mantener el botón flotante sin captura al activarlo y adaptar el flujo aprobado para que la persona elija el tipo, conceda la autorización de captura y elija qué compartir, delimite el área y solo entonces capture una imagen estática o inicie un GIF. Se preservarán los stickers y paquetes existentes, no se incorporarán dependencias y no se reutilizará una proyección entre sesiones. El selector de tipo es una capa superpuesta a pantalla completa con el tema y el color de acento de la persona usuaria (RF-7, RF-16) que debe retirarse de forma idempotente al cancelar, al solicitar la autorización y al destruirse el servicio, sin dejar tareas ni suscripciones vivas (RF-21, RNF-5).

## Archivos y responsabilidades

| Archivo | Responsabilidad | RF cubiertos |
|---|---|---|
| `../../../StickerLab/app` | Activar o detener el servicio del botón y gestionar únicamente la autorización de superposición. | RF-1 a RF-4 |
| `service/FloatingCaptureService.kt` | Mantener el botón y la notificación; coordinar el selector de tipo, la autorización, la proyección, el overlay de área, la captura, la grabación, el guardado y la liberación de recursos. Antes de solicitar autorización, preparar el tipo foreground `MEDIA_PROJECTION` a petición y con confirmación hacia la actividad visible; tras concederse, mantener la proyección activa durante la selección del área; tras confirmar, iniciar la operación elegida. Retirar el selector de tipo de forma idempotente al cancelar la sesión pendiente, al solicitar la autorización y al destruirse el servicio; al destruirse, cancelar también sus tareas y suscripciones. | RF-1, RF-2, RF-5 a RF-21; RNF-5 |
| `ui/components/CaptureTypeSelectionOverlay.kt` y `service/OverlayLifecycleOwner.kt` | Mostrar el selector de tipo como capa Compose a pantalla completa: velo oscuro semitransparente, tarjeta central con el título «Iniciar captura», las opciones «Imagen estática» y «GIF en movimiento» con su icono y la acción «Cancelar», aplicando el tema y el color de acento de la persona usuaria, con cancelación al tocar fuera de la tarjeta. El lifecycle owner de la ventana superpuesta permite disponer la composición al retirarla. | RF-7, RF-16, RF-21; RNF-2 |
| `../../../StickerLab/app` | Con una actividad visible, solicitar al servicio la preparación del tipo foreground `MEDIA_PROJECTION`, esperar su confirmación y solo entonces lanzar el diálogo de autorización del sistema; devolver el resultado al servicio. No contiene lógica de captura ni de selección de área. | RF-8, RF-9, RF-18, RF-20 |
| `../../../StickerLab/app` | Mostrar, después de concederse la autorización, el selector rectangular independiente de un fotograma y emitir el área confirmada o la cancelación. | RF-9, RF-17 |
| `../../../StickerLab/app` | Conservar el tipo elegido y, tras confirmar el overlay, el área de la operación activa. | RF-7 a RF-20 |
| `../../../StickerLab/app` | Validar áreas, calendario y límite de GIF, inmovilidad y transiciones puras del orden de estados. | RF-7 a RF-20 |
| `../../../StickerLab/app` | Procesar y guardar la imagen estática y los fotogramas de la región confirmada conforme a las restricciones de stickers. | RF-10, RF-11, RF-19, RF-20; RNF-3 |
| `../../../StickerLab/app` y sus colaboradores actuales | Codificar el GIF como WebP animado dentro del límite de 500 KB o informar fallo sin guardar un sticker. | RF-11, RF-19, RF-20; RNF-3 |
| `../../../StickerLab/app` y `CaptureFrameIdentityTest.kt` | Mantener las pruebas JVM de reglas puras, incluidas las transiciones válidas e inválidas del nuevo orden. | RF-7 a RF-20; RNF-4 |

## Diseño y flujo de estados

El botón se mantiene disponible mientras no haya una operación de captura o grabación activa. Una sesión inicia con el tipo, y solo adquiere el área después de que la proyección autorizada esté lista y la persona confirme el overlay. Los indicadores `isSessionUiActive`, `isAuthorizationPending`, `isCaptureInProgress` e `isRecording` siguen evitando selectores, autorizaciones, capturas o grabaciones simultáneas.

Estados: `Idle → ChoosingType → AwaitingPermission → SelectingArea → Capturing/Recording → Finishing → Idle`.

```text
al activar el botón:
  comprobar autorización de superposición
  iniciar el servicio solo con el botón, o informar y permanecer detenido

al pulsar el botón sin arrastrar en Idle:
  si hay una grabación: detenerla
  si no: ocultar botón y pasar a ChoosingType; mostrar selector de tipo
         (capa Compose a pantalla completa con velo, tarjeta central, tema y acento de la persona usuaria)

al cancelar el selector de tipo (con «Cancelar» o tocando fuera de la tarjeta):
  retirar el selector de la pantalla (idempotente)
  limpiar la sesión de interfaz, mostrar botón y volver a Idle

al elegir STATIC o GIF:
  retirar el selector de la pantalla (idempotente; ya puede haberse retirado)
  guardar el tipo pendiente
  pasar a AwaitingPermission
  abrir CaptureRequestActivity
  mientras la actividad está visible, preparar en el servicio el foreground MEDIA_PROJECTION
  esperar la confirmación de preparación y solo entonces solicitar la autorización de captura

al recibir autorización denegada o cancelada:
  liberar recursos si existieran
  volver a foreground SPECIAL_USE
  limpiar sesión e indicadores, mostrar botón y volver a Idle
  no mostrar el overlay de área ni guardar contenido

al recibir autorización concedida:
  crear MediaProjection, VirtualDisplay e ImageReader y registrar su callback
  mantener esos recursos activos
  pasar a SelectingArea y mostrar el overlay de área sobre el contenido compartido

al cancelar el área:
  cerrar overlay, liberar VirtualDisplay, ImageReader y MediaProjection
  volver a foreground SPECIAL_USE, limpiar sesión e indicadores, mostrar botón y volver a Idle
  no capturar ni guardar contenido

al confirmar el área:
  cerrar primero el overlay para que no aparezca en la captura
  asociar el área al tipo pendiente
  si STATIC: pasar a Capturing, tomar el último fotograma disponible, recortarlo al área y guardarlo
  si GIF: pasar a Recording e iniciar la toma de fotogramas recortados a 13 fps

al finalizar, fallar o invalidarse la proyección:
  liberar recursos y buffers; volver a SPECIAL_USE; limpiar sesión e indicadores
  mostrar botón y volver a Idle

al cancelar la sesión pendiente, al solicitar la autorización o al destruirse el servicio:
  retirar el selector de tipo de la ventana si sigue adjunto (idempotente; no fallar si ya se retiró)
  disponer la composición y su suscripción al tema y al acento al retirar la vista
  al destruirse el servicio: cancelar las tareas y suscripciones del servicio
```

El GIF termina por pulsación sin arrastre o a los 10 segundos; si todos los fotogramas son idénticos, se descarta e informa. Un arrastre mantiene la grabación. Cada sesión obtiene una autorización nueva.

## Funciones puras

| Función | Entrada → salida | Responsabilidad | RF |
|---|---|---|---|
| `normalizeSelection(rectangle, screenSize)` | rectángulo y tamaño de pantalla → rectángulo válido o inválido | Limitar el área a la pantalla y rechazar un área insuficiente. | RF-9, RF-17 |
| `frameSchedule(startMs, endMs, fps, maxDurationMs)` | tiempos y parámetros → instantes de captura | Limitar la sesión a 10 s y producir un calendario de 13 fps. | RF-12, RF-15 |
| `allFramesIdentical(frameSignatures)` y `allByteFramesIdentical(frames)` | firmas o fotogramas → booleano | Determinar inmovilidad solo cuando todos los fotogramas sean iguales. | RF-19 |
| `nextCaptureState(state, event)` | estado y evento → siguiente estado o transición inválida | Impedir flujos simultáneos y expresar el orden tipo → autorización → área → captura/grabación. | RF-7 a RF-20 |
| `shouldStopRecording(elapsedMs, buttonGesture)` | duración y gesto → motivo de finalización o ninguno | Diferenciar pulsación de arrastre y aplicar el límite temporal. | RF-13 a RF-15 |

La obtención de imágenes, permisos, almacenamiento y codificación son efectos externos. No hay reglas dependientes de fecha, por lo que no procede un parámetro `today`. La retirada del selector de tipo y la cancelación de tareas al destruir el servicio (RF-21, RNF-5) son efectos sobre la ventana superpuesta y el ciclo de vida, sin regla pura nueva; se verifican por compilación, revisión y validación manual, además de la suite existente.

## Interfaz

- La activación solo muestra o detiene el botón; no solicita captura de pantalla.
- El botón aparece inicialmente centrado en el borde derecho, se puede arrastrar y se restablece al reactivarse.
- Una pulsación sin arrastre abre el selector de tipo como capa superpuesta a pantalla completa: velo oscuro semitransparente y tarjeta central con el título «Iniciar captura», las opciones «Imagen estática» y «GIF en movimiento» con su icono y la acción «Cancelar», en español y con el tema y el color de acento configurados por la persona usuaria. «Cancelar» y el toque fuera de la tarjeta cierran el selector sin iniciar ninguna captura (RF-7, RF-16).
- El selector se retira siempre por un único camino idempotente, también al cancelar la sesión pendiente, al solicitar la autorización y al destruirse el servicio; si ya no estaba, la retirada no produce errores y nunca queda una vista superpuesta (RF-21). Al destruirse el servicio se cancelan sus tareas y suscripciones, incluida la observación de las preferencias (RNF-5).
- Tras escoger el tipo aparece la autorización del sistema para elegir qué compartir. Solo tras una concesión aparece el overlay para trazar, confirmar o cancelar el área.
- Al confirmar el área, el overlay se retira antes de leer un fotograma. Durante la grabación de GIF el botón sigue visible: pulsar lo detiene y arrastrarlo solo lo desplaza.

## Decisiones y alternativas descartadas

1. **Autorización inmediatamente después de elegir el tipo.** La autorización se solicita antes de mostrar el selector para que la persona elija el contenido a compartir y delimite el área sobre ese contenido. **Descartada:** pedirla tras confirmar el área, porque incumple RF-8 y RF-9.
2. **Proyección activa durante la selección del área.** Tras la concesión se crean y conservan `MediaProjection`, `VirtualDisplay` e `ImageReader` hasta confirmar o cancelar el área. Esto permite capturar el contenido autorizado sin una segunda autorización y garantiza que el área pertenece a lo que se comparte. **Descartada:** cerrar la proyección antes del overlay y pedirla de nuevo al confirmar, porque añade autorización redundante y rompe el flujo aprobado.
3. **Cerrar el overlay antes de capturar o grabar.** La confirmación retira el overlay antes de leer el fotograma estático o iniciar el GIF, por lo que no se captura la propia interfaz de selección. **Descartada:** conservarlo durante la primera lectura, porque contaminaría el resultado.
4. **Usar solo el último fotograma disponible al confirmar una estática.** El `ImageReader` conserva los fotogramas más recientes; los intermedios durante la delimitación no se procesan ni guardan. Al confirmar una estática se toma el último disponible y se recorta al área confirmada. **Descartada:** acumular fotogramas durante el overlay, porque consume memoria y no aporta al resultado estático.
5. **Recursos por sesión y liberación determinista.** Éxito, denegación, cancelación de área, error o revocación liberan proyección, pantalla virtual, lector y buffers; después el servicio vuelve a foreground `SPECIAL_USE`. **Descartada:** reutilizar una proyección previa, porque puede invalidarse y mantiene recursos sensibles innecesariamente.
6. **Sin dependencias nuevas.** Se mantienen las dependencias ya autorizadas y no se añade ninguna para este reordenamiento. **Descartada:** incorporar una biblioteca para coordinar permisos o captura, porque el cambio se resuelve con los componentes existentes.
7. **Devolver `CaptureRequestActivity` al frente antes de entregar el consentimiento.** En Android 14 o superior, la actividad de solicitud pide primero al servicio una preparación que solo valida que puede atender el flujo y espera su confirmación antes de abrir el diálogo del sistema; esa preparación no cambia el tipo foreground. Si se concede la autorización, la actividad conserva el resultado, vuelve a estar realmente reanudada y visible mediante el reordenamiento de su tarea al frente, y solo después de su primer frame entrega el resultado una única vez al servicio con un `ResultReceiver`. El servicio se promueve entonces a foreground `MEDIA_PROJECTION`, crea la proyección y muestra el selector de área; solo después confirma a la actividad para que se cierre y deje a la aplicación elegida disponible para delimitar el área. Ante denegación o cancelación, la actividad no vuelve al frente: limpia el resultado, el servicio restablece el flujo a `SPECIAL_USE` y la actividad se cierra. Ante error, libera los recursos antes de volver a `SPECIAL_USE`, restablece el flujo y confirma a la actividad para que se cierre con el aviso correspondiente. En la segunda validación en el físico Samsung SM-S931B con Android 17/API 37, al elegir Facebook Lite el sistema creó el token y llevó Lite al frente; StickerLab ya no tenía una actividad visible. Aunque el servicio llamó a `startForeground` con `MEDIA_PROJECTION`, `ForegroundServiceTypeLoggerModule` registró que no tenía tipos y nunca apareció `types=0x00000020`. Se creó el `VirtualDisplay`, pero `MediaProjectionManagerService` detuvo la proyección por cambio de foreground 12 ms después; el selector se añadió y retiró en 24 ms, produciendo el parpadeo. **Descartada:** entregar el consentimiento mientras `CaptureRequestActivity` queda cubierta por la aplicación elegida, porque en Android 17/API 37 el sistema no aplica `MEDIA_PROJECTION` sin una actividad de StickerLab realmente visible.
8. **Selector de tipo como capa Compose superpuesta a pantalla completa.** El selector es `CaptureTypeSelectionOverlay` (Compose) dentro de una `ComposeView` añadida a `WindowManager` como ventana `TYPE_APPLICATION_OVERLAY`, con `OverlayLifecycleOwner` para que la composición tenga ciclo de vida, y envuelta en el tema de la aplicación con el tema y el color de acento que la persona usuaria guardó en sus preferencias. **Descartada:** mantener el diálogo de la aplicación (`AlertDialog`), porque no sigue el tema ni el color de acento de la persona usuaria y, al ser una ventana del diálogo y no del servicio, su retirada no podía garantizarse desde el propio servicio; y un diálogo del sistema con vista propia, porque duplicaría el estilo de Material 3 y el tema de la aplicación.
9. **Retirada idempotente del selector desde un único camino y cierre de tareas al destruir el servicio.** Un único método privado del servicio retira la vista con `removeView` protegido, anula su referencia, destruye el `OverlayLifecycleOwner` y dispone la composición; lo invocan «Cancelar»/toque fuera, la elección de tipo, la cancelación de la sesión pendiente, la solicitud de la autorización, el restablecimiento de la sesión y `onDestroy`. En `onDestroy`, además, se cancela el `serviceScope` del servicio para terminar la observación de las preferencias iniciada en `onCreate` y cualquier corrutina pendiente. **Descartada:** confiar en cada ruta por separado y en el campo heredado del antiguo diálogo, porque deja el selector visible sobre otras aplicaciones y la composición suscrita a las preferencias cuando la sesión pendiente se cancela o el servicio se destruye; y encapsular la retirada solo en la interfaz, porque el servicio puede morir sin que la interfaz la solicite.

## Estrategia de pruebas

- Las reglas puras ya cuentan con cobertura JVM para normalización del área, 13 fps, máximo de 10 s, pulsación frente a arrastre, inmovilidad y transiciones inválidas. Al reordenar la transición, se actualizará el caso de camino feliz a `ChoosingType → AwaitingPermission → SelectingArea → Capturing/Recording` y se conservarán las comprobaciones de transiciones inválidas.
- Ejecutar `.\gradlew test` y `.\gradlew.bat assembleDebug` después del cambio. El recuento de pruebas vigente se registra en `MEMORY.md`; no se afirmará un resultado posterior sin ejecutarlo.
- La validación manual en dispositivo o emulador comprobará: tipo → preparación del servicio → diálogo del sistema y elección de qué compartir → overlay de área; captura estática y GIF; específicamente, compartir una sola aplicación con Facebook Lite; denegación o cancelación de autorización sin overlay y con retorno a `SPECIAL_USE`; cancelación de área con liberación y botón disponible; ausencia del overlay en el resultado; inmovilidad; parada manual, arrastre y límite de 10 s; y ausencia de cierres inesperados.
- Validación específica del selector de tipo (RF-7, RF-16, RF-21, RNF-5): el selector se ve con el tema y el color de acento elegidos, se cancela con «Cancelar» y tocando fuera de la tarjeta sin iniciar captura, y desaparece sin dejar vistas superpuestas ni errores cuando, con el selector visible, se cancela la sesión pendiente, se solicita la autorización o se destruye el servicio; tras destruirlo no queda ninguna tarea ni suscripción viva observando las preferencias de la persona usuaria.

## Riesgos y dependencias

- Mantener la proyección activa mientras se delimita el área consume recursos y mantiene visible el indicador de grabación/captura del sistema. La persona puede tardar en confirmar; cancelar debe liberar inmediatamente los recursos.
- Si se elige compartir una aplicación que deja de estar visible, el `ImageReader` puede no recibir ningún fotograma. La captura debe fallar sin guardar contenido, informar a la persona y devolver el botón a disponibilidad.
- La autorización del sistema puede cancelarse o invalidarse en cualquier momento; no se mostrará el overlay tras una denegación y la devolución a `SPECIAL_USE` debe ser segura.
- En Android 14 o superior, si el servicio intenta obtener el tipo foreground `MEDIA_PROJECTION` cuando StickerLab ya no está visible tras elegir compartir una aplicación, el sistema puede denegar o ignorar la promoción. Tras una concesión, `CaptureRequestActivity` debe volver a estar realmente reanudada y visible antes de entregar el resultado; sin esa condición no se debe iniciar la proyección.
- Riesgo observado en Samsung SM-S931B con Android 17/API 37: devolver `CaptureRequestActivity` al frente para promover `MEDIA_PROJECTION` puede dejar Facebook Lite en segundo plano y hacer que la proyección reciba una imagen negra. Debe validarse en el físico que la captura contiene el contenido de Facebook Lite y que el selector de área permanece estable sobre él antes de cerrar la actividad.
- El máximo de 130 fotogramas del GIF puede consumir memoria; sus buffers se liberan al finalizar, cancelar o fallar.
