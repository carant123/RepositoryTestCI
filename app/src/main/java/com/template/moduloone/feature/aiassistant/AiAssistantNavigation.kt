package com.template.moduloone.feature.aiassistant

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import kotlinx.serialization.Serializable

@Serializable
data object AiAssistantRoute

fun NavGraphBuilder.aiAssistantScreen() {
    composable<AiAssistantRoute> {
        AiAssistantScreen()
    }
}

fun NavController.navigateToAiAssistant() = navigate(AiAssistantRoute)
