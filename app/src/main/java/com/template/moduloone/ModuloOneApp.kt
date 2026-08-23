package com.template.moduloone

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.navigation.compose.rememberNavController
import com.template.moduloone.navigation.ModuloOneNavHost

/**
 * Contenedor raiz de la app: aloja el unico NavHost y el unico SnackbarHost.
 *
 * Las features emiten IDENTIFICADORES de recurso, no texto. La resolucion a
 * String ocurre aqui, en composicion, que es lo que hace que el mensaje respete
 * la configuracion vigente. Es la misma regla que siguen los *ErrorReason: el
 * tipo viaja, el texto se resuelve en la frontera de presentacion.
 */
@Composable
fun ModuloOneApp(modifier: Modifier = Modifier) {
    RequestDebugNotificationPermission()

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    var pendingMessageRes by remember { mutableStateOf<Int?>(null) }
    val pendingMessage = pendingMessageRes?.let { stringResource(it) }

    LaunchedEffect(pendingMessage) {
        pendingMessage?.let {
            snackbarHostState.showSnackbar(it)
            pendingMessageRes = null
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding ->
        ModuloOneNavHost(
            navController = navController,
            onShowMessage = { messageRes -> pendingMessageRes = messageRes },
            modifier = Modifier.padding(innerPadding),
        )
    }
}

/**
 * Chucker y LeakCanary (debugImplementation-only) muestran su UI via notificaciones.
 * En Android 13+ eso requiere POST_NOTIFICATIONS en runtime; a diferencia de LeakCanary,
 * Chucker no se autosolicita el permiso, asi que lo pedimos aqui, solo en debug.
 */
@Composable
private fun RequestDebugNotificationPermission() {
    if (!BuildConfig.DEBUG || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return

    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {}

    LaunchedEffect(Unit) {
        val isGranted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!isGranted) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}
