package com.template.moduloone.core.data.repository

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.google.mediapipe.tasks.genai.llminference.LlmInference
import com.template.moduloone.core.common.di.DispatcherProvider
import com.template.moduloone.core.common.logging.AppLogger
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
    private val appLogger: AppLogger,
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
        val request = OneTimeWorkRequestBuilder<LlmModelDownloadWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build(),
            )
            .build()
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
            }.also { result ->
                if (result is Result.Error) {
                    appLogger.logError(result.exception, "LLM generateResponse fallo")
                }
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
