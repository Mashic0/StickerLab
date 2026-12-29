# Plan 006 — Tipos de stickers por paquete

## Alcance del plan

Aplicar un tipo fijo «Animado»/«Estático» a cada paquete nuevo, impedir selecciones y asignaciones mixtas, hacer visible el tipo mediante un badge compartido y filtrar cada flujo por compatibilidad. `StickerPack.isAnimated` será la única clasificación persistida del paquete; no habrá cambios de esquema ni migración. La creación y la asignación se trasladarán a UseCase/Repository, fuera de los Composables, sin dependencias nuevas. La navegación posterior a crear mediante el FAB o «+ Crear Nuevo» conservará exactamente el comportamiento actual.

## Archivos y responsabilidades

| Archivo | Responsabilidad | RF cubiertos |
|---|---|---|
| `../../../StickerLab/app` | Reglas puras de selección, deducción y compatibilidad; resultados sin Android ni efectos. | RF-1 a RF-8, RF-11 a RF-18, RF-21, RF-22; RNF-6 |
| `../../../StickerLab/app` | Probar en JUnit 4 tipos homogéneos/mixtos, selección, filtros, validación y coherencia de transferencia. | RF-1 a RF-8, RF-11 a RF-18, RF-21, RF-22 |
| `../../../StickerLab/app` | Encapsular acceso a paquetes, capturas, creación con icono y asignación; exponer flujos observables y operaciones suspendidas. No introduce persistencia nueva. | RF-6 a RF-8, RF-11 a RF-18; RNF-1, RNF-6 |
| `../../../StickerLab/app` | Validar nombre/autor, resolver el tipo final, comprobar la homogeneidad de las capturas de origen y delegar la creación unificada. | RF-5 a RF-8, RF-17, RF-18 |
| `../../../StickerLab/app` | Validar destino y todas las capturas antes de solicitar una única asignación atómica. | RF-7, RF-8, RF-15, RF-16 |
| `../../../StickerLab/app` | Añadir una operación transaccional de inserción de paquete y asignación de todos sus IDs; conservar las consultas existentes. | RF-6 a RF-8, RF-17, RF-18; RNF-6 |
| `../../../StickerLab/app` | Mantener `StateFlow` de selección, tipo fijado y capturas de origen; convertir eventos de UI en llamadas a los UseCase; separar captura individual de selección múltiple sin mezclar su estado. | RF-1 a RF-8, RF-15 a RF-20 |
| `../../../StickerLab/app` | Renderizar atenuación y cambios de acciones; delegar clics y creación; conservar navegación, preview y textos existentes fuera del alcance. | RF-1 a RF-6, RF-15 a RF-20 |
| `../../../StickerLab/app` | Mostrar segmented buttons solo sin tipo deducido, sin preselección; deshabilitar «Crear Paquete» hasta elegir tipo y completar validación. | RF-5, RF-6, RF-17, RF-18 |
| `../../../StickerLab/app` | Recibir la lista ya filtrada, mostrar estado vacío específico y ofrecer «+ Crear Nuevo» conservando las capturas de origen. | RF-15 a RF-18 |
| `../../../StickerLab/app` | Componente compartido, textual «Animado»/«Estático», con semántica accesible equivalente. | RF-9, RF-10; RNF-4, RNF-5 |
| `../../../StickerLab/app` y `PacksScreen.kt` | Exponer el listado observable desde el repositorio y reutilizar el badge en cada tarjeta sin alterar acciones o navegación. | RF-9, RF-21 |
| `../../../StickerLab/app` | Exponer capturas compatibles, visibilidad de «De Galería», asignación validada e importación estática mediante casos de uso/repositorio. | RF-7, RF-8, RF-11 a RF-14; RNF-6 |
| `../../../StickerLab/app` | Mostrar el badge; ocultar «De Galería» en animados; usar la lista filtrada en «De Capturas» sin alterar disposición/secciones actuales; delegar importación y asignación. | RF-7, RF-8, RF-10 a RF-14 |
| `../../../StickerLab/app` | Rechazar una transferencia incoherente antes de consultar WhatsApp o iniciar el Intent, con todos los datos intactos. | RF-21, RF-22; RNF-1, RNF-6 |
| `../../../StickerLab/app` | Se mantiene sin cambios: ya publica `pack.isAnimated` como `animated_sticker_pack`; se verifica contra el tipo asignado. | RF-21 |
| `../../../StickerLab/app`, `CapturedSticker.kt`, `PackWithStickers.kt`, `StickerLabDatabase.kt` | Se inspeccionan y reutilizan `isAnimated`; no requieren campo, versión, entidad ni consulta de persistencia nueva. | RF-7, RF-21, RF-22 |

## Funciones puras

No dependen de Android, Room, archivos ni fecha actual, y se ejecutan con JUnit 4.

| Firma propuesta | Entrada → salida | Responsabilidad | RF |
|---|---|---|---|
| `selectionType(captures: List<CapturedSticker>): PackType?` | capturas → tipo común o `null` | Devolver Animado/Estático solo si todas tienen el mismo `isAnimated`; vacío y mezcla devuelven `null`. | RF-1, RF-2, RF-4, RF-6, RF-15 |
| `canAddToSelection(selected: List<CapturedSticker>, candidate: CapturedSticker): Boolean` | selección + candidata → booleano | Permitir en selección vacía, o solo cuando el tipo coincide; la candidata se rechaza silenciosamente si es incompatible. | RF-1 a RF-4 |
| `isDimmedInSelection(selected: List<CapturedSticker>, candidate: CapturedSticker): Boolean` | selección + candidata → booleano | Atenuar exclusivamente las candidatas de tipo opuesto mientras hay selección. | RF-2, RF-3 |
| `resolveCreationType(sourceCaptures: List<CapturedSticker>, chosenType: PackType?): PackType?` | capturas + elección explícita → tipo válido o `null` | Con capturas, exigir y deducir su tipo común ignorando elección; vacío, exigir `chosenType`. | RF-5, RF-6, RF-17 |
| `canConfirmPackCreation(type: PackType?, name: String, publisher: String): Boolean` | formulario → booleano | Requerir tipo resuelto y campos no vacíos; base del botón deshabilitado. | RF-5, RF-6, RF-17 |
| `compatiblePacks(packs: List<PackWithStickers>, type: PackType): List<PackWithStickers>` | paquetes + tipo → paquetes filtrados | Conservar solo paquetes con `pack.isAnimated` igual al tipo. | RF-15, RF-16 |
| `capturesCompatibleWithPack(captures: List<CapturedSticker>, isAnimatedPack: Boolean): List<CapturedSticker>` | capturas + tipo → capturas filtradas | Filtrar por tipo sin reagrupar, reordenar ni modificar presentación. | RF-7, RF-8, RF-11, RF-12 |
| `captureActions(selectionCount: Int): CaptureActions` | cantidad → visibilidad de «Asignar»/«Importar Imagen» | Hacer excluyentes ambas acciones según selección vacía/no vacía. | RF-19, RF-20 |
| `showGalleryAction(isAnimatedPack: Boolean): Boolean` | tipo → booleano | Mostrar la acción de galería únicamente para paquetes estáticos. | RF-13, RF-14 |
| `packContentMatchesType(pack: StickerPack, stickers: List<CapturedSticker>): Boolean` | paquete + contenido → booleano | Exigir que todos los stickers coincidan con `pack.isAnimated`; paquete vacío devuelve coherente porque ya tiene tipo. | RF-7, RF-21, RF-22 |
| `canAssignAllToPack(pack: StickerPack, captures: List<CapturedSticker>): Boolean` | destino + capturas → booleano | Validar todas antes de modificar, y rechazar mezcla o captura incompatible. | RF-7, RF-8, RF-15, RNF-6 |

`PackType` será un valor de dominio con conversión pura desde/hacia `isAnimated`; no será un campo persistido nuevo. Las firmas podrán emplear equivalentes Kotlin inmutables, pero deberán conservar estas entradas, salidas y RF.

## Algoritmo

### Creación unificada de paquete

```text
Entradas: nombre, autor, capturasDeOrigen, tipoElegidoOpcional
1. Resolver las capturas reales de la selección o de la captura individual.
2. deducir = selectionType(capturasDeOrigen)
3. si capturasDeOrigen no está vacía y deducir es null: rechazar; no modificar datos
4. si está vacía y tipoElegidoOpcional es null: deshabilitar confirmación / rechazar
5. tipoFinal = deducir ?: tipoElegidoOpcional
6. validar nombre y autor
7. crear el tray icon actual a partir de la primera captura o del icono predeterminado
8. construir StickerPack(isAnimated = (tipoFinal == Animado))
9. en una operación transaccional del repositorio:
     insertar el paquete
     asignar TODOS los IDs de capturasDeOrigen
10. si falla: no dejar asignaciones parciales ni perder las capturas; informar el error
11. limpiar solo el estado que corresponda al origen y conservar la navegación actual
```

Esta será la única ruta de negocio de creación. El callback del FAB con 0 o con selección y el callback de «+ Crear Nuevo» solo prepararán `capturasDeOrigen` y `tipoElegidoOpcional`; ambos invocarán el mismo `CreatePackUseCase`. Para el caso individual, la lista de origen será la captura guardada en `stickerToAssign`, resolviendo explícitamente la incidencia conocida sin que el flujo dependa de `selectedStickerIds`.

Cancelar «+ Crear Nuevo» no llamará al repositorio: cerrará el diálogo y conservará las capturas sin asignar y la selección original.

### Selección y filtrado

```text
al iniciar pulsación larga:
  aceptar la captura y fijar selectionType en su tipo

mientras haya selección:
  cada captura opuesta: atenuada; clic simple/largo = no-op sin mensaje
  cada captura compatible: alternar selección sin cambiar selectionType
  si queda vacía la selección: tipo = null, quitar atenuación, acciones ordinarias

al abrir Asignar:
  tipoOrigen = selectionType(capturas seleccionadas o captura individual)
  si no hay tipo común: no abrir una asignación válida
  paquetesMostrados = compatiblePacks(todosLosPaquetes, tipoOrigen)

al abrir De Capturas:
  lista = capturesCompatibleWithPack(capturasSinAsignar, pack.isAnimated)
  pasar lista a la misma rejilla/selector y a su estado vacío actuales, sin reagrupar
```

Las asignaciones a paquete existente validarán el conjunto completo antes de una única operación transaccional. La importación de galería solo estará disponible y será invocada en paquetes estáticos; cualquier sticker resultante será estático por construcción.

## Tipo de paquete y coherencia con WhatsApp

- «Animado» se persiste como `StickerPack.isAnimated = true`; «Estático» como `false`.
- Todos los nuevos paquetes reciben un valor explícito desde la ruta unificada; un paquete vacío conserva ese tipo.
- La lista, el detalle y el filtrado de capturas/paquetes derivarán su texto y compatibilidad del mismo valor.
- `StickerContentProvider` ya expone `pack.isAnimated` en `animated_sticker_pack`; no se duplicará ni cambiará esa lógica.
- Antes de abrir WhatsApp, `WhatsAppStickerUtil` llamará a `packContentMatchesType`; si falla, devolverá el mensaje de incompatibilidad y no iniciará el Intent.
- No se introducirán campos, tablas, columnas, versión de base de datos ni migraciones.

## Decisiones justificadas y alternativas descartadas

1. **Reutilizar `StickerPack.isAnimated` como tipo fijo.** El dato ya existe y el provider lo publica. **Descartada:** añadir una clasificación persistida nueva o una tabla de tipos, porque exigiría cambio de esquema y duplicaría el dato.
2. **Una única `CreatePackUseCase`/ruta de repositorio para FAB y «+ Crear Nuevo».** Recibe siempre la lista de origen y evita el bug de la captura individual. **Descartada:** mantener creación inline con ramas en el Composable, porque duplicaría lógica, mantiene la incidencia y dificulta la atomicidad.
3. **Filtrado puro en memoria.** Las listas actuales ya contienen `isAnimated` y el volumen local es pequeño. **Descartada:** añadir consultas DAO por tipo o índices, porque la spec no necesita esquema nuevo y duplicaría caminos equivalentes.
4. **Atenuación y no-op sin mensaje para capturas incompatibles.** Coincide exactamente con la decisión y preserva la semántica visual como única retroalimentación. **Descartada:** ocultar las capturas o mostrar toast, porque cambiaría contenido/presentación o contradiría «sin aviso».
5. **Ocultar «De Galería» en paquetes animados.** Se evita una acción imposible o confusa. **Descartada:** botón visible/deshabilitado, decisión expresamente rechazada.
6. **Badge compartido textual accesible.** Evita divergencia entre lista y detalle y no depende del color. **Descartada:** dos implementaciones locales o un indicador solo cromático.
7. **Validación de asignación previa + operación transaccional.** Evita cambios parciales y mantiene datos si alguna captura es incompatible. **Descartada:** asignar en un bucle desde Compose y validar después, porque el primer elemento podría cambiar antes de descubrir el conflicto.
8. **ViewModels con `StateFlow` y UseCase/Repository.** Saca reglas y mutaciones de Composables y conserva la arquitectura MVVM. **Descartada:** ampliar la lógica inline actual, porque incumple la constitución.
9. **Conservar la navegación actual después de crear.** El caso de uso devuelve el ID; el llamador existente decide la navegación. **Descartada:** centralizar navegación en el repositorio o añadir rutas nuevas, porque la spec la excluye.

## Estrategia de pruebas

- Tests primero para cada regla pura: test vacío, selección animada/estática, mixtura, candidata compatible/opuesta, filtros sin reordenación, cero paquetes compatibles, creación sin tipo, creación con elección, campos inválidos, paquete vacío coherente, paquete con un sticker opuesto y conjunto mixto.
- Ejecutar `.\gradlew test` desde la raíz después de T1/T2 y en la verificación final; no avanzar si una prueba queda en rojo. Ejecutar también `.\gradlew.bat assembleDebug` antes de la validación física.
- Añadir pruebas de reglas sin mocking Android: todo usa modelos simples/JUnit 4. La escritura Room transaccional y el lanzamiento de galería/WhatsApp se verificarán por revisión y validación física, no con nuevas dependencias de instrumentación.
- Verificar por revisión que el provider continúa emitiendo `animated_sticker_pack` desde el valor del paquete, y que `WhatsAppStickerUtil` rechaza antes del Intent.
- La comprobación de atomicidad ante fallo de almacenamiento se cubrirá mediante prueba de la operación/DAO disponible dentro del conjunto existente; si Room JVM no puede cubrirla de forma fiable, quedará en revisión y escenario físico reversible, documentado como limitación.

## Verificación en dispositivo físico con MCP de Android

Con dispositivo físico conectado (configuración existente `android-mcp` en `opencode.json`), preparar capturas/paquetes de prueba nuevos, sin asumir datos previos:

1. **Selección y acciones (RF-1 a RF-4, RF-19, RF-20):** pulsación larga sobre animada y estática; verificar atenuación opuesta, ningún efecto ni aviso al tocar simple/largo; selección de varias compatibles; al vaciar, reaparición de «Importar Imagen» y desaparición de «Asignar».
2. **Creación FAB (RF-5, RF-6):** sin selección, abrir diálogo sin segmento elegido y confirmar «Crear Paquete» deshabilitado; crear paquete estático y animado vacío con tipo explícito. Con selección, no mostrar segmentos y confirmar que todas quedan dentro del paquete correcto; navegación igual que antes.
3. **Listado y detalle (RF-9, RF-10; RNF-5):** badge textual «Animado»/«Estático» visible en «Mis paquetes» y dentro, también en paquetes vacíos.
4. **Detalle (RF-7, RF-8, RF-11 a RF-14):** «De Capturas» muestra solo tipo compatible y conserva la presentación actual; prueba de cero compatibles; «De Galería» solo aparece en estático y una imagen importada queda estática; en animado el botón no existe.
5. **Asignación y + Crear Nuevo (RF-15 a RF-18):** selección múltiple e individual; paquetes incompatibles ausentes; estado vacío compatible; crear desde «+ Crear Nuevo» y comprobar paquete no vacío, tipo correcto, todas las capturas asignadas y navegación actual; cancelar conserva asignación original.
6. **WhatsApp (RF-21, RF-22):** validar tipos correctos en paquetes de prueba de 3 stickers y que el provider conserve el flag. Para la incoherencia defensiva, intentar una transferencia con datos de prueba preparados de forma controlada y reversible fuera de la UI o confirmar por el test puro + revisión si la herramienta no permite alterar la relación; registrar explícitamente la limitación.
7. Volver a «Capturas» tras asignar/mover y comprobar que no se alteran otros stickers ni archivos; conservar o restaurar los datos usados en QA.

No pueden automatizarse por completo con JVM ni hacerse observables internamente desde MCP: contraste visual exacto de la atenuación, semántica anunciada por un lector de pantalla, disposición no cambiada del selector, ausencia real de reproducciones/avisos y el lanzamiento completo a WhatsApp si el dispositivo no tiene WhatsApp. En esos casos se registrarán revisión visual/código y la disponibilidad del dispositivo.

## Riesgos y mitigaciones

- **Estado de origen individual perdido al abrir/cerrar diálogos:** representar capturas de origen como una lista inmutable en el ViewModel o estado de evento y no reconstruirla desde `selectedStickerIds`; pruebas específicas del caso «+ Crear Nuevo» individual.
- **Asignaciones parciales:** validar todo el conjunto y usar una transacción única para insertar/asignar. La UI no ejecutará un bucle directo sobre `assignStickerToPack`.
- **Cambiar por accidente la presentación de «De Capturas»:** la función pura solo filtra; el Composable recibe la lista resultante y conserva la rejilla, agrupación/disposición y estado vacío existentes.
- **Desfase entre badge, filtros y provider:** todos derivan de `StickerPack.isAnimated`; la regla de coherencia y la verificación MCP/provider cubren divergencias.
- **Orfandad de icono al fallar la creación:** el repositorio eliminará el icono recién creado si falla la persistencia, sin tocar archivos de stickers existentes.
- **Refactor MVVM más amplio que la feature:** limitar los nuevos ViewModels a estado/eventos de esta spec; reutilizar consultas existentes y no refactorizar preview, captura, navegación ni borrado no relacionados.
- **No hay datos heredados:** no se diseñará ni probará migración, normalización de mixtos ni paquetes sin tipo; el único guardado de incoherencia es defensivo antes de WhatsApp.
- **Dependencias o esquema no previstos:** ningún punto requiere añadirlos; si la implementación descubre una necesidad, debe detenerse y aclararse antes de cambiar el plan.
