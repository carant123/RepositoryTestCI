package com.template.moduloone.core.data.di

import android.content.Context
import androidx.work.WorkManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Qualifier
import javax.inject.Singleton

/**
 * Cliente HTTP separado del de [NetworkModule]: ese lleva logging BODY +
 * Chucker, pensados para inspeccionar JSON, no un stream binario de
 * cientos de MB.
 */
@Qualifier
@Retention(AnnotationRetention.RUNTIME)
annotation class LlmDownloadClient

@Module
@InstallIn(SingletonComponent::class)
object LlmModule {

    @Provides
    @Singleton
    @LlmDownloadClient
    fun providesLlmDownloadClient(): OkHttpClient = OkHttpClient.Builder()
        .callTimeout(DOWNLOAD_TIMEOUT_MINUTES, TimeUnit.MINUTES)
        .build()

    @Provides
    @Singleton
    fun providesWorkManager(@ApplicationContext context: Context): WorkManager =
        WorkManager.getInstance(context)

    private const val DOWNLOAD_TIMEOUT_MINUTES = 10L
}
