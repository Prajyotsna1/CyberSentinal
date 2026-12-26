package com.example.scamcallmonitor

import com.example.scamcallmonitor.detection.QrReader

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

internal fun qrFixture(value: String, count: Int, format: Bitmap.CompressFormat): ByteArrayInputStream {
    val matrix = QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, 320, 320)
    val bitmap = Bitmap.createBitmap(320 * count, 320, Bitmap.Config.ARGB_8888)
    Canvas(bitmap).drawColor(Color.WHITE)
    for (x in 0 until bitmap.width) for (y in 0 until bitmap.height) {
        if (matrix[x % 320, y]) bitmap.setPixel(x, y, Color.BLACK)
    }
    val bytes = ByteArrayOutputStream()
    bitmap.compress(format, 95, bytes)
    bitmap.recycle()
    return bytes.toByteArray().inputStream()
}

class QrTest {
    @Test fun Q01_Q05_oneLocalImageAndNoMultipleOrExternalLinks() {
        val uri = "upi://pay?pa=sample@bank&am=2000"
        for (format in listOf(Bitmap.CompressFormat.PNG, Bitmap.CompressFormat.JPEG)) {
            assertEquals(200000L, QrReader.read(qrFixture(uri, 1, format))?.paise)
            assertNull(QrReader.read(qrFixture(uri, 2, format)))
            assertNull(QrReader.read(qrFixture("https://example.invalid", 1, format)))
        }
        assertNull(QrReader.read("invalid".byteInputStream()))
        assertNull(QrReader.read(ByteArray(10_000_001).inputStream()))
    }

    @Test fun q05_oversizedDimensionsAndUnsupportedImageTypes() {
        val uri = "upi://pay?pa=sample@bank&am=2000"
        val png = qrFixture(uri, 1, Bitmap.CompressFormat.PNG).readBytes()
        val header = java.nio.ByteBuffer.wrap(png)
        header.putInt(16, 5000)
        header.putInt(20, 4001)
        header.putInt(29, java.util.zip.CRC32().apply { update(png, 12, 17) }.value.toInt())
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(png, 0, png.size, bounds)
        assertTrue(bounds.outWidth.toLong() * bounds.outHeight > 20_000_000)
        assertNull(QrReader.read(png.inputStream()))
        assertNull(QrReader.read(qrFixture(uri, 1, Bitmap.CompressFormat.WEBP_LOSSLESS)))
    }
}
