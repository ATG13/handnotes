package io.github.atg13.handnotes.storage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import io.github.atg13.handnotes.library.CropRect
import io.github.atg13.handnotes.library.detectImageExtension
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BitmapImageCropperTest {
    private val cropper = BitmapImageCropper()

    @Test
    fun cropExtractsRequestedRegionAndKeepsPngFormat() =
        runTest {
            val png = splitBitmap().toPng()

            val cropped = cropper.crop(png, CropRect(left = 0.5f, top = 0f, right = 1f, bottom = 1f))

            assertNotNull(cropped)
            assertEquals("png", detectImageExtension(cropped!!))
            val result = BitmapFactory.decodeByteArray(cropped, 0, cropped.size)
            assertEquals(2, result.width)
            assertEquals(2, result.height)
            assertEquals(Color.BLUE, result.getPixel(0, 0))
            assertEquals(Color.BLUE, result.getPixel(1, 1))
        }

    @Test
    fun cropAppliesExifRotationBeforeCropping() =
        runTest {
            val file = File.createTempFile("handnotes_rotate_", ".jpg")
            try {
                FileOutputStream(file).use { out ->
                    splitBitmap().compress(Bitmap.CompressFormat.JPEG, 100, out)
                }
                ExifInterface(file.absolutePath).apply {
                    setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
                    saveAttributes()
                }
                val bytes = file.readBytes()

                val cropped = cropper.crop(bytes, CropRect(left = 0f, top = 0.5f, right = 1f, bottom = 1f))

                assertNotNull(cropped)
                val result = BitmapFactory.decodeByteArray(cropped!!, 0, cropped.size)
                assertEquals(2, result.width)
                assertEquals(2, result.height)
                val pixel = result.getPixel(1, 1)
                assertTrue(
                    "Expected blue after rotated bottom-half crop, was ${Integer.toHexString(pixel)}",
                    Color.blue(pixel) > Color.red(pixel),
                )
            } finally {
                file.delete()
            }
        }

    @Test
    fun cropReturnsNullForInvalidCropOrUnreadableImage() =
        runTest {
            val png = splitBitmap().toPng()

            assertNull(cropper.crop(png, CropRect(left = 0.5f, top = 0f, right = 0.5f, bottom = 1f)))
            assertNull(cropper.crop(png, CropRect(left = -0.1f, top = 0f, right = 1f, bottom = 1f)))
            assertNull(cropper.crop(png, CropRect(left = 0f, top = 0f, right = 1.1f, bottom = 1f)))
            assertNull(cropper.crop("not an image".toByteArray(), CropRect.Full))
        }

    private fun splitBitmap(): Bitmap {
        val bitmap = Bitmap.createBitmap(4, 2, Bitmap.Config.ARGB_8888)
        for (y in 0 until 2) {
            for (x in 0 until 2) {
                bitmap.setPixel(x, y, Color.RED)
            }
            for (x in 2 until 4) {
                bitmap.setPixel(x, y, Color.BLUE)
            }
        }
        return bitmap
    }

    private fun Bitmap.toPng(): ByteArray {
        val out = ByteArrayOutputStream()
        compress(Bitmap.CompressFormat.PNG, 100, out)
        return out.toByteArray()
    }
}
