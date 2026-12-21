package io.github.atg13.handnotes.library

interface UriContentReader {
    suspend fun readBytes(uri: String): ByteArray?
}
