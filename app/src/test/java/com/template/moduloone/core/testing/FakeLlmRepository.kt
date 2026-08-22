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
