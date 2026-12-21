package io.github.atg13.handnotes.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DataStoreThemeStore
    @Inject
    constructor(
        private val dataStore: DataStore<Preferences>,
    ) : ThemeStore {
        override val themeMode: Flow<ThemeMode> =
            dataStore.data.map { preferences ->
                val stored = preferences[THEME_MODE_KEY]
                ThemeMode.entries.firstOrNull { it.name == stored } ?: ThemeMode.SYSTEM
            }

        override suspend fun setThemeMode(mode: ThemeMode) {
            dataStore.edit { preferences ->
                preferences[THEME_MODE_KEY] = mode.name
            }
        }

        private companion object {
            val THEME_MODE_KEY = stringPreferencesKey("theme_mode")
        }
    }
