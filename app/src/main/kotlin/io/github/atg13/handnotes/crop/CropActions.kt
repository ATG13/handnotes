package io.github.atg13.handnotes.crop

import io.github.atg13.handnotes.library.CropRect

data class CropActions(
    val onCancel: () -> Unit,
    val onKeepOriginal: () -> Unit,
    val onCrop: (CropRect) -> Unit,
)
