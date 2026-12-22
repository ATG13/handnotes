package io.github.atg13.handnotes.capture

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.atg13.handnotes.library.AddOutcome
import io.github.atg13.handnotes.library.ImageTransform
import io.github.atg13.handnotes.storage.NoteRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class CaptureUiState(
    val saving: Boolean = false,
    val savedNoteId: String? = null,
    val pendingPhotoUri: String? = null,
    val error: CaptureError? = null,
)

sealed interface CaptureError {
    data object NoFolder : CaptureError

    data object Unreadable : CaptureError

    data object WriteFailed : CaptureError
}

@HiltViewModel
class CaptureViewModel
    @Inject
    constructor(
        private val repository: NoteRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(CaptureUiState())
        val state: StateFlow<CaptureUiState> = _state.asStateFlow()

        fun onPhotoCaptured(imageUri: String) {
            val current = _state.value
            if (current.saving || current.savedNoteId != null || current.pendingPhotoUri != null) return
            _state.value = current.copy(pendingPhotoUri = imageUri, error = null)
        }

        fun onCropConfirmed(transform: ImageTransform?) {
            val current = _state.value
            val uri = current.pendingPhotoUri ?: return
            if (current.saving || current.savedNoteId != null) return
            _state.value = current.copy(saving = true, error = null)
            viewModelScope.launch {
                when (val outcome = repository.addImageFromUri(uri, transform)) {
                    is AddOutcome.Added -> {
                        _state.value =
                            _state.value.copy(
                                saving = false,
                                savedNoteId = outcome.noteId,
                                pendingPhotoUri = null,
                            )
                    }

                    AddOutcome.NoFolder -> {
                        _state.value =
                            _state.value.copy(
                                saving = false,
                                pendingPhotoUri = null,
                                error = CaptureError.NoFolder,
                            )
                    }

                    AddOutcome.UnreadableImage -> {
                        _state.value =
                            _state.value.copy(
                                saving = false,
                                pendingPhotoUri = null,
                                error = CaptureError.Unreadable,
                            )
                    }

                    AddOutcome.WriteFailed -> {
                        _state.value =
                            _state.value.copy(
                                saving = false,
                                pendingPhotoUri = null,
                                error = CaptureError.WriteFailed,
                            )
                    }
                }
            }
        }

        fun onCropCancelled() {
            val current = _state.value
            if (current.saving || current.savedNoteId != null) return
            _state.value = current.copy(pendingPhotoUri = null, error = null)
        }

        fun onEnter() {
            _state.value = _state.value.copy(error = null)
        }

        fun onCaptureFailed() {
            if (_state.value.savedNoteId != null) return
            _state.value = _state.value.copy(error = CaptureError.Unreadable)
        }

        fun onSavedHandled() {
            if (_state.value.savedNoteId == null) return
            _state.value = _state.value.copy(savedNoteId = null)
        }
    }
