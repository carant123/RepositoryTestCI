package com.template.moduloone.core.data.network

import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.testing.FakeAppLogger
import com.template.moduloone.core.testing.TestDispatcherProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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

@OptIn(ExperimentalCoroutinesApi::class)
class ModelDownloaderTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var server: MockWebServer
    private lateinit var downloader: ModelDownloader
    private lateinit var appLogger: FakeAppLogger

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        appLogger = FakeAppLogger()
        downloader = ModelDownloader(
            client = OkHttpClient(),
            dispatcherProvider = TestDispatcherProvider(UnconfinedTestDispatcher()),
            appLogger = appLogger,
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
        assertEquals(1, appLogger.errors.size)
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
