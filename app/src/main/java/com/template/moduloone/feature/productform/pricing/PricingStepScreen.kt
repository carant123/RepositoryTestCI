package com.template.moduloone.feature.productform.pricing

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import com.template.moduloone.R
import com.template.moduloone.core.designsystem.theme.ModuloOneTheme
import com.template.moduloone.core.domain.validation.PricingErrors
import com.template.moduloone.core.model.Currency
import com.template.moduloone.feature.productform.ProductFormStep
import com.template.moduloone.feature.productform.ProductFormUiState
import com.template.moduloone.feature.productform.ProductFormViewModel
import com.template.moduloone.feature.productform.components.FormChoiceRow
import com.template.moduloone.feature.productform.components.FormTextField
import com.template.moduloone.feature.productform.components.ProductFormStepScaffold
import com.template.moduloone.feature.productform.messageRes
import kotlinx.collections.immutable.toImmutableList

@Composable
internal fun PricingStepRoute(
    graphEntry: NavBackStackEntry,
    onNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProductFormViewModel = hiltViewModel(graphEntry),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val state = uiState as? ProductFormUiState.Editing ?: return

    PricingStepContent(
        price = state.draft.price,
        currency = state.draft.currency,
        quantity = state.draft.quantity,
        errors = state.pricingErrors,
        onPriceChange = viewModel::onPriceChange,
        onCurrencyChange = viewModel::onCurrencyChange,
        onQuantityChange = viewModel::onQuantityChange,
        onNext = { if (viewModel.onStepConfirmed(ProductFormStep.PRICING)) onNext() },
        onBack = onBack,
        modifier = modifier,
    )
}

@Composable
internal fun PricingStepContent(
    price: String,
    currency: Currency,
    quantity: String,
    errors: PricingErrors,
    onPriceChange: (String) -> Unit,
    onCurrencyChange: (Currency) -> Unit,
    onQuantityChange: (String) -> Unit,
    onNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ProductFormStepScaffold(
        title = stringResource(R.string.product_form_pricing_title),
        stepNumber = 2,
        primaryActionLabel = stringResource(R.string.product_form_next),
        onPrimaryAction = onNext,
        onBack = onBack,
        modifier = modifier,
    ) {
        FormTextField(
            value = price,
            onValueChange = onPriceChange,
            label = stringResource(R.string.product_form_field_price),
            errorMessageRes = errors.price?.messageRes,
            keyboardType = KeyboardType.Decimal,
        )
        FormChoiceRow(
            label = stringResource(R.string.product_form_field_currency),
            options = Currency.entries.toImmutableList(),
            selected = currency,
            onSelect = onCurrencyChange,
            optionLabel = { it.name },
        )
        FormTextField(
            value = quantity,
            onValueChange = onQuantityChange,
            label = stringResource(R.string.product_form_field_quantity),
            errorMessageRes = errors.quantity?.messageRes,
            keyboardType = KeyboardType.Number,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PricingStepContentPreview() {
    ModuloOneTheme {
        PricingStepContent(
            price = "49.90",
            currency = Currency.EUR,
            quantity = "12",
            errors = PricingErrors(),
            onPriceChange = {},
            onCurrencyChange = {},
            onQuantityChange = {},
            onNext = {},
            onBack = {},
        )
    }
}
