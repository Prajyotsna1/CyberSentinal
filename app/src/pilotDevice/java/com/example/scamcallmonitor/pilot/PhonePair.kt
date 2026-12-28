package com.example.scamcallmonitor.pilot

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkAddress
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.*
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.util.Base64
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocket

internal interface Pairing {
    val host: Boolean
    suspend fun exchange(context: Context, rtc: VoicePeer, show: (String?) -> Unit, onGrant: (TrialGrant?) -> Unit)
}

// A single invitation conveys an ephemeral TLS certificate and a separate random bearer.
// The receiver never follows a URL or resolves a name supplied by the other phone.
internal class PhoneTicket(
    val address: Inet4Address, val port: Int, val secret: ByteArray, val certificate: X509Certificate
) {
    fun encode(): String {
        val encoder = Base64.getUrlEncoder().withoutPadding()
        return listOf("CS1", address.hostAddress, port.toString(), encoder.encodeToString(secret),
            encoder.encodeToString(certificate.encoded)).joinToString(":")
    }

    companion object {
        fun parse(value: String): PhoneTicket {
            require(value.length in 100..1200)
            val parts = value.split(':')
            require(parts.size == 5 && parts[0] == "CS1")
            val octets = parts[1].split('.')
            require(octets.size == 4)
            val address = InetAddress.getByAddress(ByteArray(4) {
                octets[it].toInt().also { n -> require(n in 0..255) }.toByte()
            }) as Inet4Address
            require(address.isSiteLocalAddress && address.hostAddress == parts[1])
            val port = parts[2].toInt()
            require(port in 1024..65535)
            val secret = Base64.getUrlDecoder().decode(parts[3])
            require(secret.size == 24)
            val cert = CertificateFactory.getInstance("X.509")
                .generateCertificate(Base64.getUrlDecoder().decode(parts[4]).inputStream()) as X509Certificate
            cert.checkValidity()
            require(cert.subjectAlternativeNames.orEmpty().any { it[0] == 7 && it[1] == parts[1] })
            val ticket = PhoneTicket(address, port, secret, cert)
            require(ticket.encode() == value)
            return ticket
        }
    }
}

// IpPrefix(InetAddress, Int) is unavailable on Android 12.
internal fun permitsPeer(local: Inet4Address, prefix: Int, peer: InetAddress): Boolean {
    if (prefix !in 1..32 || peer !is Inet4Address || peer == local ||
        !local.isSiteLocalAddress || !peer.isSiteLocalAddress) return false
    val changed = ByteBuffer.wrap(local.address).int xor ByteBuffer.wrap(peer.address).int
    return changed ushr (32 - prefix) == 0
}

private class Wifi(val network: Network, val link: LinkAddress) {
    val address get() = link.address as Inet4Address
    fun permits(peer: InetAddress) = permitsPeer(address, link.prefixLength, peer)
}

@Suppress("DEPRECATION")
private fun wifi(context: Context): Wifi {
    val connectivity = context.getSystemService(ConnectivityManager::class.java)
    return connectivity.allNetworks.firstNotNullOf { network ->
        if (connectivity.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true)
            return@firstNotNullOf null
        connectivity.getLinkProperties(network)?.linkAddresses?.firstOrNull {
            it.address is Inet4Address && it.address.isSiteLocalAddress
        }?.let { Wifi(network, it) }
    }
}

/** No desktop, persistent keys, discovery broadcasts, relay or trial privileges. */
internal class PhonePair(private val ticket: PhoneTicket? = null) : Pairing {
    override val host = ticket == null

    override suspend fun exchange(context: Context, rtc: VoicePeer, show: (String?) -> Unit,
                                  onGrant: (TrialGrant?) -> Unit) {
        val local = withContext(Dispatchers.IO) { wifi(context) }
        if (ticket == null) {
            val offer = rtc.describe(true)
            val answer = withContext(Dispatchers.IO) { serve(local, offer, show) }
            rtc.remote(answer, false)
        } else {
            require(local.permits(ticket.address))
            withContext(Dispatchers.IO) {
                val trust = HandshakeCertificates.Builder().addTrustedCertificate(ticket.certificate).build()
                local.network.socketFactory.createSocket().use { raw ->
                    raw.connect(InetSocketAddress(ticket.address, ticket.port), 5000)
                    val ip = requireNotNull(ticket.address.hostAddress)
                    (trust.sslSocketFactory().createSocket(raw, ip, ticket.port, true) as SSLSocket).use { tls ->
                        tls.soTimeout = 8000
                        tls.sslParameters = tls.sslParameters.apply { endpointIdentificationAlgorithm = "HTTPS" }
                        tls.startHandshake()
                        check(tls.session.peerCertificates.first() == ticket.certificate)
                        tls.outputStream.write(ticket.secret)
                        val offer = tls.readDescription()
                        val answer = withContext(Dispatchers.Main.immediate) {
                            rtc.remote(offer, true)
                            rtc.describe(false)
                        }
                        tls.writeDescription(answer)
                    }
                }
            }
        }
    }

    private suspend fun serve(local: Wifi, offer: String, show: (String?) -> Unit): String {
        val ip = requireNotNull(local.address.hostAddress)
        val identity = HeldCertificate.Builder().ecdsa256().commonName("Pilot")
            .addSubjectAlternativeName(ip).validityInterval(System.currentTimeMillis() - 300_000,
                System.currentTimeMillis() + 300_000).build()
        val tls = HandshakeCertificates.Builder().heldCertificate(identity).build()
        val secret = ByteArray(24).also { SecureRandom().nextBytes(it) }
        val listener = tls.sslContext().serverSocketFactory.createServerSocket(0, 2, local.address) as SSLServerSocket
        try {
            listener.soTimeout = 400
            val invite = PhoneTicket(local.address, listener.localPort, secret, identity.certificate).encode()
            withContext(Dispatchers.Main.immediate) { show(invite) }
            while (true) {
                currentCoroutineContext().ensureActive()
                val socket = try { listener.accept() as SSLSocket } catch (_: SocketTimeoutException) { continue }
                socket.use {
                    if (!local.permits(it.inetAddress)) return@use
                    it.soTimeout = 3000
                    val proof = ByteArray(secret.size)
                    try {
                        it.startHandshake()
                        DataInputStream(it.inputStream).readFully(proof)
                        if (!MessageDigest.isEqual(proof, secret)) return@use
                    } catch (_: java.io.IOException) {
                        return@use
                    } finally { proof.fill(0) }
                    listener.close()
                    withContext(Dispatchers.Main.immediate) { show(null) }
                    it.soTimeout = 15_000
                    it.writeDescription(offer)
                    return it.readDescription()
                }
            }
        } finally {
            listener.close()
            secret.fill(0)
        }
    }

    private fun SSLSocket.writeDescription(sdp: String) {
        val bytes = sdp.toByteArray()
        require(bytes.size in 1..32768)
        DataOutputStream(outputStream).apply { writeInt(bytes.size); write(bytes); flush() }
    }

    private fun SSLSocket.readDescription(): String {
        val input = DataInputStream(inputStream)
        val length = input.readInt()
        require(length in 1..32768)
        return ByteArray(length).also { input.readFully(it) }.decodeToString(throwOnInvalidSequence = true)
    }
}
