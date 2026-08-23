package com.template.moduloone.core.data.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.template.moduloone.BuildConfig
import com.template.moduloone.core.common.logging.AppLogger
import com.template.moduloone.core.data.network.ModelDownloader
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.File
import androidx.work.ListenableWorker.Result as WorkerResult
import com.template.moduloone.core.common.result.Result as DownloadResult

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
    private val appLogger: AppLogger,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): WorkerResult {
        if (!hasEnoughSpace(applicationContext.filesDir.usableSpace, MODEL_SIZE_BYTES_ESTIMATE)) {
            return WorkerResult.failure(workDataOf(KEY_ERROR_REASON to ERROR_INSUFFICIENT_STORAGE))
        }

        val modelsDir = File(applicationContext.filesDir, MODELS_DIR_NAME).apply { mkdirs() }
        val partFile = File(modelsDir, "$MODEL_FILE_NAME.part")
        val finalFile = File(modelsDir, MODEL_FILE_NAME)

        val downloadResult: DownloadResult<Unit> = modelDownloader.download(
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
            is DownloadResult.Success -> {
                if (partFile.renameTo(finalFile)) {
                    WorkerResult.success()
                } else {
                    partFile.delete()
                    WorkerResult.failure(workDataOf(KEY_ERROR_REASON to ERROR_DOWNLOAD_FAILED))
                }
            }

            is DownloadResult.Error -> {
                appLogger.logEvent("LlmModelDownloadWorker: descarga fallida, borrando .part")
                partFile.delete()
                WorkerResult.failure(
                    workDataOf(
                        KEY_ERROR_REASON to ERROR_DOWNLOAD_FAILED,
                        KEY_ERROR_DETAIL to downloadResult.exception.message,
                    ),
                )
            }

            DownloadResult.Loading -> WorkerResult.failure(workDataOf(KEY_ERROR_REASON to ERROR_DOWNLOAD_FAILED))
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
        const val KEY_ERROR_DETAIL = "error_detail"
        const val ERROR_INSUFFICIENT_STORAGE = "INSUFFICIENT_STORAGE"
        const val ERROR_DOWNLOAD_FAILED = "DOWNLOAD_FAILED"

        // ~600MB: margen sobre los ~530MB reales del .task para dejar sitio
        // al archivo .part temporal mientras ambos coexisten brevemente.
        private const val MODEL_SIZE_BYTES_ESTIMATE = 600L * 1024 * 1024

        fun hasEnoughSpace(usableBytes: Long, requiredBytes: Long): Boolean =
            usableBytes >= requiredBytes
    }
}
