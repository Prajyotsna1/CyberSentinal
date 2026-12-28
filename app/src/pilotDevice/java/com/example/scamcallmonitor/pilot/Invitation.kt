package com.example.scamcallmonitor.pilot

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.URL
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory

/** The operator gives each device a different single-use bearer invitation. No user-supplied
 * host, redirect, cleartext fallback, query parameter, disk cache or general trust store. */
internal class Invitation(private val code: String) : Pairing {
    init { require(valid(code)) }
    override val host = code.startsWith('A')
    companion object {
        fun valid(value: String) = value.matches(Regex("[AB][a-f0-9]{32}"))
    }

    override suspend fun exchange(context: Context, rtc: VoicePeer, show: (String?) -> Unit, onGrant: (TrialGrant?) -> Unit) {
        check(com.example.scamcallmonitor.BuildConfig.DESKTOP_PAIRING)
        val origin = context.assets.open("pilot-origin.txt").bufferedReader().use { it.readText() }
        require(origin.matches(Regex("""https://[0-9.]+:8643""")))
        val cert = context.assets.open("pilot-host.pem").use {
            CertificateFactory.getInstance("X.509").generateCertificate(it) as X509Certificate
        }
        cert.checkValidity()
        val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null)
            setCertificateEntry("pilot", cert)
        }
        val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(store) }
        val sockets = SSLContext.getInstance("TLS").apply { init(null, trust.trustManagers, null) }.socketFactory
        suspend fun post(path: String, payload: String = ""): String? = withContext(Dispatchers.IO) {
            val conn = URL(origin + path).openConnection() as HttpsURLConnection
            try {
                conn.sslSocketFactory = sockets
                conn.instanceFollowRedirects = false
                conn.useCaches = false
                conn.connectTimeout = 3500
                conn.readTimeout = 5000
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Authorization", "Bearer $code")
                conn.setRequestProperty("Content-Type", "application/sdp")
                val bytes = payload.toByteArray()
                require(bytes.size <= 32768)
                conn.setFixedLengthStreamingMode(bytes.size)
                conn.outputStream.use { it.write(bytes) }
                when (conn.responseCode) {
                    204 -> null
                    200 -> conn.inputStream.use { input ->
                        val grant = conn.getHeaderField("X-Pilot-Trial")?.let {
                            TrialGrant.verify(it, cert.publicKey, code, context.applicationInfo.sourceDir)
                        }
                        withContext(Dispatchers.Main.immediate) { onGrant(grant) }
                        val buffer = ByteArray(32769)
                        var count = 0
                        while (count < buffer.size) {
                            val n = input.read(buffer, count, buffer.size - count)
                            if (n < 0) break
                            count += n
                        }
                        require(count in 1..32768)
                        String(buffer, 0, count, Charsets.UTF_8)
                    }
                    else -> error("Invitation unavailable")
                }
            } finally { conn.disconnect() }
        }
        suspend fun receive(): String {
            while (true) {
                post("/read")?.let { return it }
                delay(650)
            }
        }
        if (host) {
            post("/publish", rtc.describe(true))
            rtc.remote(receive(), false)
        } else {
            rtc.remote(receive(), true)
            post("/publish", rtc.describe(false))
        }
    }
}
