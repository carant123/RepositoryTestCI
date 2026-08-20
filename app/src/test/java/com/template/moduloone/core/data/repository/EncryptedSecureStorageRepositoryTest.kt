package com.template.moduloone.core.data.repository

import androidx.datastore.preferences.core.emptyPreferences
import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.testing.FakeDataStore
import com.template.moduloone.core.testing.FakeSecretCipher
import com.template.moduloone.core.testing.TestDispatcherProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EncryptedSecureStorageRepositoryTest {

    private val dataStore = FakeDataStore(emptyPreferences())
    private val dispatcherProvider = TestDispatcherProvider(UnconfinedTestDispatcher())

    private fun repository(cipher: FakeSecretCipher = FakeSecretCipher()) =
        EncryptedSecureStorageRepository(dataStore, cipher, dispatcherProvider)

    @Test
    fun `sin secreto guardado hasSecret emite false`() = runTest {
        val target = repository()

        assertFalse(target.hasSecret.first())
    }

    @Test
    fun `saveSecret guarda el payload cifrado y hasSecret pasa a true`() = runTest {
        val target = repository()

        val result = target.saveSecret("hola mundo")

        assertTrue(result is Result.Success)
        assertTrue(target.hasSecret.first())
    }

    @Test
    fun `revealSecret descifra exactamente lo que se guardo`() = runTest {
        val target = repository()
        target.saveSecret("secreto de prueba")

        val result = target.revealSecret()

        assertTrue(result is Result.Success)
        assertEquals("secreto de prueba", (result as Result.Success).data)
    }

    @Test
    fun `revealSecret sin nada guardado devuelve Error`() = runTest {
        val target = repository()

        val result = target.revealSecret()

        assertTrue(result is Result.Error)
    }

    @Test
    fun `saveSecret propaga el error del cipher como Result Error`() = runTest {
        val target = repository(cipher = FakeSecretCipher(failWith = IllegalStateException("boom")))

        val result = target.saveSecret("x")

        assertTrue(result is Result.Error)
    }

    @Test
    fun `clearSecret borra el secreto y hasSecret vuelve a false`() = runTest {
        val target = repository()
        target.saveSecret("temporal")

        target.clearSecret()

        assertFalse(target.hasSecret.first())
    }
}
