# AGENTS.md — StickerLab

StickerLab es una app Android para crear paquetes de stickers de WhatsApp a partir de capturas parciales de pantalla de imágenes o GIFs, mediante un interactuador flotante.

## Stack y estructura
- Android nativo con Kotlin, Jetpack Compose y Material 3; Java 17 (app/build.gradle.kts: sourceCompatibility, targetCompatibility y jvmTarget 17).
- Arquitectura MVVM + Clean Architecture. Respeta las capas y patrones existentes.
- Datos locales: Room (`StickerLabDatabase`, `StickerDao`) y DataStore (`PreferencesRepository`).
- Nombre visible de la app: StickerLab (tema `Theme.StickerLab`, `StickerLabApp`, notificación y avisos); el `namespace`/`applicationId` sigue siendo `com.whatsticker.app` y la base de datos local es `stickerlab_db`.
- Integración con WhatsApp: `StickerContentProvider`, autoridad `com.whatsticker.app.stickercontentprovider`.
- Utilidades de imágenes: `ImageUtils` y `WhatsAppStickerUtil`.
- Servicio de captura flotante: `FloatingCaptureService`.

## Comandos
- Ejecutar desde el directorio del repositorio, que en disco se llama `WhatSticker/` aunque la app se llame StickerLab.
- Compilar debug en Windows: `.\gradlew.bat assembleDebug`.
- Ejecuta las pruebas disponibles y las verificaciones pertinentes al cambio.
- Tests: `.\gradlew test`

## Convenciones
- Interfaz en español; código, identificadores y comentarios en inglés.
- Usa nombres descriptivos, soluciones simples y comentarios solo cuando aporten valor.
- Mantén el diseño coherente, adaptable y funcional en móviles.
- Sigue los patrones existentes y consulta la constitución y las specs aplicables.

## Reglas de dominio / trampas conocidas
- Stickers: WebP de 512×512; estáticos ≤100 KB y animados ≤500 KB.
- Icono del paquete: WebP de 96×96 y ≤50 KB.
- Cada paquete debe contener entre 3 y 30 stickers.
- Respeta los requisitos de WhatsApp y los permisos de captura y superposición.

## Forma de trabajar
- Lee `MEMORY.md` antes de empezar y consulta las specs relevantes.
- Planifica antes de cambios complejos; mantén los cambios pequeños y enfocados.
- No añadas funcionalidades ni refactorices código ajeno a la tarea.
- Al terminar, resume los cambios, las verificaciones realizadas y los pendientes.

## Límites
- ✅ Conserva los formatos, dimensiones, pesos y restricciones de WhatsApp.
- ✅ Actualiza `MEMORY.md` al terminar cada tarea con información útil y duradera.
- ⚠️ Pregunta antes de añadir dependencias, crear archivos no previstos o cambiar formatos de datos persistidos.
- ✅ Autorizado por la persona usuaria (2026-12-27): renombrar la base de datos local `whatsticker_db` → `stickerlab_db` con `fallbackToDestructiveMigration()`, aceptando la pérdida de los datos de instalaciones existentes; detalle en `specs/001-captura-flotante/spec.md` («Excepción de conservación de datos aceptada (2026-12-27)»).
- 🚫 No introduzcas frameworks ni pasos de build nuevos sin autorización.

## Reglas obligatorias para el uso de Android MCP (Ahorro de tokens)

1. **Prohibido usar capturas de pantalla por defecto:** NUNCA llames a la herramienta de captura de pantalla (`screenshot` / `take_screenshot`) como primer paso para explorar o verificar la interfaz.
2. **Usa siempre el árbol de accesibilidad primero:** Para inspeccionar la pantalla, encontrar botones, leer textos o verificar si una acción funcionó, utiliza EXCLUSIVAMENTE las herramientas de inspección de jerarquía UI (`get_ui_tree`, `dump_hierarchy`, `get_screen_elements` o equivalente de texto/XML/JSON).
3. **Calcula coordenadas desde los nodos:** Obtén las coordenadas centrales (`bounds`) directamente de los nodos del árbol de accesibilidad para ejecutar toques (`tap` / `click`).
4. **Excepción única para capturas:** Solo tienes permitido tomar una captura de pantalla si el árbol de accesibilidad devuelve vacío, si el elemento es un gráfico/canvas sin atributos (`text`, `content-desc` o `resource-id`), o tras 2 intentos fallidos de interacción sobre el mismo elemento.
5. **Usa comandos ADB directos cuando sea posible:** Para abrir apps, navegar atrás o escribir texto en campos ya enfocados, prioriza comandos directos (`press_key`, `input_text`, `launch_app`) sin volver a leer toda la pantalla intermedia si el resultado es predecible.

## Reglas
- Lee `docs/constitution.md` y la spec activa (`specs/NNN-*/`) antes de tocar código.

## Verificación
- Compila con `.\gradlew.bat assembleDebug` desde el directorio del repositorio (`WhatSticker/`).
- Ejecuta las pruebas pertinentes; no afirmes que pasaron si no se ejecutaron.
- Revisa que el cambio respete las specs y no rompa funcionalidades existentes.