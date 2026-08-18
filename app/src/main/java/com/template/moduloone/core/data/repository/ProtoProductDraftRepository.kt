package com.template.moduloone.core.data.repository

import androidx.datastore.core.DataStore
import com.template.moduloone.core.data.datastore.CurrencyProto
import com.template.moduloone.core.data.datastore.ProductCategoryProto
import com.template.moduloone.core.data.datastore.ProductDraftProto
import com.template.moduloone.core.domain.repository.ProductDraftRepository
import com.template.moduloone.core.model.Currency
import com.template.moduloone.core.model.ProductCategory
import com.template.moduloone.core.model.ProductDraft
import com.template.moduloone.core.model.ProductVisibility
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * Borrador sobre Proto DataStore. Unica clase que conoce el formato proto del
 * borrador; hacia fuera solo circula [ProductDraft].
 */
class ProtoProductDraftRepository @Inject constructor(
    private val dataStore: DataStore<ProductDraftProto>,
) : ProductDraftRepository {

    override val draft: Flow<ProductDraft> = dataStore.data.map(ProductDraftProto::toDomain)

    override suspend fun save(draft: ProductDraft) {
        dataStore.updateData { draft.toProto() }
    }

    override suspend fun clear() {
        dataStore.updateData { ProductDraftProto.getDefaultInstance() }
    }
}

private fun ProductDraftProto.toDomain(): ProductDraft = ProductDraft(
    name = name,
    sku = sku,
    description = description,
    price = price,
    currency = currency.toDomain(),
    quantity = quantity,
    category = category.toDomainOrNull(),
    visibility = if (published) ProductVisibility.PUBLISHED else ProductVisibility.DRAFT,
    lastStep = lastStep,
)

private fun ProductDraft.toProto(): ProductDraftProto = ProductDraftProto.newBuilder()
    .setName(name)
    .setSku(sku)
    .setDescription(description)
    .setPrice(price)
    .setCurrency(currency.toProto())
    .setQuantity(quantity)
    .setCategory(category.toProto())
    .setPublished(visibility == ProductVisibility.PUBLISHED)
    .setLastStep(lastStep)
    .build()

private fun CurrencyProto.toDomain(): Currency = when (this) {
    CurrencyProto.CURRENCY_USD -> Currency.USD
    CurrencyProto.CURRENCY_PEN -> Currency.PEN
    // UNSPECIFIED (defecto de proto3) y UNRECOGNIZED caen en el valor por defecto.
    else -> Currency.EUR
}

private fun Currency.toProto(): CurrencyProto = when (this) {
    Currency.EUR -> CurrencyProto.CURRENCY_EUR
    Currency.USD -> CurrencyProto.CURRENCY_USD
    Currency.PEN -> CurrencyProto.CURRENCY_PEN
}

private fun ProductCategoryProto.toDomainOrNull(): ProductCategory? = when (this) {
    ProductCategoryProto.PRODUCT_CATEGORY_ELECTRONICS -> ProductCategory.ELECTRONICS
    ProductCategoryProto.PRODUCT_CATEGORY_CLOTHING -> ProductCategory.CLOTHING
    ProductCategoryProto.PRODUCT_CATEGORY_FOOD -> ProductCategory.FOOD
    ProductCategoryProto.PRODUCT_CATEGORY_HOME -> ProductCategory.HOME
    // Sin categoria elegida todavia.
    else -> null
}

private fun ProductCategory?.toProto(): ProductCategoryProto = when (this) {
    ProductCategory.ELECTRONICS -> ProductCategoryProto.PRODUCT_CATEGORY_ELECTRONICS
    ProductCategory.CLOTHING -> ProductCategoryProto.PRODUCT_CATEGORY_CLOTHING
    ProductCategory.FOOD -> ProductCategoryProto.PRODUCT_CATEGORY_FOOD
    ProductCategory.HOME -> ProductCategoryProto.PRODUCT_CATEGORY_HOME
    null -> ProductCategoryProto.PRODUCT_CATEGORY_UNSPECIFIED
}
