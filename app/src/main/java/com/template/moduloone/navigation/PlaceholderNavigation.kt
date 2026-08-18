package com.template.moduloone.navigation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.template.moduloone.R
import com.template.moduloone.core.designsystem.theme.ModuloOneTheme
import kotlinx.serialization.Serializable

/**
 * ANDAMIO TEMPORAL.
 *
 * Un NavHost exige un `startDestination` y todavia no existe ninguna feature.
 * La primera feature que se implemente debe sustituir este destino y borrar
 * este fichero; no es un patron a copiar.
 */
@Serializable
data object PlaceholderRoute

fun NavGraphBuilder.placeholderScreen() {
    composable<PlaceholderRoute> {
        PlaceholderScreen()
    }
}

@Composable
internal fun PlaceholderScreen(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.placeholder_title),
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            text = stringResource(R.string.placeholder_body),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PlaceholderScreenPreview() {
    ModuloOneTheme {
        PlaceholderScreen()
    }
}
