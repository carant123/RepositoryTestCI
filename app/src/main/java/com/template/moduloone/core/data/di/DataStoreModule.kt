package com.template.moduloone.core.data.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.dataStoreFile
import com.template.moduloone.core.common.di.ApplicationScope
import com.template.moduloone.core.data.datastore.ProductDraftProto
import com.template.moduloone.core.data.datastore.ProductDraftSerializer
import com.template.moduloone.core.data.datastore.UserPreferences
import com.template.moduloone.core.data.datastore.UserPreferencesSerializer
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {

    @Provides
    @Singleton
    fun providesUserPreferencesDataStore(
        @ApplicationContext context: Context,
        @ApplicationScope scope: CoroutineScope,
        serializer: UserPreferencesSerializer,
    ): DataStore<UserPreferences> = DataStoreFactory.create(
        serializer = serializer,
        scope = scope,
    ) {
        context.dataStoreFile("user_preferences.pb")
    }

    /** DataStore propio para el borrador: nada que ver con las preferencias. */
    @Provides
    @Singleton
    fun providesProductDraftDataStore(
        @ApplicationContext context: Context,
        @ApplicationScope scope: CoroutineScope,
        serializer: ProductDraftSerializer,
    ): DataStore<ProductDraftProto> = DataStoreFactory.create(
        serializer = serializer,
        scope = scope,
    ) {
        context.dataStoreFile("product_draft.pb")
    }
}
