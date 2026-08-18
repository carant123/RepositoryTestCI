package com.template.moduloone.feature.productform

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.template.moduloone.core.common.error.ServiceException
import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.domain.repository.ProductDraftRepository
import com.template.moduloone.core.domain.repository.ProductRepository
import com.template.moduloone.core.domain.validation.ClassificationErrors
import com.template.moduloone.core.domain.validation.IdentityErrors
import com.template.moduloone.core.domain.validation.PricingErrors
import com.template.moduloone.core.domain.validation.ProductFormValidator
import com.template.moduloone.core.model.Currency
import com.template.moduloone.core.model.ProductCategory
import com.template.moduloone.core.model.ProductDraft
import com.template.moduloone.core.model.ProductVisibility
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel unico de los tres pasos. Se scopea al NavBackStackEntry del grafo
 * anidado (ver ProductFormNavigation), que es lo que permite compartir estado
 * entre pasos sin recurrir a un singleton.
 */
@HiltViewModel
class ProductFormViewModel @Inject constructor(
    private val draftRepository: ProductDraftRepository,
    private val productRepository: ProductRepository,
    private val validator: ProductFormValidator,
) : ViewModel() {

    private val _uiState = MutableStateFlow<ProductFormUiState>(ProductFormUiState.Loading)
    val uiState: StateFlow<ProductFormUiState> = _uiState.asStateFlow()

    private val eventChannel = Channel<ProductFormEvent>(Channel.BUFFERED)
    val events: Flow<ProductFormEvent> = eventChannel.receiveAsFlow()

    /**
     * Un paso solo muestra errores despues del primer intento de avanzar.
     * Marcar en rojo un campo que el usuario aun no ha terminado de escribir es
     * ruido, no ayuda.
     */
    private val attemptedSteps = mutableSetOf<ProductFormStep>()

    private var autosaveJob: Job? = null

    init {
        viewModelScope.launch {
            val restored = draftRepository.draft.first()
            _uiState.value = ProductFormUiState.Editing(draft = restored)
            if (!restored.isEmpty) {
                eventChannel.send(ProductFormEvent.DraftRestored)
            }
        }
    }

    fun onNameChange(value: String) = updateDraft { copy(name = value) }

    fun onSkuChange(value: String) = updateDraft { copy(sku = value) }

    fun onDescriptionChange(value: String) =
        updateDraft { copy(description = value) }

    fun onPriceChange(value: String) = updateDraft { copy(price = value) }

    fun onCurrencyChange(value: Currency) =
        updateDraft { copy(currency = value) }

    fun onQuantityChange(value: String) =
        updateDraft { copy(quantity = value) }

    fun onCategoryChange(value: ProductCategory) =
        updateDraft { copy(category = value) }

    fun onVisibilityChange(value: ProductVisibility) =
        updateDraft { copy(visibility = value) }

    /**
     * Valida el paso. Devuelve true si se puede avanzar; la navegacion la
     * decide la UI, no el ViewModel.
     */
    fun onStepConfirmed(step: ProductFormStep): Boolean {
        val current = _uiState.value as? ProductFormUiState.Editing ?: return false
        attemptedSteps += step

        val isValid = when (step) {
            ProductFormStep.IDENTITY -> validator.validateIdentity(current.draft).isValid
            ProductFormStep.PRICING -> validator.validatePricing(current.draft).isValid
            ProductFormStep.CLASSIFICATION -> validator.validateClassification(current.draft).isValid
        }

        val advancedDraft = if (isValid) {
            current.draft.copy(lastStep = maxOf(current.draft.lastStep, step.ordinal + 1))
        } else {
            current.draft
        }

        _uiState.value = current.copy(draft = advancedDraft).withRecomputedErrors()
        if (isValid) {
            saveNow(advancedDraft)
        }
        return isValid
    }

    fun onSubmit() {
        val current = _uiState.value as? ProductFormUiState.Editing ?: return
        if (current.isSubmitting) return

        attemptedSteps += ProductFormStep.entries
        val product = validator.toProductOrNull(current.draft)
        if (product == null) {
            _uiState.value = current.withRecomputedErrors()
        } else {
            submit(product)
        }
    }

    private fun submit(product: com.template.moduloone.core.model.Product) {
        _uiState.update { (it as ProductFormUiState.Editing).copy(isSubmitting = true) }

        viewModelScope.launch {
            when (val result = productRepository.createProduct(product)) {
                is Result.Success -> {
                    // El autoguardado pendiente reescribiria el borrador que
                    // acabamos de borrar, asi que se cancela antes.
                    autosaveJob?.cancel()
                    draftRepository.clear()
                    _uiState.value = ProductFormUiState.Editing(draft = ProductDraft())
                    eventChannel.send(ProductFormEvent.Submitted(result.data))
                }

                is Result.Error -> {
                    _uiState.update { (it as ProductFormUiState.Editing).copy(isSubmitting = false) }
                    eventChannel.send(ProductFormEvent.SubmissionFailed(result.exception.toReason()))
                }

                Result.Loading -> Unit
            }
        }
    }

    private fun updateDraft(transform: ProductDraft.() -> ProductDraft) {
        val current = _uiState.value as? ProductFormUiState.Editing ?: return
        val updated = current.draft.transform()
        _uiState.value = current.copy(draft = updated).withRecomputedErrors()
        scheduleAutosave(updated)
    }

    private fun ProductFormUiState.Editing.withRecomputedErrors(): ProductFormUiState.Editing = copy(
        identityErrors = if (ProductFormStep.IDENTITY in attemptedSteps) {
            validator.validateIdentity(draft)
        } else {
            IdentityErrors()
        },
        pricingErrors = if (ProductFormStep.PRICING in attemptedSteps) {
            validator.validatePricing(draft)
        } else {
            PricingErrors()
        },
        classificationErrors = if (ProductFormStep.CLASSIFICATION in attemptedSteps) {
            validator.validateClassification(draft)
        } else {
            ClassificationErrors()
        },
    )

    /** Autoguardado con rebote: no se escribe en disco en cada pulsacion. */
    private fun scheduleAutosave(draft: ProductDraft) {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(AUTOSAVE_DEBOUNCE_MILLIS)
            draftRepository.save(draft)
        }
    }

    /** Al cambiar de paso se guarda ya, sin esperar al rebote. */
    private fun saveNow(draft: ProductDraft) {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch { draftRepository.save(draft) }
    }

    private companion object {
        const val AUTOSAVE_DEBOUNCE_MILLIS = 400L
    }
}

private fun Throwable.toReason(): SubmissionErrorReason = when (this) {
    is ServiceException.Network -> SubmissionErrorReason.NETWORK
    is ServiceException.Http -> SubmissionErrorReason.SERVER
    else -> SubmissionErrorReason.UNEXPECTED
}
