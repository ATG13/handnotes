package io.github.atg13.handnotes.library

data class Note(
    val id: String,
    val contentUri: String,
    val capturedAt: Long,
    val caption: String,
    val tags: List<String>,
    val ocrText: String,
    val ocrState: OcrState,
)
