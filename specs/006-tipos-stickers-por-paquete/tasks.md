# Tareas 006 — Tipos de stickers por paquete

- [x] **T1. Definir y probar las reglas puras de selección y creación.** RF-1, RF-2, RF-3, RF-4, RF-5, RF-6, RF-19, RF-20
  - Hecho cuando: las pruebas JUnit 4, escritas antes de la implementación, cubren selección vacía/homogénea/mixta, rechazo silencioso de tipo opuesto, atenuación, tipo deducido, tipo elegido obligatorio y acciones excluyentes, y quedan en verde con `.\gradlew test`.

- [x] **T2. Definir y probar filtros, compatibilidad y coherencia defensiva.** RF-7, RF-8, RF-11, RF-12, RF-13, RF-14, RF-15, RF-16, RF-21, RF-22
  - Hecho cuando: las pruebas en rojo/verde verifican paquetes compatibles, filtrado sin reordenar, visibilidad de galería, validación completa antes de asignar y paquete/contenido coherente o incoherente, incluida la aceptación defensiva de un paquete vacío con tipo.

- [x] **T3. Crear el repositorio y la operación transaccional de creación.** RF-6, RF-7, RF-8, RF-17, RF-18
  - Hecho cuando: una única operación de repositorio inserta `StickerPack.isAnimated` y asigna todos los IDs de origen en la misma transacción; un rechazo o fallo no produce asignaciones parciales, y los Composables no contienen la lógica de inserción.

- [x] **T4. Integrar ViewModel y estado de selección homogénea en «Capturas».** RF-1, RF-2, RF-3, RF-4, RF-19, RF-20
  - Hecho cuando: al pulsar prolongado se fija el tipo, las capturas opuestas quedan atenuadas y sus clics simple/largo son no-op sin mensaje; al vaciar selección reaparece «Importar Imagen», desaparece «Asignar» y ambas secciones recuperan apariencia normal.

- [x] **T5. Añadir el tipo al diálogo «Crear Nuevo Paquete» y conectar el FAB a la ruta unificada.** RF-5, RF-6, RF-18
  - Hecho cuando: con cero capturas aparecen los segmentos sin preselección y «Crear Paquete» está deshabilitado hasta elegir; con selección no aparecen segmentos, el tipo se deduce y la creación usa la operación de T3, conservando la navegación actual.

- [x] **T6. Filtrar la asignación y corregir «+ Crear Nuevo» con captura individual.** RF-7, RF-8, RF-15, RF-16, RF-17, RF-18
  - Hecho cuando: el diálogo muestra solo paquetes compatibles, su estado vacío mantiene «+ Crear Nuevo», y crear con selección múltiple o una sola captura de origen pasa la lista correcta a la ruta unificada; cancelarla conserva las capturas sin asignar y la selección, corrigiendo la incidencia conocida.

- [x] **T7. Mostrar badges y aplicar restricciones en paquetes.** RF-9, RF-10, RF-11, RF-12, RF-13, RF-14
  - Hecho cuando: un `PackTypeBadge` textual y accesible se reutiliza en lista/detalle, «De Capturas» recibe solo capturas compatibles sin cambiar su presentación, y «De Galería» se oculta por completo en animados y funciona solo en estáticos.

- [x] **T8. Bloquear la transferencia incoherente y verificar el provider.** RF-21, RF-22
  - Hecho cuando: `StickerPack.isAnimated` sigue siendo la fuente de `animated_sticker_pack`, una mezcla o tipo discordante impide iniciar WhatsApp sin modificar datos y los paquetes coherentes conservan el flujo actual de transferencia.

- [x] **T9. Ejecutar la batería JVM y compilar la app.** RF-1 a RF-22
  - Hecho cuando: `.\gradlew test` termina sin fallos y `.\gradlew.bat assembleDebug` finaliza correctamente desde la raíz; cualquier regresión se corrige dentro del alcance antes de validar el dispositivo.

- [x] **T10. Validar en dispositivo físico con MCP de Android y cerrar la spec.** RF-1 a RF-22
  - Hecho cuando: mediante el dispositivo físico se verifican selección/atenuación sin aviso, creación vacía y con selección, badges, filtros/estado vacío, ausencia de «De Galería» en animados, asignación compatible, «+ Crear Nuevo» individual, cancelación, navegación vigente y transferencia/coherencia; se documentan limitaciones y se actualiza `MEMORY.md` con decisiones y resultado final.
