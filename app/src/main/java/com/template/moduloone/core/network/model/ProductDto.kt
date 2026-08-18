package com.template.moduloone.core.network.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Cuerpo de alta de producto.
 *
 * [price] viaja como String y no como Double: serializar dinero en coma
 * flotante introduce una aproximacion antes incluso de salir del dispositivo.
 * Asi el backend recibe exactamente lo que se tecleo.
 */
@Serializable
data class CreateProductRequest(
    @SerialName("name") val name: String,
    @SerialName("sku") val sku: String,
    @SerialName("description") val description: String,
    @SerialName("price") val price: String,
    @SerialName("currency") val currency: String,
    @SerialName("quantity") val quantity: Int,
    @SerialName("category") val category: String,
    @SerialName("published") val published: Boolean,
)

@Serializable
data class ProductResponse(
    @SerialName("id") val id: String,
)
