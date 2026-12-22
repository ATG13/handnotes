package io.github.atg13.handnotes.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.atg13.handnotes.library.AddOutcome
import io.github.atg13.handnotes.library.CropRect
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
    val pendingImportUri: String? = null,
    val importing: Boolean = false,
)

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

        fun onImportImagePicked(uri: String) {
            val current = _state.value
            if (current.pendingImportUri != null || current.importing) return
            _state.value = current.copy(pendingImportUri = uri, importError = null)
        }

        fun onCropConfirmed(crop: CropRect?) {
            val current = _state.value
            val uri = current.pendingImportUri ?: return
            if (current.importing) return
            _state.value = current.copy(importing = true, importError = null)
            viewModelScope.launch {
                val error =
                    when (repository.addImageFromUri(uri, crop)) {
                        is AddOutcome.Added -> null
                        AddOutcome.NoFolder -> GalleryImportError.NO_FOLDER
                        AddOutcome.UnreadableImage -> GalleryImportError.UNREADABLE
                        AddOutcome.WriteFailed -> GalleryImportError.WRITE_FAILED
                    }
                _state.value =
                    _state.value.copy(
                        importing = false,
                        pendingImportUri = null,
                        importError = error,
                    )
            }
        }

        fun onImportCancelled() {
            if (_state.value.importing) return
            _state.value = _state.value.copy(pendingImportUri = null)
        }

        fun onImportErrorShown() {
            _state.value = _state.value.copy(importError = null)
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
