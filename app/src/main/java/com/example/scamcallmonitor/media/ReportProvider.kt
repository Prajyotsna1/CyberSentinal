package com.example.scamcallmonitor.media

import android.content.*
import android.database.MatrixCursor
import android.net.Uri
import android.os.*
import android.os.storage.StorageManager
import android.provider.OpenableColumns
import android.system.ErrnoException
import android.system.OsConstants
import java.io.FileNotFoundException
import java.util.UUID

/** One short-lived, read-only virtual file. There is no cache path to recover after process death. */
internal class ReportLease(private val context: Context, private val clock: () -> Long = SystemClock::elapsedRealtime) {
    private data class File(val uri: Uri, val bytes: ByteArray, val expires: Long)
    private var active: File? = null
    private val timer = Handler(Looper.getMainLooper())

    @Synchronized fun publish(pdf: ByteArray): Uri {
        active?.let { revoke(it.uri) }
        val uri = Uri.Builder().scheme("content").authority("${context.packageName}.reports")
            .appendPath(UUID.randomUUID().toString()).build()
        active = File(uri, pdf, clock() + LIFETIME)
        timer.postAtTime({ revoke(uri) }, uri, SystemClock.uptimeMillis() + LIFETIME)
        return uri
    }

    @Synchronized fun revoke(uri: Uri) {
        val file = active?.takeIf { it.uri == uri } ?: return
        active = null
        timer.removeCallbacksAndMessages(uri)
        file.bytes.fill(0)
        context.revokeUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun bytes(uri: Uri): ByteArray {
        val file = active?.takeIf { it.uri == uri } ?: throw FileNotFoundException()
        if (clock() >= file.expires) {
            revoke(uri)
            throw FileNotFoundException()
        }
        return file.bytes
    }

    @Synchronized fun size(uri: Uri) = bytes(uri).size.toLong()

    @Synchronized fun read(uri: Uri, offset: Long, size: Int, data: ByteArray): Int {
        val bytes = bytes(uri)
        if (offset !in 0L until bytes.size.toLong()) return 0
        val n = minOf(bytes.size - offset.toInt(), size, data.size)
        bytes.copyInto(data, 0, offset.toInt(), offset.toInt() + n)
        return n
    }

    companion object { const val LIFETIME = 5 * 60 * 1000L }
}

internal class ReportProvider : ContentProvider() {
    override fun onCreate() = true
    override fun getType(uri: Uri) = "application/pdf"
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                       selectionArgs: Array<out String>?, sortOrder: String?): MatrixCursor {
        val columns = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val size = reports.size(uri)
        return MatrixCursor(columns, 1).apply {
            addRow(columns.map {
                when (it) {
                    OpenableColumns.DISPLAY_NAME -> "CyberSentinel.pdf"
                    OpenableColumns.SIZE -> size
                    else -> null
                }
            })
        }
    }
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException()
        val length = reports.size(uri)
        val storage = requireNotNull(context).getSystemService(StorageManager::class.java)
        return storage.openProxyFileDescriptor(ParcelFileDescriptor.MODE_READ_ONLY, object : ProxyFileDescriptorCallback() {
            override fun onGetSize() = length
            override fun onRead(offset: Long, size: Int, data: ByteArray): Int = try {
                reports.read(uri, offset, size, data)
            } catch (_: FileNotFoundException) {
                throw ErrnoException("read", OsConstants.ENOENT)
            }
            override fun onRelease() = Unit
        }, worker)
    }

    companion object {
        val reports by lazy { ReportLease(com.example.scamcallmonitor.ScamCallApplication.instance) }
        private val worker by lazy { Handler(HandlerThread("pdf-read").apply { start() }.looper) }
    }
}
