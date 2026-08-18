package com.template.moduloone.core.data.repository

import com.template.moduloone.core.common.di.DispatcherProvider
import com.template.moduloone.core.common.error.ServiceException
import com.template.moduloone.core.common.result.Result
import com.template.moduloone.core.domain.repository.ProductRepository
import com.template.moduloone.core.model.Product
import com.template.moduloone.core.model.ProductVisibility
import com.template.moduloone.core.network.api.ProductApi
import com.template.moduloone.core.network.model.CreateProductRequest
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import retrofit2.HttpException
import java.io.IOException
import javax.inject.Inject

/**
 * Implementacion real sobre [ProductApi].
 *
 * Hoy NO esta enlazada en Hilt porque el endpoint no existe todavia; ver el
 * binding en DataModule. Se mantiene compilando y testeada para que el dia que
 * el backend este listo el cambio sea de una linea.
 *
 * Traduce los fallos de transporte a [ServiceException] para que ni el dominio
 * ni las features tengan que importar nada de Retrofit u OkHttp.
 */
class NetworkProductRepository @Inject constructor(
    private val productApi: ProductApi,
    private val dispatcherProvider: DispatcherProvider,
) : ProductRepository {

    override suspend fun createProduct(product: Product): Result<String> =
        withContext(dispatcherProvider.io) {
            try {
                val response = productApi.createProduct(product.toRequest())
                Result.Success(response.id)
            } catch (exception: HttpException) {
                Result.Error(ServiceException.Http(exception.code(), exception))
            } catch (exception: SerializationException) {
                Result.Error(ServiceException.Serialization(exception))
            } catch (exception: IOException) {
                Result.Error(ServiceException.Network(exception))
            }
        }
}

private fun Product.toRequest(): CreateProductRequest = CreateProductRequest(
    name = name,
    sku = sku,
    description = description,
    price = price.toPlainString(),
    currency = currency.name,
    quantity = quantity,
    category = category.name,
    published = visibility == ProductVisibility.PUBLISHED,
)
