package com.template.moduloone.core.data.repository

import com.template.moduloone.core.data.datastore.UserPreferences
import com.template.moduloone.core.model.DarkThemeConfig
import com.template.moduloone.core.testing.FakeDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtoUserDataRepositoryTest {

    private val dataStore = FakeDataStore(UserPreferences.getDefaultInstance())
    private val repository = ProtoUserDataRepository(dataStore)

    @Test
    fun `por defecto sigue al sistema y no usa color dinamico`() = runTest {
        val userData = repository.userData.first()

        assertEquals(DarkThemeConfig.FOLLOW_SYSTEM, userData.darkThemeConfig)
        assertFalse(userData.useDynamicColor)
    }

    @Test
    fun `setDarkThemeConfig persiste el valor elegido`() = runTest {
        repository.setDarkThemeConfig(DarkThemeConfig.DARK)

        assertEquals(DarkThemeConfig.DARK, repository.userData.first().darkThemeConfig)
    }

    @Test
    fun `setDynamicColorPreference persiste el valor elegido`() = runTest {
        repository.setDynamicColorPreference(true)

        assertTrue(repository.userData.first().useDynamicColor)
    }

    @Test
    fun `cambiar el tema no pisa la preferencia de color dinamico`() = runTest {
        repository.setDynamicColorPreference(true)
        repository.setDarkThemeConfig(DarkThemeConfig.LIGHT)

        val userData = repository.userData.first()
        assertEquals(DarkThemeConfig.LIGHT, userData.darkThemeConfig)
        assertTrue(userData.useDynamicColor)
    }
}
