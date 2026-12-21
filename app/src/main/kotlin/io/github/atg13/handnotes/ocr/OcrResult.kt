package io.github.atg13.handnotes.ocr

sealed interface OcrResult {
    data class Success(
        val text: String,
    ) : OcrResult

    data class Failure(
        val reason: String,
    ) : OcrResult
}
