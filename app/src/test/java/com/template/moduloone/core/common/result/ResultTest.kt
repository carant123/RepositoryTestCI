package com.template.moduloone.core.common.result

import app.cash.turbine.test
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class ResultTest {

    @Test
    fun `asResult emite Loading antes del primer valor`() = runTest {
        flowOf(1).asResult().test {
            assertEquals(Result.Loading, awaitItem())
            assertEquals(Result.Success(1), awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `asResult convierte un fallo aguas arriba en Error`() = runTest {
        flow<Int> { error("boom") }.asResult().test {
            assertEquals(Result.Loading, awaitItem())
            assertTrue(awaitItem() is Result.Error)
            awaitComplete()
        }
    }

    @Test
    fun `resultOf envuelve el valor devuelto en Success`() = runTest {
        assertEquals(Result.Success(42), resultOf { 42 })
    }

    @Test
    fun `resultOf captura la excepcion como Error`() = runTest {
        val result = resultOf { error("boom") }
        assertTrue(result is Result.Error)
    }

    @Test
    fun `resultOf relanza CancellationException en vez de tragarsela`() = runTest {
        try {
            resultOf { throw CancellationException("cancelado") }
            fail("Se esperaba que CancellationException se propagara")
        } catch (expected: CancellationException) {
            assertEquals("cancelado", expected.message)
        }
    }
}
