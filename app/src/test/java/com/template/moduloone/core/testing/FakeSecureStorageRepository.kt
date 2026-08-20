package com.template.moduloone.core.testing

import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.domain.repository.SecureStorageRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Repositorio de almacenamiento seguro programable: se le fijan de antemano
 * los resultados de guardar/revelar y registra lo recibido, sin tocar disco
 * ni el Keystore.
 */
class FakeSecureStorageRepository(
    initialHasSecret: Boolean = false,
) : SecureStorageRepository {

    private val hasSecretState = MutableStateFlow(initialHasSecret)
    override val hasSecret: Flow<Boolean> = hasSecretState.asStateFlow()

    var saveResult: Result<Unit> = Result.Success(Unit)
    var revealResult: Result<String> = Result.Success("valor-revelado")

    var savedPlainText: String? = null
        private set

    var clearCallCount: Int = 0
        private set

    override suspend fun saveSecret(plainText: String): Result<Unit> {
        savedPlainText = plainText
        if (saveResult is Result.Success) hasSecretState.value = true
        return saveResult
    }

    override suspend fun revealSecret(): Result<String> = revealResult

    override suspend fun clearSecret() {
        clearCallCount++
        hasSecretState.value = false
    }
}
