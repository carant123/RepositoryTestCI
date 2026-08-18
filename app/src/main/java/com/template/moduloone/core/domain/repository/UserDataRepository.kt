package com.template.moduloone.core.domain.repository

import com.template.moduloone.core.model.DarkThemeConfig
import com.template.moduloone.core.model.UserData
import kotlinx.coroutines.flow.Flow

/**
 * Contrato de acceso a las preferencias del usuario.
 *
 * Vive en `core.domain` y es deliberadamente ignorante de donde se guardan: la
 * implementacion sobre Proto DataStore esta en `core.data` y se enlaza por Hilt.
 */
interface UserDataRepository {

    val userData: Flow<UserData>

    suspend fun setDarkThemeConfig(darkThemeConfig: DarkThemeConfig)

    suspend fun setDynamicColorPreference(useDynamicColor: Boolean)
}
