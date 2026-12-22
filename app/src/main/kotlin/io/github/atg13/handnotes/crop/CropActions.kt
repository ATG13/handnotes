package io.github.atg13.handnotes.crop

import io.github.atg13.handnotes.library.ImageTransform

data class CropActions(
    val onCancel: () -> Unit,
    val onKeepOriginal: (() -> Unit)? = null,
    val onCrop: (ImageTransform) -> Unit,
)
