package com.template.moduloone.core.data.network

import com.template.moduloone.core.common.di.DispatcherProvider
import com.template.moduloone.core.common.logging.AppLogger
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
    @param:LlmDownloadClient private val client: OkHttpClient,
    private val dispatcherProvider: DispatcherProvider,
    private val appLogger: AppLogger,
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
                val body = response.body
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
        }.also { result ->
            if (result is Result.Error) {
                appLogger.logError(result.exception, "ModelDownloader.download fallo: $url")
            }
        }
    }

    private companion object {
        const val BUFFER_SIZE_BYTES = 64 * 1024
        const val PROGRESS_REPORT_THRESHOLD_BYTES = 2L * 1024 * 1024
    }
}
