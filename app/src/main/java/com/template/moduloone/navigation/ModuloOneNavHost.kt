package com.template.moduloone.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import com.template.moduloone.feature.aiassistant.aiAssistantScreen
import com.template.moduloone.feature.aiassistant.navigateToAiAssistant
import com.template.moduloone.feature.home.HomeRoute
import com.template.moduloone.feature.home.homeScreen
import com.template.moduloone.feature.productform.navigateToProductForm
import com.template.moduloone.feature.productform.productFormGraph
import com.template.moduloone.feature.securestorage.navigateToSecureStorage
import com.template.moduloone.feature.securestorage.secureStorageScreen

/**
 * Unico NavHost de la app. Cada feature aporta su extension de NavGraphBuilder
 * y se registra aqui.
 */
@Composable
fun ModuloOneNavHost(
    navController: NavHostController,
    onShowMessage: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = HomeRoute,
        modifier = modifier,
    ) {
        homeScreen(
            onCreateProduct = navController::navigateToProductForm,
            onOpenSecureStorage = navController::navigateToSecureStorage,
            onOpenAiAssistant = navController::navigateToAiAssistant,
        )
        productFormGraph(
            navController = navController,
            // Salir del formulario descarta el grafo entero (y con el su
            // ViewModel), pero NO el borrador: eso es justo lo que permite
            // recuperarlo al volver a entrar.
            onFormFinished = {
                navController.popBackStack(route = HomeRoute, inclusive = false)
            },
            onShowMessage = onShowMessage,
        )
        secureStorageScreen()
        aiAssistantScreen()
    }
}
