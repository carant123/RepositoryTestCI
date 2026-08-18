package com.template.moduloone.core.data.datastore

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.google.protobuf.InvalidProtocolBufferException
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject

class ProductDraftSerializer @Inject constructor() : Serializer<ProductDraftProto> {

    override val defaultValue: ProductDraftProto = ProductDraftProto.getDefaultInstance()

    override suspend fun readFrom(input: InputStream): ProductDraftProto =
        try {
            ProductDraftProto.parseFrom(input)
        } catch (exception: InvalidProtocolBufferException) {
            throw CorruptionException("No se pudo leer product_draft.pb", exception)
        }

    override suspend fun writeTo(t: ProductDraftProto, output: OutputStream) = t.writeTo(output)
}
