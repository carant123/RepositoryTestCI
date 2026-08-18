package com.template.moduloone.core.data.di

import com.template.moduloone.core.data.repository.ProtoUserDataRepository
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
}
