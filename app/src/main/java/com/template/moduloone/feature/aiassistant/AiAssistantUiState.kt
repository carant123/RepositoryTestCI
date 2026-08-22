package com.template.moduloone.feature.aiassistant

import androidx.compose.runtime.Immutable
import com.template.moduloone.core.model.LlmModelStatus

@Immutable
data class AiAssistantUiState(
    val modelStatus: LlmModelStatus = LlmModelStatus.NotDownloaded,
    val prompt: String = "",
    val isGenerating: Boolean = false,
    val response: String? = null,
    val errorReason: AiAssistantErrorReason? = null,
)

enum class AiAssistantErrorReason {
    DOWNLOAD_FAILED,
    INSUFFICIENT_STORAGE,
    GENERATION_FAILED,
}
