package io.github.atg13.handnotes.storage

import io.github.atg13.handnotes.library.ConfiguredFolder
import io.github.atg13.handnotes.library.FolderImage
import io.github.atg13.handnotes.library.NoteFolder
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

class InMemoryNoteFolder : NoteFolder {
    private val configured = MutableStateFlow<ConfiguredFolder?>(null)
    private val images = linkedMapOf<String, FolderImage>()
    private val contents = mutableMapOf<String, ByteArray>()
    var unavailable: Boolean = false
    var failList: Boolean = false
    var failDelete: Boolean = false
    var failWrite: Boolean = false
    var writeCapturedAt: Long = 3000L
    private val folderGate = CompletableDeferred<Unit>()
    var holdFolder: Boolean = false
    var listGate: CompletableDeferred<Unit>? = null

    fun releaseFolder() {
        folderGate.complete(Unit)
    }

    override val folder: Flow<ConfiguredFolder?> =
        flow {
            if (holdFolder) folderGate.await()
            emitAll(configured)
        }

    override suspend fun setFolder(treeUri: String) {
        configured.value = ConfiguredFolder(treeUri = treeUri, displayName = "Handnotes")
        unavailable = false
    }

    fun clearFolder() {
        configured.value = null
    }

    fun addImage(image: FolderImage) {
        images[image.filename] = image
        contents[image.filename] = byteArrayOf(1)
    }

    fun removeImage(filename: String) {
        images.remove(filename)
        contents.remove(filename)
    }

    override suspend fun listImages(): List<FolderImage>? {
        listGate?.await()
        return if (configured.value == null || unavailable || failList) null else images.values.toList()
    }

    override suspend fun readImage(filename: String): ByteArray? = contents[filename]

    override suspend fun writeImage(
        filename: String,
        bytes: ByteArray,
    ): FolderImage? {
        if (failWrite || configured.value == null || unavailable) return null
        val image =
            FolderImage(
                filename = filename,
                contentUri = "content://doc/$filename",
                capturedAt = writeCapturedAt,
            )
        images[filename] = image
        contents[filename] = bytes
        return image
    }

    override suspend fun overwriteImage(
        filename: String,
        bytes: ByteArray,
        capturedAt: Long,
    ): FolderImage? {
        if (failWrite || configured.value == null || unavailable) return null
        val existing = images[filename] ?: return null
        val image = existing.copy(capturedAt = capturedAt)
        images[filename] = image
        contents[filename] = bytes
        return image
    }

    override suspend fun deleteImage(filename: String): Boolean =
        if (failDelete) {
            false
        } else {
            images.remove(filename) !=
                null
        }
}
