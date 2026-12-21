package io.github.atg13.handnotes.storage

import io.github.atg13.handnotes.library.UriContentReader
import kotlinx.coroutines.CompletableDeferred

class FakeUriContentReader : UriContentReader {
    val responses = mutableMapOf<String, ByteArray>()
    val calls = mutableListOf<String>()
    var gate: CompletableDeferred<Unit>? = null

    override suspend fun readBytes(uri: String): ByteArray? {
        calls += uri
        gate?.await()
        return responses[uri]
    }
}
