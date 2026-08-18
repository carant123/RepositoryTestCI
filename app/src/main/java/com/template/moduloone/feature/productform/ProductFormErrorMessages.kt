package com.template.moduloone.feature.productform

import androidx.annotation.StringRes
import com.template.moduloone.R
import com.template.moduloone.core.domain.validation.CategoryErrorReason
import com.template.moduloone.core.domain.validation.DescriptionErrorReason
import com.template.moduloone.core.domain.validation.NameErrorReason
import com.template.moduloone.core.domain.validation.PriceErrorReason
import com.template.moduloone.core.domain.validation.QuantityErrorReason
import com.template.moduloone.core.domain.validation.SkuErrorReason

/**
 * Traduce los motivos de error tipados del dominio a recursos de texto.
 *
 * Este fichero es la unica frontera donde los enums de validacion se convierten
 * en texto localizado, lo que mantiene el UiState y el dominio libres de
 * dependencias de Android.
 */
@get:StringRes
val NameErrorReason.messageRes: Int
    get() = when (this) {
        NameErrorReason.BLANK -> R.string.product_form_error_name_blank
        NameErrorReason.TOO_SHORT -> R.string.product_form_error_name_too_short
        NameErrorReason.TOO_LONG -> R.string.product_form_error_name_too_long
    }

@get:StringRes
val SkuErrorReason.messageRes: Int
    get() = when (this) {
        SkuErrorReason.BLANK -> R.string.product_form_error_sku_blank
        SkuErrorReason.INVALID_FORMAT -> R.string.product_form_error_sku_format
    }

@get:StringRes
val DescriptionErrorReason.messageRes: Int
    get() = when (this) {
        DescriptionErrorReason.TOO_LONG -> R.string.product_form_error_description_too_long
    }

@get:StringRes
val PriceErrorReason.messageRes: Int
    get() = when (this) {
        PriceErrorReason.BLANK -> R.string.product_form_error_price_blank
        PriceErrorReason.NOT_A_NUMBER -> R.string.product_form_error_price_not_a_number
        PriceErrorReason.NOT_POSITIVE -> R.string.product_form_error_price_not_positive
    }

@get:StringRes
val QuantityErrorReason.messageRes: Int
    get() = when (this) {
        QuantityErrorReason.BLANK -> R.string.product_form_error_quantity_blank
        QuantityErrorReason.NOT_A_NUMBER -> R.string.product_form_error_quantity_not_a_number
        QuantityErrorReason.NEGATIVE -> R.string.product_form_error_quantity_negative
    }

@get:StringRes
val CategoryErrorReason.messageRes: Int
    get() = when (this) {
        CategoryErrorReason.NOT_SELECTED -> R.string.product_form_error_category_required
    }

@get:StringRes
val SubmissionErrorReason.messageRes: Int
    get() = when (this) {
        SubmissionErrorReason.NETWORK -> R.string.product_form_submit_error_network
        SubmissionErrorReason.SERVER -> R.string.product_form_submit_error_server
        SubmissionErrorReason.UNEXPECTED -> R.string.product_form_submit_error_unexpected
    }
