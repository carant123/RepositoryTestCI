package com.template.moduloone.feature.aiassistant

import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.domain.repository.InsufficientStorageException
import com.template.moduloone.core.model.LlmModelStatus
import com.template.moduloone.core.testing.FakeAppLogger
import com.template.moduloone.core.testing.FakeLlmRepository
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
class AiAssistantViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule(StandardTestDispatcher())

    private fun viewModel(
        repository: FakeLlmRepository = FakeLlmRepository(),
        appLogger: FakeAppLogger = FakeAppLogger(),
    ) = AiAssistantViewModel(repository, appLogger)

    @Test
    fun `arranca en NotDownloaded si el repositorio dice que el modelo no esta listo`() = runTest {
        val target = viewModel(FakeLlmRepository(isModelReadyValue = false))
        advanceUntilIdle()

        assertEquals(LlmModelStatus.NotDownloaded, target.uiState.value.modelStatus)
    }

    @Test
    fun `arranca en Ready si el repositorio dice que el modelo ya esta listo`() = runTest {
        val target = viewModel(FakeLlmRepository(isModelReadyValue = true))
        advanceUntilIdle()

        assertEquals(LlmModelStatus.Ready, target.uiState.value.modelStatus)
    }

    @Test
    fun `onDownloadClick refleja el progreso emitido por el repositorio`() = runTest {
        val repository = FakeLlmRepository().apply {
            downloadEmissions = listOf(
                Result.Success(LlmModelStatus.Downloading(100L, 1000L)),
                Result.Success(LlmModelStatus.Downloading(500L, 1000L)),
                Result.Success(LlmModelStatus.Ready),
            )
        }
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onDownloadClick()
        advanceUntilIdle()

        assertEquals(LlmModelStatus.Ready, target.uiState.value.modelStatus)
        assertNull(target.uiState.value.errorReason)
    }

    @Test
    fun `onDownloadClick con error de espacio marca INSUFFICIENT_STORAGE y loguea`() = runTest {
        val repository = FakeLlmRepository().apply {
            downloadEmissions = listOf(Result.Error(InsufficientStorageException()))
        }
        val appLogger = FakeAppLogger()
        val target = viewModel(repository, appLogger)
        advanceUntilIdle()

        target.onDownloadClick()
        advanceUntilIdle()

        assertEquals(AiAssistantErrorReason.INSUFFICIENT_STORAGE, target.uiState.value.errorReason)
        assertEquals(1, appLogger.errors.size)
    }

    @Test
    fun `onDownloadClick con error generico marca DOWNLOAD_FAILED`() = runTest {
        val repository = FakeLlmRepository().apply {
            downloadEmissions = listOf(Result.Error(IllegalStateException("boom")))
        }
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onDownloadClick()
        advanceUntilIdle()

        assertEquals(AiAssistantErrorReason.DOWNLOAD_FAILED, target.uiState.value.errorReason)
    }

    @Test
    fun `onGenerateClick con modelo no listo no hace nada`() = runTest {
        val repository = FakeLlmRepository(isModelReadyValue = false)
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onPromptChange("hola")
        target.onGenerateClick()
        advanceUntilIdle()

        assertNull(repository.lastPrompt)
        assertFalse(target.uiState.value.isGenerating)
    }

    @Test
    fun `onGenerateClick con exito guarda la respuesta`() = runTest {
        val repository = FakeLlmRepository(isModelReadyValue = true).apply {
            generateResult = Result.Success("una respuesta")
        }
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onPromptChange("hola")
        target.onGenerateClick()
        advanceUntilIdle()

        assertEquals("hola", repository.lastPrompt)
        assertEquals("una respuesta", target.uiState.value.response)
        assertFalse(target.uiState.value.isGenerating)
    }

    @Test
    fun `onGenerateClick con error marca GENERATION_FAILED y deja un breadcrumb`() = runTest {
        val repository = FakeLlmRepository(isModelReadyValue = true).apply {
            generateResult = Result.Error(IllegalStateException("boom"))
        }
        val appLogger = FakeAppLogger()
        val target = viewModel(repository, appLogger)
        advanceUntilIdle()

        target.onPromptChange("hola")
        target.onGenerateClick()
        advanceUntilIdle()

        assertEquals(AiAssistantErrorReason.GENERATION_FAILED, target.uiState.value.errorReason)
        assertFalse(target.uiState.value.isGenerating)
        assertEquals(1, appLogger.events.size)
        assertTrue(appLogger.errors.isEmpty())
    }

    @Test
    fun `onPromptChange en blanco no dispara generacion`() = runTest {
        val repository = FakeLlmRepository(isModelReadyValue = true)
        val target = viewModel(repository)
        advanceUntilIdle()

        target.onPromptChange("   ")
        target.onGenerateClick()
        advanceUntilIdle()

        assertNull(repository.lastPrompt)
        assertTrue(target.uiState.value.response == null)
    }
}
