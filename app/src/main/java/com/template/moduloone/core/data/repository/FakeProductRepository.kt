package com.template.moduloone.core.data.repository

import com.template.moduloone.core.common.di.DispatcherProvider
import com.template.moduloone.core.common.error.ServiceException
import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.domain.repository.ProductRepository
import com.template.moduloone.core.model.Product
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.UUID
import javax.inject.Inject

/**
 * ANDAMIO TEMPORAL: sustituye al servicio real mientras el backend no existe.
 *
 * Vive en el source set principal (no en tests) porque es lo que Hilt enlaza
 * hoy en produccion. Cuando el endpoint este disponible, cambiar el binding de
 * DataModule a NetworkProductRepository y borrar esta clase.
 *
 * Simula latencia para que los estados de carga de la UI sean visibles y
 * comprobables, y falla de forma determinista con un SKU concreto para poder
 * ejercitar el camino de error a mano.
 */
class FakeProductRepository @Inject constructor(
    private val dispatcherProvider: DispatcherProvider,
) : ProductRepository {

    override suspend fun createProduct(product: Product): Result<String> =
        withContext(dispatcherProvider.io) {
            delay(SIMULATED_LATENCY_MILLIS)

            if (product.sku.equals(FAILING_SKU, ignoreCase = true)) {
                Result.Error(ServiceException.Http(HTTP_SERVER_ERROR))
            } else {
                Result.Success(UUID.randomUUID().toString())
            }
        }

    private companion object {
        const val SIMULATED_LATENCY_MILLIS = 1_200L

        /** Teclea este SKU para forzar un fallo y ver el manejo de error. */
        const val FAILING_SKU = "FAIL-500"
        const val HTTP_SERVER_ERROR = 500
    }
}
