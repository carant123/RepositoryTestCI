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
