package io.github.atg13.handnotes.viewer

import io.github.atg13.handnotes.library.Note

data class NoteViewerActions(
    val onBack: () -> Unit,
    val onShare: (Note) -> Unit,
    val onRetryOcr: () -> Unit,
    val onEdit: () -> Unit,
    val onEditImage: () -> Unit,
    val onCaptionChange: (String) -> Unit,
    val onTagsChange: (String) -> Unit,
    val onOcrTextChange: (String) -> Unit,
    val onSaveEdits: () -> Unit,
    val onDismissPanel: () -> Unit,
    val onDelete: () -> Unit,
    val onConfirmDelete: () -> Unit,
    val onPageSelected: (Int) -> Unit,
)
