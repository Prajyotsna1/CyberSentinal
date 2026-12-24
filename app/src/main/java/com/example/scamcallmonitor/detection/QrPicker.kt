package com.example.scamcallmonitor.detection

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContract
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.CancellationException

/** Null means the person cancelled. A successful response with no single URI is a failed check. */
internal data class QrSelection(val uri: Uri?) {
    fun read(open: (Uri) -> InputStream?): UpiRequest? {
        if (uri == null) return null
        return try {
            open(uri)?.use(QrReader::read)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            // Includes providers that withdrew the temporary grant or stopped responding.
            null
        }
    }
}

internal object QrPicker : ActivityResultContract<Unit, QrSelection?>() {
    override fun createIntent(context: Context, input: Unit): Intent =
        Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
            .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/png", "image/jpeg"))
            .putExtra(Intent.EXTRA_LOCAL_ONLY, true)
            .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, false)

    override fun parseResult(resultCode: Int, intent: Intent?): QrSelection? {
        if (resultCode == Activity.RESULT_CANCELED) return null
        if (resultCode != Activity.RESULT_OK || intent == null) return QrSelection(null)
        return try {
            val clip = intent.clipData
            if (clip != null && clip.itemCount != 1) return QrSelection(null)
            val item = clip?.getItemAt(0)
            val uri = intent.data ?: item?.uri
            if (uri?.scheme != ContentResolver.SCHEME_CONTENT || uri.authority.isNullOrBlank() ||
                (item != null && (item.uri != uri || item.intent != null || item.text != null))) {
                QrSelection(null)
            } else QrSelection(uri)
        } catch (_: RuntimeException) {
            QrSelection(null)
        }
    }
}
