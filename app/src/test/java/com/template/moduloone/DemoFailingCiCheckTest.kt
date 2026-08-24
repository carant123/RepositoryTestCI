package com.template.moduloone

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Prueba usada para demostrar el workflow de GitHub Actions: primero fallaba
 * a propósito, ahora corregida para verificar que el check vuelve a verde.
 */
class DemoFailingCiCheckTest {

    @Test
    fun `passes once the assertion is corrected`() {
        assertEquals(3, 1 + 1 + 1)
    }
}
