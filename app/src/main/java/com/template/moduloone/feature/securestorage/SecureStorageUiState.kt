package com.template.moduloone.feature.securestorage

import androidx.compose.runtime.Immutable

@Immutable
data class SecureStorageUiState(
    val secretInput: String = "",
    val hasStoredSecret: Boolean = false,
    val revealedSecret: String? = null,
    val isBusy: Boolean = false,
    val errorReason: SecureStorageErrorReason? = null,
)

enum class SecureStorageErrorReason {
    SAVE_FAILED,
    REVEAL_FAILED,
}
