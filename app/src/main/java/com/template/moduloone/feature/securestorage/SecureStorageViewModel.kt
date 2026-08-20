package com.template.moduloone.feature.securestorage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.domain.repository.SecureStorageRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SecureStorageViewModel @Inject constructor(
    private val repository: SecureStorageRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SecureStorageUiState())
    val uiState: StateFlow<SecureStorageUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.hasSecret.collect { hasSecret ->
                _uiState.update {
                    it.copy(
                        hasStoredSecret = hasSecret,
                        revealedSecret = if (hasSecret) it.revealedSecret else null,
                    )
                }
            }
        }
    }

    fun onSecretInputChange(value: String) {
        _uiState.update { it.copy(secretInput = value, errorReason = null) }
    }

    fun onSaveClick() {
        val input = _uiState.value.secretInput
        if (input.isBlank()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorReason = null) }
            when (val result = repository.saveSecret(input)) {
                is Result.Success -> _uiState.update {
                    it.copy(isBusy = false, secretInput = "", revealedSecret = null)
                }

                is Result.Error -> _uiState.update {
                    it.copy(isBusy = false, errorReason = SecureStorageErrorReason.SAVE_FAILED)
                }

                Result.Loading -> Unit
            }
        }
    }

    fun onRevealClick() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorReason = null) }
            when (val result = repository.revealSecret()) {
                is Result.Success -> _uiState.update {
                    it.copy(isBusy = false, revealedSecret = result.data)
                }

                is Result.Error -> _uiState.update {
                    it.copy(isBusy = false, errorReason = SecureStorageErrorReason.REVEAL_FAILED)
                }

                Result.Loading -> Unit
            }
        }
    }

    fun onClearClick() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, errorReason = null) }
            repository.clearSecret()
            _uiState.update { it.copy(isBusy = false, revealedSecret = null, secretInput = "") }
        }
    }
}
