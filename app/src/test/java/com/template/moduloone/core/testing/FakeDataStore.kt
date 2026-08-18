package com.template.moduloone.core.testing

import androidx.datastore.core.DataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * DataStore en memoria, escrito a mano en lugar de mockear.
 *
 * Evita tocar disco y hace los tests de repositorio deterministas y sin
 * Robolectric.
 */
class FakeDataStore<T>(initialValue: T) : DataStore<T> {

    private val state = MutableStateFlow(initialValue)

    override val data: Flow<T> = state.asStateFlow()

    override suspend fun updateData(transform: suspend (t: T) -> T): T {
        val updated = transform(state.value)
        state.value = updated
        return updated
    }
}
