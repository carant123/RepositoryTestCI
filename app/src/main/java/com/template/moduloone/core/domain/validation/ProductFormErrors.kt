package com.template.moduloone.core.domain.validation

/**
 * Motivos de error por campo.
 *
 * Son enums y no strings ya resueltos a proposito: el UiState no debe saber de
 * Android ni de texto localizado. El mapeo a mensaje vive en la capa Compose,
 * en ProductFormErrorMessages.kt.
 */
enum class NameErrorReason {
    BLANK,
    TOO_SHORT,
    TOO_LONG,
}

enum class SkuErrorReason {
    BLANK,
    INVALID_FORMAT,
}

enum class DescriptionErrorReason {
    TOO_LONG,
}

enum class PriceErrorReason {
    BLANK,
    NOT_A_NUMBER,
    NOT_POSITIVE,
}

enum class QuantityErrorReason {
    BLANK,
    NOT_A_NUMBER,
    NEGATIVE,
}

enum class CategoryErrorReason {
    NOT_SELECTED,
}

data class IdentityErrors(
    val name: NameErrorReason? = null,
    val sku: SkuErrorReason? = null,
    val description: DescriptionErrorReason? = null,
) {
    val isValid: Boolean get() = name == null && sku == null && description == null
}

data class PricingErrors(
    val price: PriceErrorReason? = null,
    val quantity: QuantityErrorReason? = null,
) {
    val isValid: Boolean get() = price == null && quantity == null
}

data class ClassificationErrors(
    val category: CategoryErrorReason? = null,
) {
    val isValid: Boolean get() = category == null
}
