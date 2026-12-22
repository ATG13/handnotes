package io.github.atg13.handnotes.storage

import io.github.atg13.handnotes.library.ImageCropper
import io.github.atg13.handnotes.library.ImageTransform

class FakeImageCropper : ImageCropper {
    val calls = mutableListOf<Pair<ByteArray, ImageTransform>>()
    var result: ByteArray? = null

    override suspend fun transform(
        bytes: ByteArray,
        transform: ImageTransform,
    ): ByteArray? {
        calls += bytes to transform
        return result
    }
}
