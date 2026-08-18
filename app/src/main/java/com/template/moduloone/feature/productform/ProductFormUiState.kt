package com.template.moduloone.feature.productform

import androidx.compose.runtime.Stable
import com.template.moduloone.core.domain.validation.ClassificationErrors
import com.template.moduloone.core.domain.validation.IdentityErrors
import com.template.moduloone.core.domain.validation.PricingErrors
import com.template.moduloone.core.model.ProductDraft

/**
 * Estado del formulario.
 *
 * Los errores son enums tipados por campo, no textos ya resueltos: el UiState
 * no sabe de Android ni de localizacion. El mapeo a mensaje vive en
 * ProductFormErrorMessages.kt, en la capa Compose.
 */
@Stable
sealed interface ProductFormUiState {

    data object Loading : ProductFormUiState

    data class Editing(
        val draft: ProductDraft,
        val identityErrors: IdentityErrors = IdentityErrors(),
        val pricingErrors: PricingErrors = PricingErrors(),
        val classificationErrors: ClassificationErrors = ClassificationErrors(),
        val isSubmitting: Boolean = false,
    ) : ProductFormUiState
}

enum class ProductFormStep {
    IDENTITY,
    PRICING,
    CLASSIFICATION,
}

/**
 * Sucesos de una sola vez. Se exponen como Flow y se consumen con
 * LaunchedEffect, no como parte del estado: reemitir un snackbar en cada
 * recomposicion seria un bug.
 */
sealed interface ProductFormEvent {

    /** Se recupero un borrador guardado al abrir el formulario. */
    data object DraftRestored : ProductFormEvent

    data class Submitted(val productId: String) : ProductFormEvent

    data class SubmissionFailed(val reason: SubmissionErrorReason) : ProductFormEvent
}

enum class SubmissionErrorReason {
    NETWORK,
    SERVER,
    UNEXPECTED,
}
