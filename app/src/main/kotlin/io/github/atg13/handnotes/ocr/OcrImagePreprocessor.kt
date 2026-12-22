package io.github.atg13.handnotes.ocr

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Log
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import androidx.exifinterface.media.ExifInterface
import java.io.IOException

private const val TARGET_LONG_EDGE = 2048
private const val MIN_DECODE_LONG_EDGE = TARGET_LONG_EDGE / 2
private const val MAX_UPSCALE_FACTOR = 2f
private const val MIN_CONTRAST_RANGE = 16
private const val CONTRAST_CLIP_PERCENT = 5
private const val PERCENT = 100
private const val LUMINANCE_RED = 77
private const val LUMINANCE_GREEN = 150
private const val LUMINANCE_BLUE = 29
private const val LUMINANCE_SHIFT = 8
private const val COLOR_CHANNEL_MAX = 255
private const val SHARP_CENTER_WEIGHT = 5
private const val ALPHA_OPAQUE = 0xFF000000.toInt()
private const val CHANNEL_SHIFT_RED = 16
private const val CHANNEL_SHIFT_GREEN = 8
private const val CHANNEL_MASK = 0xFF
private const val ROTATE_90_DEGREES = 90f
private const val ROTATE_180_DEGREES = 180f
private const val ROTATE_270_DEGREES = -90f
private const val FLIP_HORIZONTAL = -1f
private const val NO_FLIP = 1f
private const val LOG_TAG = "OcrImagePreprocessor"

internal class OcrImagePreprocessor(
    private val contentResolver: ContentResolver,
) {
    fun decode(contentUri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = contentResolver.openInputStream(contentUri) ?: return null
        boundsStream.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options =
            BitmapFactory.Options().apply {
                inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight)
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
        val decoded =
            contentResolver.openInputStream(contentUri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            } ?: return null
        val orientation = readOrientation(contentUri)
        val oriented = applyOrientation(decoded, orientation)
        return scaleForOcr(oriented)
    }

    fun contrast(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val luminance = ByteArray(width * height)
        val histogram = IntArray(COLOR_CHANNEL_MAX + 1)
        val row = IntArray(width)
        for (y in 0 until height) {
            source.getPixels(row, 0, width, 0, y, width, 1)
            for (x in 0 until width) {
                val value = luminanceOf(row[x])
                luminance[y * width + x] = value.toByte()
                histogram[value]++
            }
        }
        val total = width * height
        val clipCount = total * CONTRAST_CLIP_PERCENT / PERCENT
        val low = percentile(histogram, clipCount.coerceAtLeast(1))
        val high = percentile(histogram, (total - clipCount).coerceAtLeast(1))
        val range = high - low
        val output = createBitmap(width, height, Bitmap.Config.ARGB_8888)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val value = luminance[y * width + x].toInt() and COLOR_CHANNEL_MAX
                val stretched =
                    if (range < MIN_CONTRAST_RANGE) {
                        value
                    } else {
                        ((value - low) * COLOR_CHANNEL_MAX / range).coerceIn(0, COLOR_CHANNEL_MAX)
                    }
                row[x] = grayArgb(stretched)
            }
            output.setPixels(row, 0, width, 0, y, width, 1)
        }
        return output
    }

    fun sharpen(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val output = createBitmap(width, height, Bitmap.Config.ARGB_8888)
        var previous = IntArray(width)
        var current = IntArray(width)
        var next = IntArray(width)
        val row = IntArray(width)
        readLuminanceRow(source, 0, current, row)
        if (height > 1) readLuminanceRow(source, 1, next, row)
        val outputRow = IntArray(width)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val center = current[x]
                val left = current[(x - 1).coerceAtLeast(0)]
                val right = current[(x + 1).coerceAtMost(width - 1)]
                val up = if (y == 0) center else previous[x]
                val down = if (y == height - 1) center else next[x]
                val value =
                    (SHARP_CENTER_WEIGHT * center - left - right - up - down)
                        .coerceIn(0, COLOR_CHANNEL_MAX)
                outputRow[x] = grayArgb(value)
            }
            output.setPixels(outputRow, 0, width, 0, y, width, 1)
            val recycled = previous
            previous = current
            current = next
            next = recycled
            if (y + 2 < height) readLuminanceRow(source, y + 2, next, row)
        }
        return output
    }

    private fun sampleSize(
        width: Int,
        height: Int,
    ): Int {
        var sample = 1
        var longest = maxOf(width, height)
        while (longest / 2 >= MIN_DECODE_LONG_EDGE) {
            sample *= 2
            longest /= 2
        }
        return sample
    }

    internal fun scaleForOcr(bitmap: Bitmap): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= 0) return bitmap
        val scale = minOf(TARGET_LONG_EDGE.toFloat() / longest, MAX_UPSCALE_FACTOR)
        if (scale == 1f) return bitmap
        val targetWidth = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val targetHeight = (bitmap.height * scale).toInt().coerceAtLeast(1)
        val scaled = bitmap.scale(targetWidth, targetHeight, filter = true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    private fun readOrientation(uri: Uri): Int =
        try {
            contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (e: IOException) {
            Log.w(LOG_TAG, "Could not read EXIF orientation", e)
            ExifInterface.ORIENTATION_NORMAL
        }

    private fun applyOrientation(
        bitmap: Bitmap,
        orientation: Int,
    ): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> {
                matrix.setScale(FLIP_HORIZONTAL, NO_FLIP)
            }

            ExifInterface.ORIENTATION_ROTATE_180 -> {
                matrix.setRotate(ROTATE_180_DEGREES)
            }

            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setRotate(ROTATE_180_DEGREES)
                matrix.postScale(FLIP_HORIZONTAL, NO_FLIP)
            }

            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(ROTATE_90_DEGREES)
                matrix.postScale(FLIP_HORIZONTAL, NO_FLIP)
            }

            ExifInterface.ORIENTATION_ROTATE_90 -> {
                matrix.setRotate(ROTATE_90_DEGREES)
            }

            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(ROTATE_270_DEGREES)
                matrix.postScale(FLIP_HORIZONTAL, NO_FLIP)
            }

            ExifInterface.ORIENTATION_ROTATE_270 -> {
                matrix.setRotate(ROTATE_270_DEGREES)
            }

            else -> {
                return bitmap
            }
        }
        val oriented = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (oriented !== bitmap) bitmap.recycle()
        return oriented
    }

    private fun readLuminanceRow(
        source: Bitmap,
        y: Int,
        destination: IntArray,
        row: IntArray,
    ) {
        source.getPixels(row, 0, source.width, 0, y, source.width, 1)
        for (x in row.indices) {
            destination[x] = luminanceOf(row[x])
        }
    }

    private fun luminanceOf(pixel: Int): Int =
        (
            ((pixel shr CHANNEL_SHIFT_RED) and CHANNEL_MASK) * LUMINANCE_RED +
                ((pixel shr CHANNEL_SHIFT_GREEN) and CHANNEL_MASK) * LUMINANCE_GREEN +
                (pixel and CHANNEL_MASK) * LUMINANCE_BLUE
        ) shr LUMINANCE_SHIFT

    private fun percentile(
        histogram: IntArray,
        target: Int,
    ): Int {
        var accumulated = 0
        for (value in histogram.indices) {
            accumulated += histogram[value]
            if (accumulated >= target) return value
        }
        return histogram.lastIndex
    }

    private fun grayArgb(value: Int): Int =
        ALPHA_OPAQUE or (value shl CHANNEL_SHIFT_RED) or (value shl CHANNEL_SHIFT_GREEN) or value
}
