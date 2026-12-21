package io.github.atg13.handnotes.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ThemeStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val scopes = mutableListOf<CoroutineScope>()
    private lateinit var file: File

    @Before
    fun setUp() {
        file = File(tempFolder.root, "settings.preferences_pb")
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
    }

    private fun createDataStore(): androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences> {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        scopes += scope
        return PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = { file },
        )
    }

    private fun createStore(): DataStoreThemeStore = DataStoreThemeStore(createDataStore())

    private suspend fun releaseScopes() {
        scopes.forEach { it.coroutineContext.job.cancelAndJoin() }
        scopes.clear()
    }

    @Test
    fun defaultThemeModeIsSystem() =
        runBlocking {
            val store = createStore()

            assertEquals(ThemeMode.SYSTEM, store.themeMode.first())
        }

    @Test
    fun setDarkPersistsAcrossStoreInstances() =
        runBlocking {
            val store = createStore()
            store.setThemeMode(ThemeMode.DARK)
            releaseScopes()

            val reopened = createStore()

            assertEquals(ThemeMode.DARK, reopened.themeMode.first())
        }

    @Test
    fun setLightRoundTrips() =
        runBlocking {
            val store = createStore()
            store.setThemeMode(ThemeMode.LIGHT)
            assertEquals(ThemeMode.LIGHT, store.themeMode.first())
            store.setThemeMode(ThemeMode.DARK)
            assertEquals(ThemeMode.DARK, store.themeMode.first())
            store.setThemeMode(ThemeMode.LIGHT)
            assertEquals(ThemeMode.LIGHT, store.themeMode.first())
        }

    @Test
    fun unknownStoredValueFallsBackToSystem() =
        runBlocking {
            val dataStore = createDataStore()
            dataStore.edit { preferences ->
                preferences[stringPreferencesKey("theme_mode")] = "SEPIA"
            }
            releaseScopes()

            val reopened = createStore()

            assertEquals(ThemeMode.SYSTEM, reopened.themeMode.first())
        }
}
