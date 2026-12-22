package io.github.atg13.handnotes.ocr

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.core.net.toUri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

private const val LOG_TAG = "MlKitOcrEngine"

@Singleton
class MlKitOcrEngine
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : OcrEngine {
        private val preprocessor = OcrImagePreprocessor(context.contentResolver)

        override suspend fun recognize(contentUri: String): OcrResult {
            val base = decodeImage(contentUri) ?: return OcrResult.Failure("unreadable image")

            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            var contrast: Bitmap? = null
            var sharpened: Bitmap? = null
            return try {
                val passes = mutableListOf<List<OcrLine>>()
                val fallbackTexts = mutableListOf<String>()
                var firstFailure: String? = null
                var anySuccess = false

                suspend fun runPass(bitmap: Bitmap) {
                    when (val outcome = recognizeBitmap(recognizer, bitmap)) {
                        is OcrPass.Recognized -> {
                            anySuccess = true
                            passes += outcome.lines
                            fallbackTexts += outcome.text
                        }

                        is OcrPass.Failed -> {
                            if (firstFailure == null) firstFailure = outcome.reason
                        }
                    }
                }

                runPass(base)
                val contrastBitmap =
                    withContext(Dispatchers.Default) {
                        preprocessor.contrast(base)
                    }
                contrast = contrastBitmap
                release(base)
                runPass(contrastBitmap)
                val sharpenedBitmap =
                    withContext(Dispatchers.Default) {
                        preprocessor.sharpen(contrastBitmap)
                    }
                sharpened = sharpenedBitmap
                release(contrastBitmap)
                runPass(sharpenedBitmap)

                if (!anySuccess) {
                    OcrResult.Failure(firstFailure ?: "unreadable image")
                } else {
                    val merged =
                        mergeOcrLines(passes).ifBlank {
                            fallbackTexts.firstOrNull { it.isNotBlank() } ?: ""
                        }
                    OcrResult.Success(merged.trim())
                }
            } finally {
                release(sharpened)
                release(contrast)
                release(base)
                recognizer.close()
            }
        }

        private suspend fun decodeImage(contentUri: String): Bitmap? =
            try {
                withContext(Dispatchers.IO) {
                    preprocessor.decode(contentUri.toUri())
                }
            } catch (e: IOException) {
                Log.w(LOG_TAG, "Could not decode note image", e)
                null
            } catch (e: SecurityException) {
                Log.w(LOG_TAG, "Could not read note image", e)
                null
            }

        private suspend fun recognizeBitmap(
            recognizer: TextRecognizer,
            bitmap: Bitmap,
        ): OcrPass =
            suspendCoroutine { continuation ->
                var finished = false
                recognizer
                    .process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { text ->
                        if (finished) return@addOnSuccessListener
                        finished = true
                        val width = bitmap.width.toFloat()
                        val height = bitmap.height.toFloat()
                        val lines =
                            text.textBlocks
                                .flatMap { it.lines }
                                .mapNotNull { line ->
                                    val box = line.boundingBox ?: return@mapNotNull null
                                    val content = line.text.trim()
                                    if (content.isEmpty()) {
                                        null
                                    } else {
                                        OcrLine(
                                            text = content,
                                            confidence = line.confidence,
                                            left = box.left / width,
                                            top = box.top / height,
                                            right = box.right / width,
                                            bottom = box.bottom / height,
                                        )
                                    }
                                }
                        continuation.resume(OcrPass.Recognized(lines, text.text.orEmpty()))
                    }.addOnFailureListener { error ->
                        if (finished) return@addOnFailureListener
                        finished = true
                        continuation.resume(
                            OcrPass.Failed(error.message ?: error.javaClass.simpleName),
                        )
                    }.addOnCanceledListener {
                        if (finished) return@addOnCanceledListener
                        finished = true
                        continuation.resume(OcrPass.Failed("cancelled"))
                    }
            }

        private fun release(bitmap: Bitmap?) {
            if (bitmap != null && !bitmap.isRecycled) bitmap.recycle()
        }
    }

private sealed interface OcrPass {
    data class Recognized(
        val lines: List<OcrLine>,
        val text: String,
    ) : OcrPass

    data class Failed(
        val reason: String,
    ) : OcrPass
}
