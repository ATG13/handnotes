package io.github.atg13.handnotes.capture

data class CaptureActions(
    val onBack: () -> Unit,
    val onShutter: () -> Unit,
)
