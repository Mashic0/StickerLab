# Constitución — StickerLab
Principios innegociables. Toda spec, plan y tarea debe cumplirlos.
1. **Simplicidad del stack**: Kotlin + Jetpack Compose + Material 3; datos locales con Room y DataStore; sin backend ni dependencias nuevas sin autorización.
2. **La spec manda**: nada se implementa fuera de la spec activa; un cambio de requisitos empieza en la spec.
3. **MVVM móvil**: ViewModel + estado observable (StateFlow); la lógica de negocio vive en UseCase/Repository, no en Composables.
4. **Tests como puerta**: la lógica se prueba con `.\gradlew test`, sin instalar dependencias; no avanzar con tests en rojo.
5. **Datos del usuario sagrados**: solo almacenamiento local, sin cuentas ni servidores; compatibilidad hacia atrás; nunca se pierden stickers ni paquetes. *Excepción aceptada (2026-12-27):* por decisión explícita de la persona usuaria, al renombrar la aplicación a StickerLab la base de datos local pasó de `whatsticker_db` a `stickerlab_db` con recreación destructiva del esquema; al actualizar una instalación existente sus stickers, paquetes y capturas anteriores no se migran ni se recuperan. Es un riesgo asumido, no una autorización general; detalle en `specs/001-captura-flotante/spec.md` («Excepción de conservación de datos aceptada (2026-12-27)»). El resto de operaciones sigue obligado por este principio.
6. **Idioma**: código e identificadores en inglés; interfaz y documentación en español.
