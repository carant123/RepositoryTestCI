package com.template.moduloone.feature.securestorage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.template.moduloone.R
import com.template.moduloone.core.designsystem.theme.ModuloOneTheme

@Composable
internal fun SecureStorageScreen(
    modifier: Modifier = Modifier,
    viewModel: SecureStorageViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    SecureStorageContent(
        uiState = uiState,
        onSecretInputChange = viewModel::onSecretInputChange,
        onSaveClick = viewModel::onSaveClick,
        onRevealClick = viewModel::onRevealClick,
        onClearClick = viewModel::onClearClick,
        modifier = modifier,
    )
}

@Composable
internal fun SecureStorageContent(
    uiState: SecureStorageUiState,
    onSecretInputChange: (String) -> Unit,
    onSaveClick: () -> Unit,
    onRevealClick: () -> Unit,
    onClearClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.secure_storage_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        OutlinedTextField(
            value = uiState.secretInput,
            onValueChange = onSecretInputChange,
            label = { Text(stringResource(R.string.secure_storage_input_label)) },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = onSaveClick,
            enabled = !uiState.isBusy && uiState.secretInput.isNotBlank(),
        ) {
            Text(stringResource(R.string.secure_storage_save))
        }
        Button(
            onClick = onRevealClick,
            enabled = !uiState.isBusy && uiState.hasStoredSecret,
        ) {
            Text(stringResource(R.string.secure_storage_reveal))
        }
        Button(
            onClick = onClearClick,
            enabled = !uiState.isBusy && uiState.hasStoredSecret,
        ) {
            Text(stringResource(R.string.secure_storage_clear))
        }
        uiState.revealedSecret?.let { revealed ->
            Text(text = stringResource(R.string.secure_storage_revealed_label, revealed))
        }
        uiState.errorReason?.let { reason ->
            Text(
                text = stringResource(reason.messageRes),
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SecureStorageContentPreview() {
    ModuloOneTheme {
        SecureStorageContent(
            uiState = SecureStorageUiState(hasStoredSecret = true, revealedSecret = "demo"),
            onSecretInputChange = {},
            onSaveClick = {},
            onRevealClick = {},
            onClearClick = {},
        )
    }
}
