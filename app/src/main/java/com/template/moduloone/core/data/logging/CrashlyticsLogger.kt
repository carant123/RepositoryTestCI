package com.template.moduloone.core.data.logging

import com.google.firebase.Firebase
import com.google.firebase.crashlytics.crashlytics
import com.template.moduloone.BuildConfig
import com.template.moduloone.core.common.logging.AppLogger
import javax.inject.Inject

/**
 * Sin `app/google-services.json` el proyecto Firebase no existe todavia
 * (ver `CRASHLYTICS_CONFIGURED` en app/build.gradle.kts); en ese caso estas
 * llamadas quedan en no-op en vez de crashear con "Default FirebaseApp is
 * not initialized".
 */
class CrashlyticsLogger @Inject constructor() : AppLogger {

    override fun logEvent(message: String) {
        if (BuildConfig.CRASHLYTICS_CONFIGURED) {
            Firebase.crashlytics.log(message)
        }
    }

    override fun logError(throwable: Throwable, message: String?) {
        if (BuildConfig.CRASHLYTICS_CONFIGURED) {
            message?.let { Firebase.crashlytics.log(it) }
            Firebase.crashlytics.recordException(throwable)
        }
    }
}
