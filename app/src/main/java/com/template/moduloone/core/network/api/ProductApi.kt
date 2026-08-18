package com.template.moduloone.core.network.api

import com.template.moduloone.core.network.model.CreateProductRequest
import com.template.moduloone.core.network.model.ProductResponse
import retrofit2.http.Body
import retrofit2.http.POST

/**
 * Contrato del servicio de productos.
 *
 * El endpoint todavia no existe: la ruta es la prevista y esta interfaz se
 * mantiene lista para cuando el backend este disponible. Ver DataModule para
 * el binding que hoy usa el fake en su lugar.
 */
interface ProductApi {

    @POST("products")
    suspend fun createProduct(@Body body: CreateProductRequest): ProductResponse
}
