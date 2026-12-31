package com.mika.gamespace.ultron

import android.graphics.Bitmap
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * On-device bilingual OCR engine (Latin + Devanagari) powered by ML Kit.
 * Receives already-cropped small banner Bitmaps from [MikaScreenWatcher].
 * Runs offline with zero network calls; caller owns recycling the Bitmap.
 */
class MlKitBilingualOcrEngine : MikaScreenWatcher.BilingualOcrEngine {

    private val closed = java.util.concurrent.atomic.AtomicBoolean(false)
    private val latinRecognizer: TextRecognizer =
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val devanagariRecognizer: TextRecognizer =
        TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())

    override suspend fun recognizeBannerText(croppedBanner: Bitmap): String {
        if (closed.get() || croppedBanner.isRecycled) return ""
        val image = InputImage.fromBitmap(croppedBanner, 0)
        val latinText = awaitText(latinRecognizer.process(image))
        if (closed.get()) return latinText.trim()
        val devanagariText = awaitText(devanagariRecognizer.process(image))
        return buildString {
            val l = latinText.trim()
            val d = devanagariText.trim()
            if (l.isNotEmpty()) append(l)
            if (d.isNotEmpty() && !l.equals(d, ignoreCase = true)) {
                if (isNotEmpty()) append(' ')
                append(d)
            }
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { latinRecognizer.close() }
        runCatching { devanagariRecognizer.close() }
    }

    private suspend fun awaitText(task: Task<com.google.mlkit.vision.text.Text>): String =
        suspendCancellableCoroutine { cont ->
            task.addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result?.text.orEmpty())
            }.addOnFailureListener {
                if (cont.isActive) cont.resume("")
            }.addOnCanceledListener {
                if (cont.isActive) cont.resume("")
            }
        }
}
