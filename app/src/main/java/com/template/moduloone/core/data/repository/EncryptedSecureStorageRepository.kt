package com.template.moduloone.core.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.template.moduloone.core.common.di.DispatcherProvider
import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.common.result.resultOf
import com.template.moduloone.core.data.crypto.SecretCipher
import com.template.moduloone.core.data.di.SecureStorageDataStore
import com.template.moduloone.core.domain.repository.SecureStorageRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.io.encoding.Base64

/**
 * Implementacion de [SecureStorageRepository]: cifra con [SecretCipher] y
 * persiste el blob resultante (Base64) en un Preferences DataStore dedicado.
 */
class EncryptedSecureStorageRepository @Inject constructor(
    @param:SecureStorageDataStore private val secureStorage: DataStore<Preferences>,
    private val secretCipher: SecretCipher,
    private val dispatcherProvider: DispatcherProvider,
) : SecureStorageRepository {

    override val hasSecret: Flow<Boolean> = secureStorage.data.map { preferences ->
        preferences.contains(SECRET_KEY)
    }

    override suspend fun saveSecret(plainText: String): Result<Unit> =
        withContext(dispatcherProvider.io) {
            resultOf {
                val payload = secretCipher.encrypt(plainText)
                secureStorage.edit { preferences ->
                    preferences[SECRET_KEY] = Base64.encode(payload)
                }
                Unit
            }
        }

    override suspend fun revealSecret(): Result<String> =
        withContext(dispatcherProvider.io) {
            resultOf {
                val encoded = secureStorage.data.first()[SECRET_KEY]
                    ?: error("No hay ningun secreto guardado")
                secretCipher.decrypt(Base64.decode(encoded))
            }
        }

    override suspend fun clearSecret() {
        withContext(dispatcherProvider.io) {
            secureStorage.edit { preferences -> preferences.remove(SECRET_KEY) }
        }
    }

    private companion object {
        val SECRET_KEY = stringPreferencesKey("encrypted_secret")
    }
}
