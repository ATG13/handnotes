package io.github.atg13.handnotes.library

private val JPEG_SIGNATURE = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
private val PNG_SIGNATURE =
    byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
private val RIFF_SIGNATURE = "RIFF".toByteArray()
private val WEBP_SIGNATURE = "WEBP".toByteArray()

private const val WEBP_OFFSET = 8

fun detectImageExtension(bytes: ByteArray): String? =
    when {
        bytes.matches(0, JPEG_SIGNATURE) -> "jpg"
        bytes.matches(0, PNG_SIGNATURE) -> "png"
        bytes.matches(0, RIFF_SIGNATURE) && bytes.matches(WEBP_OFFSET, WEBP_SIGNATURE) -> "webp"
        else -> null
    }

private fun ByteArray.matches(
    offset: Int,
    signature: ByteArray,
): Boolean {
    if (size < offset + signature.size) return false
    return signature.indices.all { this[offset + it] == signature[it] }
}
