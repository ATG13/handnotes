package io.github.atg13.handnotes.ocr

interface OcrEngine {
    suspend fun recognize(contentUri: String): OcrResult
}
