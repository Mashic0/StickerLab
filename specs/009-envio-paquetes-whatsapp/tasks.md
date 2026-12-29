# Tareas 009 — Envío de paquetes a WhatsApp

Estimación total: 310 minutos. Orden de dependencia: T1 y T2 → T3/T4 → T5 → T6 → T7/T8 → T9 → T10 → T11. En cada bloque de dominio se escriben primero las pruebas y se comprueba que fallan antes de implementar; no se avanza con pruebas en rojo.

- [x] **T1. Crear y probar las reglas puras de metadatos exportables.** RF-2, RF-4; RNF-5 — 30 min
  - Hecho cuando: `PackExportRulesTest`, escrito antes de la implementación, cubre cantidad 2/3/30/31, identificador, nombre/editor, enlaces y hosts, correo, nombres seguros, colisiones, versión, emojis y texto accesible, con mensajes en español; `PackExportRules.kt` hace verdes esos casos sin Android, archivos ni dependencias nuevas.

- [x] **T2. Añadir y probar la evaluación estructural de activos y su sonda Android.** RF-3, RF-4; RNF-4, RNF-5 — 30 min
  - Hecho cuando: las pruebas nuevas de `PackExportRulesTest` y `AnimatedWebpInspectorTest`, iniciadas en rojo, distinguen contenedor íntegro, estático, animado, desconocido y truncado, y verifican pesos, 512×512/96×96, tipos y archivos ausentes/ilegibles; el inspector inyectable y `AndroidStickerAssetInspector`/`ImageUtils` satisfacen esas reglas sin decodificar fotogramas completos ni extraer duraciones.

- [x] **T3. Definir y probar columnas, filas, rutas y pertenencia del contrato.** RF-5 a RF-12; RNF-5 — 30 min
  - Hecho cuando: `WhatsAppContractTest`, escrito primero, verifica 13/3 columnas ordenadas sin `_id`, enteros 0/1, opcionales `""`, accesible `null`, rutas y MIME oficiales, metadata individual frente a stickers, cero filas para inválidos y resolución/rechazo de activos por `packId + fileName`; `WhatsAppContract.kt` deja toda la suite en verde.

- [x] **T4. Crear y probar disponibilidad, elección, resultados y mensajes de transferencia.** RF-13 a RF-23; RNF-2, RNF-5 — 30 min
  - Hecho cuando: `WhatsAppTransferRulesTest`, escrito primero, cubre instalación + resolución + paquete coincidente, 0/1/2 destinos y toda la matriz `RESULT_OK`/`RESULT_CANCELED`/otros con `validation_error` nulo, ausente, vacío, con espacios, no vacío y contradictorio; las reglas puras y mensajes en español quedan en verde y nunca aceptan por un extra con otro código.

- [x] **T5. Implementar y probar el caso de uso que recarga y prepara el envío.** RF-1, RF-4, RF-13 a RF-18; RNF-3, RNF-5 — 30 min
  - Hecho cuando: `PrepareWhatsAppTransferUseCaseTest`, con puertos falsos escrito antes del caso de uso, demuestra recarga actual en cada intento, rechazo antes de consultar destinos, diálogo/directo/ninguno, nueva validación y resolución al confirmar, cancelación sin lanzamiento y destino/paquete que deja de estar disponible; el caso de uso queda en verde sin Android.

- [x] **T6. Conectar repositorio, DAO, sonda de destinos y creación del intent.** RF-1, RF-3, RF-13, RF-17, RF-18; RNF-1, RNF-4 — 30 min
  - Hecho cuando: `StickerPackRepository` implementa la recarga/evaluación compartida con inspector inyectable, `StickerDao` obtiene todos los paquetes con stickers, y `WhatsAppStickerUtil` solo resuelve destinos y crea intents explícitos con acción/autoridad/extras correctos; no queda `startActivity`, prioridad a Messenger ni `Pair` con «Enviando…», y el manifiesto/Gradle permanecen sin cambios.

- [x] **T7. Reescribir el proveedor sobre el contrato y la evaluación compartida.** RF-5 a RF-12; RNF-1, RNF-3, RNF-5 — 30 min
  - Hecho cuando: `StickerContentProvider` responde `metadata`, `metadata/{packId}` y `stickers/{packId}` mediante las filas de T3, omite paquetes inválidos en cada consulta y abre `stickers_asset/{packId}/{fileName}` solo en lectura tras revalidar, resolver pertenencia y comprobar contención canónica; no sirve `stickers/{packId}` como archivo ni busca por nombre en la carpeta común.

- [x] **T8. Crear ViewModel y componente compartido con launcher, selector y avisos.** RF-14 a RF-23; RNF-2, RNF-3 — 30 min
  - Hecho cuando: `WhatsAppTransferViewModel` y `WhatsAppTransferHost` gestionan validación, diálogo con dos destinos como filas `Surface` seleccionables («WhatsApp» y «WhatsApp Business») y «Cancelar» como único botón, sin botón de confirmación (RF-14 enmendado), `rememberLauncherForActivityResult`, fallo de apertura, espera sin éxito prematuro y resultado/mensaje de un solo consumo; las transiciones puras de T4 permanecen en verde y no se crea un launcher por tarjeta.

- [x] **T9. Unificar la acción en lista y detalle sin alterar el resto de las pantallas.** RF-1, RF-14 a RF-23; RNF-1 a RNF-3 — 30 min
  - Hecho cuando: `PacksScreen` y `PackDetailScreen` usan `WhatsAppTransferHost` y pasan el identificador actual, han eliminado sus llamadas directas/Toasts antiguos de WhatsApp y conservan navegación, edición, previews y avisos no relacionados; ninguna validación basada solo en cantidad autoriza el envío.

- [x] **T10. Ejecutar la verificación autorizada y registrar la validación real pendiente.** Todos los RF automatizables; RNF-5 a RNF-7 — 30 min
  - Hecho cuando: `.\gradlew.bat test` termina sin fallos, `.\gradlew.bat assembleDebug` finaliza correctamente y `MEMORY.md` registra la ruta implementada, las limitaciones de inspección y que la incorporación real estática/animada con WhatsApp y WhatsApp Business sigue pendiente; no se usa MCP/instrumentación/E2E ni se declara la integración terminada sin RNF-7.

- [x] **T11. Alinear con StickerLab el comentario del test del contrato y comprobar el diálogo de destino enmendado.** RF-14; RNF-2, RNF-5 — 10 min
  - Archivos: `app/src/test/java/com/whatsticker/app/domain/whatsapp/WhatsAppContractTest.kt` (solo el comentario de clase, hacia la línea 12), `app/src/main/java/com/whatsticker/app/ui/components/WhatsAppTransferHost.kt` y `app/src/main/java/com/whatsticker/app/domain/whatsapp/WhatsAppTransferRules.kt` (solo revisión; no se prevé cambio).
  - Notas técnicas: cambiar el comentario de clase de `WhatsAppContractTest.kt` de `the contract WhatSticker offers` a `the contract StickerLab offers`; no se modifica ninguna aserción. Revisar que el diálogo de destino mantenga el título «Elige dónde añadir el paquete», las filas `Surface` seleccionables con los rótulos «WhatsApp» y «WhatsApp Business», `confirmButton = {}` y «Cancelar» como único botón (RF-14 enmendado).
  - Hecho cuando: el comentario de clase de `WhatsAppContractTest.kt` nombra StickerLab y no queda ninguna mención a «WhatSticker» como nombre visible de la aplicación ni en comentarios del código Kotlin (el paquete `com.whatsticker.app` y la autoridad `com.whatsticker.app.stickercontentprovider` no cambian); `.\gradlew.bat test` y `.\gradlew.bat assembleDebug` finalizan correctamente sin cambios en las aserciones.
