# StickerLab

Aplicación Android nativa para crear paquetes de stickers de WhatsApp a partir de capturas parciales de pantalla (imágenes estáticas o GIFs en movimiento) de otras aplicaciones, mediante un botón flotante superpuesto. Todo el procesado y almacenamiento es local: no hay backend, cuentas ni servidores.

> Nombre visible de la app: **StickerLab**. El `namespace`/`applicationId` sigue siendo `com.whatsticker.app` y la autoridad del ContentProvider para WhatsApp es `com.whatsticker.app.stickercontentprovider`.

---

## Características principales

- **Botón flotante de captura**: activo sobre otras aplicaciones, arrastrable, centrado inicialmente en el borde derecho; se desactiva arrastrándolo a una zona de descarte no táctil.
- **Selector de tipo de captura**: capa superpuesta (velo + tarjeta) para iniciar «Imagen estática», «GIF en movimiento» o «Cancelar»; aplica el tema y el color de acento configurados.
- **Captura por área**: autorización `MediaProjection`, delimitación y confirmación de un área rectangular; el recorte coincide con el rectángulo visible.
- **Grabación de GIF**: máximo 10 segundos a 13 fps, con indicación visual en pantalla (velo no táctil, contorno, cuenta atrás 10→0 y botón flotante como único control). La grabación se guarda como WebP animado.
- **Cierre y guardado garantizado del GIF**: el guardado se realiza tras liberar la proyección, con indicador «Guardando…», duraciones reales entre fotogramas y límite de 500 KB.
- **Gestión de capturas**: secciones «Capturas animadas» y «Capturas estáticas», agrupación, miniaturas y vista previa animada de GIFs.
- **Paquetes**: creación de paquetes estáticos o animados (tipo fijo por paquete), asignación de capturas, detalle del paquete y validación previa para WhatsApp.
- **Envío a WhatsApp**: incorporación directa de paquetes a **WhatsApp** o **WhatsApp Business** mediante el contrato oficial de stickers, con diálogo de elección si ambas están disponibles, validación local previa y aviso de éxito solo tras la confirmación (`RESULT_OK`) de la app de destino.
- **Personalización**: tema Sistema/Claro/Oscuro y color de acento (Material You (Dinámico), Verde WhatsApp, Azul Océano, Púrpura Vibrante, Coral Energético, Ámbar Solar) persistidos con DataStore.

---

## Reglas y especificaciones de stickers

| Elemento | Formato | Dimensiones | Peso máximo | Cantidad |
|---|---|---|---|---|
| Sticker estático | WebP | 512×512 | 100 KB | — |
| Sticker animado | WebP animado | 512×512 | 500 KB | — |
| Icono del paquete (bandeja) | WebP | 96×96 | 50 KB | — |
| Paquete | — | — | — | 3–30 stickers |

- El GIF se captura a 13 fps durante un máximo de 10 segundos (130 fotogramas máximos) y se codifica en WebP animado con escalera de calidad para caber en 500 KB.
- Cada paquete tiene un tipo fijo (estático o animado); no se mezclan capturas de tipo distinto ni se exportan paquetes incoherentes.
- La validación local reduce errores antes de abrir WhatsApp, pero la aceptación final la decide la aplicación de destino.

---

## Stack tecnológico

| Componente | Versión / detalle |
|---|---|
| Lenguaje | Kotlin 2.0.21 |
| UI | Jetpack Compose (BOM 2024.10.00) + Material 3 + Navigation Compose 2.8.3 |
| Arquitectura | MVVM + Clean Architecture (Composable → ViewModel/StateFlow → UseCase/Repository) |
| Persistencia local | Room 2.6.1 (BD `stickerlab_db`) + DataStore Preferences 1.1.1 (`user_settings`) |
| Carga de imágenes | Coil 2.7.0 (`coil-compose`, `coil-gif`) |
| WebP animado | `com.aureusapps.android:webp-android:1.1.2` |
| Coroutines | `kotlinx-coroutines-android` 1.9.0 |
| AndroidX | Core KTX 1.13.1, Lifecycle 2.8.6, Activity Compose 1.9.3 |
| Build | Android Gradle Plugin 8.6.0, KSP 2.0.21-1.0.26, Gradle 9.3.1 (wrapper) |
| Java | Source/target compatibility y `jvmTarget` 17 |
| Tests | JUnit 4.13.2 (pruebas JVM) |
| SDK | `compileSdk` 35, `targetSdk` 35, `minSdk` 26 (Android 8.0+) |

Permisos y componentes declarados en `AndroidManifest.xml`: `SYSTEM_ALERT_WINDOW`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `FOREGROUND_SERVICE_MEDIA_PROJECTION`, `POST_NOTIFICATIONS`; consultas a los paquetes `com.whatsapp` y `com.whatsapp.w4b`; `FloatingCaptureService`, `CaptureRequestActivity`, `StickerContentProvider` y `FileProvider`.

---

## Requisitos previos

- **JDK 17** para compilar (el proyecto fija `sourceCompatibility`, `targetCompatibility` y `jvmTarget` en 17).
- **Gradle 9.3.1** vía wrapper incluido. El daemon usa una toolchain Java 25 declarada en `gradle/gradle-daemon-jvm.properties` (Gradle la descarga automáticamente si no está instalada).
- **Android Studio** con soporte para AGP 8.6.0 y **Android SDK Platform 35** instalado.
- **Dispositivo o emulador Android 8.0+ (API 26+)**. Las funciones de captura requieren permiso de superposición y `MediaProjection`; la integración con WhatsApp requiere tener instalado WhatsApp y/o WhatsApp Business.
- En Windows, `local.properties` con la ruta del SDK local (lo genera Android Studio y está ignorado por git).

---

## Instalación y ejecución

1. Clonar el repositorio (remoto configurado en `.git/config`):

   ```bash
   git clone https://github.com/Mashic0/WhatSticker.git
   cd WhatSticker
   ```

   > La carpeta local se llama `WhatSticker/`, aunque la app se denomine StickerLab y el proyecto Gradle sea `StickerLab`.

2. Abrir la carpeta en Android Studio y dejar que sincronice Gradle, o ejecutar desde la raíz:

   **Windows (PowerShell / CMD):**

   ```powershell
   .\gradlew.bat assembleDebug
   ```

   **macOS / Linux:**

   ```bash
   ./gradlew assembleDebug
   ```

3. El APK debug se genera en `app/build/outputs/apk/debug/`. Instalar en un dispositivo:

   ```powershell
   .\gradlew.bat installDebug
   ```

4. En el dispositivo, conceder el permiso «mostrar sobre otras aplicaciones» al activar el botón flotante y la autorización de captura de pantalla cuando se solicite.

---

## Testing

Comando de la suite de pruebas JVM (no requiere dispositivo ni dependencias extra):

```powershell
.\gradlew.bat test
```

Para forzar la reejecución completa:

```powershell
.\gradlew.bat test --rerun-tasks
```

- Las pruebas están en `app/src/test/java/com/whatsticker/app/` (19 clases JUnit 4, organizadas por paquete: `domain`, `service`, `ui.screens.captures`, `ui.screens.packs`, `util`). No existe carpeta `app/src/androidTest/`.
- **Cobertura actual** (lógica pura y reglas, sin Android framework):
  - Captura: `CaptureRulesTest`, `CaptureFrameIdentityTest`, `CaptureGroupingRulesTest`.
  - Botón flotante y grabación: `FloatingButtonRulesTest`, `RecordingWindowRulesTest`, `RecordingCloseRulesTest`, `GifRecordingIndicatorRulesTest`, `FrameDurationRulesTest`, `AnimatedStickerSaveRulesTest`.
  - Imágenes y WebP: `AnimatedWebpEncoderTest`, `AnimatedWebpInspectorTest`, `AnimatedWebpSizePolicyTest`, `AndroidStickerAssetInspectorTest`.
  - Paquetes: `PackTypeRulesTest`.
  - WhatsApp: `WhatsAppContractTest`, `PackExportRulesTest`, `WhatsAppTransferRulesTest`, `PrepareWhatsAppTransferUseCaseTest`, `WhatsAppTransferViewModelTest`.
- Última ejecución registrada en `MEMORY.md`: 698 pruebas JVM, 0 fallos.
- Clases dependientes del framework Android (servicio, overlays, provider) no tienen cobertura JVM y se validan en dispositivo.

---

## Estructura del proyecto

```text
.
├── app/
│   ├── build.gradle.kts              # Configuración Android, dependencias, SDK y versión
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml   # Permisos, servicio, activity de captura, providers
│       │   ├── java/com/whatsticker/app/
│       │   │   ├── MainActivity.kt / StickerLabApp.kt
│       │   │   ├── data/             # Room, DataStore, modelos, repositorio y ContentProvider
│       │   │   │   ├── local/        # StickerLabDatabase, StickerDao, PreferencesRepository
│       │   │   │   ├── model/        # StickerPack, PackWithStickers, CapturedSticker
│       │   │   │   ├── provider/     # StickerContentProvider (contrato WhatsApp)
│       │   │   │   └── repository/   # StickerPackRepository
│       │   │   ├── domain/           # Lógica de negocio pura
│       │   │   │   ├── pack/         # CreatePackUseCase, AssignCapturesUseCase, PackTypeRules
│       │   │   │   └── whatsapp/     # Contrato, reglas de exportación y transferencia
│       │   │   ├── service/          # FloatingCaptureService, overlays, reglas de grabación
│       │   │   ├── ui/               # Compose: navegación, pantallas, componentes y tema
│       │   │   │   ├── components/   # Overlays, previews animados, host de transferencia
│       │   │   │   ├── navigation/   # Rutas: Capturas, Mis Paquetes, Configuración, Detalle
│       │   │   │   ├── screens/      # captures/, packs/, settings/
│       │   │   │   └── theme/        # Tema Material 3 (Theme.StickerLab)
│       │   │   └── util/             # ImageUtils, WhatsAppStickerUtil, codificador/inspector WebP
│       │   └── res/                  # Strings, temas XML, iconos y mipmaps
│       └── test/java/com/whatsticker/app/   # Pruebas JVM (JUnit 4) por paquete (domain, service, ui, util)
├── docs/constitution.md              # Principios innegociables del proyecto
├── specs/                            # Specs SDD 001–009 (spec, plan, tasks)
├── gradle/libs.versions.toml         # Catálogo de versiones y dependencias
├── gradle/wrapper/                   # Gradle 9.3.1
├── build.gradle.kts / settings.gradle.kts
├── gradlew / gradlew.bat
├── AGENTS.md                         # Convenciones para agentes y colaboradores
└── MEMORY.md                         # Memoria de estado del proyecto entre sesiones
```

> `docs/`, `specs/`, `AGENTS.md`, `MEMORY.md` y `opencode.json` están listados en `.gitignore`: son documentación local de trabajo y pueden no estar presentes en un clon nuevo.

---

## Flujo de trabajo / Contribución

- **Constitución** (`docs/constitution.md`): 6 principios obligatorios (stack simple sin backend, la spec manda, MVVM con lógica en UseCase/Repository, tests como puerta con `.\gradlew test`, datos del usuario sagrados con la excepción documentada de `whatsticker_db` → `stickerlab_db`, e idioma: código en inglés e interfaz/documentación en español).
- **Spec-Driven Development** (`specs/`): cada funcionalidad nace como spec en EARS (`spec.md`), seguida de `plan.md` y `tasks.md`. Un cambio de requisitos empieza en la spec; nada se implementa fuera de la spec activa.
- **Convenciones** (`AGENTS.md`): leer constitución y spec activa antes de tocar código; cambios pequeños y enfocados; no añadir dependencias ni frameworks sin autorización; actualizar `MEMORY.md` al terminar.
- **Antes de cerrar un cambio**: compilar con `.\gradlew.bat assembleDebug`, ejecutar `.\gradlew.bat test` en verde y verificar en dispositivo lo que requiera framework Android.
- **Idioma**: interfaz y documentación en español; código, identificadores y comentarios en inglés.

---

## Estado del proyecto / Roadmap

### Implementado y aprobado (specs)

| Spec | Funcionalidad | Estado |
|---|---|---|
| 001 | Captura mediante botón flotante (selector de tipo, MediaProjection, área, GIF 10 s/13 fps) | Aprobada; T13 (retirada idempotente del selector) validada por código y compilación; validación manual en dispositivo pendiente |
| 002 | Ocultar botón flotante mediante zona de descarte | Implementada y validada |
| 003 | Vista previa de capturas animadas (secciones y badge «GIF») | Implementada y validada |
| 004 | Vista previa de GIFs en paquetes | Implementada y validada |
| 005 | Recorte de captura sin desplazamiento | Implementada y validada |
| 006 | Tipos de stickers por paquete (estático/animado fijo) | Implementada |
| 007 | Indicación visual durante la grabación de GIF | Implementada (probada en dispositivo SM-S931B/Android 17) |
| 008 | Cierre de grabación GIF y guardado garantizado | Aprobada |
| 009 | Envío de paquetes a WhatsApp (Messenger y Business) | Aprobada; T1–T11 hechas |

### Pendientes y riesgos conocidos

- **009 / RNF-7**: verificación manual en dispositivo pendiente (una incorporación estática y una animada entre WhatsApp y WhatsApp Business, y comprobación del diálogo con ambas instaladas).
- **001 / T13**: validación manual en dispositivo de la retirada del selector superpuesto en cancelación, autorización, reinicio de sesión y destrucción del servicio.
- **Riesgo heredado**: `processStickerBitmap` puede devolver un WebP estático mayor de 100 KB si se agotan los intentos de calidad.
- **Limitaciones de validación WhatsApp**: no se decodifican fotogramas completos ni duraciones del WebP animado (validación estructural); las clases dependientes de Android no tienen cobertura JVM.
- **Riesgos aceptados de la spec 007**: sin extracción de fotogramas del WebP, TalkBack no probado, posibles peculiaridades del contador a 0, GIF parcial si el bucle falla, carrera `onStop`/`onStart` y variantes de insets en móviles sin revalidar.
- **Pérdida de datos al actualizar**: el renombrado de la BD a `stickerlab_db` usa migración destructiva (`fallbackToDestructiveMigration`); los datos de instalaciones anteriores (`whatsticker_db`) no se migran (excepción aceptada y documentada en `docs/constitution.md` y la spec 001).

## Licencia

Distribuido bajo los términos de la **GNU Affero General Public License v3.0 (AGPL-3.0)**. Consulta [`LICENSE`](LICENSE) para el texto completo.

---

*Documentación del proyecto: `docs/constitution.md`, `AGENTS.md`, `MEMORY.md` y `specs/`.*
