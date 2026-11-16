package com.flexzone.organizer.data.ocr

import android.graphics.BitmapFactory
import com.flexzone.organizer.domain.ocr.OcrText
import com.flexzone.organizer.domain.ocr.TextRecognizer
import com.flexzone.organizer.domain.repository.SharedImageRepository
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/**
 * On-device OCR with ML Kit Text Recognition v2 (bundled Latin model).
 * Runs fully offline; the image never leaves the device. Recognized text is
 * never logged (it may contain names or access codes).
 */
@Singleton
class MlKitTextRecognizer @Inject constructor(
    private val images: SharedImageRepository,
) : TextRecognizer {

    override val isAvailable: Boolean = true

    // Created lazily: no native model is loaded until OCR is actually requested.
    private val client by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    override suspend fun recognize(imageId: String): OcrText {
        val bitmap = withContext(Dispatchers.IO) {
            val file = images.fileFor(imageId)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            // ML Kit recommends ~16px per character; screenshots rarely need > 2048 px.
            var sample = 1
            while (bounds.outWidth / sample > MAX_SIDE || bounds.outHeight / sample > MAX_SIDE) sample *= 2
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: throw IOException("Imagen no legible")
        }
        val input = InputImage.fromBitmap(bitmap, 0)
        return suspendCancellableCoroutine { cont ->
            client.process(input)
                .addOnSuccessListener { result -> cont.resume(OcrText(result.text)) }
                .addOnFailureListener { e -> cont.resumeWithException(e) }
        }
    }

    private companion object {
        const val MAX_SIDE = 2048
    }
}
