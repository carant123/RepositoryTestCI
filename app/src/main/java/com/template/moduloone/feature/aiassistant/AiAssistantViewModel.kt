package com.template.moduloone.feature.aiassistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.template.moduloone.core.common.logging.AppLogger
import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.domain.repository.InsufficientStorageException
import com.template.moduloone.core.domain.repository.LlmRepository
import com.template.moduloone.core.model.LlmModelStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class AiAssistantViewModel @Inject constructor(
    private val repository: LlmRepository,
    private val appLogger: AppLogger,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AiAssistantUiState())
    val uiState: StateFlow<AiAssistantUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            if (repository.isModelReady()) {
                _uiState.update { it.copy(modelStatus = LlmModelStatus.Ready) }
            }
        }
    }

    fun onDownloadClick() {
        viewModelScope.launch {
            repository.downloadModel().collect { result ->
                when (result) {
                    is Result.Success -> _uiState.update {
                        it.copy(modelStatus = result.data, errorReason = null)
                    }

                    is Result.Error -> {
                        appLogger.logError(result.exception, "AiAssistant: descarga de modelo fallo")
                        _uiState.update {
                            it.copy(
                                errorReason = if (result.exception is InsufficientStorageException) {
                                    AiAssistantErrorReason.INSUFFICIENT_STORAGE
                                } else {
                                    AiAssistantErrorReason.DOWNLOAD_FAILED
                                },
                            )
                        }
                    }

                    Result.Loading -> Unit
                }
            }
        }
    }

    fun onPromptChange(value: String) {
        _uiState.update { it.copy(prompt = value, errorReason = null) }
    }

    fun onGenerateClick() {
        val currentState = _uiState.value
        if (currentState.prompt.isBlank() || currentState.modelStatus != LlmModelStatus.Ready) {
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isGenerating = true, errorReason = null, response = null) }
            when (val result = repository.generateResponse(currentState.prompt)) {
                is Result.Success -> _uiState.update {
                    it.copy(isGenerating = false, response = result.data)
                }

                is Result.Error -> {
                    appLogger.logEvent("AiAssistant: usuario vio error de generacion")
                    _uiState.update {
                        it.copy(isGenerating = false, errorReason = AiAssistantErrorReason.GENERATION_FAILED)
                    }
                }

                Result.Loading -> Unit
            }
        }
    }
}
