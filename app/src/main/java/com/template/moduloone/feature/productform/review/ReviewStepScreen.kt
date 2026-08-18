package com.template.moduloone.feature.productform.review

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import com.template.moduloone.R
import com.template.moduloone.core.designsystem.theme.ModuloOneTheme
import com.template.moduloone.core.domain.validation.ClassificationErrors
import com.template.moduloone.core.model.ProductCategory
import com.template.moduloone.core.model.ProductDraft
import com.template.moduloone.core.model.ProductVisibility
import com.template.moduloone.feature.productform.ProductFormEvent
import com.template.moduloone.feature.productform.ProductFormUiState
import com.template.moduloone.feature.productform.ProductFormViewModel
import com.template.moduloone.feature.productform.components.FormChoiceRow
import com.template.moduloone.feature.productform.components.ProductFormStepScaffold
import com.template.moduloone.feature.productform.messageRes
import kotlinx.collections.immutable.toImmutableList

@Composable
internal fun ReviewStepRoute(
    graphEntry: NavBackStackEntry,
    onFinish: () -> Unit,
    onBack: () -> Unit,
    onShowMessage: (Int) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProductFormViewModel = hiltViewModel(graphEntry),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // El efecto tiene clave Unit y por tanto no se reinicia: capturar las
    // lambdas directamente las congelaria en su valor de la primera
    // composicion. rememberUpdatedState mantiene vivas siempre las ultimas.
    val currentOnFinish by rememberUpdatedState(onFinish)
    val currentOnShowMessage by rememberUpdatedState(onShowMessage)

    // El envio solo se dispara desde aqui, asi que aqui se recogen su exito y
    // su fallo. En el fallo NO se navega: el borrador sigue intacto para que el
    // usuario pueda reintentar sin volver a teclear nada.
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ProductFormEvent.Submitted -> {
                    currentOnShowMessage(R.string.product_form_submit_success)
                    currentOnFinish()
                }

                is ProductFormEvent.SubmissionFailed -> {
                    currentOnShowMessage(event.reason.messageRes)
                }

                ProductFormEvent.DraftRestored -> Unit
            }
        }
    }

    val state = uiState as? ProductFormUiState.Editing ?: return

    ReviewStepContent(
        draft = state.draft,
        errors = state.classificationErrors,
        isSubmitting = state.isSubmitting,
        onCategoryChange = viewModel::onCategoryChange,
        onVisibilityChange = viewModel::onVisibilityChange,
        onSubmit = viewModel::onSubmit,
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
internal fun ReviewStepContent(
    draft: ProductDraft,
    errors: ClassificationErrors,
    isSubmitting: Boolean,
    onCategoryChange: (ProductCategory) -> Unit,
    onVisibilityChange: (ProductVisibility) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ProductFormStepScaffold(
        title = stringResource(R.string.product_form_review_title),
        stepNumber = 3,
        primaryActionLabel = stringResource(R.string.product_form_submit),
        onPrimaryAction = onSubmit,
        onBack = onBack,
        modifier = modifier,
        isBusy = isSubmitting,
    ) {
        FormChoiceRow(
            label = stringResource(R.string.product_form_field_category),
            options = ProductCategory.entries.toImmutableList(),
            selected = draft.category,
            onSelect = onCategoryChange,
            optionLabel = { it.name },
            errorMessageRes = errors.category?.messageRes,
        )

        Text(text = stringResource(R.string.product_form_field_visibility))
        Switch(
            checked = draft.visibility == ProductVisibility.PUBLISHED,
            onCheckedChange = { checked ->
                onVisibilityChange(
                    if (checked) ProductVisibility.PUBLISHED else ProductVisibility.DRAFT,
                )
            },
        )

        DraftSummaryCard(draft = draft)
    }
}

@Composable
private fun DraftSummaryCard(draft: ProductDraft, modifier: Modifier = Modifier) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = stringResource(R.string.product_form_summary_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(text = stringResource(R.string.product_form_summary_name, draft.name))
            Text(text = stringResource(R.string.product_form_summary_sku, draft.sku))
            Text(
                text = stringResource(
                    R.string.product_form_summary_price,
                    draft.price,
                    draft.currency.name,
                ),
            )
            Text(text = stringResource(R.string.product_form_summary_quantity, draft.quantity))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ReviewStepContentPreview() {
    ModuloOneTheme {
        ReviewStepContent(
            draft = ProductDraft(
                name = "Teclado mecanico",
                sku = "KB-001",
                price = "49.90",
                quantity = "12",
                category = ProductCategory.ELECTRONICS,
            ),
            errors = ClassificationErrors(),
            isSubmitting = false,
            onCategoryChange = {},
            onVisibilityChange = {},
            onSubmit = {},
            onBack = {},
        )
    }
}
