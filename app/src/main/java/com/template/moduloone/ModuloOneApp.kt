package com.template.moduloone

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.rememberNavController
import com.template.moduloone.navigation.ModuloOneNavHost

/**
 * Contenedor raiz de la app: aloja el unico NavHost del proyecto.
 *
 * Cuando existan varias features, aqui es donde se ensamblan como lambdas los
 * callbacks de navegacion entre ellas; una feature nunca llama directamente a la
 * navegacion de otra.
 */
@Composable
fun ModuloOneApp(modifier: Modifier = Modifier) {
    val navController = rememberNavController()

    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        ModuloOneNavHost(
            navController = navController,
            modifier = Modifier.padding(innerPadding),
        )
    }
}
