# Plan 003 — Vista previa de capturas animadas

## Alcance del plan

Separar las capturas sin asignar por tipo, identificarlas con etiquetas exclusivamente textuales y reproducir un WebP animado válido solo al abrir «Opciones de Captura» en API 28 o superior. Las miniaturas se representarán siempre con un único fotograma fijo. Antes de registrar una nueva captura animada se verificará su contenedor WebP y su decodificación animada; las capturas existentes inválidas se conservarán y mostrarán un estado de vista previa no disponible. No se añadirán dependencias, no se modificarán formatos, límites, datos persistidos ni migraciones.

## Archivos y responsabilidades

| Archivo | Responsabilidad | RF cubiertos |
|---|---|---|
| `../../../StickerLab/app` | Analizar de forma pura la estructura RIFF/WebP y declarar si el contenedor es válido, animado y contiene al menos dos `ANMF`. | RF-12, RF-14; RNF-1, RNF-2 |
| `../../../StickerLab/app` | Agrupar las capturas sin asignar, ordenarlas por fecha descendente y decidir la visibilidad de cada sección. | RF-1 a RF-5, RF-13 |
| `../../../StickerLab/app` | Renderizar las secciones, etiquetas y miniaturas fijas; crear el preview del diálogo, controlar su ciclo de vida y mostrar los estados por API o archivo inválido. | RF-1 a RF-11, RF-13, RF-14; RNF-3, RNF-4 |
| `../../../StickerLab/app` | Insertar la verificación estructural y la decodificación real antes de insertar un GIF; limpiar el archivo nuevo ante error sin alterar datos preexistentes. | RF-12; RNF-1, RNF-2 |
| `../../../StickerLab/app` | Se inspecciona y se reutiliza solo para persistir archivos y obtener un bitmap fijo; no contiene actualmente un lector de cabeceras WebP. | RF-11, RF-12 |
| `../../../StickerLab/app` | Se inspecciona para confirmar que no configura un `ImageLoaderFactory`; no se prevé modificarlo. | RF-9 a RF-11 |
| `../../../StickerLab/app` | Probar en JVM los encabezados, tamaños, padding y recuento de fotogramas del parser WebP. | RF-12, RF-14; RNF-5 |
| `../../../StickerLab/app` | Probar en JVM agrupación exclusiva, orden, secciones vacías y estabilidad de la clasificación. | RF-1 a RF-5, RF-13; RNF-5 |
| `../../../StickerLab/app` | Probar en JVM las decisiones puras de aceptar o rechazar el registro según el resultado estructural. | RF-12; RNF-1, RNF-5 |
| `../../../StickerLab/app` y `gradle/libs.versions.toml` | Se inspeccionan para confirmar que ya existen Coil Compose y Coil GIF; no se prevé modificarlos. | RNF-1 |

## Diseño y flujo

### Agrupación y miniaturas

La consulta actual ya entrega capturas sin asignar ordenadas por fecha descendente. Se expresará esa regla en un helper puro que reciba una lista, la separe por `isAnimated`, ordene cada grupo explícitamente y devuelva secciones únicamente cuando no estén vacías. La selección actual seguirá basada en identificadores y no dependerá de la posición de las secciones.

Las miniaturas no usarán un cargador capaz de reproducir animaciones: se obtendrá un bitmap del primer fotograma y se renderizará como representación fija. Así se mantiene ese resultado al desplazarse, volver a la pantalla o recomponerla. La etiqueta «GIF» se superpondrá sin icono y con semántica «Captura animada».

La inspección muestra que `StickerLabApp` no implementa `ImageLoaderFactory` y que no existe otro `ImageLoader` explícito: los `AsyncImage` actuales recurren al cargador singleton por defecto. Con `coil-gif` presente, dejar los `AsyncImage` de la rejilla sin controlar podría permitir que Coil decodifique y anime WebP en API compatibles. Por ello, la rejilla no utilizará ese camino para archivos animados; se usará la representación bitmap fija.

### Diálogo y reproducción

El diálogo real es el `AlertDialog` titulado «Opciones de Captura» que se abre al pulsar una captura sin asignar. El preview del diálogo recibirá un `ImageLoader` específico, creado y recordado para el ciclo de vida del diálogo, que habilite el decodificador de imágenes animadas solo en API 28 o superior. Al retirar el diálogo, asignar o eliminar, el estado del preview se desechará antes de cerrar o modificar el archivo. Al volver a abrirlo se construirá un nuevo estado de preview, por lo que la reproducción empezará desde el inicio.

Antes de solicitar la reproducción se inspeccionará el archivo: si no es un WebP animado estructuralmente válido o no declara al menos dos fotogramas, se conservará la captura existente y se mostrará «Vista previa no disponible». En API 26–27, aun si el archivo es válido, se mostrará el bitmap fijo con «GIF animado», sin declarar movimiento.

### Verificación previa al registro de un GIF nuevo

`finishGifRecording` codifica el resultado y lo persiste antes de insertar directamente mediante `StickerDao`. El punto de RF-12 será después de escribir el archivo temporal o definitivo y antes de `insertSticker`: se leerán sus bytes con el inspector puro y, en API 28 o superior, se realizará una comprobación aislada de decodificación real como animación. Solo tras ambas validaciones se insertará el `CapturedSticker(isAnimated = true)`.

```text
al finalizar la codificación de GIF:
  guardar bytes como archivo candidato
  inspeccionar bytes con AnimatedWebpInspector
  si el contenedor no es RIFF/WebP válido, no declara ANIM o tiene menos de 2 ANMF:
    intentar borrar el archivo candidato
    no insertar en Room
    informar «No se pudo generar un GIF con movimiento»
    continuar la limpieza del servicio

  si API >= 28 y la decodificación real no confirma animación:
    aplicar el mismo descarte

  insertar el registro animado únicamente tras ambas validaciones
  si falla la inserción:
    intentar borrar únicamente el archivo candidato
    no alterar capturas ni paquetes preexistentes
    informar el error de guardado y continuar la limpieza
```

Un borrado fallido se registrará para diagnóstico, pero no interrumpirá la limpieza ni creará el registro. Esta secuencia evita publicar una captura nueva inválida; no puede convertir archivo y Room en una transacción física única, por lo que la compensación del archivo candidato ante fallo de inserción será explícita y nunca afectará a otros archivos.

## Funciones puras

| Función | Entrada → salida | Responsabilidad | RF |
|---|---|---|---|
| `groupUnassignedCaptures(captures)` | lista de capturas → secciones ordenadas | Separar por `isAnimated`, ordenar cada grupo por `createdAt` descendente y omitir grupos vacíos. | RF-1 a RF-5, RF-13 |
| `sectionVisibility(groupedCaptures)` | grupos → visibilidad de secciones/estado vacío | Decidir de modo determinista qué encabezados y estado vacío se muestran. | RF-3 a RF-5 |
| `inspectAnimatedWebp(bytes)` | bytes → resultado estructurado | Validar RIFF, tamaño declarado, firma WEBP, límites y padding de chunks; detectar `VP8X`, `ANIM` y contar `ANMF`. | RF-12, RF-14 |
| `isAcceptableAnimatedWebp(inspection)` | inspección → booleano | Aceptar solo contenedor válido, con señal de animación y al menos dos `ANMF`. | RF-12 |
| `saveDisposition(inspection, decodeResult)` | resultados de validación → aceptar o descartar | Decidir sin efectos si procede insertar el registro o borrar el archivo candidato. | RF-12 |

El parser recorrerá bytes little-endian: comprobará cabeceras `RIFF` y `WEBP`, exigirá que el tamaño RIFF declarado coincida con los bytes disponibles, leerá cada fourCC y tamaño de chunk, verificará que no desborde el contenedor y respetará el byte de padding de tamaños impares. Comprobará `VP8X` con marca de animación, `ANIM` y un mínimo de dos chunks `ANMF` estructuralmente completos. Los accesos a archivos, la decodificación Android, Room, Coil y Compose son efectos y no forman parte de estas funciones. No hay reglas dependientes de fecha actual; por tanto, no procede parámetro `today`.

## Decisiones y alternativas descartadas

1. **Bitmap fijo para la rejilla y cargador específico solo para el diálogo.** Evita inequívocamente autoplay de WebP animados en miniaturas y acota la reproducción a la vista aprobada. **Descartada:** reutilizar el `AsyncImage` con el cargador por defecto en todas las vistas, porque `coil-gif` puede registrar decodificadores animados y reproducir la rejilla sin querer.
2. **Habilitar la animación del diálogo solo en API 28+.** Permite reproducción del WebP animado donde la plataforma puede decodificarlo y ofrece una representación fija explícita en API 26–27. **Descartada:** simular movimiento o usar un decodificador adicional en API antiguas, porque contradice la decisión aprobada y añadiría alcance o dependencias.
3. **Parser RIFF/WebP puro con validación de decodificación aislada.** Hace comprobable en JVM la estructura y el mínimo de dos fotogramas, dejando la capacidad real del decodificador para una prueba/integración Android en API 28+. **Descartada:** usar únicamente la decodificación Android, porque no es ejecutable en pruebas JVM y no da una comprobación explícita de chunks ni conteo.
4. **Validar antes de insertar y compensar solo el archivo candidato.** Mantiene la creación de registros después de validar; un fallo de borrado no bloquea la limpieza y un fallo de Room no toca datos existentes. **Descartada:** insertar primero y corregir después, porque podría dejar capturas inválidas visibles o requerir borrar registros ya publicados.
5. **Conservar archivos existentes inválidos.** Se informa «Vista previa no disponible» sin reparación automática. **Descartada:** borrar, convertir o reclasificar datos existentes, porque vulneraría la conservación de datos y excede la spec.
6. **Mantener el DAO y el modelo existentes.** `isAnimated`, la consulta de no asignadas y la inserción ya permiten el comportamiento. **Descartada:** cambiar el esquema o añadir campos de validez, porque requeriría migración no aprobada.

## Riesgos y mitigaciones

- **Contenedor WebP válido pero decodificador no compatible:** el parser y la decodificación Android se mantienen como comprobaciones distintas; API 26–27 no promete reproducción.
- **Parser demasiado permisivo o estricto:** las pruebas JVM usarán contenedores sintéticos válidos, truncados, con tamaños inválidos, padding impar, ausencia de `ANIM`, uno y dos `ANMF`.
- **Autoplay accidental de Coil:** las miniaturas animadas se servirán como bitmap fijo, sin el cargador animado del diálogo; la validación manual incluirá desplazamiento y recomposición.
- **Archivo huérfano al fallar el borrado o Room:** se intentará borrar solo el archivo nuevo, se registrará el error y no se insertará ni modificará ningún dato previo.
- **Liberación tardía del preview:** el estado que abre el diálogo se cerrará antes de asignar/eliminar; las pruebas manuales cubrirán apertura, cierre y cambio de captura.

## Estrategia de pruebas

- Crear pruebas JVM para el inspector con firmas RIFF/WebP, tamaño declarado exacto e incorrecto, chunk truncado, tamaño impar con y sin padding, `VP8X`/`ANIM` ausentes, uno y dos `ANMF`; y para la decisión pura de persistencia.
- Crear pruebas JVM para la agrupación: solo animadas, solo estáticas, mezcla, fechas desordenadas, fechas iguales, secciones vacías y conservación de la clasificación al seleccionar o asignar.
- La decodificación real mediante plataforma no se prueba en JVM: se comprobará manualmente con MCP en emulador API 28 o superior y se aislará para que el resultado de plataforma no contamine el parser puro.
- Ejecutar `.\gradlew test` y `.\gradlew.bat assembleDebug` desde el directorio del repositorio (en disco `WhatSticker/`, aunque la app se llame StickerLab). No se afirmará que pasan hasta ejecutarlos.
- Validar manualmente en un emulador API 28 o superior con el MCP de Android: crear un GIF desde movimiento continuo y observar al menos dos estados en «Opciones de Captura»; crear una fuente estática y confirmar su descarte; abrir un WebP corrupto y uno de un fotograma como datos de prueba y comprobar «Vista previa no disponible» sin modificar los datos; comprobar miniaturas fijas al desplazar, volver y recomponer; comprobar secciones, orden, badges, API 26–27 si se dispone de emulador, apertura/cierre repetidos, asignación y eliminación.
