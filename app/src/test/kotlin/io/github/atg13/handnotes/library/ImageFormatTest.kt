package io.github.atg13.handnotes.library

import org.junit.Assert.assertEquals
import org.junit.Test

class ImageFormatTest {
    @Test
    fun detectsJpegPngAndWebpSignatures() {
        val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00)
        val webp =
            "RIFF".toByteArray() +
                byteArrayOf(0x24, 0x00, 0x00, 0x00) +
                "WEBP".toByteArray() +
                byteArrayOf(0x56, 0x50, 0x38)

        assertEquals("jpg", detectImageExtension(jpeg))
        assertEquals("png", detectImageExtension(png))
        assertEquals("webp", detectImageExtension(webp))
    }

    @Test
    fun returnsNullForUnknownEmptyAndShortArrays() {
        assertEquals(null, detectImageExtension(byteArrayOf()))
        assertEquals(null, detectImageExtension(byteArrayOf(0xFF.toByte())))
        assertEquals(null, detectImageExtension(byteArrayOf(0xFF.toByte(), 0xD8.toByte())))
        assertEquals(null, detectImageExtension(byteArrayOf(0x89.toByte(), 0x50, 0x4E)))
        assertEquals(null, detectImageExtension("RIFF".toByteArray()))
        assertEquals(null, detectImageExtension("RIFF1234WEB".toByteArray()))
        assertEquals(null, detectImageExtension("GIF89a".toByteArray()))
    }
}
