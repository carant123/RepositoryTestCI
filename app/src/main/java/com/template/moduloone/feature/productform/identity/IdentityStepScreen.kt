package com.template.moduloone.feature.productform.identity

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import com.template.moduloone.R
import com.template.moduloone.core.designsystem.theme.ModuloOneTheme
import com.template.moduloone.core.domain.validation.IdentityErrors
import com.template.moduloone.feature.productform.ProductFormEvent
import com.template.moduloone.feature.productform.ProductFormStep
import com.template.moduloone.feature.productform.ProductFormUiState
import com.template.moduloone.feature.productform.ProductFormViewModel
import com.template.moduloone.feature.productform.components.FormTextField
import com.template.moduloone.feature.productform.components.ProductFormStepScaffold
import com.template.moduloone.feature.productform.messageRes

@Composable
internal fun IdentityStepRoute(
    graphEntry: NavBackStackEntry,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onShowMessage: (Int) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProductFormViewModel = hiltViewModel(graphEntry),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // El efecto tiene clave Unit y por tanto no se reinicia: capturar la lambda
    // directamente la congelaria en su valor de la primera composicion.
    // rememberUpdatedState mantiene viva siempre la ultima.
    val currentOnShowMessage by rememberUpdatedState(onShowMessage)

    // El aviso de borrador recuperado se emite al abrir el formulario, que es
    // cuando esta pantalla esta visible. Recogerlo aqui evita duplicar la
    // suscripcion en los tres pasos.
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            if (event is ProductFormEvent.DraftRestored) {
                currentOnShowMessage(R.string.product_form_draft_restored)
            }
        }
    }

    val state = uiState as? ProductFormUiState.Editing ?: return

    IdentityStepContent(
        name = state.draft.name,
        sku = state.draft.sku,
        description = state.draft.description,
        errors = state.identityErrors,
        onNameChange = viewModel::onNameChange,
        onSkuChange = viewModel::onSkuChange,
        onDescriptionChange = viewModel::onDescriptionChange,
        onNext = { if (viewModel.onStepConfirmed(ProductFormStep.IDENTITY)) onNext() },
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
internal fun IdentityStepContent(
    name: String,
    sku: String,
    description: String,
    errors: IdentityErrors,
    onNameChange: (String) -> Unit,
    onSkuChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ProductFormStepScaffold(
        title = stringResource(R.string.product_form_identity_title),
        stepNumber = 1,
        primaryActionLabel = stringResource(R.string.product_form_next),
        onPrimaryAction = onNext,
        onBack = onBack,
        modifier = modifier,
    ) {
        FormTextField(
            value = name,
            onValueChange = onNameChange,
            label = stringResource(R.string.product_form_field_name),
            errorMessageRes = errors.name?.messageRes,
        )
        FormTextField(
            value = sku,
            onValueChange = onSkuChange,
            label = stringResource(R.string.product_form_field_sku),
            errorMessageRes = errors.sku?.messageRes,
        )
        FormTextField(
            value = description,
            onValueChange = onDescriptionChange,
            label = stringResource(R.string.product_form_field_description),
            errorMessageRes = errors.description?.messageRes,
            singleLine = false,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun IdentityStepContentPreview() {
    ModuloOneTheme {
        IdentityStepContent(
            name = "Teclado mecanico",
            sku = "KB-001",
            description = "Switches lineales",
            errors = IdentityErrors(),
            onNameChange = {},
            onSkuChange = {},
            onDescriptionChange = {},
            onNext = {},
            onBack = {},
        )
    }
}
