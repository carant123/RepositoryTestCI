package com.template.moduloone.feature.securestorage

import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.testing.FakeSecureStorageRepository
import com.template.moduloone.core.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SecureStorageViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    private fun viewModel(
        repository: FakeSecureStorageRepository = FakeSecureStorageRepository(),
    ) = SecureStorageViewModel(repository)

    @Test
    fun `arranca sin busy ni error`() = runTest {
        val target = viewModel()
        advanceUntilIdle()

        assertFalse(target.uiState.value.isBusy)
        assertNull(target.uiState.value.errorReason)
    }

    @Test
    fun `refleja hasSecret del repositorio al arrancar`() = runTest {
        val repository = FakeSecureStorageRepository(initialHasSecret = true)
        val target = viewModel(repository)
        advanceUntilIdle()

        assertTrue(target.uiState.value.hasStoredSecret)
    }

    @Test
    fun `onSaveClick con texto en blanco no hace nada`() = runTest {
        val repository = FakeSecureStorageRepository()
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onSaveClick()
        advanceUntilIdle()

        assertNull(repository.savedPlainText)
        assertFalse(target.uiState.value.isBusy)
    }

    @Test
    fun `onSaveClick guarda el secreto y limpia el input`() = runTest {
        val repository = FakeSecureStorageRepository()
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onSecretInputChange("mi secreto")
        target.onSaveClick()
        advanceUntilIdle()

        assertEquals("mi secreto", repository.savedPlainText)
        assertEquals("", target.uiState.value.secretInput)
        assertTrue(target.uiState.value.hasStoredSecret)
        assertFalse(target.uiState.value.isBusy)
    }

    @Test
    fun `onSaveClick con error de repositorio marca SAVE_FAILED`() = runTest {
        val repository = FakeSecureStorageRepository().apply {
            saveResult = Result.Error(IllegalStateException("boom"))
        }
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onSecretInputChange("mi secreto")
        target.onSaveClick()
        advanceUntilIdle()

        assertEquals(SecureStorageErrorReason.SAVE_FAILED, target.uiState.value.errorReason)
        assertFalse(target.uiState.value.isBusy)
    }

    @Test
    fun `onRevealClick con exito guarda el valor revelado`() = runTest {
        val repository = FakeSecureStorageRepository().apply {
            revealResult = Result.Success("valor-secreto")
        }
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onRevealClick()
        advanceUntilIdle()

        assertEquals("valor-secreto", target.uiState.value.revealedSecret)
    }

    @Test
    fun `onRevealClick con error marca REVEAL_FAILED`() = runTest {
        val repository = FakeSecureStorageRepository().apply {
            revealResult = Result.Error(IllegalStateException("boom"))
        }
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onRevealClick()
        advanceUntilIdle()

        assertEquals(SecureStorageErrorReason.REVEAL_FAILED, target.uiState.value.errorReason)
    }

    @Test
    fun `onClearClick borra el secreto y limpia el estado`() = runTest {
        val repository = FakeSecureStorageRepository(initialHasSecret = true).apply {
            revealResult = Result.Error(IllegalStateException("boom"))
        }
        val target = viewModel(repository)
        advanceUntilIdle()
        target.onRevealClick()
        advanceUntilIdle()
        assertEquals(SecureStorageErrorReason.REVEAL_FAILED, target.uiState.value.errorReason)

        target.onClearClick()
        advanceUntilIdle()

        assertEquals(1, repository.clearCallCount)
        assertNull(target.uiState.value.revealedSecret)
        assertEquals("", target.uiState.value.secretInput)
        assertFalse(target.uiState.value.hasStoredSecret)
        assertNull(target.uiState.value.errorReason)
    }
}
