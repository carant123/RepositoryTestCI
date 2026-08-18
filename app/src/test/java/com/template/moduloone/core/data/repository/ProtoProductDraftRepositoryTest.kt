package com.template.moduloone.core.data.repository

import com.template.moduloone.core.data.datastore.ProductDraftProto
import com.template.moduloone.core.model.Currency
import com.template.moduloone.core.model.ProductCategory
import com.template.moduloone.core.model.ProductDraft
import com.template.moduloone.core.model.ProductVisibility
import com.template.moduloone.core.testing.FakeDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtoProductDraftRepositoryTest {

    private val dataStore = FakeDataStore(ProductDraftProto.getDefaultInstance())
    private val repository = ProtoProductDraftRepository(dataStore)

    @Test
    fun `sin nada guardado el borrador esta vacio`() = runTest {
        val draft = repository.draft.first()

        assertTrue(draft.isEmpty)
        assertNull(draft.category)
        assertEquals(Currency.EUR, draft.currency)
        assertEquals(ProductVisibility.DRAFT, draft.visibility)
    }

    @Test
    fun `guardar y releer conserva todos los campos`() = runTest {
        val saved = ProductDraft(
            name = "Teclado",
            sku = "KB-001",
            description = "Switches",
            price = "49.90",
            currency = Currency.PEN,
            quantity = "7",
            category = ProductCategory.HOME,
            visibility = ProductVisibility.PUBLISHED,
            lastStep = 2,
        )

        repository.save(saved)

        assertEquals(saved, repository.draft.first())
    }

    @Test
    fun `el precio se guarda como texto crudo sin normalizar`() = runTest {
        repository.save(ProductDraft(price = "0012.3400"))

        assertEquals("0012.3400", repository.draft.first().price)
    }

    @Test
    fun `clear deja el borrador vacio`() = runTest {
        repository.save(ProductDraft(name = "Teclado", sku = "KB-001"))

        repository.clear()

        assertTrue(repository.draft.first().isEmpty)
    }

    @Test
    fun `un borrador a medias no se considera vacio`() = runTest {
        repository.save(ProductDraft(name = "Tec"))

        assertTrue(!repository.draft.first().isEmpty)
    }
}
