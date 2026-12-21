package io.github.atg13.handnotes.library

sealed interface AddOutcome {
    data class Added(
        val noteId: String,
    ) : AddOutcome

    data object NoFolder : AddOutcome

    data object UnreadableImage : AddOutcome

    data object WriteFailed : AddOutcome
}
