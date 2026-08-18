package com.template.moduloone.feature.productform

import androidx.compose.runtime.remember
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.template.moduloone.feature.productform.identity.IdentityStepRoute
import com.template.moduloone.feature.productform.pricing.PricingStepRoute
import com.template.moduloone.feature.productform.review.ReviewStepRoute
import kotlinx.serialization.Serializable

@Serializable
data object ProductFormGraph

@Serializable
internal data object IdentityStep

@Serializable
internal data object PricingStep

@Serializable
internal data object ReviewStep

fun NavController.navigateToProductForm() = navigate(ProductFormGraph)

/**
 * Grafo anidado de los tres pasos.
 *
 * Cada pantalla resuelve su ViewModel contra el NavBackStackEntry del GRAFO, no
 * el suyo propio: asi los tres pasos comparten una unica instancia, que muere al
 * salir del grafo entero. Es lo que evita un singleton o pasar el estado por
 * argumentos de navegacion.
 *
 * Se pasa el entry del grafo, no el ViewModel ya resuelto, porque reenviar un
 * ViewModel de un composable a otro es justo lo que prohibe la regla
 * ViewModelForwarding de compose-rules.
 */
fun NavGraphBuilder.productFormGraph(
    navController: NavHostController,
    onFormFinished: () -> Unit,
    onShowMessage: (Int) -> Unit,
) {
    navigation<ProductFormGraph>(startDestination = IdentityStep) {
        composable<IdentityStep> { entry ->
            val graphEntry = remember(entry) { navController.getBackStackEntry(ProductFormGraph) }
            IdentityStepRoute(
                graphEntry = graphEntry,
                onNext = { navController.navigate(PricingStep) },
                onBack = onFormFinished,
                onShowMessage = onShowMessage,
            )
        }
        composable<PricingStep> { entry ->
            val graphEntry = remember(entry) { navController.getBackStackEntry(ProductFormGraph) }
            PricingStepRoute(
                graphEntry = graphEntry,
                onNext = { navController.navigate(ReviewStep) },
                onBack = { navController.popBackStack() },
            )
        }
        composable<ReviewStep> { entry ->
            val graphEntry = remember(entry) { navController.getBackStackEntry(ProductFormGraph) }
            ReviewStepRoute(
                graphEntry = graphEntry,
                onFinish = onFormFinished,
                onBack = { navController.popBackStack() },
                onShowMessage = onShowMessage,
            )
        }
    }
}
