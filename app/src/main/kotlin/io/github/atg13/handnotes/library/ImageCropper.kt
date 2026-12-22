package io.github.atg13.handnotes.library

interface ImageCropper {
    suspend fun transform(
        bytes: ByteArray,
        transform: ImageTransform,
    ): ByteArray?
}
