package com.template.moduloone.feature.productform

import app.cash.turbine.test
import com.template.moduloone.core.common.error.ServiceException
import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.domain.validation.ProductFormValidator
import com.template.moduloone.core.model.ProductCategory
import com.template.moduloone.core.model.ProductDraft
import com.template.moduloone.core.testing.FakeProductDraftRepository
import com.template.moduloone.core.testing.FakeSubmitProductRepository
import com.template.moduloone.core.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.math.BigDecimal

@OptIn(ExperimentalCoroutinesApi::class)
class ProductFormViewModelTest {

    /**
     * StandardTestDispatcher y no Unconfined: el init lanza la carga del
     * borrador y queremos que quede encolada hasta que el test decida avanzar
     * el tiempo, no que se ejecute antes de que runTest tome el control.
     */
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    private val validDraft = ProductDraft(
        name = "Teclado mecanico",
        sku = "KB-001",
        price = "49.90",
        quantity = "12",
        category = ProductCategory.ELECTRONICS,
    )

    private fun viewModel(
        draftRepository: FakeProductDraftRepository = FakeProductDraftRepository(),
        productRepository: FakeSubmitProductRepository = FakeSubmitProductRepository(),
    ) = ProductFormViewModel(draftRepository, productRepository, ProductFormValidator())

    @Test
    fun `arranca en Loading antes de leer el borrador`() = runTest {
        val target = viewModel()

        assertEquals(ProductFormUiState.Loading, target.uiState.value)
    }

    @Test
    fun `restaura el borrador guardado y avisa de ello`() = runTest {
        val draftRepository = FakeProductDraftRepository(validDraft)
        val target = viewModel(draftRepository = draftRepository)

        target.events.test {
            advanceUntilIdle()

            assertEquals(ProductFormEvent.DraftRestored, awaitItem())
            val state = target.uiState.value as ProductFormUiState.Editing
            assertEquals("Teclado mecanico", state.draft.name)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `sin borrador previo no avisa de restauracion`() = runTest {
        val target = viewModel()

        target.events.test {
            advanceUntilIdle()

            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `no muestra errores hasta el primer intento de avanzar`() = runTest {
        val target = viewModel()
        advanceUntilIdle()

        target.onNameChange("a")
        val before = target.uiState.value as ProductFormUiState.Editing
        assertNull(before.identityErrors.name)

        target.onStepConfirmed(ProductFormStep.IDENTITY)
        val after = target.uiState.value as ProductFormUiState.Editing
        assertNotNull(after.identityErrors.name)
    }

    @Test
    fun `no deja avanzar con el paso invalido`() = runTest {
        val target = viewModel()
        advanceUntilIdle()

        assertFalse(target.onStepConfirmed(ProductFormStep.IDENTITY))
    }

    @Test
    fun `deja avanzar cuando el paso es valido`() = runTest {
        val target = viewModel(draftRepository = FakeProductDraftRepository(validDraft))
        advanceUntilIdle()

        assertTrue(target.onStepConfirmed(ProductFormStep.IDENTITY))
    }

    @Test
    fun `el autoguardado espera al rebote en vez de escribir en cada tecla`() = runTest {
        val draftRepository = FakeProductDraftRepository()
        val target = viewModel(draftRepository = draftRepository)
        advanceUntilIdle()

        target.onNameChange("T")
        target.onNameChange("Te")
        target.onNameChange("Tec")
        advanceUntilIdle()

        // Solo sobrevive la ultima escritura: las anteriores se cancelaron.
        assertEquals("Tec", draftRepository.current.name)
    }

    @Test
    fun `un envio correcto borra el borrador y emite el id`() = runTest {
        val draftRepository = FakeProductDraftRepository(validDraft)
        val productRepository = FakeSubmitProductRepository(Result.Success("abc-123"))
        val target = viewModel(draftRepository, productRepository)

        target.events.test {
            advanceUntilIdle()
            assertEquals(ProductFormEvent.DraftRestored, awaitItem())

            target.onSubmit()
            advanceUntilIdle()

            assertEquals(ProductFormEvent.Submitted("abc-123"), awaitItem())
            assertEquals(1, draftRepository.clearCount)
            assertTrue(draftRepository.current.isEmpty)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `el producto enviado lleva el precio como BigDecimal exacto`() = runTest {
        val productRepository = FakeSubmitProductRepository()
        val target = viewModel(FakeProductDraftRepository(validDraft), productRepository)
        advanceUntilIdle()

        target.onSubmit()
        advanceUntilIdle()

        assertEquals(BigDecimal("49.90"), productRepository.submitted?.price)
    }

    @Test
    fun `un envio fallido conserva el borrador para poder reintentar`() = runTest {
        val draftRepository = FakeProductDraftRepository(validDraft)
        val productRepository = FakeSubmitProductRepository(
            Result.Error(ServiceException.Network()),
        )
        val target = viewModel(draftRepository, productRepository)

        target.events.test {
            advanceUntilIdle()
            assertEquals(ProductFormEvent.DraftRestored, awaitItem())

            target.onSubmit()
            advanceUntilIdle()

            assertEquals(
                ProductFormEvent.SubmissionFailed(SubmissionErrorReason.NETWORK),
                awaitItem(),
            )
            assertEquals(0, draftRepository.clearCount)
            assertEquals("Teclado mecanico", draftRepository.current.name)

            val state = target.uiState.value as ProductFormUiState.Editing
            assertFalse(state.isSubmitting)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `un error http se traduce a motivo de servidor`() = runTest {
        val productRepository = FakeSubmitProductRepository(
            Result.Error(ServiceException.Http(code = 500)),
        )
        val target = viewModel(FakeProductDraftRepository(validDraft), productRepository)

        target.events.test {
            advanceUntilIdle()
            awaitItem()

            target.onSubmit()
            advanceUntilIdle()

            assertEquals(
                ProductFormEvent.SubmissionFailed(SubmissionErrorReason.SERVER),
                awaitItem(),
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `no envia si el borrador esta incompleto`() = runTest {
        val productRepository = FakeSubmitProductRepository()
        val target = viewModel(
            FakeProductDraftRepository(validDraft.copy(category = null)),
            productRepository,
        )
        advanceUntilIdle()

        target.onSubmit()
        advanceUntilIdle()

        assertEquals(0, productRepository.callCount)
        val state = target.uiState.value as ProductFormUiState.Editing
        assertNotNull(state.classificationErrors.category)
    }
}
