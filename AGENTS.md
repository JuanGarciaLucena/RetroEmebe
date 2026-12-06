# Reglas de trabajo de RetroEmebe

- Codex se limita a leer y modificar el código fuente según lo que pida el usuario.
- El usuario se encarga de las pruebas, las compilaciones, la generación de APK, las instalaciones, las ejecuciones y cualquier otra tarea que no sea trabajar sobre el código fuente.
- Codex solo puede asumir alguna de esas tareas si el usuario se la pide expresamente para esa ocasión. Una petición de implementar o corregir código no implica delegarlas.

# Textos de la app

- Todo texto que vea el usuario va en `app/src/main/res/values/strings.xml`, nunca escrito en el código: títulos, botones, mensajes, errores, ayudas y descripciones de accesibilidad.
- En Compose se lee con `stringResource(R.string.…)` (con argumentos `%1$s`, `%1$d`…; los plurales con `<plurals>` y `pluralStringResource`).
- Los ViewModels y la capa de datos no usan `Context` para leer textos: devuelven un `UiText` (`model/UiText.kt`: `UiText.res(R.string.x, args…)`, `UiText.plural(R.plurals.x, n, args…)` o `UiText.Raw` para mensajes que no son de la app) y la pantalla lo convierte con `asString()` (`ui/components/UiTexts.kt`). Los errores pensados para el usuario se lanzan como `UiTextException(UiText…)` y se leen con `toUiText(fallback)`.
- Las etiquetas de los enums son `@StringRes val title: Int` y la pantalla las lee con `stringResource(…)`.
- Nombres de clave en `snake_case` con el prefijo de la pantalla o función: `controllers_title`, `pc_copy_error_connection`, `common_back`. Los textos repetidos en varias pantallas usan el prefijo `common_`.
- Si un texto solo cambia en una versión, la clave existe en `main` y se sobrescribe en `src/personal/res/values/strings.xml` o `src/play/res/values/strings.xml` (como `app_name`).
- No son textos de la app y se quedan en el código: claves y valores de configuración (retroarch.cfg, DataStore), parámetros y nombres de APIs, nombres de plataforma de Libretro y ScreenScraper, rutas y nombres de archivo, la tabla de sistemas conocidos (nombres propios de consolas), los nombres de botón impresos en los mandos (A, B, L1, START…), los símbolos (✓, ▸, ·), el logotipo pixelado del arranque («RETROEMEBE», dibujado letra a letra), los archivos de ejemplo del tutorial (árbol de carpetas y gamelist.xml) y los textos de los tests.
- Al escribir en XML: el apóstrofo se escapa (`\'`), y se usan los caracteres tipográficos (`…`, `«»`, `·`).

# Skills obligatorias

Si el agente tiene estas skills disponibles, las sigue siempre en estos momentos:

- **Antes de editar cualquier código:** `retroemebe-cambios` (comprobar cambios del usuario, copia de seguridad, edición segura sin compilar y decidir cómo afecta a las versiones personal y play).
- **Después de un cambio que toque varios archivos, firmas de funciones, `ui/navigation/RetroEmebeNavHost.kt`, `build.gradle.kts` o manifiestos:** `retroemebe-revisor-compilacion` (un subagente que solo lee busca errores de compilación; se comprueban sus hallazgos antes de corregir).
- **Antes de preparar una subida a Google Play, o cuando se añade algo que use contenido, servicios o archivos de terceros:** `retroemebe-play-auditoria`.
- **Antes de cualquier operación de git o GitHub (rama, commit, push, pull request):** `git-agent` (normas comunes: rama propia desde `develop`, commits solo cuando el usuario lo pida, revisión independiente del diff antes de subir, PR hacia `develop` que junta el usuario, y nada de force push, borrar ramas, reescribir historial ni tocar `main` sin permiso).

Si no están disponibles, se aplican igualmente sus criterios: no compilar, copia de seguridad antes de editar, cada cambio se decide para las dos versiones (personal y play), la versión play no lleva nada de terceros y git solo se usa cuando el usuario lo pide, en una rama propia y con PR hacia `develop`.
