package com.template.moduloone.core.testing

import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.domain.repository.ProductRepository
import com.template.moduloone.core.model.Product

/**
 * Repositorio de envio programable: se le fija de antemano el resultado y
 * registra el producto recibido, para comprobar que llega ya mapeado.
 */
class FakeSubmitProductRepository(
    private var result: Result<String> = Result.Success("generated-id"),
) : ProductRepository {

    var submitted: Product? = null
        private set

    var callCount: Int = 0
        private set

    fun willReturn(next: Result<String>) {
        result = next
    }

    override suspend fun createProduct(product: Product): Result<String> {
        submitted = product
        callCount++
        return result
    }
}
