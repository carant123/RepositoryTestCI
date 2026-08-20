package com.template.moduloone.feature.home

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

fun NavGraphBuilder.homeScreen(
    onCreateProduct: () -> Unit,
    onOpenSecureStorage: () -> Unit,
) {
    composable<HomeRoute> {
        HomeScreen(onCreateProduct = onCreateProduct, onOpenSecureStorage = onOpenSecureStorage)
    }
}
