package com.template.moduloone.core.common.logging

/**
 * Abstraccion de logging/observabilidad. Vive en `core.common` para que
 * `core.data`/`core.domain`/`feature.*` puedan loguear sin conocer el backend
 * real (Crashlytics hoy, podria ser otro manana) — la implementacion se
 * bindea en `core.data.di.DataModule`.
 */
interface AppLogger {

    /** Breadcrumb de contexto: se adjunta al proximo crash/error reportado. */
    fun logEvent(message: String)

    /** Excepcion ya atrapada que igual quieres ver reportada. */
    fun logError(throwable: Throwable, message: String? = null)
}
