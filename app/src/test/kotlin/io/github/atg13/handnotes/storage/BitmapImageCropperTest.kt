package io.github.atg13.handnotes.storage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import io.github.atg13.handnotes.library.CropRect
import io.github.atg13.handnotes.library.ImageTransform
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

            val cropped =
                cropper.transform(
                    png,
                    ImageTransform(crop = CropRect(left = 0.5f, top = 0f, right = 1f, bottom = 1f)),
                )

            assertNotNull(cropped)
            assertEquals("png", detectImageExtension(cropped ?: ByteArray(0)))
            val result = BitmapFactory.decodeByteArray(cropped, 0, cropped?.size ?: 0)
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

                val cropped =
                    cropper.transform(
                        bytes,
                        ImageTransform(crop = CropRect(left = 0f, top = 0.5f, right = 1f, bottom = 1f)),
                    )

                assertNotNull(cropped)
                val result = BitmapFactory.decodeByteArray(cropped, 0, cropped?.size ?: 0)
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
    fun rotationAppliesClockwiseBeforeCropping() =
        runTest {
            val png = splitBitmap().toPng()

            val rotated = cropper.transform(png, ImageTransform(rotationDegrees = 90))
            assertNotNull(rotated)
            val rotatedBitmap = BitmapFactory.decodeByteArray(rotated, 0, rotated?.size ?: 0)
            assertEquals(2, rotatedBitmap.width)
            assertEquals(4, rotatedBitmap.height)
            assertEquals(Color.RED, rotatedBitmap.getPixel(0, 0))
            assertEquals(Color.BLUE, rotatedBitmap.getPixel(0, 3))

            val cropped =
                cropper.transform(
                    png,
                    ImageTransform(
                        crop = CropRect(left = 0f, top = 0.5f, right = 1f, bottom = 1f),
                        rotationDegrees = 90,
                    ),
                )
            assertNotNull(cropped)
            val croppedBitmap = BitmapFactory.decodeByteArray(cropped, 0, cropped?.size ?: 0)
            assertEquals(2, croppedBitmap.width)
            assertEquals(2, croppedBitmap.height)
            assertEquals(Color.BLUE, croppedBitmap.getPixel(0, 0))
        }

    @Test
    fun transformReturnsNullForInvalidCropRotationOrUnreadableImage() =
        runTest {
            val png = splitBitmap().toPng()

            assertNull(
                cropper.transform(
                    png,
                    ImageTransform(crop = CropRect(left = 0.5f, top = 0f, right = 0.5f, bottom = 1f)),
                ),
            )
            assertNull(
                cropper.transform(
                    png,
                    ImageTransform(crop = CropRect(left = -0.1f, top = 0f, right = 1f, bottom = 1f)),
                ),
            )
            assertNull(
                cropper.transform(
                    png,
                    ImageTransform(crop = CropRect(left = 0f, top = 0f, right = 1.1f, bottom = 1f)),
                ),
            )
            assertNull(cropper.transform(png, ImageTransform(rotationDegrees = 45)))
            assertNull(cropper.transform("not an image".toByteArray(), ImageTransform()))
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
