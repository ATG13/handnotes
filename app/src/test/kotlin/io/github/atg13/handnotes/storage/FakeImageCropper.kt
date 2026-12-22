package io.github.atg13.handnotes.storage

import io.github.atg13.handnotes.library.CropRect
import io.github.atg13.handnotes.library.ImageCropper

class FakeImageCropper : ImageCropper {
    val calls = mutableListOf<Pair<ByteArray, CropRect>>()
    var result: ByteArray? = null

    override suspend fun crop(
        bytes: ByteArray,
        crop: CropRect,
    ): ByteArray? {
        calls += bytes to crop
        return result
    }
}
