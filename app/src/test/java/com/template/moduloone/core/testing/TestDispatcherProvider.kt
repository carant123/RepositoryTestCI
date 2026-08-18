package com.template.moduloone.core.testing

import com.template.moduloone.core.common.di.DispatcherProvider
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.TestDispatcher

/**
 * Sustituye los tres dispatchers reales por el [TestDispatcher] del test, que es
 * justo el motivo por el que los repositorios inyectan [DispatcherProvider] en
 * vez de nombrar `Dispatchers.IO` directamente.
 */
class TestDispatcherProvider(testDispatcher: TestDispatcher) : DispatcherProvider {
    override val main: CoroutineDispatcher = testDispatcher
    override val io: CoroutineDispatcher = testDispatcher
    override val default: CoroutineDispatcher = testDispatcher
}
