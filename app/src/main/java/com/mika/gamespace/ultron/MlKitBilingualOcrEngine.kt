package com.mika.gamespace.ultron

import android.graphics.Bitmap
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.mika.gamespace.data.MikaAutoOptimizer
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * On-device bilingual OCR engine (Latin + Devanagari) powered by ML Kit.
 * Receives already-cropped small banner Bitmaps from [MikaScreenWatcher].
 * Runs offline with zero network calls; caller owns recycling the Bitmap.
 * Automatically degrades to Latin-only or silent no-op if a low-RAM/older device fails to load a model.
 */
class MlKitBilingualOcrEngine(
    private val enableDevanagari: Boolean = true
) : MikaScreenWatcher.BilingualOcrEngine {

    private val closed = java.util.concurrent.atomic.AtomicBoolean(false)
    private var latinRecognizer: TextRecognizer? = runCatching {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }.onFailure { err ->
        MikaAutoOptimizer.recordRuntimeFallback("ocr", "Latin OCR unavailable: ${err.javaClass.simpleName}")
    }.getOrNull()

    private var devanagariRecognizer: TextRecognizer? = if (enableDevanagari) {
        runCatching {
            TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build())
        }.onFailure { err ->
            MikaAutoOptimizer.recordRuntimeFallback("ocr", "Hindi OCR fallback to English-only: ${err.javaClass.simpleName}")
        }.getOrNull()
    } else null

    override suspend fun recognizeBannerText(croppedBanner: Bitmap): String {
        if (closed.get() || croppedBanner.isRecycled) return ""
        val latin = latinRecognizer
        val deva = devanagariRecognizer
        if (latin == null && deva == null) return ""

        return try {
            val image = InputImage.fromBitmap(croppedBanner, 0)
            val latinText = if (latin != null) awaitText(latin.process(image)) else ""
            if (closed.get()) return latinText.trim()
            val devanagariText = if (deva != null) awaitText(deva.process(image)) else ""
            buildString {
                val l = latinText.trim()
                val d = devanagariText.trim()
                if (l.isNotEmpty()) append(l)
                if (d.isNotEmpty() && !l.equals(d, ignoreCase = true)) {
                    if (isNotEmpty()) append(' ')
                    append(d)
                }
            }
        } catch (t: Throwable) {
            MikaAutoOptimizer.recordRuntimeFallback("ocr", "OCR paused after error: ${t.javaClass.simpleName}")
            ""
        }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        runCatching { latinRecognizer?.close() }
        runCatching { devanagariRecognizer?.close() }
        latinRecognizer = null
        devanagariRecognizer = null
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
