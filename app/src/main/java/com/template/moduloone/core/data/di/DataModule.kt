package com.template.moduloone.core.data.di

import com.template.moduloone.core.common.logging.AppLogger
import com.template.moduloone.core.data.crypto.KeystoreSecretCipher
import com.template.moduloone.core.data.crypto.SecretCipher
import com.template.moduloone.core.data.logging.CrashlyticsLogger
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

    @Binds
    @Singleton
    abstract fun bindsAppLogger(impl: CrashlyticsLogger): AppLogger
}
