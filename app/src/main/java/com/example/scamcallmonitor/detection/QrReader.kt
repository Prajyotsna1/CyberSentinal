package com.example.scamcallmonitor.detection

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.multi.qrcode.detector.MultiDetector
import com.google.zxing.qrcode.decoder.Decoder
import java.io.InputStream

/** A temporary picker grant is the only image input. Call from a worker and close the stream. */
object QrReader {
    fun read(stream: InputStream): UpiRequest? {
        try {
            val bitmap = SelectedImage.decode(stream) ?: return null
            val luminance = try {
                val pixels = IntArray(bitmap.width * bitmap.height)
                bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
            } finally {
                bitmap.recycle()
            }
            val binary = BinaryBitmap(HybridBinarizer(luminance))
            // Count candidate symbols before decoding to reject even two identical requests.
            val code = MultiDetector(binary.blackMatrix).detectMulti(emptyMap<com.google.zxing.DecodeHintType, Any>()).singleOrNull() ?: return null
            val decoded = Decoder().decode(code.bits)
            if (decoded.hasStructuredAppend()) return null
            return UpiRequest.parse(decoded.text)
        } catch (_: Exception) {
            return null
        }
    }
}
