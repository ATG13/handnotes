package io.github.atg13.handnotes.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.atg13.handnotes.library.AddOutcome
import io.github.atg13.handnotes.library.ImageTransform
import io.github.atg13.handnotes.library.Note
import io.github.atg13.handnotes.library.ScanResult
import io.github.atg13.handnotes.library.searchNotes
import io.github.atg13.handnotes.storage.NoteRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Clock
import javax.inject.Inject

data class GalleryUiState(
    val content: GalleryContent = GalleryContent.Loading,
    val scanning: Boolean = false,
    val folderName: String? = null,
    val query: String = "",
    val importError: GalleryImportError? = null,
    val pendingImportUris: List<String> = emptyList(),
    val importing: Boolean = false,
) {
    val pendingImportUri: String?
        get() = pendingImportUris.firstOrNull()
}

sealed interface GalleryContent {
    data object Loading : GalleryContent

    data object NoFolder : GalleryContent

    data object FolderUnavailable : GalleryContent

    data object Empty : GalleryContent

    data object NoResults : GalleryContent

    data class Notes(
        val sections: List<DaySection>,
    ) : GalleryContent
}

@HiltViewModel
class GalleryViewModel
    @Inject
    constructor(
        private val repository: NoteRepository,
        private val clock: Clock,
    ) : ViewModel() {
        private val _state = MutableStateFlow(GalleryUiState())
        val state: StateFlow<GalleryUiState> = _state.asStateFlow()

        private var lastResult: ScanResult? = null
        private var latestNotes: List<Note> = emptyList()
        private val importFailures = mutableListOf<AddOutcome>()
        private var importTotal = 0

        init {
            viewModelScope.launch {
                repository.folder.collect { folder ->
                    _state.value = _state.value.copy(folderName = folder?.displayName)
                }
            }
            viewModelScope.launch {
                repository.notes.collect { notes ->
                    latestNotes = notes
                    val result = lastResult
                    if (result is ScanResult.Synced) {
                        _state.value =
                            _state.value.copy(content = contentFor(result, notes, _state.value.query))
                    }
                }
            }
            viewModelScope.launch { refresh() }
        }

        fun onFolderChosen(treeUri: String) {
            viewModelScope.launch {
                startScanning()
                val result = repository.setFolder(treeUri)
                finishScan(result)
            }
        }

        fun onRefresh() {
            viewModelScope.launch { refresh() }
        }

        fun onQueryChange(query: String) {
            _state.value = _state.value.copy(query = query)
            val result = lastResult
            if (result is ScanResult.Synced) {
                _state.value =
                    _state.value.copy(content = contentFor(result, latestNotes, query))
            }
        }

        fun onImportImagesPicked(uris: List<String>) {
            if (uris.isEmpty()) return
            val current = _state.value
            if (current.pendingImportUris.isNotEmpty() || current.importing) return
            importFailures.clear()
            importTotal = uris.size
            _state.value = current.copy(pendingImportUris = uris, importError = null)
        }

        fun onCropConfirmed(transform: ImageTransform?) {
            val current = _state.value
            val uri = current.pendingImportUris.firstOrNull() ?: return
            if (current.importing) return
            _state.value = current.copy(importing = true, importError = null)
            viewModelScope.launch {
                val outcome = repository.addImageFromUri(uri, transform)
                if (outcome !is AddOutcome.Added) importFailures += outcome
                val remaining = _state.value.pendingImportUris.drop(1)
                _state.value =
                    _state.value.copy(
                        importing = false,
                        pendingImportUris = remaining,
                        importError = if (remaining.isEmpty()) importErrorForBatch() else null,
                    )
            }
        }

        fun onImportCancelled() {
            if (_state.value.importing) return
            importFailures.clear()
            importTotal = 0
            _state.value = _state.value.copy(pendingImportUris = emptyList())
        }

        fun onImportErrorShown() {
            _state.value = _state.value.copy(importError = null)
        }

        private fun importErrorForBatch(): GalleryImportError? {
            if (importFailures.isEmpty()) return null
            if (importFailures.size < importTotal) return GalleryImportError.SOME_FAILED
            return when {
                importFailures.any { it == AddOutcome.NoFolder } -> GalleryImportError.NO_FOLDER
                importFailures.any { it == AddOutcome.WriteFailed } -> GalleryImportError.WRITE_FAILED
                else -> GalleryImportError.UNREADABLE
            }
        }

        private suspend fun refresh() {
            startScanning()
            val result = repository.rescan()
            finishScan(result)
        }

        private fun startScanning() {
            val knownContent = _state.value.content != GalleryContent.Loading
            _state.value = _state.value.copy(scanning = knownContent)
        }

        private suspend fun finishScan(result: ScanResult) {
            lastResult = result
            val notes = if (result is ScanResult.Synced) repository.notes.first() else latestNotes
            latestNotes = notes
            _state.value =
                _state.value.copy(
                    content = contentFor(result, notes, _state.value.query),
                    scanning = false,
                )
        }

        private fun contentFor(
            result: ScanResult,
            notes: List<Note>,
            query: String,
        ): GalleryContent =
            when (result) {
                ScanResult.NotConfigured -> {
                    GalleryContent.NoFolder
                }

                ScanResult.FolderUnavailable -> {
                    GalleryContent.FolderUnavailable
                }

                is ScanResult.Synced -> {
                    if (notes.isEmpty() && query.isBlank()) {
                        GalleryContent.Empty
                    } else {
                        val filtered = searchNotes(notes, query)
                        if (filtered.isEmpty()) {
                            GalleryContent.NoResults
                        } else {
                            GalleryContent.Notes(groupByDay(filtered, clock))
                        }
                    }
                }
            }
    }
