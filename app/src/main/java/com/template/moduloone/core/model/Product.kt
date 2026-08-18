package com.template.moduloone.core.model

import java.math.BigDecimal

/**
 * Producto listo para enviar al servicio. Solo se construye cuando el borrador
 * ha pasado las tres validaciones, asi que aqui todos los tipos son ya los
 * definitivos y ninguno es nulo.
 *
 * [price] es [BigDecimal] y nunca Double: el binario en coma flotante no
 * representa exactamente las cantidades decimales y en dinero eso termina en
 * centimos perdidos.
 */
data class Product(
    val name: String,
    val sku: String,
    val description: String,
    val price: BigDecimal,
    val currency: Currency,
    val quantity: Int,
    val category: ProductCategory,
    val visibility: ProductVisibility,
)

enum class Currency {
    EUR,
    USD,
    PEN,
}

enum class ProductCategory {
    ELECTRONICS,
    CLOTHING,
    FOOD,
    HOME,
}

enum class ProductVisibility {
    DRAFT,
    PUBLISHED,
}
