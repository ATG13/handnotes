package io.github.atg13.handnotes.settings

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

class InMemoryThemeStore(
    initial: ThemeMode = ThemeMode.SYSTEM,
) : ThemeStore {
    private val state = MutableStateFlow(initial)
    val recorded = mutableListOf<ThemeMode>()

    override val themeMode: Flow<ThemeMode> = state

    override suspend fun setThemeMode(mode: ThemeMode) {
        recorded += mode
        state.value = mode
    }
}
