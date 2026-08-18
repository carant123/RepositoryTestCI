package com.template.moduloone.core.data.repository

import androidx.datastore.core.DataStore
import com.template.moduloone.core.data.datastore.DarkThemeConfigProto
import com.template.moduloone.core.data.datastore.UserPreferences
import com.template.moduloone.core.domain.repository.UserDataRepository
import com.template.moduloone.core.model.DarkThemeConfig
import com.template.moduloone.core.model.UserData
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/**
 * Implementacion de [UserDataRepository] sobre Proto DataStore.
 *
 * Es la unica clase que conoce el formato proto: hacia fuera solo expone
 * [UserData], el modelo de dominio.
 */
class ProtoUserDataRepository @Inject constructor(
    private val userPreferences: DataStore<UserPreferences>,
) : UserDataRepository {

    override val userData: Flow<UserData> = userPreferences.data.map { preferences ->
        UserData(
            darkThemeConfig = preferences.darkThemeConfig.toDomain(),
            useDynamicColor = preferences.useDynamicColor,
        )
    }

    override suspend fun setDarkThemeConfig(darkThemeConfig: DarkThemeConfig) {
        userPreferences.updateData { current ->
            current.toBuilder()
                .setDarkThemeConfig(darkThemeConfig.toProto())
                .build()
        }
    }

    override suspend fun setDynamicColorPreference(useDynamicColor: Boolean) {
        userPreferences.updateData { current ->
            current.toBuilder()
                .setUseDynamicColor(useDynamicColor)
                .build()
        }
    }
}

private fun DarkThemeConfigProto.toDomain(): DarkThemeConfig = when (this) {
    DarkThemeConfigProto.DARK_THEME_CONFIG_LIGHT -> DarkThemeConfig.LIGHT
    DarkThemeConfigProto.DARK_THEME_CONFIG_DARK -> DarkThemeConfig.DARK
    // UNSPECIFIED (valor por defecto de proto3) y UNRECOGNIZED caen aqui.
    else -> DarkThemeConfig.FOLLOW_SYSTEM
}

private fun DarkThemeConfig.toProto(): DarkThemeConfigProto = when (this) {
    DarkThemeConfig.LIGHT -> DarkThemeConfigProto.DARK_THEME_CONFIG_LIGHT
    DarkThemeConfig.DARK -> DarkThemeConfigProto.DARK_THEME_CONFIG_DARK
    DarkThemeConfig.FOLLOW_SYSTEM -> DarkThemeConfigProto.DARK_THEME_CONFIG_FOLLOW_SYSTEM
}
