package com.template.moduloone.core.model

/**
 * Preferencias del usuario expuestas al resto de la app.
 *
 * Modelo de dominio puro: no conoce Proto, DataStore ni Android. El mapeo desde
 * el `UserPreferences` generado por protobuf vive en `core.data`.
 */
data class UserData(
    val darkThemeConfig: DarkThemeConfig,
    val useDynamicColor: Boolean,
)

enum class DarkThemeConfig {
    FOLLOW_SYSTEM,
    LIGHT,
    DARK,
}
