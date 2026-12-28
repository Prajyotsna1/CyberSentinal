package com.example.scamcallmonitor.gateway

import android.content.Context
import android.util.AtomicFile
import com.example.scamcallmonitor.history.EncryptedFile
import com.example.scamcallmonitor.screening.internationalNumber
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

internal fun validOrigin(origin: String) =
    origin.length <= 253 && origin.matches(Regex("""https://[a-z0-9]+(?:[.-][a-z0-9]+)+"""))

/** No provider credential is provisioned to the handset. */
internal class Connection(val origin: String, private val token: String, val number: String, val outbound: Boolean) {
    init {
        require(validOrigin(origin) && token.matches(Regex("[a-f0-9]{64}")))
        require(internationalNumber(number) == number)
    }

    fun samePair(other: Connection?) = origin == other?.origin && token == other.token && number == other.number

    suspend fun verify() = provision(origin, token)

    fun socketRequest() = request(origin, token, "/device").build()

    suspend fun callback(target: String) = withContext(Dispatchers.IO) {
        require(outbound && target != number && internationalNumber(target) == target)
        val req = request(origin, token, "/callback").post(target.toRequestBody()).build()
        client.newCall(req).execute().use { check(it.code == 202) }
    }

    fun encode() = JSONObject().put("url", origin).put("key", token).put("number", number)
        .put("outbound", outbound).toString().toByteArray()

    companion object {
        val client = OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
            .retryOnConnectionFailure(false).connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS).pingInterval(5, TimeUnit.SECONDS).build()

        private fun request(origin: String, token: String, path: String): Request.Builder {
            require(validOrigin(origin) && token.matches(Regex("[a-f0-9]{64}")))
            return Request.Builder().url(origin + path).header("Authorization", "Bearer $token")
                .header("Cache-Control", "no-store")
        }

        suspend fun provision(origin: String, token: String) = withContext(Dispatchers.IO) {
            val req = request(origin, token, "/info").post(ByteArray(0).toRequestBody()).build()
            client.newCall(req).execute().use { response ->
                check(response.code == 200)
                val bytes = response.body.source()
                require(!bytes.request(1025))
                val json = JSONObject(bytes.readUtf8())
                Connection(origin, token, json.getString("number"), json.getBoolean("outbound"))
            }
        }

        private fun store(context: Context) = EncryptedFile(
            AtomicFile(context.noBackupFilesDir.resolve("guard.gateway")), "cs.guard.gateway.v1")

        @Synchronized fun save(context: Context, connection: Connection?) {
            val payload = connection?.encode()
            try { store(context).write(payload) } finally { payload?.fill(0) }
        }

        @Synchronized fun load(context: Context): Connection? {
            val payload = store(context).read() ?: return null
            return try {
                val json = JSONObject(payload.toString(Charsets.UTF_8))
                Connection(json.getString("url"), json.getString("key"), json.getString("number"),
                    json.getBoolean("outbound"))
            } finally { payload.fill(0) }
        }
    }
}
