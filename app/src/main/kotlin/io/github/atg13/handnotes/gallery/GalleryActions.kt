package io.github.atg13.handnotes.gallery

data class GalleryActions(
    val onChooseFolder: () -> Unit,
    val onRefresh: () -> Unit,
    val onQueryChange: (String) -> Unit,
    val onNoteClick: (String) -> Unit,
    val onCapturePhoto: () -> Unit,
    val onImportImage: () -> Unit,
    val onImportErrorShown: () -> Unit,
    val onOpenSettings: () -> Unit,
)
