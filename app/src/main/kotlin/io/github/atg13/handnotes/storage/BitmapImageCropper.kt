package io.github.atg13.handnotes.storage

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import androidx.exifinterface.media.ExifInterface
import io.github.atg13.handnotes.library.CropRect
import io.github.atg13.handnotes.library.ImageCropper
import io.github.atg13.handnotes.library.ImageTransform
import io.github.atg13.handnotes.library.detectImageExtension
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

private const val JPEG_QUALITY = 92
private const val PNG_QUALITY = 100
private const val MIRROR_SCALE = -1f
private const val NORMAL_SCALE = 1f
private const val ROTATE_90_DEGREES = 90f
private const val ROTATE_180_DEGREES = 180f
private const val ROTATE_270_DEGREES = -90f
private const val ROTATION_90 = 90
private const val ROTATION_180 = 180
private const val ROTATION_270 = 270

@Singleton
class BitmapImageCropper
    @Inject
    constructor() : ImageCropper {
        override suspend fun transform(
            bytes: ByteArray,
            transform: ImageTransform,
        ): ByteArray? =
            withContext(Dispatchers.Default) {
                if (!transform.isValid()) return@withContext null
                val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@withContext null
                val oriented = applyOrientation(decoded, readOrientation(bytes))
                if (oriented !== decoded) decoded.recycle()
                val rotated = applyRotation(oriented, transform.normalizedRotationDegrees())
                if (rotated !== oriented) oriented.recycle()
                val crop = transform.crop
                val left = (crop.left * rotated.width).roundToInt().coerceIn(0, rotated.width - 1)
                val top = (crop.top * rotated.height).roundToInt().coerceIn(0, rotated.height - 1)
                val right = (crop.right * rotated.width).roundToInt().coerceIn(left + 1, rotated.width)
                val bottom = (crop.bottom * rotated.height).roundToInt().coerceIn(top + 1, rotated.height)
                val cropped = Bitmap.createBitmap(rotated, left, top, right - left, bottom - top)
                if (cropped !== rotated) rotated.recycle()
                val format =
                    if (detectImageExtension(bytes) == "png") {
                        Bitmap.CompressFormat.PNG
                    } else {
                        Bitmap.CompressFormat.JPEG
                    }
                val result = encode(cropped, format)
                cropped.recycle()
                result
            }

        private fun readOrientation(bytes: ByteArray): Int =
            try {
                ExifInterface(ByteArrayInputStream(bytes))
                    .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } catch (_: IOException) {
                ExifInterface.ORIENTATION_NORMAL
            }

        private fun applyOrientation(
            bitmap: Bitmap,
            orientation: Int,
        ): Bitmap {
            val matrix = Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> {
                    matrix.setScale(MIRROR_SCALE, NORMAL_SCALE)
                }

                ExifInterface.ORIENTATION_ROTATE_180 -> {
                    matrix.setRotate(ROTATE_180_DEGREES)
                }

                ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                    matrix.setRotate(ROTATE_180_DEGREES)
                    matrix.postScale(MIRROR_SCALE, NORMAL_SCALE)
                }

                ExifInterface.ORIENTATION_TRANSPOSE -> {
                    matrix.setRotate(ROTATE_90_DEGREES)
                    matrix.postScale(MIRROR_SCALE, NORMAL_SCALE)
                }

                ExifInterface.ORIENTATION_ROTATE_90 -> {
                    matrix.setRotate(ROTATE_90_DEGREES)
                }

                ExifInterface.ORIENTATION_TRANSVERSE -> {
                    matrix.setRotate(ROTATE_270_DEGREES)
                    matrix.postScale(MIRROR_SCALE, NORMAL_SCALE)
                }

                ExifInterface.ORIENTATION_ROTATE_270 -> {
                    matrix.setRotate(ROTATE_270_DEGREES)
                }

                else -> {
                    return bitmap
                }
            }
            return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }

        private fun applyRotation(
            bitmap: Bitmap,
            degrees: Int,
        ): Bitmap =
            when (degrees) {
                ROTATION_90 -> rotate(bitmap, ROTATE_90_DEGREES)
                ROTATION_180 -> rotate(bitmap, ROTATE_180_DEGREES)
                ROTATION_270 -> rotate(bitmap, ROTATE_270_DEGREES)
                else -> bitmap
            }

        private fun rotate(
            bitmap: Bitmap,
            degrees: Float,
        ): Bitmap {
            val matrix = Matrix().apply { setRotate(degrees) }
            return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        }

        private fun encode(
            bitmap: Bitmap,
            format: Bitmap.CompressFormat,
        ): ByteArray? {
            val out = ByteArrayOutputStream()
            val quality = if (format == Bitmap.CompressFormat.PNG) PNG_QUALITY else JPEG_QUALITY
            return if (bitmap.compress(format, quality, out)) out.toByteArray() else null
        }
    }
