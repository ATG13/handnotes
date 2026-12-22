package io.github.atg13.handnotes.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OcrImagePreprocessorTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val preprocessor = OcrImagePreprocessor(context.contentResolver)

    @Test
    fun contrastStretchesNarrowLuminanceRangeAndOutputsGray() {
        val source = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.rgb(100, 100, 100))
        for (y in 0 until 10) {
            for (x in 5 until 10) {
                source.setPixel(x, y, Color.rgb(140, 140, 140))
            }
        }

        val result = preprocessor.contrast(source)

        assertEquals(0, result.getPixel(0, 0) and 0xFF)
        assertEquals(255, result.getPixel(9, 9) and 0xFF)
        val pixel = result.getPixel(1, 1)
        assertEquals((pixel shr 16) and 0xFF, pixel and 0xFF)
        assertEquals((pixel shr 8) and 0xFF, pixel and 0xFF)
    }

    @Test
    fun contrastLeavesFlatImagesGrayWithoutAmplifyingNoise() {
        val source = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.rgb(120, 120, 120))

        val result = preprocessor.contrast(source)

        for (y in 0 until 4) {
            for (x in 0 until 4) {
                assertEquals(Color.rgb(120, 120, 120), result.getPixel(x, y))
            }
        }
    }

    @Test
    fun sharpenIncreasesContrastAtEdges() {
        val source = Bitmap.createBitmap(5, 5, Bitmap.Config.ARGB_8888)
        for (y in 0 until 5) {
            for (x in 0 until 5) {
                val value = if (x < 2) 100 else 200
                source.setPixel(x, y, Color.rgb(value, value, value))
            }
        }

        val result = preprocessor.sharpen(source)

        assertEquals(0, result.getPixel(1, 2) and 0xFF)
        assertEquals(255, result.getPixel(2, 2) and 0xFF)
        assertEquals(100, result.getPixel(0, 0) and 0xFF)
        assertEquals(200, result.getPixel(4, 4) and 0xFF)
    }

    @Test
    fun decodeReadsFileUriAndUpscalesSmallImageAtMostTwice() {
        val file = File(context.cacheDir, "ocr-preprocessor-test.png")
        val source = Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.rgb(200, 200, 200))
        FileOutputStream(file).use { stream ->
            assertTrue(source.compress(Bitmap.CompressFormat.PNG, 100, stream))
        }

        val decoded = preprocessor.decode(Uri.fromFile(file))

        assertNotNull(decoded)
        assertEquals(80, decoded?.width)
        assertEquals(60, decoded?.height)
        source.recycle()
        decoded?.recycle()
        file.delete()
    }

    @Test
    fun scaleForOcrUpscalesSmallImageAtMostTwice() {
        val source = Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.rgb(200, 200, 200))

        val scaled = preprocessor.scaleForOcr(source)

        assertEquals(80, scaled.width)
        assertEquals(60, scaled.height)
        scaled.recycle()
    }

    @Test
    fun scaleForOcrCapsLongEdgeAtTarget() {
        val source = Bitmap.createBitmap(2100, 1400, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.rgb(200, 200, 200))

        val scaled = preprocessor.scaleForOcr(source)

        assertEquals(2048, scaled.width)
        assertEquals(1365, scaled.height)
        scaled.recycle()
    }
}
