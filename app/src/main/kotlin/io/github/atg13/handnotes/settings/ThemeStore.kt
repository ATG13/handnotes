package io.github.atg13.handnotes.settings

import kotlinx.coroutines.flow.Flow

interface ThemeStore {
    val themeMode: Flow<ThemeMode>

    suspend fun setThemeMode(mode: ThemeMode)
}
