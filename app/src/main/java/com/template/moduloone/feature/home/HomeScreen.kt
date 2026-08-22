package com.template.moduloone.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.template.moduloone.R
import com.template.moduloone.core.designsystem.theme.ModuloOneTheme

/**
 * Pantalla de entrada. Existe sobre todo para dar un sitio al que salir desde el
 * formulario: sin ella no habria forma de comprobar que el borrador se recupera
 * al volver a entrar.
 */
@Composable
internal fun HomeScreen(
    onCreateProduct: () -> Unit,
    onOpenSecureStorage: () -> Unit,
    onOpenAiAssistant: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.home_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        Button(onClick = onCreateProduct) {
            Text(text = stringResource(R.string.home_create_product))
        }
        Button(onClick = onOpenSecureStorage) {
            Text(text = stringResource(R.string.home_open_secure_storage))
        }
        Button(onClick = onOpenAiAssistant) {
            Text(text = stringResource(R.string.home_open_ai_assistant))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenPreview() {
    ModuloOneTheme {
        HomeScreen(onCreateProduct = {}, onOpenSecureStorage = {}, onOpenAiAssistant = {})
    }
}
