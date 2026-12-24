package com.example.scamcallmonitor.media

import android.graphics.*
import androidx.core.graphics.createBitmap
import com.example.scamcallmonitor.detection.SelectedImage
import com.example.scamcallmonitor.detection.TextScamChecker
import com.googlecode.tesseract.android.TessBaseAPI
import com.googlecode.tesseract.android.TessBaseAPI.PageIteratorLevel.RIL_TEXTLINE
import java.io.File
import java.io.InputStream

internal data class ScreenshotDraft(val text: String, val topPercent: Int, val bottomPercent: Int, val amount: String? = null) : MediaDraft

/** Single image, single engine. No temporary image, text output file or recognition log. */
internal object ScreenshotReader {
    private inline fun <T> recognize(root: File, bitmap: Bitmap, result: (TessBaseAPI, String) -> T): T? {
        checkInterrupted()
        lateinit var engine: TessBaseAPI
        engine = TessBaseAPI { if (Thread.currentThread().isInterrupted) engine.stop() }
        try {
            if (engine.version != EnglishPack.ENGINE ||
                !engine.init(root.absolutePath, "eng", TessBaseAPI.OEM_LSTM_ONLY)) return null
            engine.pageSegMode = TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK
            engine.setImage(bitmap)
            val text = engine.getUTF8Text() ?: return null
            checkInterrupted()
            return result(engine, text)
        } finally {
            engine.recycle()
        }
    }

    fun selfTest(root: File): Boolean {
        val bitmap = createBitmap(920, 152)
        return try {
            Canvas(bitmap).apply {
                drawColor(Color.WHITE)
                drawText(EnglishPack.PHRASE, 38f, 107f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = 86f
                    color = Color.BLACK
                })
            }
            recognize(root, bitmap) { _, text -> text.trim() == EnglishPack.PHRASE } == true
        } finally {
            bitmap.recycle()
        }
    }

    fun read(pack: OcrPack, stream: InputStream): ScreenshotDraft? {
        val bitmap = SelectedImage.decode(stream) ?: return null
        return try {
            pack.withVerifiedData { root ->
                recognize(root, bitmap) { engine, text ->
                    if (text.length > TextScamChecker.MAX_CHARS || engine.meanConfidence() < 50) return@recognize null
                    val masked = MediaText.mask(text)
                    if (masked.none { it.isLetter() }) return@recognize null
                    val region = Rect()
                    val lines = engine.resultIterator ?: return@recognize null
                    try {
                        lines.begin()
                        do {
                            checkInterrupted()
                            region.union(lines.getBoundingRect(RIL_TEXTLINE))
                        } while (lines.next(RIL_TEXTLINE))
                    } finally {
                        lines.delete()
                    }
                    if (!region.intersect(0, 0, bitmap.width, bitmap.height)) return@recognize null
                    ScreenshotDraft(masked, region.top * 100 / bitmap.height,
                        (region.bottom * 100 + bitmap.height - 1) / bitmap.height, ScreenshotAmount.find(text))
                }
            }
        } finally {
            bitmap.recycle()
        }
    }
}
