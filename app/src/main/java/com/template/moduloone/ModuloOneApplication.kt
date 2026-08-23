package com.template.moduloone

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

/**
 * Punto de entrada de Hilt y de WorkManager.
 *
 * Al implementar [Configuration.Provider] con [HiltWorkerFactory], WorkManager se
 * inicializa bajo demanda con soporte para `@HiltWorker`. Eso exige desactivar su
 * inicializador por defecto en el manifest (ver `tools:node="remove"`).
 */
@HiltAndroidApp
class ModuloOneApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.CRASHLYTICS_CONFIGURED) {
            Firebase.crashlytics.setCrashlyticsCollectionEnabled(!BuildConfig.DEBUG)
        }
    }
}
