package com.template.moduloone.core.domain.validation

import com.template.moduloone.core.model.Product
import com.template.moduloone.core.model.ProductDraft
import java.math.BigDecimal
import javax.inject.Inject

/**
 * Validacion del formulario de producto. Kotlin puro: sin Android, sin corrutinas
 * y sin estado, de modo que se puede testear exhaustivamente sin instrumentacion.
 */
class ProductFormValidator @Inject constructor() {

    fun validateIdentity(draft: ProductDraft): IdentityErrors = IdentityErrors(
        name = when {
            draft.name.isBlank() -> NameErrorReason.BLANK
            draft.name.trim().length < NAME_MIN_LENGTH -> NameErrorReason.TOO_SHORT
            draft.name.trim().length > NAME_MAX_LENGTH -> NameErrorReason.TOO_LONG
            else -> null
        },
        sku = when {
            draft.sku.isBlank() -> SkuErrorReason.BLANK
            !SKU_PATTERN.matches(draft.sku.trim()) -> SkuErrorReason.INVALID_FORMAT
            else -> null
        },
        description = when {
            draft.description.length > DESCRIPTION_MAX_LENGTH -> DescriptionErrorReason.TOO_LONG
            else -> null
        },
    )

    fun validatePricing(draft: ProductDraft): PricingErrors {
        val parsedPrice = draft.price.trim().toBigDecimalOrNull()
        val parsedQuantity = draft.quantity.trim().toIntOrNull()

        return PricingErrors(
            price = when {
                draft.price.isBlank() -> PriceErrorReason.BLANK
                parsedPrice == null -> PriceErrorReason.NOT_A_NUMBER
                parsedPrice <= BigDecimal.ZERO -> PriceErrorReason.NOT_POSITIVE
                else -> null
            },
            quantity = when {
                draft.quantity.isBlank() -> QuantityErrorReason.BLANK
                parsedQuantity == null -> QuantityErrorReason.NOT_A_NUMBER
                parsedQuantity < 0 -> QuantityErrorReason.NEGATIVE
                else -> null
            },
        )
    }

    fun validateClassification(draft: ProductDraft): ClassificationErrors = ClassificationErrors(
        category = if (draft.category == null) CategoryErrorReason.NOT_SELECTED else null,
    )

    /**
     * Devuelve el producto solo si los tres pasos son validos. Null significa
     * "todavia no se puede enviar", nunca un producto a medias.
     */
    fun toProductOrNull(draft: ProductDraft): Product? {
        val valid = validateIdentity(draft).isValid &&
            validatePricing(draft).isValid &&
            validateClassification(draft).isValid
        if (!valid) return null

        return Product(
            name = draft.name.trim(),
            sku = draft.sku.trim(),
            description = draft.description.trim(),
            price = requireNotNull(draft.price.trim().toBigDecimalOrNull()),
            currency = draft.currency,
            quantity = requireNotNull(draft.quantity.trim().toIntOrNull()),
            category = requireNotNull(draft.category),
            visibility = draft.visibility,
        )
    }

    private companion object {
        const val NAME_MIN_LENGTH = 3
        const val NAME_MAX_LENGTH = 80
        const val DESCRIPTION_MAX_LENGTH = 500
        val SKU_PATTERN = Regex("^[A-Za-z0-9-]+$")
    }
}
