package com.example.scamcallmonitor.accounts

import android.content.Context
import android.util.AtomicFile
import com.example.scamcallmonitor.history.EncryptedFile
import org.json.JSONObject

/** One owner per process. Call from the serialized sync worker, never from composition. */
internal interface SyncJournal {
    fun read(): JSONObject?
    fun replace(state: JSONObject?)
}

internal class EncryptedSyncJournal(context: Context, alias: String = "account-queue-v1") : SyncJournal {
    private val storage = EncryptedFile(AtomicFile(context.noBackupFilesDir.resolve(alias)), alias)

    override fun read(): JSONObject? {
        val data = storage.read() ?: return null
        return try {
            require(data.size <= MAX_BYTES)
            JSONObject(data.decodeToString())
        } finally {
            data.fill(0)
        }
    }

    override fun replace(state: JSONObject?) {
        val bytes = state?.toString()?.encodeToByteArray()
        try {
            require(bytes == null || bytes.size <= MAX_BYTES)
            storage.write(bytes)
        } finally {
            bytes?.fill(0)
        }
    }

    private companion object { const val MAX_BYTES = 256 * 1024 }
}
