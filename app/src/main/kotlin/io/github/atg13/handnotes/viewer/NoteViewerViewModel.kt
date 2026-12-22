package io.github.atg13.handnotes.viewer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.atg13.handnotes.library.ImageTransform
import io.github.atg13.handnotes.library.Note
import io.github.atg13.handnotes.library.parseTags
import io.github.atg13.handnotes.storage.NoteRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class NoteViewerUiState(
    val content: ViewerContent = ViewerContent.Loading,
    val pages: List<Note> = emptyList(),
    val currentPage: Int = 0,
    val panel: ViewerPanel? = null,
    val deleteFailed: Boolean = false,
    val imageEditFailed: Boolean = false,
)

sealed interface ViewerContent {
    data object Loading : ViewerContent

    data object Missing : ViewerContent

    data class Loaded(
        val note: Note,
    ) : ViewerContent
}

sealed interface ViewerPanel {
    data object DeleteConfirm : ViewerPanel

    data class EditDraft(
        val caption: String,
        val tagsInput: String,
        val ocrText: String,
        val saving: Boolean = false,
    ) : ViewerPanel

    data class EditImage(
        val saving: Boolean = false,
    ) : ViewerPanel
}

@HiltViewModel
class NoteViewerViewModel
    @Inject
    constructor(
        private val repository: NoteRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(NoteViewerUiState())
        val state: StateFlow<NoteViewerUiState> = _state.asStateFlow()

        private var openedId: String? = null
        private var observeJob: Job? = null
        private var deleting: Boolean = false

        fun open(noteId: String) {
            if (noteId == openedId) return
            openedId = noteId
            observeJob?.cancel()
            deleting = false
            _state.value = NoteViewerUiState()
            observeJob =
                viewModelScope.launch {
                    repository.notes.collect { notes ->
                        val noteIdToShow = openedId ?: return@collect
                        val index = notes.indexOfFirst { it.id == noteIdToShow }
                        _state.value =
                            if (index < 0) {
                                _state.value.copy(
                                    content = ViewerContent.Missing,
                                    pages = emptyList(),
                                    currentPage = 0,
                                )
                            } else {
                                _state.value.copy(
                                    content = ViewerContent.Loaded(notes[index]),
                                    pages = notes,
                                    currentPage = index,
                                )
                            }
                    }
                }
        }

        fun close() {
            observeJob?.cancel()
            observeJob = null
            openedId = null
            deleting = false
            _state.value = NoteViewerUiState()
        }

        fun onPageSelected(index: Int) {
            val current = _state.value
            val note = current.pages.getOrNull(index) ?: return
            val loaded = current.content as? ViewerContent.Loaded
            if (loaded?.note?.id == note.id && current.currentPage == index) return
            openedId = note.id
            _state.value =
                current.copy(
                    content = ViewerContent.Loaded(note),
                    currentPage = index,
                    panel = null,
                    deleteFailed = false,
                    imageEditFailed = false,
                )
        }

        fun onEditRequested() {
            val loaded = _state.value.content as? ViewerContent.Loaded ?: return
            val note = loaded.note
            _state.value =
                _state.value.copy(
                    panel =
                        ViewerPanel.EditDraft(
                            caption = note.caption,
                            tagsInput = note.tags.joinToString(", "),
                            ocrText = note.ocrText,
                        ),
                )
        }

        fun onEditImageRequested() {
            if (_state.value.content !is ViewerContent.Loaded) return
            _state.value =
                _state.value.copy(
                    panel = ViewerPanel.EditImage(),
                    imageEditFailed = false,
                )
        }

        fun onImageEditDismiss() {
            val panel = _state.value.panel as? ViewerPanel.EditImage ?: return
            if (panel.saving) return
            _state.value = _state.value.copy(panel = null)
        }

        fun onImageEditConfirmed(transform: ImageTransform) {
            val current = _state.value
            val loaded = current.content as? ViewerContent.Loaded ?: return
            val panel = current.panel as? ViewerPanel.EditImage ?: return
            if (panel.saving || !transform.isValid()) return
            val noteId = loaded.note.id
            if (transform.isNoOp()) {
                _state.value = current.copy(panel = null)
                return
            }
            _state.value =
                current.copy(
                    panel = panel.copy(saving = true),
                    imageEditFailed = false,
                )
            viewModelScope.launch {
                val edited = repository.editImage(noteId, transform)
                if (openedId != noteId) return@launch
                _state.value =
                    _state.value.copy(
                        panel = null,
                        imageEditFailed = !edited,
                    )
            }
        }

        fun onCaptionChange(value: String) {
            updateDraft { it.copy(caption = value) }
        }

        fun onTagsChange(value: String) {
            updateDraft { it.copy(tagsInput = value) }
        }

        fun onOcrTextChange(value: String) {
            updateDraft { it.copy(ocrText = value) }
        }

        fun onEditDismiss() {
            _state.value = _state.value.copy(panel = null)
        }

        fun onSaveEdits() {
            val current = _state.value
            val loaded = current.content as? ViewerContent.Loaded ?: return
            val draft = current.panel as? ViewerPanel.EditDraft ?: return
            if (draft.saving) return
            val noteId = loaded.note.id
            val caption = draft.caption.trim()
            val tags = parseTags(draft.tagsInput)
            val ocrText = draft.ocrText.trim()
            _state.value = current.copy(panel = draft.copy(saving = true))
            viewModelScope.launch {
                repository.updateMetadata(noteId, caption, tags, ocrText)
                if (openedId == noteId) {
                    _state.value = _state.value.copy(panel = null)
                }
            }
        }

        fun onDeleteRequested() {
            if (_state.value.content !is ViewerContent.Loaded) return
            _state.value =
                _state.value.copy(
                    panel = ViewerPanel.DeleteConfirm,
                    deleteFailed = false,
                )
        }

        fun onDeleteDismiss() {
            _state.value = _state.value.copy(panel = null)
        }

        fun confirmDelete() {
            val current = _state.value
            val loaded = current.content as? ViewerContent.Loaded ?: return
            if (current.panel !is ViewerPanel.DeleteConfirm || deleting) return
            deleting = true
            val noteId = loaded.note.id
            _state.value = current.copy(deleteFailed = false)
            viewModelScope.launch {
                val deleted = repository.deleteNote(noteId)
                deleting = false
                if (openedId != noteId) return@launch
                _state.value =
                    if (deleted) {
                        _state.value.copy(panel = null, deleteFailed = false)
                    } else {
                        _state.value.copy(panel = null, deleteFailed = true)
                    }
            }
        }

        fun onRetryOcr() {
            val loaded = _state.value.content as? ViewerContent.Loaded ?: return
            val noteId = loaded.note.id
            viewModelScope.launch { repository.retryOcr(noteId) }
        }

        private fun updateDraft(update: (ViewerPanel.EditDraft) -> ViewerPanel.EditDraft) {
            val current = _state.value
            val draft = current.panel as? ViewerPanel.EditDraft ?: return
            _state.value = current.copy(panel = update(draft))
        }
    }
