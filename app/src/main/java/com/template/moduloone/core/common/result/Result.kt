package com.template.moduloone.core.common.result

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlin.coroutines.cancellation.CancellationException

/**
 * Envoltorio de estado para operaciones que pueden fallar.
 *
 * Vive en `core.common` porque lo consumen todas las capas; es la unica
 * dependencia que `core.domain` toma de `core.common`.
 */
sealed interface Result<out T> {
    data class Success<T>(val data: T) : Result<T>

    data class Error(val exception: Throwable) : Result<Nothing>

    data object Loading : Result<Nothing>
}

/**
 * Convierte un flujo de datos en un flujo de [Result], emitiendo [Result.Loading]
 * antes del primer valor y capturando cualquier fallo aguas arriba.
 */
fun <T> Flow<T>.asResult(): Flow<Result<T>> = map<T, Result<T>> { Result.Success(it) }
    .onStart { emit(Result.Loading) }
    .catch { emit(Result.Error(it)) }

/**
 * Ejecuta [block] devolviendo [Result.Error] si lanza.
 *
 * [CancellationException] se relanza a proposito: cancelar una corrutina no es
 * un error de negocio y tragarla romperia la cancelacion estructurada.
 */
suspend fun <T> resultOf(block: suspend () -> T): Result<T> = try {
    Result.Success(block())
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (throwable: Throwable) {
    Result.Error(throwable)
}
