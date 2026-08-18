package com.template.moduloone.core.common.error

/**
 * Errores de llamada a servicio, independientes del transporte.
 *
 * `core.network` traduce las excepciones de OkHttp/Retrofit a estas, para que
 * `core.domain` y las features nunca tengan que importar nada de Retrofit.
 */
sealed class ServiceException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause) {

    /** No hubo respuesta: sin red, DNS, timeout de conexion. */
    class Network(cause: Throwable? = null) : ServiceException("Fallo de red", cause)

    /** El servidor respondio con un codigo de error. */
    class Http(val code: Int, cause: Throwable? = null) : ServiceException("HTTP $code", cause)

    /** La respuesta llego pero no se pudo interpretar. */
    class Serialization(cause: Throwable? = null) :
        ServiceException("Respuesta con formato inesperado", cause)

    /** Cualquier otro fallo no clasificado. */
    class Unknown(cause: Throwable? = null) : ServiceException("Error desconocido", cause)
}
