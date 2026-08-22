package com.template.moduloone.feature.aiassistant

import androidx.annotation.StringRes
import com.template.moduloone.R

@get:StringRes
val AiAssistantErrorReason.messageRes: Int
    get() = when (this) {
        AiAssistantErrorReason.DOWNLOAD_FAILED -> R.string.ai_assistant_error_download
        AiAssistantErrorReason.INSUFFICIENT_STORAGE -> R.string.ai_assistant_error_storage
        AiAssistantErrorReason.GENERATION_FAILED -> R.string.ai_assistant_error_generation
    }
