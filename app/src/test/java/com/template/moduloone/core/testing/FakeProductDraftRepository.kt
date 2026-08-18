package com.template.moduloone.core.testing

import com.template.moduloone.core.domain.repository.ProductDraftRepository
import com.template.moduloone.core.model.ProductDraft
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Borrador en memoria. Cuenta los borrados para poder afirmar que el borrador
 * se limpia tras un envio correcto y NO se limpia tras uno fallido.
 */
class FakeProductDraftRepository(
    initial: ProductDraft = ProductDraft(),
) : ProductDraftRepository {

    private val state = MutableStateFlow(initial)

    override val draft: Flow<ProductDraft> = state.asStateFlow()

    var clearCount: Int = 0
        private set

    val current: ProductDraft get() = state.value

    override suspend fun save(draft: ProductDraft) {
        state.value = draft
    }

    override suspend fun clear() {
        clearCount++
        state.value = ProductDraft()
    }
}
