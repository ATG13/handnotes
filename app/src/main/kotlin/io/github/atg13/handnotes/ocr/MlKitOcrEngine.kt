package io.github.atg13.handnotes.ocr

import android.content.Context
import androidx.core.net.toUri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class MlKitOcrEngine
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : OcrEngine {
        override suspend fun recognize(contentUri: String): OcrResult {
            val image =
                try {
                    InputImage.fromFilePath(context, contentUri.toUri())
                } catch (e: IOException) {
                    return OcrResult.Failure(e.message ?: "unreadable image")
                } catch (e: SecurityException) {
                    return OcrResult.Failure(e.message ?: "unreadable image")
                }
            val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            return suspendCancellableCoroutine { continuation ->
                recognizer
                    .process(image)
                    .addOnSuccessListener { text ->
                        if (continuation.isActive) {
                            continuation.resume(OcrResult.Success(text.text.orEmpty()))
                        }
                    }.addOnFailureListener { error ->
                        if (continuation.isActive) {
                            continuation.resume(OcrResult.Failure(error.message ?: error.javaClass.simpleName))
                        }
                    }.addOnCanceledListener {
                        if (continuation.isActive) {
                            continuation.resume(OcrResult.Failure("cancelled"))
                        }
                    }.addOnCompleteListener {
                        recognizer.close()
                    }
            }
        }
    }
