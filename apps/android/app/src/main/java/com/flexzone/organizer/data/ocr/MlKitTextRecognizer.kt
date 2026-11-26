package com.flexzone.organizer.data.ocr

import android.graphics.BitmapFactory
import com.flexzone.organizer.domain.ocr.OcrText
import com.flexzone.organizer.domain.ocr.TextRecognizer
import com.flexzone.organizer.domain.repository.SharedImageRepository
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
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
                .addOnSuccessListener { result -> cont.resume(OcrText(readingOrder(result))) }
                .addOnFailureListener { e -> cont.resumeWithException(e) }
        }
    }

    private companion object {
        const val MAX_SIDE = 2048
    }

    /**
     * ML Kit's block order is not always top-to-bottom (photos of a phone screen mix the
     * status bar and list rows). Rebuild the text line by line by on-screen position:
     * lines whose vertical centres are within half a line height share a row, read left to right.
     */
    private fun readingOrder(result: Text): String {
        val lines = result.textBlocks.flatMap { it.lines }.filter { it.boundingBox != null }
        if (lines.isEmpty()) return result.text
        val sorted = lines.sortedBy { it.boundingBox!!.centerY() }
        val rows = mutableListOf<MutableList<Text.Line>>()
        for (line in sorted) {
            val box = line.boundingBox!!
            val row = rows.lastOrNull()
            val ref = row?.first()?.boundingBox
            if (ref != null && kotlin.math.abs(box.centerY() - ref.centerY()) < ref.height() / 2) row.add(line) else rows.add(mutableListOf(line))
        }
        return rows.joinToString("\n") { row -> row.sortedBy { it.boundingBox!!.left }.joinToString(" ") { it.text } }
    }
}
