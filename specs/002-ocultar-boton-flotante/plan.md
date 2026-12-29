# Plan 002 — Ocultar botón flotante mediante zona de descarte

## Alcance del plan

Incorporar una zona de descarte visual con una «X» para el botón flotante disponible. Un arrastre que supere el umbral vigente mostrará la zona y, si el centro del botón se suelta en ella, seguirá el mismo camino de parada completa que los controles existentes. El cambio preservará el flujo de captura de la spec 001: durante autorización, selección, captura estática, GIF y la limpieza posterior no se mostrará ni aceptará la zona. No se añadirán dependencias ni se modificarán stickers, paquetes, permisos o el manifiesto.

## Archivos y responsabilidades

| Archivo | Responsabilidad | RF cubiertos |
|---|---|---|
| `../../../StickerLab/app` | Definir datos y cálculos puros de arrastre efectivo, límites visibles, recolocación, centro del botón y pertenencia a la zona. | RF-1 a RF-4, RF-6 a RF-9, RF-15, RF-16; RNF-2, RNF-4 |
| `../../../StickerLab/app` | Dibujar la zona no táctil, la «X» y su resaltado; exponer descripción y anuncios accesibles. | RF-2 a RF-4, RF-17, RF-18; RNF-1, RNF-2 |
| `../../../StickerLab/app` | Crear, actualizar y retirar la zona; integrar geometría y gestos; bloquearla en sesiones; reutilizar la parada existente y limpiar de forma idempotente. | RF-1 a RF-17; RNF-2 a RNF-4 |
| `../../../StickerLab/app` | Mantener la representación derivada de `isRunning` para mostrar «Botón Flotante Detenido» y «Activar» tras la parada. Solo se modificará si la verificación revela que el estado observable no se refleja tras volver o recrear. | RF-13 |
| `../../../StickerLab/app` | Mantener el control existente que inicia o envía la parada del servicio; no requiere cambio previsto si el estado observable se actualiza al finalizar la parada. | RF-5, RF-13, RF-14 |
| `../../../StickerLab/app` | Probar en JVM las reglas puras de umbral, geometría, zona y recolocación. | RF-1 a RF-4, RF-6 a RF-9, RF-15, RF-16; RNF-4, RNF-5 |
| `../../../StickerLab/app` | Se inspecciona para confirmar que los permisos de superposición y el servicio foreground existentes bastan; no se prevé modificarlo. | RF-5, RF-17 |

## Diseño y flujo

La zona será una vista de superposición independiente del botón y del selector de área. Tendrá un rectángulo de descarte calculado dentro del área visible utilizable y se añadirá como una ventana no táctil; el botón seguirá recibiendo todo el gesto. La vista se mostrará solo después de superar 10 píxeles de desplazamiento en alguno de los ejes, se resaltará según el centro geométrico del botón y se retirará en cualquier finalización, cancelación o cambio de estado de sesión.

```text
al ACTION_DOWN del botón disponible:
  guardar posición y punto inicial; marcar gesto no arrastrado

al ACTION_MOVE:
  si supera 10 px en un eje, marcar arrastre efectivo
  limitar la posición al área visible utilizable
  si no hay captura en curso, mostrar zona no táctil
  calcular centro del botón y resaltar solo si está dentro de la zona

al ACTION_UP:
  si no hubo arrastre efectivo, conservar pulsación existente
  si hubo arrastre y no hay captura en curso:
    limitar posición, evaluar el centro y retirar zona
    si está dentro: ejecutar el mismo camino de ACTION_STOP
    si está fuera: conservar la posición limitada

al ACTION_CANCEL o cambio de sesión:
  retirar zona, cancelar descarte y conservar última posición visible

al iniciar una sesión, finalizar un GIF o destruir el servicio:
  retirar zona y resetear el estado de arrastre
```

Durante un GIF, incluido el intervalo entre la pulsación de parada y `cleanupAfterGif`, el gesto de arrastre conserva el movimiento del botón pero no crea ni evalúa la zona. La zona se retira antes de ocultar el botón o añadir el selector, por lo que no se superpone a él ni puede entrar en el contenido capturado.

## Funciones puras

| Función | Entrada → salida | Responsabilidad | RF |
|---|---|---|---|
| `isEffectiveDrag(deltaX, deltaY, thresholdPx)` | desplazamientos y umbral → booleano | Aplicar estrictamente el umbral de más de 10 px en cualquiera de los ejes. | RF-1, RF-8, RF-9 |
| `clampButtonPosition(position, buttonSize, usableBounds)` | posición, tamaño y límites → posición | Mantener todo el botón dentro del área visible utilizable y devolver el punto más cercano. | RF-6, RF-7, RF-15; RNF-4 |
| `buttonCenter(position, buttonSize)` | posición y tamaño → punto | Obtener el centro geométrico con el que se evalúa la zona. | RF-3 a RF-6 |
| `isPointInDiscardZone(point, discardBounds)` | punto y límites → booleano | Decidir resaltado y descarte sin depender de Android. | RF-3 a RF-6 |
| `canShowDiscardZone(sessionState)` | estado de sesión → booleano | Permitir la zona solo cuando el botón está disponible; excluir autorización, selección, captura, GIF y limpieza. | RF-1, RF-10 a RF-12, RF-16, RF-17 |

Las consultas de insets, la creación de ventanas, los eventos de toque, la detención del servicio, la notificación y los anuncios de accesibilidad son efectos de Android y quedan fuera de estas funciones. No hay reglas dependientes de fecha, por lo que no procede un parámetro `today`.

## Decisiones y alternativas descartadas

1. **Vista overlay independiente y no táctil para la zona.** Permite dibujar la X sin desplazar ni sustituir el botón y evita que intercepte gestos de la aplicación subyacente; el toque continúa en el botón. **Descartada:** ampliar el propio botón o usar un diálogo, porque no ofrece un destino de descarte visible en la parte inferior.
2. **Geometría en helpers puros testeables.** El umbral, el centro, la pertenencia y el clamping se expresarán con datos Kotlin sin `View` ni `WindowManager`. **Descartada:** cálculos incrustados en el listener, porque no permitirían cubrir las reglas con pruebas JVM.
3. **Conservar el umbral actual de más de 10 px.** Se mantiene la semántica actual de pulsación frente a arrastre y se hace explícita. **Descartada:** cambiarlo a dp o al `touchSlop` del dispositivo, porque modificaría el comportamiento aprobado.
4. **Centro del botón como único criterio de descarte.** El resaltado y la soltada usan el mismo punto geométrico, eliminando resultados ambiguos en los bordes. **Descartada:** cualquier intersección o contención completa, porque producirían activaciones diferentes según el tamaño de la vista.
5. **Clamping continuo al área visible utilizable.** La posición se limita al mover y al soltar, considerando barras del sistema y navegación gestual, para que el botón nunca quede parcialmente inaccesible. **Descartada:** corregir solo al soltar, porque durante el gesto seguiría invadiendo zonas no utilizables.
6. **Reutilizar el camino de `ACTION_STOP` para descartar.** La zona iniciará la misma parada completa que la notificación y la aplicación; `onDestroy` seguirá siendo el punto idempotente de retirada de vistas, cancelación de trabajo, liberación y actualización de `isRunning`. **Descartada:** ocultar solo la vista del botón, porque dejaría servicio, notificación o recursos activos.
7. **No crear ni evaluar la zona durante una sesión.** El estado de captura en curso incluye el GIF hasta que concluya su limpieza; todo cambio de sesión cancela un arrastre existente. **Descartada:** habilitar la zona en la ventana de procesamiento del GIF, porque podría cancelar o guardar resultados de forma indeterminada.
8. **Retirar la zona antes de cualquier captura o selector.** La zona no coexistirá con el selector y será no táctil mientras exista para no contaminar capturas ni bloquear interacción. **Descartada:** dejarla visible hasta el siguiente gesto, porque puede aparecer en una proyección o solaparse con el selector.
9. **Accesibilidad mediante descripción y anuncio, con fallback existente.** La vista expondrá «Soltar para desactivar botón flotante» y anunciará el resaltado; si Android no permite accionar la superposición con TalkBack, permanecen disponibles los controles de aplicación y notificación. **Descartada:** tratar la X como un botón táctil independiente, porque alteraría el gesto definido y capturaría toques ajenos.
10. **Sin cambios previstos en manifiesto, MainActivity o almacenamiento.** Los permisos de overlay y el servicio ya existen; la pantalla de capturas ya observa `isRunning`. **Descartada:** añadir permisos, dependencias o persistencia de posición, porque no son necesarios y exceden la spec.

## Riesgos y mitigaciones

- **Interferencia entre overlays:** la zona y el selector usan ventanas distintas. Se retirará la zona antes de crear selector/captura y en todos los caminos de limpieza; la zona será no táctil.
- **La X aparece en una captura:** la zona solo existe en estado disponible y se retira al iniciar sesión. Se verificará una estática y un GIF tras un arrastre previo.
- **Pantallas pequeñas, plegables, insets o rotación:** los límites utilizables se obtendrán en el momento del gesto y el clamping se aplicará continuamente; se validará en orientación disponible y tras un cambio de configuración.
- **Estado transitorio de GIF:** `isRecording` deja de ser suficiente al solicitar parada; la disponibilidad de la zona dependerá también de captura/procesamiento/limpieza hasta restaurar el botón.
- **Parada durante una sesión:** aunque la zona no será elegible durante sesión, el camino de parada debe continuar liberando recursos y cerrando la actividad de solicitud de forma segura e idempotente.
- **Accesibilidad de overlays:** TalkBack puede no accionar una ventana overlay en todos los dispositivos. Se aportarán descripción y anuncio, y se conservarán las rutas accesibles existentes de parada.

## Estrategia de pruebas

- Crear pruebas JVM en `FloatingButtonRulesTest.kt` para: exactamente 10 px frente a más de 10 px; desplazamientos horizontal y vertical; centro dentro, fuera y en el borde de la zona; clamping en cada lado, con botón parcial o totalmente fuera; límites con barras y navegación; y estados disponibles, GIF, finalización de GIF y sesión activa.
- Ejecutar `.\gradlew test` y `.\gradlew.bat assembleDebug` desde la raíz. No se afirmará que pasan hasta ejecutarlos.
- Validar manualmente en el dispositivo físico `RFCY7248BSJ` (Samsung SM-S931B, Android 17/API 37): activar el botón; arrastrarlo a la X y comprobar retirada de botón/notificación y estado «Botón Flotante Detenido»/«Activar» al volver a la app; soltar fuera; cancelar el gesto; forzar límites de pantalla; iniciar estática, autorización, selector y GIF; arrastrar durante GIF y durante su limpieza; comprobar que la X no aparece en capturas ni junto al selector; y revisar TalkBack o sus controles alternativos.
