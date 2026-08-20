package com.template.moduloone.core.domain.repository

import com.template.moduloone.core.common.result.Result
import kotlinx.coroutines.flow.Flow

/**
 * Contrato de un almacen cifrado de un unico secreto de texto.
 *
 * Vive en `core.domain` y no sabe nada de Keystore, DataStore ni Base64: la
 * implementacion real esta en `core.data` y se enlaza por Hilt.
 */
interface SecureStorageRepository {

    val hasSecret: Flow<Boolean>

    suspend fun saveSecret(plainText: String): Result<Unit>

    suspend fun revealSecret(): Result<String>

    suspend fun clearSecret()
}
