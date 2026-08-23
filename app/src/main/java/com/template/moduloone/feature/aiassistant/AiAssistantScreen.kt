package com.template.moduloone.feature.aiassistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.template.moduloone.R
import com.template.moduloone.core.designsystem.theme.ModuloOneTheme
import com.template.moduloone.core.model.LlmModelStatus
import kotlin.math.roundToInt

@Composable
internal fun AiAssistantScreen(
    modifier: Modifier = Modifier,
    viewModel: AiAssistantViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    AiAssistantContent(
        uiState = uiState,
        onDownloadClick = viewModel::onDownloadClick,
        onPromptChange = viewModel::onPromptChange,
        onGenerateClick = viewModel::onGenerateClick,
        modifier = modifier,
    )
}

@Suppress("LongMethod")
@Composable
internal fun AiAssistantContent(
    uiState: AiAssistantUiState,
    onDownloadClick: () -> Unit,
    onPromptChange: (String) -> Unit,
    onGenerateClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.ai_assistant_title),
            style = MaterialTheme.typography.headlineSmall,
        )

        when (val status = uiState.modelStatus) {
            LlmModelStatus.NotDownloaded -> {
                Button(onClick = onDownloadClick) {
                    Text(stringResource(R.string.ai_assistant_download))
                }
            }

            is LlmModelStatus.Downloading -> {
                Text(stringResource(R.string.ai_assistant_downloading))
                val fraction = if (status.totalBytes > 0) {
                    (status.bytesDownloaded.toFloat() / status.totalBytes.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.size(DOWNLOAD_PROGRESS_SIZE_DP.dp),
                        strokeWidth = DOWNLOAD_PROGRESS_STROKE_DP.dp,
                    )
                    Text(
                        text = "${(fraction * PERCENT_MAX).roundToInt()}%",
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            }

            LlmModelStatus.Ready -> {
                OutlinedTextField(
                    value = uiState.prompt,
                    onValueChange = onPromptChange,
                    label = { Text(stringResource(R.string.ai_assistant_prompt_label)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(PROMPT_FIELD_HEIGHT_DP.dp),
                )
                Button(
                    onClick = onGenerateClick,
                    enabled = !uiState.isGenerating && uiState.prompt.isNotBlank(),
                ) {
                    if (uiState.isGenerating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(GENERATE_PROGRESS_SIZE_DP.dp),
                            strokeWidth = GENERATE_PROGRESS_STROKE_DP.dp,
                            color = LocalContentColor.current,
                        )
                    } else {
                        Text(stringResource(R.string.ai_assistant_generate))
                    }
                }
                uiState.response?.let { response ->
                    Text(
                        text = stringResource(R.string.ai_assistant_response_label, response),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
        }

        uiState.errorReason?.let { reason ->
            Text(
                text = stringResource(reason.messageRes),
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

private const val PROMPT_FIELD_HEIGHT_DP = 160
private const val DOWNLOAD_PROGRESS_SIZE_DP = 120
private const val DOWNLOAD_PROGRESS_STROKE_DP = 8
private const val PERCENT_MAX = 100
private const val GENERATE_PROGRESS_SIZE_DP = 20
private const val GENERATE_PROGRESS_STROKE_DP = 2

@Preview(showBackground = true)
@Composable
private fun AiAssistantContentPreview() {
    ModuloOneTheme {
        AiAssistantContent(
            uiState = AiAssistantUiState(
                modelStatus = LlmModelStatus.Ready,
                prompt = "Cuentame un chiste corto.",
                response = "Respuesta de ejemplo.",
            ),
            onDownloadClick = {},
            onPromptChange = {},
            onGenerateClick = {},
        )
    }
}
