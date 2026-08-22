# Asistente IA on-device (Gemma 3 1B) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Reemplazar el spike desechable de Gemma 3 1B (adb push manual) por una
feature real (`feature.aiassistant`) que descarga el modelo `.task` desde la
app vía WorkManager y genera texto on-device con MediaPipe LLM Inference.

**Architecture:** `core.domain.repository.LlmRepository` (interfaz) →
`core.data.repository.MediaPipeLlmRepository` (impl) que encola
`core.data.worker.LlmModelDownloadWorker` (WorkManager/Hilt) para la descarga
y usa `com.google.mediapipe.tasks.genai.llminference.LlmInference` para
inferir. La descarga HTTP en sí vive en `core.data.network.ModelDownloader`,
una clase pura sin dependencias de Android/WorkManager — así es 100%
testeable en JVM sin Robolectric.

**Tech Stack:** Kotlin, Hilt (`androidx.hilt:hilt-work` para el Worker),
WorkManager, OkHttp (cliente dedicado sin logging/Chucker), MediaPipe
`tasks-genai` (ya en el catálogo), MockWebServer + `work-testing` para tests
(ambos ya son dependencias de test existentes).

**Spec:** `docs/superpowers/specs/2026-08-22-ai-assistant-gemma-design.md`

## Global Constraints

- minSdk se queda en 24 (MediaPipe LLM Inference no exige subirlo, a
  diferencia del spike descartado de ML Kit GenAI que sí lo requería).
- `Dispatchers.IO`/`Default`/`Main` solo se nombran en
  `core/common/di/DispatcherProvider.kt`; todo lo demás inyecta
  `DispatcherProvider`.
- Operaciones fallibles envueltas en `resultOf { }` / devuelven
  `com.template.moduloone.core.common.result.Result<T>` — nunca excepciones
  sin capturar hacia el ViewModel.
- Todo texto de UI vía `stringResource`, nunca literal en el `@Composable`.
- `@Preview` privada, nombrada `<Nombre>Preview`, envuelta en
  `ModuloOneTheme { }`.
- `@Immutable`/`@Stable` van en los `UiState` de ViewModel, no en
  `core.model`.
- Fakes de test son clases simples con `var` configurables (ver
  `FakeSecureStorageRepository`), no mocks de librería.
- `gradlew.bat :app:detekt` debe pasar antes de dar cualquier tarea por
  terminada.
- Ningún literal numérico "mágico" fuera de una `const val` nombrada
  (detekt `MagicNumber` con `ignoreConstantDeclaration` por defecto).

---

## Task 1: Quitar el spike y dejar la dependencia de MediaPipe como permanente

**Files:**
- Delete: `app/src/main/java/com/template/moduloone/feature/gemmaspike/` (carpeta completa)
- Modify: `app/src/main/java/com/template/moduloone/feature/home/HomeScreen.kt`
- Modify: `app/src/main/java/com/template/moduloone/feature/home/HomeNavigation.kt`
- Modify: `app/src/main/java/com/template/moduloone/navigation/ModuloOneNavHost.kt`
- Modify: `app/build.gradle.kts:186-188`
- Modify: `gradle/libs.versions.toml:56-58,167-168`
- Modify: `local.defaults.properties`

**Interfaces:**
- Produces: `HomeScreen(onCreateProduct, onOpenSecureStorage)` vuelve a su
  firma pre-spike (sin `onOpenGemmaSpike`) — Task 8 le añadirá
  `onOpenAiAssistant` de nuevo, ya con el nombre definitivo.

- [ ] **Step 1: Borrar la carpeta del spike**

```bash
rm -rf app/src/main/java/com/template/moduloone/feature/gemmaspike
```

- [ ] **Step 2: Revertir `HomeScreen.kt` a su firma sin el spike**

Reemplazar todo el archivo:

```kotlin
package com.template.moduloone.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.template.moduloone.R
import com.template.moduloone.core.designsystem.theme.ModuloOneTheme

/**
 * Pantalla de entrada. Existe sobre todo para dar un sitio al que salir desde el
 * formulario: sin ella no habria forma de comprobar que el borrador se recupera
 * al volver a entrar.
 */
@Composable
internal fun HomeScreen(
    onCreateProduct: () -> Unit,
    onOpenSecureStorage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.home_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        Button(onClick = onCreateProduct) {
            Text(text = stringResource(R.string.home_create_product))
        }
        Button(onClick = onOpenSecureStorage) {
            Text(text = stringResource(R.string.home_open_secure_storage))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenPreview() {
    ModuloOneTheme {
        HomeScreen(onCreateProduct = {}, onOpenSecureStorage = {})
    }
}
```

- [ ] **Step 3: Revertir `HomeNavigation.kt`**

Reemplazar todo el archivo:

```kotlin
package com.template.moduloone.feature.home

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

fun NavGraphBuilder.homeScreen(
    onCreateProduct: () -> Unit,
    onOpenSecureStorage: () -> Unit,
) {
    composable<HomeRoute> {
        HomeScreen(onCreateProduct = onCreateProduct, onOpenSecureStorage = onOpenSecureStorage)
    }
}
```

- [ ] **Step 4: Revertir `ModuloOneNavHost.kt`**

Reemplazar todo el archivo:

```kotlin
package com.template.moduloone.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import com.template.moduloone.feature.home.HomeRoute
import com.template.moduloone.feature.home.homeScreen
import com.template.moduloone.feature.productform.navigateToProductForm
import com.template.moduloone.feature.productform.productFormGraph
import com.template.moduloone.feature.securestorage.navigateToSecureStorage
import com.template.moduloone.feature.securestorage.secureStorageScreen

/**
 * Unico NavHost de la app. Cada feature aporta su extension de NavGraphBuilder
 * y se registra aqui.
 */
@Composable
fun ModuloOneNavHost(
    navController: NavHostController,
    onShowMessage: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = HomeRoute,
        modifier = modifier,
    ) {
        homeScreen(
            onCreateProduct = navController::navigateToProductForm,
            onOpenSecureStorage = navController::navigateToSecureStorage,
        )
        productFormGraph(
            navController = navController,
            // Salir del formulario descarta el grafo entero (y con el su
            // ViewModel), pero NO el borrador: eso es justo lo que permite
            // recuperarlo al volver a entrar.
            onFormFinished = {
                navController.popBackStack(route = HomeRoute, inclusive = false)
            },
            onShowMessage = onShowMessage,
        )
        secureStorageScreen()
    }
}
```

- [ ] **Step 5: Relabel el comentario de la dependencia de MediaPipe en `app/build.gradle.kts`**

Cambiar (línea ~186):

```kotlin
    // -------------- Spike: MediaPipe LLM Inference (Gemma) --------------------
    implementation(libs.mediapipe.tasks.genai)
```

por:

```kotlin
    // ---------------- MediaPipe LLM Inference (Gemma 3 1B) --------------------
    implementation(libs.mediapipe.tasks.genai)
```

- [ ] **Step 6: Relabel los comentarios en `gradle/libs.versions.toml`**

Cambiar (línea ~56):

```toml
# --- Spike: MediaPipe LLM Inference (Gemma) --------------------------------
mediapipeTasksGenai = "0.10.27"
```

por:

```toml
# --- MediaPipe LLM Inference (Gemma 3 1B) ----------------------------------
mediapipeTasksGenai = "0.10.27"
```

Y (línea ~167):

```toml
# ==================== SPIKE: MediaPipe LLM Inference (Gemma) =================
mediapipe-tasks-genai = { group = "com.google.mediapipe", name = "tasks-genai", version.ref = "mediapipeTasksGenai" }
```

por:

```toml
# ================== MediaPipe LLM Inference (Gemma 3 1B) =====================
mediapipe-tasks-genai = { group = "com.google.mediapipe", name = "tasks-genai", version.ref = "mediapipeTasksGenai" }
```

- [ ] **Step 7: Añadir el placeholder de `HF_TOKEN` en `local.defaults.properties`**

El archivo actual solo tiene `API_KEY=""`. Añadir debajo:

```properties
API_KEY=""
HF_TOKEN=""
```

Este es el archivo versionado (placeholder). El valor real va en
`secrets.properties` (gitignored) — **eso lo hace el usuario a mano**, no es
un paso automatizable: necesita generar un token de solo lectura en
`huggingface.co/settings/tokens` con acceso concedido a
`litert-community/Gemma3-1B-IT`, y añadir la línea
`HF_TOKEN="hf_..."` a `secrets.properties`. Sin ese paso, la app compila
pero la descarga del modelo devolverá 401 en tiempo de ejecución.

- [ ] **Step 8: Verificar que compila**

Run: `gradlew.bat :app:compileDebugKotlin`
Expected: `BUILD SUCCESSFUL`, sin referencias colgantes a `gemmaspike`.

- [ ] **Step 9: Commit**

```bash
git add -A
git commit -m "Remove Gemma spike scaffolding, promote MediaPipe dependency to permanent"
```

---

## Task 2: Capa de dominio — `LlmModelStatus` y `LlmRepository`

**Files:**
- Create: `app/src/main/java/com/template/moduloone/core/model/LlmModelStatus.kt`
- Create: `app/src/main/java/com/template/moduloone/core/domain/repository/LlmRepository.kt`

**Interfaces:**
- Produces: `LlmModelStatus` (sealed interface: `NotDownloaded`,
  `Downloading(bytesDownloaded: Long, totalBytes: Long)`, `Ready`),
  `LlmRepository` (interfaz: `suspend fun isModelReady(): Boolean`,
  `fun downloadModel(): Flow<Result<LlmModelStatus>>`,
  `suspend fun generateResponse(prompt: String): Result<String>`),
  `InsufficientStorageException`. Todo esto lo consumen las Tasks 4-7.

No hay ciclo de test aquí: son declaraciones puras sin lógica propia, igual
que `SecureStorageRepository` o `DarkThemeConfig` no tienen test dedicado.

- [ ] **Step 1: Crear `core/model/LlmModelStatus.kt`**

```kotlin
package com.template.moduloone.core.model

sealed interface LlmModelStatus {
    data object NotDownloaded : LlmModelStatus
    data class Downloading(val bytesDownloaded: Long, val totalBytes: Long) : LlmModelStatus
    data object Ready : LlmModelStatus
}
```

- [ ] **Step 2: Crear `core/domain/repository/LlmRepository.kt`**

```kotlin
package com.template.moduloone.core.domain.repository

import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.model.LlmModelStatus
import kotlinx.coroutines.flow.Flow

/**
 * Contrato de generacion de texto on-device con un LLM local.
 *
 * Vive en `core.domain` y no sabe nada de MediaPipe, WorkManager ni de donde
 * sale el archivo del modelo: la implementacion real esta en `core.data` y
 * se enlaza por Hilt.
 */
interface LlmRepository {

    suspend fun isModelReady(): Boolean

    fun downloadModel(): Flow<Result<LlmModelStatus>>

    suspend fun generateResponse(prompt: String): Result<String>
}

/** Espacio insuficiente en disco para descargar el modelo. */
class InsufficientStorageException :
    Exception("No hay espacio suficiente para descargar el modelo")
```

- [ ] **Step 3: Verificar que compila**

Run: `gradlew.bat :app:compileDebugKotlin`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 4: Commit**

```bash
git add app/src/main/java/com/template/moduloone/core/model/LlmModelStatus.kt \
        app/src/main/java/com/template/moduloone/core/domain/repository/LlmRepository.kt
git commit -m "Add LlmModelStatus and LlmRepository domain contract"
```

---

## Task 3: `LlmModule` — cliente HTTP dedicado y `WorkManager` inyectable

**Files:**
- Create: `app/src/main/java/com/template/moduloone/core/data/di/LlmModule.kt`

**Interfaces:**
- Consumes: nada de tasks anteriores.
- Produces: anotación `@LlmDownloadClient` (qualifier), un `OkHttpClient`
  calificado con ella, y un `WorkManager` sin calificar — Task 4 consume
  `@LlmDownloadClient OkHttpClient`; Task 6 consume `WorkManager`.

Módulo de DI puro: sin test dedicado, igual que `NetworkModule` o
`DataStoreModule` no tienen test propio.

- [ ] **Step 1: Crear `core/data/di/LlmModule.kt`**

```kotlin
package com.template.moduloone.core.data.di

import android.content.Context
import androidx.work.WorkManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.time.Duration
import javax.inject.Qualifier
import javax.inject.Singleton

/**
 * Cliente HTTP separado del de [NetworkModule]: ese lleva logging BODY +
 * Chucker, pensados para inspeccionar JSON, no un stream binario de
 * cientos de MB.
 */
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
        .callTimeout(Duration.ofMinutes(DOWNLOAD_TIMEOUT_MINUTES))
        .build()

    @Provides
    @Singleton
    fun providesWorkManager(@ApplicationContext context: Context): WorkManager =
        WorkManager.getInstance(context)

    private const val DOWNLOAD_TIMEOUT_MINUTES = 10L
}
```

- [ ] **Step 2: Verificar que compila**

Run: `gradlew.bat :app:compileDebugKotlin`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 3: Commit**

```bash
git add app/src/main/java/com/template/moduloone/core/data/di/LlmModule.kt
git commit -m "Add LlmModule with a dedicated download OkHttpClient and WorkManager binding"
```

---

## Task 4: `ModelDownloader` — descarga en streaming, con TDD completo

**Files:**
- Create: `app/src/main/java/com/template/moduloone/core/data/network/ModelDownloader.kt`
- Test: `app/src/test/java/com/template/moduloone/core/data/network/ModelDownloaderTest.kt`

**Interfaces:**
- Consumes: `@LlmDownloadClient OkHttpClient` (Task 3), `DispatcherProvider`
  (ya existente), `com.template.moduloone.core.common.result.Result` /
  `resultOf` (ya existentes).
- Produces: `class ModelDownloader(client: OkHttpClient, dispatcherProvider: DispatcherProvider)`
  con `suspend fun download(url: String, authToken: String, destination: File, onProgress: suspend (bytesDownloaded: Long, totalBytes: Long) -> Unit): Result<Unit>`
  — Task 5 (el Worker) es el único consumidor.

Esta es la pieza con lógica real (streaming, buffer, throttling de
progreso, manejo de HTTP no exitoso y cortes de conexión), así que lleva
TDD completo con `MockWebServer` — sin tocar Android/WorkManager, 100% JVM.

- [ ] **Step 1: Escribir el test que falla**

Crear `app/src/test/java/com/template/moduloone/core/data/network/ModelDownloaderTest.kt`:

```kotlin
package com.template.moduloone.core.data.network

import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.testing.TestDispatcherProvider
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ModelDownloaderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var downloader: ModelDownloader

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        downloader = ModelDownloader(
            client = OkHttpClient(),
            dispatcherProvider = TestDispatcherProvider(StandardTestDispatcher()),
        )
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `descarga completa escribe el archivo y reporta progreso`() = runTest {
        val content = "x".repeat(THREE_MB)
        server.enqueue(MockResponse().setBody(content))
        val destination = File(tempFolder.root, "modelo.task")
        val progressUpdates = mutableListOf<Pair<Long, Long>>()

        val result = downloader.download(
            url = server.url("/modelo.task").toString(),
            authToken = "token-de-prueba",
            destination = destination,
            onProgress = { downloaded, total -> progressUpdates.add(downloaded to total) },
        )

        assertTrue(result is Result.Success)
        assertEquals(content.length.toLong(), destination.length())
        assertTrue(progressUpdates.isNotEmpty())
        assertEquals(content.length.toLong(), progressUpdates.last().first)
    }

    @Test
    fun `envia el token como header Authorization Bearer`() = runTest {
        server.enqueue(MockResponse().setBody("contenido"))
        val destination = File(tempFolder.root, "modelo.task")

        downloader.download(
            url = server.url("/modelo.task").toString(),
            authToken = "mi-token",
            destination = destination,
            onProgress = { _, _ -> },
        )

        val recordedRequest = server.takeRequest()
        assertEquals("Bearer mi-token", recordedRequest.getHeader("Authorization"))
    }

    @Test
    fun `HTTP 401 devuelve Result Error`() = runTest {
        server.enqueue(MockResponse().setResponseCode(HTTP_UNAUTHORIZED))
        val destination = File(tempFolder.root, "modelo.task")

        val result = downloader.download(
            url = server.url("/modelo.task").toString(),
            authToken = "token-invalido",
            destination = destination,
            onProgress = { _, _ -> },
        )

        assertTrue(result is Result.Error)
    }

    @Test
    fun `corte de conexion a mitad de la descarga devuelve Result Error`() = runTest {
        server.enqueue(
            MockResponse()
                .setBody("x".repeat(THREE_MB))
                .setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY),
        )
        val destination = File(tempFolder.root, "modelo.task")

        val result = downloader.download(
            url = server.url("/modelo.task").toString(),
            authToken = "token",
            destination = destination,
            onProgress = { _, _ -> },
        )

        assertFalse(result is Result.Success)
    }

    private companion object {
        const val THREE_MB = 3 * 1024 * 1024
        const val HTTP_UNAUTHORIZED = 401
    }
}
```

- [ ] **Step 2: Ejecutar el test y comprobar que falla**

Run: `gradlew.bat :app:testDebugUnitTest --tests "com.template.moduloone.core.data.network.ModelDownloaderTest"`
Expected: FAIL — `ModelDownloader` no existe todavía (error de compilación).

- [ ] **Step 3: Implementar `ModelDownloader`**

Crear `app/src/main/java/com/template/moduloone/core/data/network/ModelDownloader.kt`:

```kotlin
package com.template.moduloone.core.data.network

import com.template.moduloone.core.common.di.DispatcherProvider
import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.common.result.resultOf
import com.template.moduloone.core.data.di.LlmDownloadClient
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject

/**
 * Descarga en streaming un archivo remoto a [destination], reportando
 * progreso via [onProgress] cada [PROGRESS_REPORT_THRESHOLD_BYTES] para no
 * inundar al llamador (que en producción es un `Worker` escribiendo a la
 * base de datos interna de WorkManager en cada llamada).
 *
 * Sin dependencias de Android/WorkManager a propósito: así se testea con
 * `MockWebServer` en JVM puro, sin Robolectric.
 */
class ModelDownloader @Inject constructor(
    @LlmDownloadClient private val client: OkHttpClient,
    private val dispatcherProvider: DispatcherProvider,
) {

    suspend fun download(
        url: String,
        authToken: String,
        destination: File,
        onProgress: suspend (bytesDownloaded: Long, totalBytes: Long) -> Unit,
    ): Result<Unit> = withContext(dispatcherProvider.io) {
        resultOf {
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $authToken")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Descarga fallo: HTTP ${response.code}")
                }
                val body = response.body ?: error("Respuesta sin cuerpo")
                val totalBytes = body.contentLength()
                var downloadedBytes = 0L
                var bytesSinceLastReport = 0L

                body.byteStream().use { input ->
                    FileOutputStream(destination).use { output ->
                        val buffer = ByteArray(BUFFER_SIZE_BYTES)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloadedBytes += read
                            bytesSinceLastReport += read
                            if (bytesSinceLastReport >= PROGRESS_REPORT_THRESHOLD_BYTES) {
                                onProgress(downloadedBytes, totalBytes)
                                bytesSinceLastReport = 0L
                            }
                        }
                    }
                }
                onProgress(downloadedBytes, totalBytes)
            }
        }
    }

    private companion object {
        const val BUFFER_SIZE_BYTES = 64 * 1024
        const val PROGRESS_REPORT_THRESHOLD_BYTES = 2L * 1024 * 1024
    }
}
```

- [ ] **Step 4: Ejecutar el test y comprobar que pasa**

Run: `gradlew.bat :app:testDebugUnitTest --tests "com.template.moduloone.core.data.network.ModelDownloaderTest"`
Expected: 4 tests, `BUILD SUCCESSFUL`.

- [ ] **Step 5: Commit**

```bash
git add app/src/main/java/com/template/moduloone/core/data/network/ModelDownloader.kt \
        app/src/test/java/com/template/moduloone/core/data/network/ModelDownloaderTest.kt
git commit -m "Add ModelDownloader with streaming download and TDD coverage"
```

---

## Task 5: `LlmModelDownloadWorker` — primer Worker del proyecto

**Files:**
- Create: `app/src/main/java/com/template/moduloone/core/data/worker/LlmModelDownloadWorker.kt`
- Test: `app/src/test/java/com/template/moduloone/core/data/worker/LlmModelDownloadWorkerTest.kt`

**Interfaces:**
- Consumes: `ModelDownloader` (Task 4).
- Produces: `LlmModelDownloadWorker` con companion `UNIQUE_WORK_NAME`,
  `MODELS_DIR_NAME`, `MODEL_FILE_NAME`, `KEY_BYTES_DOWNLOADED`,
  `KEY_TOTAL_BYTES`, `KEY_ERROR_REASON`, `ERROR_INSUFFICIENT_STORAGE`,
  `ERROR_DOWNLOAD_FAILED`, y la función pura
  `hasEnoughSpace(usableBytes: Long, requiredBytes: Long): Boolean` — Task 6
  (el repositorio) consume todas estas constantes para construir la ruta
  del archivo y mapear `WorkInfo`.

El Worker en sí es una envoltura fina (delega toda la lógica real a
`ModelDownloader`, ya cubierto por TDD en la Task 4): no hace falta
`TestListenableWorkerBuilder` ni un `Context` real. Lo único con lógica
propia es `hasEnoughSpace`, una función pura — eso es lo que se testea aquí.

- [ ] **Step 1: Escribir el test que falla**

Crear `app/src/test/java/com/template/moduloone/core/data/worker/LlmModelDownloadWorkerTest.kt`:

```kotlin
package com.template.moduloone.core.data.worker

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LlmModelDownloadWorkerTest {

    @Test
    fun `hay espacio si lo usable alcanza lo requerido`() {
        assertTrue(LlmModelDownloadWorker.hasEnoughSpace(usableBytes = 700L, requiredBytes = 600L))
    }

    @Test
    fun `hay espacio si lo usable es exactamente lo requerido`() {
        assertTrue(LlmModelDownloadWorker.hasEnoughSpace(usableBytes = 600L, requiredBytes = 600L))
    }

    @Test
    fun `no hay espacio si lo usable es menor a lo requerido`() {
        assertFalse(LlmModelDownloadWorker.hasEnoughSpace(usableBytes = 500L, requiredBytes = 600L))
    }
}
```

- [ ] **Step 2: Ejecutar el test y comprobar que falla**

Run: `gradlew.bat :app:testDebugUnitTest --tests "com.template.moduloone.core.data.worker.LlmModelDownloadWorkerTest"`
Expected: FAIL — `LlmModelDownloadWorker` no existe todavía.

- [ ] **Step 3: Implementar `LlmModelDownloadWorker`**

Crear `app/src/main/java/com/template/moduloone/core/data/worker/LlmModelDownloadWorker.kt`:

```kotlin
package com.template.moduloone.core.data.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.template.moduloone.BuildConfig
import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.data.network.ModelDownloader
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.File
import androidx.work.ListenableWorker.Result as WorkerResult

/**
 * Descarga el `.task` de Gemma 3 1B a `filesDir/models/`. Toda la lógica de
 * streaming vive en [ModelDownloader] (testeada aparte); este Worker solo
 * valida espacio en disco, arma las rutas y traduce el resultado a
 * [WorkerResult] con el motivo de fallo en `outputData` cuando aplica.
 */
@HiltWorker
class LlmModelDownloadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val modelDownloader: ModelDownloader,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): WorkerResult {
        if (!hasEnoughSpace(applicationContext.filesDir.usableSpace, MODEL_SIZE_BYTES_ESTIMATE)) {
            return WorkerResult.failure(workDataOf(KEY_ERROR_REASON to ERROR_INSUFFICIENT_STORAGE))
        }

        val modelsDir = File(applicationContext.filesDir, MODELS_DIR_NAME).apply { mkdirs() }
        val partFile = File(modelsDir, "$MODEL_FILE_NAME.part")
        val finalFile = File(modelsDir, MODEL_FILE_NAME)

        val downloadResult = modelDownloader.download(
            url = MODEL_URL,
            authToken = BuildConfig.HF_TOKEN,
            destination = partFile,
        ) { bytesDownloaded, totalBytes ->
            setProgress(
                workDataOf(
                    KEY_BYTES_DOWNLOADED to bytesDownloaded,
                    KEY_TOTAL_BYTES to totalBytes,
                ),
            )
        }

        return when (downloadResult) {
            is Result.Success -> {
                partFile.renameTo(finalFile)
                WorkerResult.success()
            }

            is Result.Error -> {
                partFile.delete()
                WorkerResult.failure(workDataOf(KEY_ERROR_REASON to ERROR_DOWNLOAD_FAILED))
            }

            Result.Loading -> WorkerResult.failure(workDataOf(KEY_ERROR_REASON to ERROR_DOWNLOAD_FAILED))
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "llm_model_download"
        const val MODELS_DIR_NAME = "models"
        const val MODEL_FILE_NAME = "gemma3-1b-it-int4.task"
        const val MODEL_URL =
            "https://huggingface.co/litert-community/Gemma3-1B-IT/resolve/main/$MODEL_FILE_NAME"
        const val KEY_BYTES_DOWNLOADED = "bytes_downloaded"
        const val KEY_TOTAL_BYTES = "total_bytes"
        const val KEY_ERROR_REASON = "error_reason"
        const val ERROR_INSUFFICIENT_STORAGE = "INSUFFICIENT_STORAGE"
        const val ERROR_DOWNLOAD_FAILED = "DOWNLOAD_FAILED"

        // ~600MB: margen sobre los ~530MB reales del .task para dejar sitio
        // al archivo .part temporal mientras ambos coexisten brevemente.
        private const val MODEL_SIZE_BYTES_ESTIMATE = 600L * 1024 * 1024

        fun hasEnoughSpace(usableBytes: Long, requiredBytes: Long): Boolean =
            usableBytes >= requiredBytes
    }
}
```

- [ ] **Step 4: Ejecutar el test y comprobar que pasa**

Run: `gradlew.bat :app:testDebugUnitTest --tests "com.template.moduloone.core.data.worker.LlmModelDownloadWorkerTest"`
Expected: 3 tests, `BUILD SUCCESSFUL`.

- [ ] **Step 5: Verificar que el codegen de Hilt para el Worker funciona**

Run: `gradlew.bat :app:kspDebugKotlin`
Expected: `BUILD SUCCESSFUL` (confirma que `@HiltWorker`/`@AssistedInject` generan código sin error).

- [ ] **Step 6: Commit**

```bash
git add app/src/main/java/com/template/moduloone/core/data/worker/LlmModelDownloadWorker.kt \
        app/src/test/java/com/template/moduloone/core/data/worker/LlmModelDownloadWorkerTest.kt
git commit -m "Add LlmModelDownloadWorker, the project's first HiltWorker"
```

---

## Task 6: `MediaPipeLlmRepository` — mapeo de `WorkInfo` con TDD + DI binding

**Files:**
- Create: `app/src/main/java/com/template/moduloone/core/data/repository/MediaPipeLlmRepository.kt`
- Test: `app/src/test/java/com/template/moduloone/core/data/repository/MediaPipeLlmRepositoryTest.kt`
- Modify: `app/src/main/java/com/template/moduloone/core/data/di/DataModule.kt`

**Interfaces:**
- Consumes: `LlmRepository` (Task 2), `LlmModelDownloadWorker` constantes
  (Task 5), `WorkManager` (Task 3), `DispatcherProvider` (existente).
- Produces: `MediaPipeLlmRepository` (impl de `LlmRepository`) y la función
  `internal fun List<WorkInfo>.toLlmModelStatusResult(): Result<LlmModelStatus>`
  — Task 7 (ViewModel) consume `LlmRepository` vía el `@Binds` añadido aquí,
  nunca la clase concreta directamente.

Solo se testea `toLlmModelStatusResult()`: es la única lógica no trivial
del archivo (branching sobre `WorkInfo.State`) y es 100% pura — se
construye `WorkInfo` a mano, sin WorkManager real ni Context.
`isModelReady()`/`downloadModel()`/`generateResponse()` dependen de
`Context`/`WorkManager`/`LlmInference` reales y no se testean a este nivel
(igual que `KeystoreSecretCipher` no tiene test unitario, solo
instrumentado — y aquí ni eso, porque instrumentarlo exigiría el .task de
530MB en el dispositivo de test, ver spec "Testing").

- [ ] **Step 1: Escribir el test que falla**

Crear `app/src/test/java/com/template/moduloone/core/data/repository/MediaPipeLlmRepositoryTest.kt`:

```kotlin
package com.template.moduloone.core.data.repository

import androidx.work.Data
import androidx.work.WorkInfo
import androidx.work.workDataOf
import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.data.worker.LlmModelDownloadWorker
import com.template.moduloone.core.domain.repository.InsufficientStorageException
import com.template.moduloone.core.model.LlmModelStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class MediaPipeLlmRepositoryTest {

    @Test
    fun `lista vacia mapea a NotDownloaded`() {
        val result = emptyList<WorkInfo>().toLlmModelStatusResult()

        assertEquals(Result.Success(LlmModelStatus.NotDownloaded), result)
    }

    @Test
    fun `RUNNING con progreso mapea a Downloading`() {
        val progress = workDataOf(
            LlmModelDownloadWorker.KEY_BYTES_DOWNLOADED to 1000L,
            LlmModelDownloadWorker.KEY_TOTAL_BYTES to 5000L,
        )
        val workInfo = WorkInfo(UUID.randomUUID(), WorkInfo.State.RUNNING, emptySet(), Data.EMPTY, progress, 0)

        val result = listOf(workInfo).toLlmModelStatusResult()

        assertEquals(Result.Success(LlmModelStatus.Downloading(1000L, 5000L)), result)
    }

    @Test
    fun `SUCCEEDED mapea a Ready`() {
        val workInfo =
            WorkInfo(UUID.randomUUID(), WorkInfo.State.SUCCEEDED, emptySet(), Data.EMPTY, Data.EMPTY, 0)

        val result = listOf(workInfo).toLlmModelStatusResult()

        assertEquals(Result.Success(LlmModelStatus.Ready), result)
    }

    @Test
    fun `FAILED por espacio insuficiente mapea a InsufficientStorageException`() {
        val output = workDataOf(
            LlmModelDownloadWorker.KEY_ERROR_REASON to LlmModelDownloadWorker.ERROR_INSUFFICIENT_STORAGE,
        )
        val workInfo = WorkInfo(UUID.randomUUID(), WorkInfo.State.FAILED, emptySet(), output, Data.EMPTY, 0)

        val result = listOf(workInfo).toLlmModelStatusResult()

        assertTrue(result is Result.Error)
        assertTrue((result as Result.Error).exception is InsufficientStorageException)
    }

    @Test
    fun `FAILED generico mapea a un error que no es de espacio`() {
        val workInfo =
            WorkInfo(UUID.randomUUID(), WorkInfo.State.FAILED, emptySet(), Data.EMPTY, Data.EMPTY, 0)

        val result = listOf(workInfo).toLlmModelStatusResult()

        assertTrue(result is Result.Error)
        assertTrue((result as Result.Error).exception !is InsufficientStorageException)
    }
}
```

- [ ] **Step 2: Ejecutar el test y comprobar que falla**

Run: `gradlew.bat :app:testDebugUnitTest --tests "com.template.moduloone.core.data.repository.MediaPipeLlmRepositoryTest"`
Expected: FAIL — `MediaPipeLlmRepository.kt` (y por tanto
`toLlmModelStatusResult`) no existe todavía.

- [ ] **Step 3: Implementar `MediaPipeLlmRepository`**

Crear `app/src/main/java/com/template/moduloone/core/data/repository/MediaPipeLlmRepository.kt`:

```kotlin
package com.template.moduloone.core.data.repository

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.template.moduloone.core.common.di.DispatcherProvider
import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.common.result.resultOf
import com.template.moduloone.core.data.worker.LlmModelDownloadWorker
import com.template.moduloone.core.domain.repository.InsufficientStorageException
import com.template.moduloone.core.domain.repository.LlmRepository
import com.template.moduloone.core.model.LlmModelStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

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
 * Un HF_TOKEN personal embebido en BuildConfig es extraible de cualquier
 * APK: aceptable para desarrollo/uso propio, no para distribucion publica
 * (ver docs/superpowers/specs/2026-08-22-ai-assistant-gemma-design.md).
 *
 * Alternativa evaluada y descartada por ahora: Gemma 4 via LiteRT-LM
 * (com.google.ai.edge.litertlm) - modelo mas capaz y licencia Apache 2.0,
 * pero runtime mas nuevo con tooling Android todavia incompleto.
 */
class MediaPipeLlmRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val workManager: WorkManager,
    private val dispatcherProvider: DispatcherProvider,
) : LlmRepository {

    private var llmInference: LlmInference? = null

    private val modelFile: File
        get() = File(
            File(context.filesDir, LlmModelDownloadWorker.MODELS_DIR_NAME),
            LlmModelDownloadWorker.MODEL_FILE_NAME,
        )

    override suspend fun isModelReady(): Boolean = withContext(dispatcherProvider.io) {
        modelFile.exists()
    }

    override fun downloadModel(): Flow<Result<LlmModelStatus>> {
        val request = OneTimeWorkRequestBuilder<LlmModelDownloadWorker>().build()
        workManager.enqueueUniqueWork(
            LlmModelDownloadWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request,
        )
        return workManager.getWorkInfosForUniqueWorkFlow(LlmModelDownloadWorker.UNIQUE_WORK_NAME)
            .map { it.toLlmModelStatusResult() }
    }

    override suspend fun generateResponse(prompt: String): Result<String> =
        withContext(dispatcherProvider.io) {
            resultOf {
                val inference = llmInference ?: createLlmInference().also { llmInference = it }
                inference.generateResponse(prompt)
            }
        }

    private fun createLlmInference(): LlmInference {
        val options = LlmInference.LlmInferenceOptions.builder()
            .setModelPath(modelFile.absolutePath)
            .setMaxTokens(MAX_TOKENS)
            .build()
        return LlmInference.createFromOptions(context, options)
    }

    private companion object {
        const val MAX_TOKENS = 512
    }
}

internal fun List<WorkInfo>.toLlmModelStatusResult(): Result<LlmModelStatus> {
    val workInfo = firstOrNull() ?: return Result.Success(LlmModelStatus.NotDownloaded)
    return when (workInfo.state) {
        WorkInfo.State.SUCCEEDED -> Result.Success(LlmModelStatus.Ready)

        WorkInfo.State.FAILED -> {
            val reason = workInfo.outputData.getString(LlmModelDownloadWorker.KEY_ERROR_REASON)
            val exception = if (reason == LlmModelDownloadWorker.ERROR_INSUFFICIENT_STORAGE) {
                InsufficientStorageException()
            } else {
                IllegalStateException("La descarga del modelo fallo")
            }
            Result.Error(exception)
        }

        WorkInfo.State.RUNNING -> Result.Success(
            LlmModelStatus.Downloading(
                bytesDownloaded = workInfo.progress.getLong(LlmModelDownloadWorker.KEY_BYTES_DOWNLOADED, 0L),
                totalBytes = workInfo.progress.getLong(LlmModelDownloadWorker.KEY_TOTAL_BYTES, 0L),
            ),
        )

        else -> Result.Success(LlmModelStatus.Downloading(bytesDownloaded = 0L, totalBytes = 0L))
    }
}
```

- [ ] **Step 4: Ejecutar el test y comprobar que pasa**

Run: `gradlew.bat :app:testDebugUnitTest --tests "com.template.moduloone.core.data.repository.MediaPipeLlmRepositoryTest"`
Expected: 5 tests, `BUILD SUCCESSFUL`.

- [ ] **Step 5: Añadir el `@Binds` en `DataModule.kt`**

Reemplazar todo el archivo `app/src/main/java/com/template/moduloone/core/data/di/DataModule.kt`:

```kotlin
package com.template.moduloone.core.data.di

import com.template.moduloone.core.data.crypto.KeystoreSecretCipher
import com.template.moduloone.core.data.crypto.SecretCipher
import com.template.moduloone.core.data.repository.EncryptedSecureStorageRepository
import com.template.moduloone.core.data.repository.FakeProductRepository
import com.template.moduloone.core.data.repository.MediaPipeLlmRepository
import com.template.moduloone.core.data.repository.ProtoProductDraftRepository
import com.template.moduloone.core.data.repository.ProtoUserDataRepository
import com.template.moduloone.core.domain.repository.LlmRepository
import com.template.moduloone.core.domain.repository.ProductDraftRepository
import com.template.moduloone.core.domain.repository.ProductRepository
import com.template.moduloone.core.domain.repository.SecureStorageRepository
import com.template.moduloone.core.domain.repository.UserDataRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Enlaza las interfaces de `core.domain` con sus implementaciones de `core.data`.
 *
 * Las features solo ven la interfaz; este modulo es el unico sitio donde se
 * decide que implementacion la satisface.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {

    @Binds
    @Singleton
    abstract fun bindsUserDataRepository(impl: ProtoUserDataRepository): UserDataRepository

    @Binds
    @Singleton
    abstract fun bindsProductDraftRepository(
        impl: ProtoProductDraftRepository,
    ): ProductDraftRepository

    // PENDIENTE DE BACKEND: el endpoint de productos no existe todavia. Cuando
    // este disponible, cambiar FakeProductRepository por NetworkProductRepository
    // (ya escrito y testeado) y borrar el fake. Este binding es el unico punto a
    // tocar; no hay ninguna otra referencia al fake en el proyecto.
    @Binds
    @Singleton
    abstract fun bindsProductRepository(impl: FakeProductRepository): ProductRepository

    @Binds
    @Singleton
    abstract fun bindsSecretCipher(impl: KeystoreSecretCipher): SecretCipher

    @Binds
    @Singleton
    abstract fun bindsSecureStorageRepository(
        impl: EncryptedSecureStorageRepository,
    ): SecureStorageRepository

    @Binds
    @Singleton
    abstract fun bindsLlmRepository(impl: MediaPipeLlmRepository): LlmRepository
}
```

- [ ] **Step 6: Verificar que el grafo de Hilt resuelve**

Run: `gradlew.bat :app:kspDebugKotlin`
Expected: `BUILD SUCCESSFUL` (sin `Cannot be provided` para `LlmRepository`).

- [ ] **Step 7: Commit**

```bash
git add app/src/main/java/com/template/moduloone/core/data/repository/MediaPipeLlmRepository.kt \
        app/src/test/java/com/template/moduloone/core/data/repository/MediaPipeLlmRepositoryTest.kt \
        app/src/main/java/com/template/moduloone/core/data/di/DataModule.kt
git commit -m "Add MediaPipeLlmRepository with WorkInfo-to-status mapping and Hilt binding"
```

---

## Task 7: `AiAssistantViewModel` con TDD (fake de repositorio)

**Files:**
- Create: `app/src/test/java/com/template/moduloone/core/testing/FakeLlmRepository.kt`
- Create: `app/src/main/java/com/template/moduloone/feature/aiassistant/AiAssistantUiState.kt`
- Create: `app/src/main/java/com/template/moduloone/feature/aiassistant/AiAssistantViewModel.kt`
- Test: `app/src/test/java/com/template/moduloone/feature/aiassistant/AiAssistantViewModelTest.kt`

**Interfaces:**
- Consumes: `LlmRepository` (Task 2), `InsufficientStorageException` (Task
  2), `LlmModelStatus` (Task 2).
- Produces: `AiAssistantUiState(modelStatus, prompt, isGenerating, response, errorReason)`,
  `AiAssistantErrorReason` (enum: `DOWNLOAD_FAILED`, `INSUFFICIENT_STORAGE`,
  `GENERATION_FAILED`), `AiAssistantViewModel` con
  `uiState: StateFlow<AiAssistantUiState>`,
  `onDownloadClick()`, `onPromptChange(String)`, `onGenerateClick()` — Task
  8 (la pantalla) consume todo esto tal cual.

- [ ] **Step 1: Crear el fake de repositorio (infraestructura de test, no producción)**

Crear `app/src/test/java/com/template/moduloone/core/testing/FakeLlmRepository.kt`:

```kotlin
package com.template.moduloone.core.testing

import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.domain.repository.LlmRepository
import com.template.moduloone.core.model.LlmModelStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow

/**
 * Repositorio LLM programable: se le fijan de antemano si el modelo esta
 * listo, la secuencia de emisiones de la descarga, y el resultado de
 * generar texto — sin tocar WorkManager ni MediaPipe.
 */
class FakeLlmRepository(
    var isModelReadyValue: Boolean = false,
) : LlmRepository {

    var downloadEmissions: List<Result<LlmModelStatus>> = emptyList()
    var generateResult: Result<String> = Result.Success("respuesta-fake")

    var lastPrompt: String? = null
        private set

    override suspend fun isModelReady(): Boolean = isModelReadyValue

    override fun downloadModel(): Flow<Result<LlmModelStatus>> = downloadEmissions.asFlow()

    override suspend fun generateResponse(prompt: String): Result<String> {
        lastPrompt = prompt
        return generateResult
    }
}
```

- [ ] **Step 2: Escribir el test del ViewModel que falla**

Crear `app/src/test/java/com/template/moduloone/feature/aiassistant/AiAssistantViewModelTest.kt`:

```kotlin
package com.template.moduloone.feature.aiassistant

import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.domain.repository.InsufficientStorageException
import com.template.moduloone.core.model.LlmModelStatus
import com.template.moduloone.core.testing.FakeLlmRepository
import com.template.moduloone.core.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AiAssistantViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    private fun viewModel(repository: FakeLlmRepository = FakeLlmRepository()) =
        AiAssistantViewModel(repository)

    @Test
    fun `arranca en NotDownloaded si el repositorio dice que el modelo no esta listo`() = runTest {
        val target = viewModel(FakeLlmRepository(isModelReadyValue = false))
        advanceUntilIdle()

        assertEquals(LlmModelStatus.NotDownloaded, target.uiState.value.modelStatus)
    }

    @Test
    fun `arranca en Ready si el repositorio dice que el modelo ya esta listo`() = runTest {
        val target = viewModel(FakeLlmRepository(isModelReadyValue = true))
        advanceUntilIdle()

        assertEquals(LlmModelStatus.Ready, target.uiState.value.modelStatus)
    }

    @Test
    fun `onDownloadClick refleja el progreso emitido por el repositorio`() = runTest {
        val repository = FakeLlmRepository().apply {
            downloadEmissions = listOf(
                Result.Success(LlmModelStatus.Downloading(100L, 1000L)),
                Result.Success(LlmModelStatus.Downloading(500L, 1000L)),
                Result.Success(LlmModelStatus.Ready),
            )
        }
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onDownloadClick()
        advanceUntilIdle()

        assertEquals(LlmModelStatus.Ready, target.uiState.value.modelStatus)
        assertNull(target.uiState.value.errorReason)
    }

    @Test
    fun `onDownloadClick con error de espacio marca INSUFFICIENT_STORAGE`() = runTest {
        val repository = FakeLlmRepository().apply {
            downloadEmissions = listOf(Result.Error(InsufficientStorageException()))
        }
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onDownloadClick()
        advanceUntilIdle()

        assertEquals(AiAssistantErrorReason.INSUFFICIENT_STORAGE, target.uiState.value.errorReason)
    }

    @Test
    fun `onDownloadClick con error generico marca DOWNLOAD_FAILED`() = runTest {
        val repository = FakeLlmRepository().apply {
            downloadEmissions = listOf(Result.Error(IllegalStateException("boom")))
        }
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onDownloadClick()
        advanceUntilIdle()

        assertEquals(AiAssistantErrorReason.DOWNLOAD_FAILED, target.uiState.value.errorReason)
    }

    @Test
    fun `onGenerateClick con modelo no listo no hace nada`() = runTest {
        val repository = FakeLlmRepository(isModelReadyValue = false)
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onPromptChange("hola")
        target.onGenerateClick()
        advanceUntilIdle()

        assertNull(repository.lastPrompt)
        assertFalse(target.uiState.value.isGenerating)
    }

    @Test
    fun `onGenerateClick con exito guarda la respuesta`() = runTest {
        val repository = FakeLlmRepository(isModelReadyValue = true).apply {
            generateResult = Result.Success("una respuesta")
        }
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onPromptChange("hola")
        target.onGenerateClick()
        advanceUntilIdle()

        assertEquals("hola", repository.lastPrompt)
        assertEquals("una respuesta", target.uiState.value.response)
        assertFalse(target.uiState.value.isGenerating)
    }

    @Test
    fun `onGenerateClick con error marca GENERATION_FAILED`() = runTest {
        val repository = FakeLlmRepository(isModelReadyValue = true).apply {
            generateResult = Result.Error(IllegalStateException("boom"))
        }
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onPromptChange("hola")
        target.onGenerateClick()
        advanceUntilIdle()

        assertEquals(AiAssistantErrorReason.GENERATION_FAILED, target.uiState.value.errorReason)
        assertFalse(target.uiState.value.isGenerating)
    }

    @Test
    fun `onPromptChange en blanco no dispara generacion`() = runTest {
        val repository = FakeLlmRepository(isModelReadyValue = true)
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onPromptChange("   ")
        target.onGenerateClick()
        advanceUntilIdle()

        assertNull(repository.lastPrompt)
        assertTrue(target.uiState.value.response == null)
    }
}
```

- [ ] **Step 3: Ejecutar el test y comprobar que falla**

Run: `gradlew.bat :app:testDebugUnitTest --tests "com.template.moduloone.feature.aiassistant.AiAssistantViewModelTest"`
Expected: FAIL — `AiAssistantUiState`/`AiAssistantViewModel`/`AiAssistantErrorReason` no existen.

- [ ] **Step 4: Crear `AiAssistantUiState.kt`**

```kotlin
package com.template.moduloone.feature.aiassistant

import androidx.compose.runtime.Immutable
import com.template.moduloone.core.model.LlmModelStatus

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

- [ ] **Step 5: Crear `AiAssistantViewModel.kt`**

```kotlin
package com.template.moduloone.feature.aiassistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.domain.repository.InsufficientStorageException
import com.template.moduloone.core.domain.repository.LlmRepository
import com.template.moduloone.core.model.LlmModelStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AiAssistantViewModel @Inject constructor(
    private val repository: LlmRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AiAssistantUiState())
    val uiState: StateFlow<AiAssistantUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            if (repository.isModelReady()) {
                _uiState.update { it.copy(modelStatus = LlmModelStatus.Ready) }
            }
        }
    }

    fun onDownloadClick() {
        viewModelScope.launch {
            repository.downloadModel().collect { result ->
                when (result) {
                    is Result.Success -> _uiState.update {
                        it.copy(modelStatus = result.data, errorReason = null)
                    }

                    is Result.Error -> _uiState.update {
                        it.copy(
                            errorReason = if (result.exception is InsufficientStorageException) {
                                AiAssistantErrorReason.INSUFFICIENT_STORAGE
                            } else {
                                AiAssistantErrorReason.DOWNLOAD_FAILED
                            },
                        )
                    }

                    Result.Loading -> Unit
                }
            }
        }
    }

    fun onPromptChange(value: String) {
        _uiState.update { it.copy(prompt = value, errorReason = null) }
    }

    fun onGenerateClick() {
        val currentState = _uiState.value
        if (currentState.prompt.isBlank() || currentState.modelStatus != LlmModelStatus.Ready) {
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isGenerating = true, errorReason = null, response = null) }
            when (val result = repository.generateResponse(currentState.prompt)) {
                is Result.Success -> _uiState.update {
                    it.copy(isGenerating = false, response = result.data)
                }

                is Result.Error -> _uiState.update {
                    it.copy(isGenerating = false, errorReason = AiAssistantErrorReason.GENERATION_FAILED)
                }

                Result.Loading -> Unit
            }
        }
    }
}
```

- [ ] **Step 6: Ejecutar el test y comprobar que pasa**

Run: `gradlew.bat :app:testDebugUnitTest --tests "com.template.moduloone.feature.aiassistant.AiAssistantViewModelTest"`
Expected: 9 tests, `BUILD SUCCESSFUL`.

- [ ] **Step 7: Commit**

```bash
git add app/src/test/java/com/template/moduloone/core/testing/FakeLlmRepository.kt \
        app/src/main/java/com/template/moduloone/feature/aiassistant/AiAssistantUiState.kt \
        app/src/main/java/com/template/moduloone/feature/aiassistant/AiAssistantViewModel.kt \
        app/src/test/java/com/template/moduloone/feature/aiassistant/AiAssistantViewModelTest.kt
git commit -m "Add AiAssistantViewModel with fake-repository TDD coverage"
```

---

## Task 8: Pantalla, navegación, strings y wiring en Home/NavHost

**Files:**
- Create: `app/src/main/java/com/template/moduloone/feature/aiassistant/AiAssistantErrorMessages.kt`
- Create: `app/src/main/java/com/template/moduloone/feature/aiassistant/AiAssistantScreen.kt`
- Create: `app/src/main/java/com/template/moduloone/feature/aiassistant/AiAssistantNavigation.kt`
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `app/src/main/java/com/template/moduloone/feature/home/HomeScreen.kt`
- Modify: `app/src/main/java/com/template/moduloone/feature/home/HomeNavigation.kt`
- Modify: `app/src/main/java/com/template/moduloone/navigation/ModuloOneNavHost.kt`

**Interfaces:**
- Consumes: `AiAssistantViewModel`/`AiAssistantUiState`/`AiAssistantErrorReason`
  (Task 7).
- Produces: `AiAssistantRoute`, `aiAssistantScreen()`,
  `navigateToAiAssistant()` — usados solo por `ModuloOneNavHost`.

No hay ciclo de test aquí (no hay Compose UI tests en este proyecto, ver
`androidTest/` actual — solo `KeystoreSecretCipherTest`). La verificación es
manual, instalando en el dispositivo real.

- [ ] **Step 1: Crear `AiAssistantErrorMessages.kt`**

```kotlin
package com.template.moduloone.feature.aiassistant

import androidx.annotation.StringRes
import com.template.moduloone.R

@get:StringRes
val AiAssistantErrorReason.messageRes: Int
    get() = when (this) {
        AiAssistantErrorReason.DOWNLOAD_FAILED -> R.string.ai_assistant_error_download
        AiAssistantErrorReason.INSUFFICIENT_STORAGE -> R.string.ai_assistant_error_storage
        AiAssistantErrorReason.GENERATION_FAILED -> R.string.ai_assistant_error_generation
    }
```

- [ ] **Step 2: Añadir los strings nuevos a `strings.xml`**

Añadir al final de `app/src/main/res/values/strings.xml`, antes de `</resources>`:

```xml
    <!-- Asistente IA -->
    <string name="home_open_ai_assistant">Asistente IA</string>
    <string name="ai_assistant_title">Asistente IA (Gemma 3 1B)</string>
    <string name="ai_assistant_download">Descargar modelo (~530MB)</string>
    <string name="ai_assistant_downloading">Descargando…</string>
    <string name="ai_assistant_prompt_label">Prompt</string>
    <string name="ai_assistant_generate">Generar</string>
    <string name="ai_assistant_response_label">Respuesta: %1$s</string>
    <string name="ai_assistant_error_download">No se pudo descargar el modelo</string>
    <string name="ai_assistant_error_storage">No hay espacio suficiente para descargar el modelo</string>
    <string name="ai_assistant_error_generation">No se pudo generar una respuesta</string>
```

- [ ] **Step 3: Crear `AiAssistantScreen.kt`**

```kotlin
package com.template.moduloone.feature.aiassistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.template.moduloone.R
import com.template.moduloone.core.designsystem.theme.ModuloOneTheme
import com.template.moduloone.core.model.LlmModelStatus

@Composable
internal fun AiAssistantScreen(
    modifier: Modifier = Modifier,
    viewModel: AiAssistantViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    AiAssistantContent(
        uiState = uiState,
        onDownloadClick = viewModel::onDownloadClick,
        onPromptChange = viewModel::onPromptChange,
        onGenerateClick = viewModel::onGenerateClick,
        modifier = modifier,
    )
}

@Composable
internal fun AiAssistantContent(
    uiState: AiAssistantUiState,
    onDownloadClick: () -> Unit,
    onPromptChange: (String) -> Unit,
    onGenerateClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.ai_assistant_title),
            style = MaterialTheme.typography.headlineSmall,
        )

        when (val status = uiState.modelStatus) {
            LlmModelStatus.NotDownloaded -> {
                Button(onClick = onDownloadClick) {
                    Text(stringResource(R.string.ai_assistant_download))
                }
            }

            is LlmModelStatus.Downloading -> {
                Text(stringResource(R.string.ai_assistant_downloading))
                val fraction = if (status.totalBytes > 0) {
                    status.bytesDownloaded.toFloat() / status.totalBytes.toFloat()
                } else {
                    0f
                }
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            LlmModelStatus.Ready -> {
                OutlinedTextField(
                    value = uiState.prompt,
                    onValueChange = onPromptChange,
                    label = { Text(stringResource(R.string.ai_assistant_prompt_label)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(PROMPT_FIELD_HEIGHT_DP.dp),
                )
                Button(
                    onClick = onGenerateClick,
                    enabled = !uiState.isGenerating && uiState.prompt.isNotBlank(),
                ) {
                    Text(stringResource(R.string.ai_assistant_generate))
                }
                uiState.response?.let { response ->
                    Text(
                        text = stringResource(R.string.ai_assistant_response_label, response),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }

        uiState.errorReason?.let { reason ->
            Text(
                text = stringResource(reason.messageRes),
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

private const val PROMPT_FIELD_HEIGHT_DP = 160

@Preview(showBackground = true)
@Composable
private fun AiAssistantContentPreview() {
    ModuloOneTheme {
        AiAssistantContent(
            uiState = AiAssistantUiState(
                modelStatus = LlmModelStatus.Ready,
                prompt = "Cuentame un chiste corto.",
                response = "Respuesta de ejemplo.",
            ),
            onDownloadClick = {},
            onPromptChange = {},
            onGenerateClick = {},
        )
    }
}
```

- [ ] **Step 4: Crear `AiAssistantNavigation.kt`**

```kotlin
package com.template.moduloone.feature.aiassistant

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object AiAssistantRoute

fun NavGraphBuilder.aiAssistantScreen() {
    composable<AiAssistantRoute> {
        AiAssistantScreen()
    }
}

fun NavController.navigateToAiAssistant() = navigate(AiAssistantRoute)
```

- [ ] **Step 5: Añadir el botón y el parámetro en `HomeScreen.kt`**

Reemplazar todo el archivo `app/src/main/java/com/template/moduloone/feature/home/HomeScreen.kt`:

```kotlin
package com.template.moduloone.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.template.moduloone.R
import com.template.moduloone.core.designsystem.theme.ModuloOneTheme

/**
 * Pantalla de entrada. Existe sobre todo para dar un sitio al que salir desde el
 * formulario: sin ella no habria forma de comprobar que el borrador se recupera
 * al volver a entrar.
 */
@Composable
internal fun HomeScreen(
    onCreateProduct: () -> Unit,
    onOpenSecureStorage: () -> Unit,
    onOpenAiAssistant: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.home_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        Button(onClick = onCreateProduct) {
            Text(text = stringResource(R.string.home_create_product))
        }
        Button(onClick = onOpenSecureStorage) {
            Text(text = stringResource(R.string.home_open_secure_storage))
        }
        Button(onClick = onOpenAiAssistant) {
            Text(text = stringResource(R.string.home_open_ai_assistant))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenPreview() {
    ModuloOneTheme {
        HomeScreen(onCreateProduct = {}, onOpenSecureStorage = {}, onOpenAiAssistant = {})
    }
}
```

- [ ] **Step 6: Añadir el parámetro en `HomeNavigation.kt`**

Reemplazar todo el archivo `app/src/main/java/com/template/moduloone/feature/home/HomeNavigation.kt`:

```kotlin
package com.template.moduloone.feature.home

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

fun NavGraphBuilder.homeScreen(
    onCreateProduct: () -> Unit,
    onOpenSecureStorage: () -> Unit,
    onOpenAiAssistant: () -> Unit,
) {
    composable<HomeRoute> {
        HomeScreen(
            onCreateProduct = onCreateProduct,
            onOpenSecureStorage = onOpenSecureStorage,
            onOpenAiAssistant = onOpenAiAssistant,
        )
    }
}
```

- [ ] **Step 7: Registrar la ruta en `ModuloOneNavHost.kt`**

Reemplazar todo el archivo `app/src/main/java/com/template/moduloone/navigation/ModuloOneNavHost.kt`:

```kotlin
package com.template.moduloone.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import com.template.moduloone.feature.aiassistant.aiAssistantScreen
import com.template.moduloone.feature.aiassistant.navigateToAiAssistant
import com.template.moduloone.feature.home.HomeRoute
import com.template.moduloone.feature.home.homeScreen
import com.template.moduloone.feature.productform.navigateToProductForm
import com.template.moduloone.feature.productform.productFormGraph
import com.template.moduloone.feature.securestorage.navigateToSecureStorage
import com.template.moduloone.feature.securestorage.secureStorageScreen

/**
 * Unico NavHost de la app. Cada feature aporta su extension de NavGraphBuilder
 * y se registra aqui.
 */
@Composable
fun ModuloOneNavHost(
    navController: NavHostController,
    onShowMessage: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = HomeRoute,
        modifier = modifier,
    ) {
        homeScreen(
            onCreateProduct = navController::navigateToProductForm,
            onOpenSecureStorage = navController::navigateToSecureStorage,
            onOpenAiAssistant = navController::navigateToAiAssistant,
        )
        productFormGraph(
            navController = navController,
            // Salir del formulario descarta el grafo entero (y con el su
            // ViewModel), pero NO el borrador: eso es justo lo que permite
            // recuperarlo al volver a entrar.
            onFormFinished = {
                navController.popBackStack(route = HomeRoute, inclusive = false)
            },
            onShowMessage = onShowMessage,
        )
        secureStorageScreen()
        aiAssistantScreen()
    }
}
```

- [ ] **Step 8: Compilar, correr todos los tests y detekt**

Run: `gradlew.bat :app:testDebugUnitTest`
Expected: todos los tests `BUILD SUCCESSFUL` (incluye Tasks 4, 5, 6 y 7).

Run: `gradlew.bat :app:detekt`
Expected: `BUILD SUCCESSFUL`.

- [ ] **Step 9: Verificación manual en dispositivo**

Requiere `HF_TOKEN` real en `secrets.properties` (ver Task 1, Step 7) y un
dispositivo conectado.

Run: `gradlew.bat :app:installDebug`

En el teléfono: abrir la app → "Asistente IA" → "Descargar modelo" → esperar
a que la barra de progreso llegue al final → escribir un prompt → "Generar"
→ confirmar que aparece una respuesta. Este es el mismo flujo ya validado a
mano durante el spike, ahora disparado desde la propia UI en vez de `adb
push`.

- [ ] **Step 10: Commit**

```bash
git add app/src/main/java/com/template/moduloone/feature/aiassistant/ \
        app/src/main/res/values/strings.xml \
        app/src/main/java/com/template/moduloone/feature/home/HomeScreen.kt \
        app/src/main/java/com/template/moduloone/feature/home/HomeNavigation.kt \
        app/src/main/java/com/template/moduloone/navigation/ModuloOneNavHost.kt
git commit -m "Add AiAssistantScreen, navigation, and wire it into Home/NavHost"
```
