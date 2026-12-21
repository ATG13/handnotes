package io.github.atg13.handnotes.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.atg13.handnotes.library.ScanResult
import io.github.atg13.handnotes.storage.NoteRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val folderName: String? = null,
    val noteCount: Int = 0,
    val scanning: Boolean = false,
    val error: SettingsError? = null,
)

sealed interface SettingsError {
    data object FolderUnavailable : SettingsError
}

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val repository: NoteRepository,
        private val themeStore: ThemeStore,
    ) : ViewModel() {
        private val scanning = MutableStateFlow(false)
        private val error = MutableStateFlow<SettingsError?>(null)

        val state: StateFlow<SettingsUiState> =
            combine(
                themeStore.themeMode,
                repository.folder,
                repository.notes,
                scanning,
                error,
            ) { themeMode, folder, notes, isScanning, settingsError ->
                SettingsUiState(
                    themeMode = themeMode,
                    folderName = folder?.displayName,
                    noteCount = notes.size,
                    scanning = isScanning,
                    error = settingsError,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), SettingsUiState())

        fun onThemeSelected(mode: ThemeMode) {
            viewModelScope.launch { themeStore.setThemeMode(mode) }
        }

        private fun errorFor(result: ScanResult): SettingsError? =
            if (result is ScanResult.FolderUnavailable) SettingsError.FolderUnavailable else null

        fun onFolderChosen(treeUri: String) {
            viewModelScope.launch {
                scanning.value = true
                error.value = null
                val result = repository.setFolder(treeUri)
                error.value = errorFor(result)
                scanning.value = false
            }
        }

        fun onRescan() {
            viewModelScope.launch {
                scanning.value = true
                error.value = null
                val result = repository.rescan()
                error.value = errorFor(result)
                scanning.value = false
            }
        }
    }
