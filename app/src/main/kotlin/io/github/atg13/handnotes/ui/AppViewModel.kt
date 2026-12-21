package io.github.atg13.handnotes.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.atg13.handnotes.settings.ThemeMode
import io.github.atg13.handnotes.settings.ThemeStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class AppViewModel
    @Inject
    constructor(
        themeStore: ThemeStore,
    ) : ViewModel() {
        val themeMode: StateFlow<ThemeMode> =
            themeStore.themeMode.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)
    }
