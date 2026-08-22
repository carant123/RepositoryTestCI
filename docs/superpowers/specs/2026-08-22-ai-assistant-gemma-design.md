# Asistente IA on-device con Gemma 3 1B — Diseño

Fecha: 2026-08-22
Estado: aprobado, pendiente de plan de implementación

## Objetivo

Formalizar como feature real (`feature.aiassistant`) el spike validado a mano
en un Galaxy S24: generación de texto on-device con **Gemma 3 1B** vía
**MediaPipe LLM Inference API** (`com.google.mediapipe:tasks-genai`), sin
tokens de API ni llamadas de red para la inferencia en sí.

El spike (código desechable, ya revertido) confirmó en dispositivo real que:

- Gemini Nano / ML Kit GenAI **no es viable** en el S24 (`FEATURE_NOT_FOUND`,
  el allowlist de AICore de Google todavía no incluye este modelo).
- MediaPipe + Gemma 3 1B **sí funciona**: ~5s de carga + inferencia para un
  prompt corto, 100% offline una vez descargado el modelo.

A diferencia del spike, aquí el `.task` (~530MB) se descarga **desde la app**
en primer uso, en vez de `adb push` manual.

## Decisiones ya tomadas

- **Modelo**: Gemma 3 1B (`gemma3-1b-it-int4.task`, variante QAT int4),
  no Gemma 2B ni Gemma 4. Gemma 2B casi duplica el uso de RAM en pico
  (~6.2GB) frente al 1B, riesgo real de OOM en un S24 base de 8GB. Gemma 4
  se distribuye para móvil vía **LiteRT-LM**
  (`com.google.ai.edge.litertlm:litertlm-android`), un runtime distinto y
  más nuevo que el `tasks-genai` ya validado; su tooling Android todavía
  tiene huecos de documentación (issues abiertos pidiendo guías más claras).
  Queda como upgrade futuro cuando madure.
- **Persistencia de la descarga**: WorkManager, no `viewModelScope`. El
  proyecto ya tiene `HiltWorkerFactory` cableado sin ningún worker todavía;
  este es el primero. La descarga (~530MB) debe sobrevivir si el usuario
  sale de la pantalla.
- **Origen del modelo**: descarga directa desde el repo gated de Hugging
  Face (`litert-community/Gemma3-1B-IT`) con un token personal en
  `secrets.properties`, mismo mecanismo ya usado para `API_KEY`. Válido para
  desarrollo/uso propio de este template; si el día de mañana se publica la
  app, hay que migrar a un storage propio (Firebase Storage, GitHub
  Releases) porque un token de HF embebido en el `BuildConfig` es
  extraíble de cualquier APK.
- **Sin resume real de descarga**: si falla a mitad de camino, se borra el
  archivo parcial y se reintenta desde cero (sin `Range` headers). Corte de
  alcance deliberado — ver "Fuera de alcance".

## Arquitectura y flujo de datos

```
AiAssistantScreen (Compose)
        │  eventos (descargar / prompt / generar)
        ▼
AiAssistantViewModel (@HiltViewModel)
        │  isModelReady() / downloadModel() / generateResponse()
        ▼
LlmRepository (interfaz, core.domain)
        │
        ▼
MediaPipeLlmRepository (core.data)
        │                              │
        ▼                              ▼
LlmModelDownloadWorker            LlmInference (MediaPipe)
(core.data.worker, encolado          │
 vía WorkManager)                    ▼
        │                       archivo .task en
        ▼                       filesDir/models/
huggingface.co (HTTP, streaming,
header Authorization: Bearer HF_TOKEN)
```

### `core.model.LlmModelStatus`

```kotlin
sealed interface LlmModelStatus {
    data object NotDownloaded : LlmModelStatus
    data class Downloading(val bytesDownloaded: Long, val totalBytes: Long) : LlmModelStatus
    data object Ready : LlmModelStatus
}
```

Plano, sin dependencias de Android/WorkManager — igual que `UserData` o
`DarkThemeConfig`.

### `core.domain.repository.LlmRepository`

```kotlin
interface LlmRepository {
    suspend fun isModelReady(): Boolean
    fun downloadModel(): Flow<Result<LlmModelStatus>>
    suspend fun generateResponse(prompt: String): Result<String>
}
```

`downloadModel()` devuelve `Flow<Result<LlmModelStatus>>` (no
`Flow<LlmModelStatus>` directo) porque la descarga puede fallar a mitad de
camino (red, 401 de HF, disco lleno) y el error debe viajar por el mismo
canal que el progreso, igual que cualquier otra operación fallible del
proyecto.

### `core.data.worker.LlmModelDownloadWorker`

```kotlin
@HiltWorker
class LlmModelDownloadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    @LlmDownloadClient private val downloadClient: OkHttpClient,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result = // ...
}
```

Primer uso de `@HiltWorker`/`@AssistedInject` en el proyecto — el patrón
estándar de `androidx.hilt:hilt-work` (ya en el catálogo), no algo nuevo que
inventar. `ModuloOneApplication` ya expone `HiltWorkerFactory` vía
`Configuration.Provider`, así que no hace falta tocarlo.
- Antes de empezar: compara `filesDir.usableSpace` contra un margen fijo
  sobre el tamaño esperado del `.task`; si no alcanza, `Result.failure()`
  con una `workDataOf(KEY_ERROR to "INSUFFICIENT_STORAGE")`.
- Descarga en streaming a un archivo temporal (`gemma3-1b-it-int4.task.part`)
  con un `ByteArray` buffer de 64KB, reportando progreso vía
  `setProgress(workDataOf(KEY_BYTES_DOWNLOADED to ..., KEY_TOTAL_BYTES to ...))`
  solo cada ~2MB acumulados (no en cada iteración del buffer): `setProgress`
  persiste en la base de datos interna de WorkManager, y en una red rápida
  8000 escrituras (530MB / 64KB) por descarga serían innecesarias.
- HTTP no exitoso (401/403/5xx) o excepción de I/O → borra el `.part` y
  `Result.failure()` con el motivo en `workDataOf(KEY_ERROR to ...)`.
- Al completar, renombra el `.part` al nombre final y `Result.success()`.

### `core.data.repository.MediaPipeLlmRepository`

```kotlin
/**
 * Gemma 3 1B via MediaPipe LLM Inference (`tasks-genai`), 100% on-device:
 * sin llamadas de red para inferir, sin costo por token.
 *
 * El .task se descarga una vez desde el repo GATED de Hugging Face
 * (litert-community/Gemma3-1B-IT) usando HF_TOKEN (secrets.properties).
 * Licencia del modelo: Gemma Terms of Use (ai.google.dev/gemma/terms) — uso
 * comercial permitido, sin fees ni revenue share, PERO si este .task se
 * redistribuye (p. ej. empaquetado dentro de un APK publicado) hay que
 * incluir el aviso de licencia y cumplir la Gemma Prohibited Use Policy.
 * Un HF_TOKEN personal embebido en BuildConfig es extraíble de cualquier
 * APK: aceptable para desarrollo/uso propio, no para distribución pública
 * (ver spec de diseño, sección "Decisiones ya tomadas").
 *
 * Alternativa evaluada y descartada por ahora: Gemma 4 vía LiteRT-LM
 * (com.google.ai.edge.litertlm) — modelo más capaz y licencia Apache 2.0,
 * pero runtime más nuevo con tooling Android todavía incompleto.
 */
class MediaPipeLlmRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val workManager: WorkManager,
    private val dispatcherProvider: DispatcherProvider,
) : LlmRepository {
    // ...
}
```

- `isModelReady()`: `withContext(dispatcherProvider.io) { modelFile.exists() }`.
- `downloadModel()`: encola `LlmModelDownloadWorker` como
  `enqueueUniqueWork(UNIQUE_WORK_NAME, ExistingWorkPolicy.KEEP, request)` y
  mapea `workManager.getWorkInfosForUniqueWorkFlow(UNIQUE_WORK_NAME)` a
  `Flow<Result<LlmModelStatus>>`:
  - `WorkInfo.State.RUNNING` + `progress` → `Result.Success(Downloading(...))`.
  - `WorkInfo.State.SUCCEEDED` → `Result.Success(Ready)`.
  - `WorkInfo.State.FAILED` → `Result.Error` con el motivo de `outputData`.
- `generateResponse(prompt)`: `resultOf { }` sobre
  `withContext(dispatcherProvider.io)`; crea el `LlmInference` la primera
  vez (`LlmInference.LlmInferenceOptions.builder().setModelPath(...)`) y lo
  cachea en una propiedad de instancia — el repositorio es `@Singleton`, así
  que el modelo se carga en memoria una sola vez por proceso.

### `core.data.di.LlmModule`

```kotlin
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class LlmDownloadClient

@Module
@InstallIn(SingletonComponent::class)
object LlmModule {
    @Provides
    @Singleton
    @LlmDownloadClient
    fun providesLlmDownloadClient(): OkHttpClient = OkHttpClient.Builder()
        .callTimeout(Duration.ofMinutes(10))
        .build()
    // sin logging ni Chucker: un stream binario de 530MB no debe pasar por
    // interceptores pensados para inspeccionar JSON.

    @Provides
    @Singleton
    fun providesWorkManager(@ApplicationContext context: Context): WorkManager =
        WorkManager.getInstance(context)
}
```

`WorkManager.getInstance(context)` se provee vía Hilt (en vez de llamarlo
directo dentro del repositorio) para que `MediaPipeLlmRepository` reciba la
instancia por constructor como cualquier otra dependencia — más fácil de
testear si algún día se necesita, y consistente con cómo el resto del
proyecto inyecta todo.

// en DataModule.kt:
@Binds
@Singleton
abstract fun bindsLlmRepository(impl: MediaPipeLlmRepository): LlmRepository
```

### Secretos (`secrets.properties` / `local.defaults.properties`)

- `local.defaults.properties`: `HF_TOKEN=""` (placeholder, versionado).
- `secrets.properties` (gitignored): `HF_TOKEN="hf_..."` — token personal de
  solo lectura, generado en `huggingface.co/settings/tokens`, con acceso ya
  concedido al repo gated `litert-community/Gemma3-1B-IT`.
- El Secrets Gradle Plugin ya configurado genera `BuildConfig.HF_TOKEN`
  automáticamente a partir de la clave, igual que con `API_KEY` — no hace
  falta tocar `app/build.gradle.kts` más que documentar la nueva key.

## UI

### `feature.aiassistant.AiAssistantUiState`

```kotlin
@Immutable
data class AiAssistantUiState(
    val modelStatus: LlmModelStatus = LlmModelStatus.NotDownloaded,
    val prompt: String = "",
    val isGenerating: Boolean = false,
    val response: String? = null,
    val errorReason: AiAssistantErrorReason? = null,
)

enum class AiAssistantErrorReason {
    DOWNLOAD_FAILED,
    INSUFFICIENT_STORAGE,
    GENERATION_FAILED,
}
```

Mismo patrón que `SecureStorageErrorReason`: el `UiState` no conoce
Android ni idiomas; la traducción a `@StringRes` vive en
`AiAssistantErrorMessages.kt`.

### `feature.aiassistant.AiAssistantViewModel`

- `init`: `viewModelScope.launch { if (repository.isModelReady()) modelStatus = Ready }`.
- `onDownloadClick()`: colecciona `repository.downloadModel()`, actualiza
  `modelStatus` en cada `Result.Success`, setea `errorReason =
  DOWNLOAD_FAILED` (o `INSUFFICIENT_STORAGE` si el motivo lo indica) en
  `Result.Error`.
- `onPromptChange(value)`: actualiza `prompt`, limpia `errorReason`.
- `onGenerateClick()`: ignora si `prompt` en blanco o `modelStatus != Ready`;
  `isGenerating = true`, llama `generateResponse`; en éxito guarda
  `response`; en error `errorReason = GENERATION_FAILED`.

### `feature.aiassistant.AiAssistantScreen`

- Si `modelStatus != Ready`: botón "Descargar modelo (530MB)" + barra de
  progreso (`LinearProgressIndicator` con la fracción de
  `Downloading.bytesDownloaded / totalBytes`) mientras está en curso.
- Si `modelStatus == Ready`: `OutlinedTextField` para el prompt + botón
  "Generar" (deshabilitado si vacío o `isGenerating`) + texto con la
  respuesta.
- Texto de error visible cuando `errorReason != null`.
- `@Preview` privada, envuelta en `ModuloOneTheme { }`.

### `feature.aiassistant.AiAssistantNavigation`

Mismo patrón que `SecureStorageNavigation`: `AiAssistantRoute` sin
parámetros, `aiAssistantScreen()`, `navigateToAiAssistant()`.

### Integración en `HomeScreen` / `ModuloOneNavHost`

- `HomeScreen` recibe `onOpenAiAssistant: () -> Unit`, tercer botón bajo
  "Almacenamiento seguro".
- Nuevos strings: `home_open_ai_assistant`, `ai_assistant_title`,
  `ai_assistant_download`, `ai_assistant_prompt_label`,
  `ai_assistant_generate`, `ai_assistant_error_download`,
  `ai_assistant_error_storage`, `ai_assistant_error_generation`.
- `ModuloOneNavHost` registra `aiAssistantScreen()`.

## Manejo de errores

- Espacio insuficiente se detecta **antes** de abrir el stream HTTP (evita
  descargar 500MB para fallar al final por falta de disco).
- 401/403 de Hugging Face se propagan como `DOWNLOAD_FAILED` genérico en la
  UI (no hay necesidad de exponerle al usuario final el detalle de
  autenticación), pero el `Worker` sí deja el código HTTP en el log/
  `outputData` para depurar en desarrollo.
- Cualquier archivo `.part` de un intento fallido se borra antes de
  reintentar — nunca se deja al `LlmInference` intentar cargar un archivo
  incompleto.
- Excepciones de `LlmInference` (`generateResponse`) quedan capturadas por
  `resultOf { }`, igual que en el resto del proyecto.

## Testing

- `test/.../core/testing/FakeLlmRepository.kt`: fake en memoria con forma de
  forzar cada estado (`NotDownloaded` → `Downloading` → `Ready` → error),
  para `AiAssistantViewModelTest`.
- `test/.../feature/aiassistant/AiAssistantViewModelTest.kt`: estado inicial
  según `isModelReady()`, progreso de descarga, error de descarga, generar
  con éxito, generar con error.
- `test/.../core/data/worker/LlmModelDownloadWorkerTest.kt`: usa
  `TestListenableWorkerBuilder` (ya en el catálogo vía
  `androidx-work-testing`) + `MockWebServer` (`okhttp-mockwebserver`, ya
  dependencia de test) para simular la descarga completa, un 401, y un
  corte de conexión a mitad de stream — sin tocar red real ni el modelo de
  verdad.
- No hay test instrumentado: `LlmInference` real requiere el `.task` de
  530MB en el dispositivo, que no es un fixture razonable para
  `connectedDebugAndroidTest`. La verificación en dispositivo real ya se
  hizo a mano durante el spike.

## Fuera de alcance

- Resume real de descargas interrumpidas (`Range` headers).
- Migrar la fuente del modelo a un storage propio para distribución pública
  (queda anotado como trabajo futuro si la app se publica).
- Gemma 4 / LiteRT-LM (evaluado y descartado por ahora, ver "Decisiones ya
  tomadas").
- Cancelar una descarga en curso desde la UI (solo se puede esperar a que
  termine o falle).
- Multi-turno / historial de conversación: cada `generateResponse(prompt)`
  es independiente, sin sesión ni contexto previo.
- Liberar el `LlmInference` cargado en memoria cuando no está en uso: al
  ser el repositorio `@Singleton`, una vez generada la primera respuesta el
  modelo (~1-2GB en RAM) queda cargado durante toda la vida del proceso. Si
  esto resulta un problema real de memoria en la práctica, la solución
  (cerrar el modelo tras un tiempo de inactividad y recrearlo bajo demanda)
  queda para una iteración futura.
