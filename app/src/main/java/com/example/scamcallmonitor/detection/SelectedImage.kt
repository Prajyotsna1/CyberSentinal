package com.example.scamcallmonitor.detection

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.io.InputStream

/** Identical stream, format and pixel limits for QR and text. The caller owns the bitmap. */
internal object SelectedImage {
    private const val MAX_BYTES = 10_000_000
    private const val MAX_PIXELS = 20_000_000L

    fun decode(stream: InputStream): Bitmap? {
        val bytes = boundedBytes(stream) ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        if (bounds.outMimeType !in setOf("image/png", "image/jpeg") ||
            w < 21 || h < 21 || w.toLong() * h > MAX_PIXELS) return null

        // Limit peak bitmap and luminance allocations even on a small device.
        val options = BitmapFactory.Options().apply { inSampleSize = 1 }
        while (maxOf(w, h) / options.inSampleSize > 2048) options.inSampleSize *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private fun boundedBytes(input: InputStream): ByteArray? {
        val buffer = ByteArray(8192)
        val output = ByteArrayOutputStream()
        while (true) {
            if (Thread.currentThread().isInterrupted) return null
            val n = input.read(buffer, 0, minOf(buffer.size, MAX_BYTES + 1 - output.size()))
            if (n == -1) return output.toByteArray()
            if (n <= 0 || n + output.size() > MAX_BYTES) return null
            output.write(buffer, 0, n)
        }
    }
}
