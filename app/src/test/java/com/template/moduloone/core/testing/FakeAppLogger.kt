package com.template.moduloone.core.testing

import com.template.moduloone.core.common.logging.AppLogger

/** Registra las llamadas en vez de tocar Crashlytics, para poder assertear sobre ellas. */
class FakeAppLogger : AppLogger {

    val events = mutableListOf<String>()
    val errors = mutableListOf<Pair<Throwable, String?>>()

    override fun logEvent(message: String) {
        events += message
    }

    override fun logError(throwable: Throwable, message: String?) {
        errors += throwable to message
    }
}
