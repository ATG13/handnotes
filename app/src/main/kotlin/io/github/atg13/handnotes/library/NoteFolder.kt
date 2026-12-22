package io.github.atg13.handnotes.library

import kotlinx.coroutines.flow.Flow

interface NoteFolder {
    val folder: Flow<ConfiguredFolder?>

    suspend fun setFolder(treeUri: String)

    suspend fun listImages(): List<FolderImage>?

    suspend fun readImage(filename: String): ByteArray?

    suspend fun writeImage(
        filename: String,
        bytes: ByteArray,
    ): FolderImage?

    suspend fun overwriteImage(
        filename: String,
        bytes: ByteArray,
        capturedAt: Long,
    ): FolderImage?

    suspend fun deleteImage(filename: String): Boolean
}
