package com.template.moduloone.core.domain.repository

import com.template.moduloone.core.model.ProductDraft
import kotlinx.coroutines.flow.Flow

/**
 * Borrador persistido del formulario de alta.
 *
 * Es lo que permite salir del formulario a medias y encontrarlo igual al
 * volver, incluso despues de cerrar la app.
 */
interface ProductDraftRepository {

    val draft: Flow<ProductDraft>

    suspend fun save(draft: ProductDraft)

    /** Se invoca tras un envio correcto; nunca en un fallo. */
    suspend fun clear()
}
