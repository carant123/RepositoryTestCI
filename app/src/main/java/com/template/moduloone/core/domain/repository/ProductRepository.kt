package com.template.moduloone.core.domain.repository

import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.model.Product

/**
 * Alta de productos contra el servicio remoto.
 *
 * Devuelve [Result] en lugar de lanzar: el fallo de red es un desenlace
 * esperado del flujo, no una excepcion. El error concreto viaja dentro como
 * ServiceException.
 */
interface ProductRepository {

    suspend fun createProduct(product: Product): Result<String>
}
