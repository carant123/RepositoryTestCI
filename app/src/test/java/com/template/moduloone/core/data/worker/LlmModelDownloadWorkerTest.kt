package com.template.moduloone.core.data.worker

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LlmModelDownloadWorkerTest {

    @Test
    fun `hay espacio si lo usable alcanza lo requerido`() {
        assertTrue(LlmModelDownloadWorker.hasEnoughSpace(usableBytes = 700L, requiredBytes = 600L))
    }

    @Test
    fun `hay espacio si lo usable es exactamente lo requerido`() {
        assertTrue(LlmModelDownloadWorker.hasEnoughSpace(usableBytes = 600L, requiredBytes = 600L))
    }

    @Test
    fun `no hay espacio si lo usable es menor a lo requerido`() {
        assertFalse(LlmModelDownloadWorker.hasEnoughSpace(usableBytes = 500L, requiredBytes = 600L))
    }
}
