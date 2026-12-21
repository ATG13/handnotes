package io.github.atg13.handnotes.gallery

data class GalleryActions(
    val onChooseFolder: () -> Unit,
    val onRefresh: () -> Unit,
)
