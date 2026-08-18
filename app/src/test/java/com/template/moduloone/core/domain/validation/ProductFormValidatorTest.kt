package com.template.moduloone.core.domain.validation

import com.template.moduloone.core.model.ProductCategory
import com.template.moduloone.core.model.ProductDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

class ProductFormValidatorTest {

    private val validator = ProductFormValidator()

    private val validDraft = ProductDraft(
        name = "Teclado mecanico",
        sku = "KB-001",
        description = "Switches lineales",
        price = "49.90",
        quantity = "12",
        category = ProductCategory.ELECTRONICS,
    )

    @Test
    fun `un borrador completo no tiene errores en ningun paso`() {
        assertTrue(validator.validateIdentity(validDraft).isValid)
        assertTrue(validator.validatePricing(validDraft).isValid)
        assertTrue(validator.validateClassification(validDraft).isValid)
    }

    @Test
    fun `nombre vacio se distingue de nombre corto`() {
        assertEquals(
            NameErrorReason.BLANK,
            validator.validateIdentity(validDraft.copy(name = "   ")).name,
        )
        assertEquals(
            NameErrorReason.TOO_SHORT,
            validator.validateIdentity(validDraft.copy(name = "ab")).name,
        )
    }

    @Test
    fun `nombre de mas de 80 caracteres es demasiado largo`() {
        val tooLong = "x".repeat(81)

        assertEquals(
            NameErrorReason.TOO_LONG,
            validator.validateIdentity(validDraft.copy(name = tooLong)).name,
        )
    }

    @Test
    fun `el sku rechaza caracteres fuera de letras numeros y guiones`() {
        assertEquals(
            SkuErrorReason.INVALID_FORMAT,
            validator.validateIdentity(validDraft.copy(sku = "KB 001")).sku,
        )
        assertNull(validator.validateIdentity(validDraft.copy(sku = "KB-001-A")).sku)
    }

    @Test
    fun `la descripcion es opcional pero acotada`() {
        assertNull(validator.validateIdentity(validDraft.copy(description = "")).description)
        assertEquals(
            DescriptionErrorReason.TOO_LONG,
            validator.validateIdentity(validDraft.copy(description = "x".repeat(501))).description,
        )
    }

    @Test
    fun `precio vacio no numerico y no positivo son motivos distintos`() {
        assertEquals(
            PriceErrorReason.BLANK,
            validator.validatePricing(validDraft.copy(price = "")).price,
        )
        assertEquals(
            PriceErrorReason.NOT_A_NUMBER,
            validator.validatePricing(validDraft.copy(price = "12,50")).price,
        )
        assertEquals(
            PriceErrorReason.NOT_POSITIVE,
            validator.validatePricing(validDraft.copy(price = "0")).price,
        )
    }

    @Test
    fun `la cantidad admite cero pero no negativos ni decimales`() {
        assertNull(validator.validatePricing(validDraft.copy(quantity = "0")).quantity)
        assertEquals(
            QuantityErrorReason.NEGATIVE,
            validator.validatePricing(validDraft.copy(quantity = "-1")).quantity,
        )
        assertEquals(
            QuantityErrorReason.NOT_A_NUMBER,
            validator.validatePricing(validDraft.copy(quantity = "1.5")).quantity,
        )
    }

    @Test
    fun `sin categoria el paso de clasificacion no es valido`() {
        assertEquals(
            CategoryErrorReason.NOT_SELECTED,
            validator.validateClassification(validDraft.copy(category = null)).category,
        )
    }

    @Test
    fun `toProductOrNull devuelve null si algun paso es invalido`() {
        assertNull(validator.toProductOrNull(validDraft.copy(price = "abc")))
        assertNull(validator.toProductOrNull(validDraft.copy(category = null)))
    }

    @Test
    fun `toProductOrNull conserva el precio exacto sin pasar por coma flotante`() {
        val product = validator.toProductOrNull(validDraft.copy(price = "19.99"))

        assertNotNull(product)
        assertEquals(BigDecimal("19.99"), product?.price)
    }

    @Test
    fun `toProductOrNull recorta los espacios sobrantes`() {
        val product = validator.toProductOrNull(
            validDraft.copy(name = "  Teclado  ", sku = " KB-001 "),
        )

        assertEquals("Teclado", product?.name)
        assertEquals("KB-001", product?.sku)
    }
}
