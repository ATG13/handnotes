package io.github.atg13.handnotes.ocr

import kotlinx.coroutines.CompletableDeferred

class FakeOcrEngine : OcrEngine {
    val calls = mutableListOf<String>()
    var result: OcrResult = OcrResult.Success("")
    var gate: CompletableDeferred<Unit>? = null
    var started: CompletableDeferred<Unit>? = null

    override suspend fun recognize(contentUri: String): OcrResult {
        calls += contentUri
        started?.complete(Unit)
        gate?.await()
        return result
    }
}
