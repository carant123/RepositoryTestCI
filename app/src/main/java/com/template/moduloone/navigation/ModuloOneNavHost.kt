package com.template.moduloone.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost

/**
 * Unico NavHost de la app.
 *
 * Cada feature aporta su propia extension de `NavGraphBuilder` y se registra
 * aqui; hoy solo existe el destino placeholder.
 */
@Composable
fun ModuloOneNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = PlaceholderRoute,
        modifier = modifier,
    ) {
        placeholderScreen()
    }
}
