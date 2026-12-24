package com.example.scamcallmonitor.media

import java.io.File
import java.io.InputStream
import java.io.InterruptedIOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/** This preview accepts exactly one upstream file. The detached signature covers the whole allowlist. */
internal object EnglishPack {
    const val SIZE = 4_113_088
    const val ENGINE = "5.5.1"
    const val VERSION = "4.1.0"
    const val PHRASE = "CHECK MESSAGE"
    private const val SHA = "7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2"
    private const val PUBLIC_KEY = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEdRA/MFNif9LZh2wvzJsohsX/ZBJms6tXFRi/nBqO/jYojNlXSPdlPvx7lXxlN6livZFIUvViqi0/1hYItXfPjA=="
    private const val SIGNATURE = "MEYCIQDRr3D2tOJY96K7u9gkA0PrDNxtUT4AAKWWSDYWms+RHQIhAI/SKq6iQo6Q344ClZkMWE1PueJ3AoY61Y2BWkz4UVzE"

    fun trusted(): Boolean {
        val decoder = Base64.getDecoder()
        val key = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(decoder.decode(PUBLIC_KEY)))
        return Signature.getInstance("SHA256withECDSA").run {
            initVerify(key)
            update("eng|$VERSION|$ENGINE|$SIZE|$SHA|$PHRASE".toByteArray())
            verify(decoder.decode(SIGNATURE))
        }
    }

    fun matches(bytes: ByteArray): Boolean {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return bytes.size == SIZE && digest.joinToString("") { "%02x".format(it) } == SHA
    }
}

internal fun checkInterrupted() {
    if (Thread.currentThread().isInterrupted) throw InterruptedIOException()
}

/** Serialize validation, activation and removal. Disk never receives untrusted picker bytes. */
internal class OcrPack(private val root: File, private val selfTest: (File) -> Boolean) {
    private val active = root.resolve("tessdata/eng.traineddata")
    private val staging = root.resolve("pending")

    private fun checked(input: InputStream): ByteArray? {
        if (!EnglishPack.trusted()) return null
        val bytes = ByteArray(EnglishPack.SIZE)
        var offset = 0
        while (offset < bytes.size) {
            checkInterrupted()
            val count = input.read(bytes, offset, minOf(8192, bytes.size - offset))
            if (count <= 0) return null
            offset += count
        }
        return bytes.takeIf { input.read() == -1 && EnglishPack.matches(it) }
    }

    @Synchronized fun installed(): Boolean {
        staging.deleteRecursively()
        return active.isFile && active.inputStream().use { checked(it) != null }
    }

    @Synchronized fun remove() = root.deleteRecursively()

    @Synchronized fun install(input: InputStream): Boolean {
        staging.deleteRecursively()
        val bytes = checked(input) ?: return false
        val file = staging.resolve("tessdata/eng.traineddata")
        try {
            if (!file.parentFile!!.mkdirs()) return false
            file.outputStream().use { out ->
                out.write(bytes)
                out.fd.sync()
            }
            checkInterrupted()
            if (!selfTest(staging)) return false
            active.parentFile!!.mkdirs()
            checkInterrupted()
            Files.move(file.toPath(), active.toPath(), StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING)
            return true
        } finally {
            staging.deleteRecursively()
        }
    }

    @Synchronized fun <T> withVerifiedData(block: (File) -> T): T? =
        if (installed()) block(root) else null
}
