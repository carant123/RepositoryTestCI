package com.template.moduloone.feature.securestorage

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object SecureStorageRoute

fun NavGraphBuilder.secureStorageScreen() {
    composable<SecureStorageRoute> {
        SecureStorageScreen()
    }
}

fun NavController.navigateToSecureStorage() = navigate(SecureStorageRoute)
