package com.template.moduloone

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Fallo intencional para probar que el workflow de GitHub Actions marca
 * un PR como fallido cuando `verifyCi` no pasa. No mergear.
 */
class DemoFailingCiCheckTest {

    @Test
    fun `intentionally fails to demonstrate a red CI check`() {
        assertEquals(2, 1 + 1 + 1)
    }
}
