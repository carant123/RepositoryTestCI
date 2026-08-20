package com.template.moduloone.feature.securestorage

import androidx.annotation.StringRes
import com.template.moduloone.R

/**
 * Traduce el motivo de error tipado a un recurso de texto, igual que
 * ProductFormErrorMessages.kt: el UiState no sabe de Android ni de idiomas.
 */
@get:StringRes
val SecureStorageErrorReason.messageRes: Int
    get() = when (this) {
        SecureStorageErrorReason.SAVE_FAILED -> R.string.secure_storage_error_save
        SecureStorageErrorReason.REVEAL_FAILED -> R.string.secure_storage_error_reveal
    }
