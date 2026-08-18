package com.template.moduloone

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.template.moduloone.core.designsystem.theme.ModuloOneTheme
import com.template.moduloone.core.model.DarkThemeConfig
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val viewModel: MainActivityViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val systemInDarkTheme = isSystemInDarkTheme()

            ModuloOneTheme(
                darkTheme = shouldUseDarkTheme(uiState, systemInDarkTheme),
                dynamicColor = shouldUseDynamicColor(uiState),
            ) {
                ModuloOneApp()
            }
        }
    }
}

/**
 * Mientras las preferencias se cargan se respeta el ajuste del sistema, para no
 * provocar un parpadeo de tema en el arranque.
 */
private fun shouldUseDarkTheme(
    uiState: MainActivityUiState,
    systemInDarkTheme: Boolean,
): Boolean = when (uiState) {
    MainActivityUiState.Loading -> systemInDarkTheme
    is MainActivityUiState.Success -> when (uiState.userData.darkThemeConfig) {
        DarkThemeConfig.FOLLOW_SYSTEM -> systemInDarkTheme
        DarkThemeConfig.LIGHT -> false
        DarkThemeConfig.DARK -> true
    }
}

private fun shouldUseDynamicColor(uiState: MainActivityUiState): Boolean = when (uiState) {
    MainActivityUiState.Loading -> true
    is MainActivityUiState.Success -> uiState.userData.useDynamicColor
}
