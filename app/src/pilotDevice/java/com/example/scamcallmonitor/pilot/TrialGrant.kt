package com.example.scamcallmonitor.pilot

import java.io.File
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Signature
import java.util.Base64

internal enum class TrialMode { SHADOW, DISCONNECT }

/** Issued only by the pinned lab host for a single invitation. Never saved. */
internal class TrialGrant private constructor(
    val mode: TrialMode,
    val actor: Boolean,
    val language: String,
    val route: String,
    private val issued: Long,
    private val expires: Long,
    private val deadline: Long
) {
    fun current(wall: Long = System.currentTimeMillis(), elapsed: Long = android.os.SystemClock.elapsedRealtime()) =
        wall in issued until expires && elapsed < deadline

    companion object {
        fun verify(header: String, key: PublicKey, code: String, path: String,
                   wall: Long = System.currentTimeMillis(), elapsed: Long = android.os.SystemClock.elapsedRealtime()
        ): TrialGrant? = runCatching {
            if (header.length > 1024) return null
            val value = header.substringBefore('.')
            val valid = Signature.getInstance("SHA256withRSA").run {
                initVerify(key)
                update(value.toByteArray())
                verify(Base64.getDecoder().decode(header.substringAfter('.')))
            }
            if (!valid) return null
            val f = value.split('|')
            if (f.size != 9 || f[0] != "pilot-webrtc-49" || f[2] !in listOf("A", "B")) return null
            val mode = when (f[1]) {
                "shadow" -> TrialMode.SHADOW
                "disconnect" -> TrialMode.DISCONNECT
                else -> return null
            }
            val issued = f[6].toLong()
            val expires = f[7].toLong()
            if (issued < 0 || wall !in issued until expires || expires - issued > 300_000) return null
            val digest = MessageDigest.getInstance("SHA-256")
            fun hex() = digest.digest().joinToString("") { "%02x".format(it) }
            digest.update(code.toByteArray())
            if (hex() != f[8]) return null
            File(path).inputStream().use { input ->
                val bytes = ByteArray(65536)
                while (true) {
                    val length = input.read(bytes)
                    if (length < 0) break
                    digest.update(bytes, 0, length)
                }
            }
            if (hex() != f[5]) return null
            TrialGrant(mode, code.startsWith(f[2]), f[3], f[4], issued, expires, elapsed + (expires - wall))
        }.getOrNull()
    }
}
