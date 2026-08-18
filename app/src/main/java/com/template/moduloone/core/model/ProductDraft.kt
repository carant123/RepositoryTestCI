package com.template.moduloone.core.model

/**
 * Estado a medio rellenar del formulario, tal y como lo escribio el usuario.
 *
 * Todo lo numerico es [String] a proposito: es entrada cruda que puede estar a
 * medias o no ser un numero. Convertirla aqui obligaria a decidir que hacer con
 * "12," mientras el usuario sigue tecleando. El parseo ocurre una sola vez, en
 * la validacion.
 */
data class ProductDraft(
    val name: String = "",
    val sku: String = "",
    val description: String = "",
    val price: String = "",
    val currency: Currency = Currency.EUR,
    val quantity: String = "",
    val category: ProductCategory? = null,
    val visibility: ProductVisibility = ProductVisibility.DRAFT,
    val lastStep: Int = 0,
) {
    /**
     * No hay flag persistido de "existe borrador": un borrador sin nada escrito
     * es indistinguible de no tener borrador, y mantener el flag aparte solo
     * crea dos fuentes de verdad que pueden discrepar.
     */
    val isEmpty: Boolean
        get() = name.isBlank() &&
            sku.isBlank() &&
            description.isBlank() &&
            price.isBlank() &&
            quantity.isBlank() &&
            category == null
}
