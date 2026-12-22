package io.github.atg13.handnotes.library

interface ImageCropper {
    suspend fun crop(
        bytes: ByteArray,
        crop: CropRect,
    ): ByteArray?
}
