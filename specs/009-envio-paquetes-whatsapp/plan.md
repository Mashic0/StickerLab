# Plan 009 — Envío de paquetes a WhatsApp

## Alcance y diagnóstico verificado

Se implementará una única ruta de validación y envío para la lista y el detalle, compatible con paquetes estáticos y animados, WhatsApp Messenger y WhatsApp Business. No se cambiarán las entidades, la base de datos, los formatos persistidos, las reglas de captura/edición ni las dependencias. El contrato de referencia es https://github.com/WhatsApp/stickers.

Hallazgos confirmados en el código actual:

- El proveedor registra `stickers/*/*` en lugar de `stickers/*`, responde `metadata/{packId}` con filas de stickers y no responde la consulta oficial `stickers/{packId}`.
- Usa nombres no oficiales (`publisher_email`, `publisher_website`, `avoid_cache`, `sticker_pack_animation_data`), añade `_id`, serializa indicadores como `Boolean` y publica todos los paquetes sin validar sus activos.
- La lectura de activos busca por nombre en la carpeta común, sin comprobar que el archivo pertenezca al `packId` solicitado.
- `WhatsAppStickerUtil` elige WhatsApp Messenger si está instalado, usa `startActivity` y devuelve «Enviando paquete a WhatsApp...» sin recibir el resultado.
- Las dos pantallas llaman directamente a esa utilidad. Sus indicadores visuales actuales solo consideran el número de stickers; se conservarán como ayuda de presentación, nunca como autorización de exportación.
- La autoridad, el permiso de lectura del proveedor y las dos declaraciones `<package>` ya existen. La inspección animada actual valida RIFF/WebP, tamaño declarado, recorrido de bloques, `VP8X`, indicador de animación, `ANIM` y al menos dos `ANMF`, pero no extrae duraciones.

### Matriz de cobertura

| Parte | Requisitos |
|---|---|
| Reglas de metadatos y activos (T1, T2) | RF-2, RF-3, RF-4, RF-10, RF-11; RNF-1, RNF-5 |
| Esquema, filas y rutas del contrato (T3) | RF-5 a RF-12; RNF-5 |
| Destinos, resultado y mensajes (T4) | RF-13 a RF-23; RNF-2, RNF-5 |
| Caso de uso de preparación (T5) | RF-1, RF-4, RF-13 a RF-18; RNF-3, RNF-5 |
| Adaptadores Android y repositorio (T6) | RF-1, RF-3, RF-13, RF-17, RF-18; RNF-1, RNF-4 |
| Proveedor de contenido (T7) | RF-5 a RF-12; RNF-1, RNF-3, RNF-5 |
| ViewModel y componente compartido (T8) | RF-14 a RF-23; RNF-2, RNF-3 |
| Integración en lista y detalle (T9) | RF-1, RF-14 a RF-23; RNF-1 a RNF-3 |
| Verificación JVM y compilación (T10) | Todos los RF automatizables; RNF-5, RNF-6; RNF-7 queda pendiente |

## Archivos y responsabilidades

### Archivos nuevos de dominio y pruebas

| Archivo | Responsabilidad | RF/RNF |
|---|---|---|
| `domain/whatsapp/PackExportRules.kt` | Modelos de sonda de activos, validación de identificador/textos/enlaces/correo/nombres/emojis, unicidad, límites, coherencia de tipos, evaluación de sondas y mensajes de validación. Sin Android ni E/S propia. | RF-2 a RF-4, RF-10, RF-11; RNF-5 |
| `domain/whatsapp/WhatsAppContract.kt` | Autoridad, acción, paquetes, columnas ordenadas, rutas, tipos de contenido, filas de metadata/stickers y resolución de activo por paquete. | RF-5 a RF-12; RNF-5 |
| `domain/whatsapp/WhatsAppTransferRules.kt` | Disponibilidad a partir de sondas, decisión diálogo/directo/ninguno, clasificación de códigos y `validation_error`, mensajes y transiciones de estado de UI. | RF-13 a RF-23; RNF-2, RNF-5 |
| `domain/whatsapp/PrepareWhatsAppTransferUseCase.kt` | Recargar el paquete actual, exigir exportabilidad, consultar destinos y decidir o confirmar el lanzamiento. Define puertos para paquetes y destinos. | RF-1, RF-4, RF-13 a RF-18; RNF-3 |
| `domain/whatsapp/PackExportRulesTest.kt` | Casos límite de metadatos, nombres, emojis, tamaños, dimensiones, estructura, tipos y mensajes. | RF-2 a RF-4, RF-10, RF-11 |
| `domain/whatsapp/WhatsAppContractTest.kt` | Esquema exacto, nulos/cadenas vacías, enteros, rutas, tipos MIME y pertenencia de activos. | RF-5 a RF-12 |
| `domain/whatsapp/WhatsAppTransferRulesTest.kt` | Matriz de disponibilidad y de resultados, incluidos extras nulos, vacíos y contradictorios. | RF-13 a RF-23 |
| `domain/whatsapp/PrepareWhatsAppTransferUseCaseTest.kt` | Puertos falsos sin librerías de mocks; recarga, paquete inválido, 0/1/2 destinos y nueva comprobación al confirmar. | RF-1, RF-4, RF-13 a RF-18 |

Las rutas completas de producción estarán bajo `../../../StickerLab/app` y las de pruebas bajo `../../../StickerLab/app`, conservando los paquetes indicados.

### Archivos nuevos de integración y UI

- `util/AndroidStickerAssetInspector.kt`: adaptador que lee archivos, usa la inspección WebP existente y obtiene dimensiones sin decodificar fotogramas completos. Traduce el resultado al modelo de dominio; no decide la exportabilidad. RF-3, RF-10, RF-11; RNF-4.
- `ui/screens/packs/WhatsAppTransferViewModel.kt`: ejecuta el caso de uso, mantiene `StateFlow` con `Idle`, `Validating`, `ChoosingTarget`, `ReadyToLaunch` y `AwaitingResult`, y emite mensajes una sola vez. RF-14 a RF-23; RNF-2, RNF-3.
- `ui/components/WhatsAppTransferHost.kt`: componente compartido que posee un único launcher por pantalla, el diálogo de destino y los avisos; entrega a su contenido el callback `onAddToWhatsApp(packId)`. RF-14 a RF-23; RNF-2, RNF-3.

### Archivos existentes modificados

- `util/AnimatedWebpInspector.kt`: se reutiliza su recorrido estructural sin convertirlo en un decodificador nuevo. Solo se ajustará si la integración demuestra un defecto en las comprobaciones ya existentes, sin añadir duraciones.
- `util/ImageUtils.kt`: añadir una lectura de dimensiones de cabecera con las capacidades actuales de imagen; conservar generación, compresión y carpetas existentes.
- `data/local/StickerDao.kt`: añadir la variante síncrona suspendida, con relación, para obtener todos los paquetes con sus stickers. Reutilizar la consulta individual ya disponible.
- `data/repository/StickerPackRepository.kt`: implementar el puerto de exportación, recargar uno/todos los paquetes en segundo plano y evaluar con las reglas compartidas e inspector inyectable. Las operaciones de edición existentes no cambian.
- `data/provider/StickerContentProvider.kt`: usar las rutas y filas del contrato, filtrar por exportabilidad en cada consulta y servir solo el activo resuelto por `packId + fileName` y contenido en la carpeta canónica de stickers.
- `util/WhatsAppStickerUtil.kt`: sustituir el antiguo resultado `Pair<Boolean, String>` por adaptadores de disponibilidad y creación del intent explícito; eliminar la selección prioritaria y el aviso prematuro.
- `ui/screens/packs/PacksScreen.kt` y `PackDetailScreen.kt`: envolver su contenido en `WhatsAppTransferHost` y delegar la acción con el identificador actual; retirar únicamente las llamadas y avisos antiguos de esta transferencia.
- `util/AnimatedWebpInspectorTest.kt`: ampliar fixtures de contenedores estáticos y de clasificación estructural, sin pruebas de decodificación Android.

### Archivos revisados que no requieren cambios

- `data/model/StickerPack.kt`, `CapturedSticker.kt`, `PackWithStickers.kt`: no hay campos ni migraciones nuevas. El texto accesible se publica como `null`, la versión de imagen como entero `1` y los metadatos opcionales ausentes como `""`.
- `../../../StickerLab/app`: no se prevén cambios; ver apartado de visibilidad.
- `../../../StickerLab/app`: no se añaden dependencias, frameworks, tareas ni cambios de SDK.
- `MainActivity.kt`: no hace falta elevar el flujo; el componente compartido evita modificar navegación.
- `PackTypeRules.kt`: se reutiliza la coherencia de tipos declarados ya probada; la nueva validación estructural no duplica esa regla.

## Contratos y funciones puras

Las firmas son orientativas y podrán usar nombres equivalentes si conservan entradas, salidas y ausencia de Android en dominio.

### Validación de paquetes y activos

```kotlin
data class WebpStructureProbe(
    val containerValid: Boolean,
    val hasVp8x: Boolean,
    val hasAnimationFlag: Boolean,
    val hasAnim: Boolean,
    val frameCount: Int
)

data class AssetProbe(
    val exists: Boolean,
    val readable: Boolean,
    val sizeBytes: Long,
    val structure: WebpStructureProbe?,
    val width: Int?,
    val height: Int?
)

fun interface StickerAssetInspector {
    fun inspect(path: String): AssetProbe
}

sealed interface PackExportError

data class PackExportAssessment(
    val pack: PackWithStickers,
    val normalizedEmojis: Map<Long, String>,
    val error: PackExportError?
) {
    val isExportable: Boolean get() = error == null
}

fun assessPackForExport(
    pack: PackWithStickers,
    inspect: (String) -> AssetProbe
): PackExportAssessment

fun normalizeEmojis(raw: String): String?
fun validAssetFileName(name: String): Boolean
fun validOptionalUrl(value: String, requiredHost: String? = null): Boolean
fun validOptionalEmail(value: String): Boolean
fun packExportMessage(error: PackExportError): String
```

La función de evaluación recibe la sonda para que las reglas sean deterministas en JVM; el adaptador Android es quien realiza E/S. Un paquete inválido conserva sus datos y devuelve el primer error en orden determinista: estructura/metadatos, icono y stickers en su orden persistido.

### Esquema y contrato observable

```kotlin
sealed interface StickerRoute {
    data object AllMetadata : StickerRoute
    data class PackMetadata(val packId: String) : StickerRoute
    data class PackStickers(val packId: String) : StickerRoute
    data class Asset(val packId: String, val fileName: String) : StickerRoute
}

fun matchStickerRoute(pathSegments: List<String>): StickerRoute?
fun contentType(route: StickerRoute): String
fun metadataRows(validPacks: List<PackExportAssessment>): List<List<Any?>>
fun stickerRows(validPack: PackExportAssessment): List<List<Any?>>
fun resolvePackAsset(
    validPack: PackExportAssessment,
    requestedPackId: String,
    requestedFileName: String
): String?
```

`METADATA_COLUMNS` contendrá exactamente las 13 columnas aprobadas, sin `_id`; `STICKER_COLUMNS`, las tres aprobadas. Los enteros serán `Int`, no `Boolean` ni texto. `metadataRows` usará los valores del paquete, el enlace Android válido ya existente, `""` para opcionales ausentes, versión `1`, caché `0` y animación `0/1`. `stickerRows` usará emojis normalizados y texto accesible `null` mientras el modelo no lo almacene.

### Destinos y resultados

```kotlin
enum class WhatsAppTarget(val packageName: String, val displayName: String)

data class TargetProbe(
    val target: WhatsAppTarget,
    val installed: Boolean,
    val resolvesOfficialActivity: Boolean,
    val resolvedPackageName: String?
)

fun availableTargets(probes: List<TargetProbe>): List<WhatsAppTarget>
fun classifyActivityResult(resultCode: Int, validationError: String?): TransferOutcome
fun transferMessage(outcome: TransferOutcome, target: WhatsAppTarget?, validationError: String?): String
```

Clasificación obligatoria: `RESULT_OK (-1)` → aceptado con cualquier extra; `RESULT_CANCELED (0)` + error recortado no vacío → rechazo por validación; `RESULT_CANCELED` sin ese detalle → no añadido sin detalle; cualquier otro código → no reconocido. Los mensajes se generan en una única función, con explicaciones específicas para motivos conocidos de cantidad, tamaño, dimensiones, icono, animación y metadatos, y un rechazo genérico comprensible para los demás.

### Puertos del caso de uso

```kotlin
interface PackExportGateway {
    suspend fun assessPack(packId: String): PackExportAssessment?
    suspend fun assessAllPacks(): List<PackExportAssessment>
}

interface WhatsAppTargetGateway {
    fun probeTargets(): List<TargetProbe>
}

suspend fun prepare(packId: String, preferredTarget: WhatsAppTarget? = null): PreparationResult
```

`PreparationResult` será `Invalid`, `Unavailable`, `ChooseTarget` o `ReadyToLaunch`. La variante `ReadyToLaunch` solo contiene destino, identificador y nombre; la creación del `Intent` queda en el adaptador Android.

## Algoritmos en pseudocódigo

### 1. Evaluar un paquete sin modificar datos

```text
EVALUAR(paquete, sonda):
  validar cantidad 3..30, identificador, nombre/editor, nombres y colisiones,
  enlaces, correo, versión/indicadores, emojis y texto accesible
  validar coherencia del tipo declarado con PackTypeRules
  si hay error: devolver evaluación no exportable sin inspeccionar más archivos

  inspeccionar icono:
    exigir existencia, lectura, bytes > 0, <= 50 KB, contenedor íntegro,
    estructura estática y dimensiones reales 96x96
    si falla: devolver error correspondiente

  para cada sticker en orden persistido:
    exigir existencia, lectura y contenedor RIFF/WebP íntegro
    determinar ANIMADO solo con VP8X + flag + ANIM + >=2 ANMF
    determinar ESTÁTICO solo sin flag, ANIM ni ANMF; otro caso = DESCONOCIDO
    exigir coincidencia estructura/registro/tipo de paquete
    exigir 512x512 reales
    exigir <=100 KB si estático o <=500 KB si animado
    si falla: devolver error; no reparar ni borrar

  devolver paquete exportable con emojis normalizados
  no extraer ni afirmar tiempos de fotogramas/duración total
```

La sonda comprobará tamaño antes de leer cuando ya sea suficiente para rechazar, y dimensiones sin decodificar el bitmap completo. Para estáticos no se utilizará `isAcceptableAnimatedWebp` como sinónimo de contenedor válido: un WebP estático puede carecer legítimamente de los elementos exigidos para animación.

### 2. Consultar el proveedor

```text
CONSULTAR(uri):
  ruta = matchStickerRoute(uri.pathSegments)
  si ruta no existe: rechazar sin datos

  METADATA:
    evaluaciones = repositorio.assessAllPacks()   // recarga en cada consulta
    filas = metadataRows(solo evaluaciones exportables)
    devolver cursor con exactamente METADATA_COLUMNS y esas filas

  METADATA/{id}:
    evaluación = repositorio.assessPack(id)
    filas = una sola si existe y es exportable; cero en otro caso
    devolver cursor de metadata, nunca de stickers

  STICKERS/{id}:
    evaluación = repositorio.assessPack(id)
    filas = stickerRows solo si es exportable; cero en otro caso
    devolver cursor con exactamente STICKER_COLUMNS

TIPO(uri):
  resolver con la misma ruta; assets = image/webp; stickers = colección de cursor

ABRIR_ACTIVO(packId, fileName, modo):
  exigir modo de solo lectura
  evaluación = repositorio.assessPack(packId)     // revalidación actual
  rutaGuardada = resolvePackAsset(evaluación, packId, fileName)
  rechazar si no existe o la evaluación es inválida/colisionada
  archivo = canonicalFile(rutaGuardada)
  exigir archivo.parent == canonicalStickersDir y archivo.name == fileName
  abrir el archivo asociado, nunca File(carpetaComún, fileName)
```

### 3. Preparar y lanzar desde cualquier pantalla

```text
SOLICITAR(packId, destinoPreferido = null):
  evaluación = recargarYEvaluar(packId)
  si no existe o no es exportable: estado Idle + mensaje de causa; no consultar Intent

  destinos = availableTargets(sondaInstalaciónYResolución)
  si destinoPreferido != null:
    si evaluación y resolución siguen siendo válidas y está disponible:
      devolver ReadyToLaunch(destinoPreferido, id, nombreActual)
    si no: estado Idle + error de no iniciado

  sin preferencia:
    0 destinos -> mensaje instalar/actualizar
    1 destino  -> ReadyToLaunch(ese destino)
    2 destinos -> ChoosingTarget(ambos); no abrir nada

AL ELEGIR EN DIÁLOGO: repetir SOLICITAR con destinoPreferido
AL CANCELAR DIÁLOGO: estado Idle, sin launcher ni mensaje
AL ESTAR READY:
  crear Intent con acción oficial, setPackage(destino) y los 3 extras
  estado AwaitingResult antes de launcher.launch(intent)
  no Toast de éxito ni «Enviando...» como resultado
AL FALLAR LA APERTURA: estado Idle + mensaje de no iniciado
AL RECIBIR ActivityResult:
  clasificar solo resultCode + validationError
  estado Idle + mensaje correspondiente exactamente una vez
```

## Interfaz y estado

- `PacksScreen` y `PackDetailScreen` conservan tarjetas, botones y navegación; solo cambia el origen de la acción de WhatsApp.
- `WhatsAppTransferHost` envuelve cada pantalla y ofrece `onAddToWhatsApp(packId)`. Habrá un launcher por pantalla, no uno por tarjeta.
- Se usará `rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult())`; el callback extraerá `resultCode` y `data?.getStringExtra("validation_error")` y los entregará al ViewModel.
- `Validating` evita solicitudes repetidas. `ChoosingTarget` muestra un `AlertDialog` titulado «Elige dónde añadir el paquete» cuyo contenido es una columna de filas `Surface` seleccionables, una por aplicación, rotuladas «WhatsApp» y «WhatsApp Business»; `confirmButton = {}` (sin botón de confirmación) y «Cancelar» como único botón en `dismissButton`. Tocar una fila elige ese destino directamente, sin un paso adicional de confirmación (RF-14). `AwaitingResult` no produce mensaje de éxito.
- Los avisos se mostrarán con el `Toast` existente mediante un flujo de eventos de un solo consumo. Un resultado aceptado dirá que el paquete quedó disponible en el destino; `RESULT_CANCELED` sin detalle mostrará exactamente «No se añadió el paquete».
- Las etiquetas y colores actuales basados en cantidad pueden permanecer como ayuda visual, pero el clic siempre ejecuta la recarga y validación completa. Ningún `isValidForWhatsApp` calculado solo con cantidad autorizará el envío.

## Visibilidad de paquetes y manifiesto

No se prevén cambios en `AndroidManifest.xml`:

- Las entradas `<package android:name="com.whatsapp">` y `<package android:name="com.whatsapp.w4b">` ya hacen visibles esos dos paquetes concretos en Android 11+. El adaptador comprobará instalación y ejecutará `resolveActivity` con un intent explícito `setPackage(paquete)` y la acción oficial; exigirá que `activityInfo.packageName` coincida.
- No hace falta añadir una consulta `<intent>` para esta resolución dirigida a paquetes ya declarados. Una consulta de intención sería necesaria para descubrir otras aplicaciones por filtros implícitos, comportamiento que esta spec no permite.
- El proveedor ya tiene la autoridad esperada, `exported="true"` y `readPermission="com.whatsapp.sticker.READ"`. No se añadirán permisos ni se relajará esa protección.
- Si la verificación real revelara una resolución nula pese a estas declaraciones, se registrará como pendiente y se revisará el plan antes de modificar el manifiesto; no se añadirán consultas duplicadas a ciegas.

## Decisiones y alternativas descartadas

1. **Reglas en dominio con sondas inyectables.** Permite probar metadatos, bytes, dimensiones, destinos y resultados en JVM sin Android ni mocks externos. **Descartada:** validar directamente con `File`, `PackageManager` y `ActivityResult` en Compose/provider, porque impediría las pruebas exigidas y duplicaría reglas.
2. **Un solo repositorio de paquetes para UI y proveedor.** La recarga y evaluación comparten DAO, inspector y reglas. **Descartada:** una validación ligera para la pantalla y otra para WhatsApp, que podría mostrar destinos para paquetes que el proveedor luego omitiría.
3. **Sin caché de exportabilidad.** Cada consulta vuelve a evaluar para reflejar retiradas o archivos dañados; se sale pronto ante errores y no se decodifican bitmaps completos. **Descartada:** cachear paquetes válidos al iniciar el proveedor, porque serviría estados obsoletos.
4. **Filas y rutas puras, cursor solo como adaptador.** Garantiza orden, 13/3 columnas, ausencia de `_id`, tipos y valores opcionales con JUnit 4. **Descartada:** construir `MatrixCursor` manualmente en cada rama, causa de las columnas y respuestas incorrectas actuales.
5. **Resolver por pertenencia y después contención canónica.** Se usa la ruta persistida del registro perteneciente al paquete y se exige que su padre canónico sea la carpeta de stickers. **Descartada:** abrir por nombre en la carpeta común, porque permite colisiones y acceso a activos ajenos.
6. **Componente compartido con launcher y ViewModel propios por pantalla.** Evita duplicación sin cambiar navegación ni crear launchers por tarjeta. **Descartadas:** dos flujos inline, o elevar todo a `MainActivity`, que ampliaría innecesariamente el cambio.
7. **Diálogo propio y explícito, no chooser del sistema.** Permite mostrar solo las dos aplicaciones disponibles y lanzar el paquete elegido con resultado asociado. **Descartado:** `Intent.createChooser`, porque puede incluir otros handlers y complica distinguir cancelación/destino; tampoco se elegirá WhatsApp por prioridad.
8. **Reutilizar la inspección estructural y lectura de dimensiones existente.** No se añade decodificador ni análisis de tiempos. **Descartada:** incorporar una librería de validación WebP o afirmar que la JVM decodificó archivos reales, contrario a la spec y a RNF-4.
9. **Sin cambios de persistencia ni manifiesto.** Los valores ausentes del contrato se derivan (`null` accesible, versión 1, opcionales vacíos). **Descartadas:** añadir columnas Room para campos no editables o consultas `<intent>` redundantes.

## Estrategia de pruebas JUnit 4

Tests primero en cada bloque de dominio; implementación después hasta verde. No se usarán MCP, instrumentación, E2E, Robolectric ni nuevas librerías.

1. **`PackExportRulesTest`**: identificadores válidos/inválidos; Unicode permitido en nombre/editor y longitud 128/129; extensiones, separadores, `..`, colisiones icono/sticker; hosts y esquemas; correo; versión; 0/1/3/4 emojis, elementos vacíos, espacios, Unicode multicodepoint; texto accesible 125/126 y 255/256; 2/3/30/31 stickers; archivos ausentes, vacíos, pesos límite/límite+1, dimensiones incorrectas/no legibles, estáticos/animados/mixtos/desconocidos y mensajes en español.
2. **`AnimatedWebpInspectorTest` ampliado**: fixtures estáticos válidos y estructuras con `ANIM`/`ANMF` o truncadas; confirmar que contenedor íntegro y animación aceptable son conceptos distintos. No se probarán tiempos no implementados.
3. **`WhatsAppContractTest`**: orden y número exacto de columnas; ausencia de `_id`; `Int` 0/1 y versión; `""` frente a `null`; metadata individual frente a stickers; rutas inválidas; MIME; cero filas para paquete desconocido/inválido; activo correcto, otro paquete, nombre ajeno, colisión y archivo que desaparece.
4. **`WhatsAppTransferRulesTest`**: instalado/resuelto/paquete resuelto en las ocho combinaciones relevantes por destino; ambos instalados pero solo Business compatible; tabla completa de `-1`, `0` y otros códigos con datos nulos, error ausente/vacío/espacios/no vacío y extras contradictorios; mensajes y transiciones sin éxito antes del resultado.
5. **`PrepareWhatsAppTransferUseCaseTest`**: puertos falsos que registran llamadas; paquete recargado en cada intento, no uso del snapshot visual, error antes de consultar destinos, 0/1/2 destinos, cancelación sin launcher, destino que deja de resolver y paquete que deja de ser exportable antes de confirmar.
6. **Verificación final**: ejecutar `.\gradlew.bat test` y después `.\gradlew.bat assembleDebug`; no avanzar con tests rojos ni declarar comandos no ejecutados. Las clases Android se comprobarán por compilación y revisión de adaptación, sin afirmar cobertura JVM de `PackageManager`, cursor, descriptor, dimensiones reales o Compose.

La verificación real seguirá pendiente conforme a RNF-7: una incorporación estática y una animada cubriendo ambas aplicaciones entre ambas, más el diálogo cuando ambas estén instaladas. No se marcará como realizada por compilar ni se forzará artificialmente un rechazo.

## Riesgos y mitigaciones

- **Datos actuales que no superen la nueva validación:** se omitirán del proveedor y se explicará la causa; nunca se repararán ni eliminarán automáticamente. Es especialmente relevante el riesgo heredado de estáticos >100 KB.
- **Falso estático por usar la regla animada equivocada:** la clasificación usa los campos estructurales; ausencia de animación no sustituye a contenedor válido y lo desconocido se rechaza.
- **Duraciones fuera de contrato no detectadas localmente:** limitación aprobada; WhatsApp puede devolver `validation_error`, que se clasificará como rechazo. La prueba manual real sigue siendo necesaria.
- **Cambios entre consulta y lectura:** no hay caché; el activo vuelve a evaluar todo el paquete y se rechaza si deja de ser válido.
- **Coste de inspeccionar todos los paquetes:** el volumen local es pequeño; se validan primero metadatos y tamaños, se evita decodificación completa y no se introduce una caché que incumpla frescura.
- **Visibilidad Android 11+:** se mantienen los `<package>` existentes y resolución explícita; la comprobación real queda como riesgo pendiente, no se simula en JVM.
- **Resultado tras cambio de configuración/proceso:** el launcher pertenece a la pantalla y el ViewModel conserva el estado en configuración; no se persistirá un falso «añadido». Si Android no devuelve resultado tras recrear el proceso, se informa como no confirmado al reintentar, nunca como éxito.

## Cambios posteriores (2026-12-27)

- Rebranding a StickerLab: las menciones visibles a la aplicación pasan a «StickerLab» sin cambiar el identificador `com.whatsticker.app` ni la autoridad `com.whatsticker.app.stickercontentprovider`. El diálogo de destino descrito en «Interfaz y estado» usa filas `Surface` seleccionables y solo «Cancelar» como botón (RF-14). El comentario de clase de `WhatsAppContractTest.kt` se actualiza a StickerLab en la tarea T11, sin cambios de aserciones.
