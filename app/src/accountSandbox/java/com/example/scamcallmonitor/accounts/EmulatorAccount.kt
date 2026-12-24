package com.example.scamcallmonitor.accounts

import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.util.concurrent.atomic.AtomicReference

/** Compiled only into the opt-in test package. Both ports use adb reverse. */
internal class EmulatorAccount : SyncGateway {
    private val active = AtomicReference<HttpURLConnection?>()
    @Volatile private var stopped = false
    @Volatile var session: VerifiedSession? = null
        private set
    private var token: String? = null

    fun cancel() {
        stopped = true
        val connection = active.getAndSet(null) ?: return
        // An interrupted socket close must not block Android's main thread.
        Thread({ connection.disconnect() }, "account-disconnect").start()
    }

    fun resumeAfterCancellation() {
        check(active.get() == null)
        stopped = false
    }

    fun signOut() {
        session = null
        token = null
    }

    private fun post(path: String, data: JSONObject, bearer: String? = null): JSONObject {
        val connection = URL("http://127.0.0.1:$path").openConnection(Proxy.NO_PROXY) as HttpURLConnection
        check(active.compareAndSet(null, connection))
        try {
            check(!stopped)
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.connectTimeout = 5_000
            connection.readTimeout = 25_000
            connection.setRequestProperty("Content-Type", "application/json")
            bearer?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
            connection.doOutput = true
            connection.outputStream.use { it.write(data.toString().encodeToByteArray()) }
            val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
            val result = requireNotNull(stream).bufferedReader().use { reader ->
                val text = StringBuilder()
                val buffer = CharArray(2048)
                while (true) {
                    val size = reader.read(buffer)
                    if (size < 0) break
                    require(text.length + size <= 64 * 1024)
                    text.append(buffer, 0, size)
                }
                JSONObject(text.toString())
            }
            check(!stopped)
            return result
        } finally {
            active.compareAndSet(connection, null)
            connection.disconnect()
        }
    }

    class RejectedCredentials : Exception()

    private fun identity(action: String, data: JSONObject) =
        post("9099/identitytoolkit.googleapis.com/v1/accounts:$action?key=demo", data)
            .also {
                if (action == "signInWithPassword" && it.optJSONObject("error")?.optString("message")
                    in setOf("EMAIL_NOT_FOUND", "INVALID_LOGIN_CREDENTIALS", "USER_DISABLED")) {
                    throw RejectedCredentials()
                }
                check(!it.has("error"))
            }

    private fun credentials(email: String, password: String) = JSONObject().apply {
        require(email.matches(Regex("[A-Za-z0-9._+-]{1,90}@example[.]invalid")))
        put("email", email)
        if (password.isNotEmpty()) {
            require(password.length in 6..256)
            put("password", password)
            put("returnSecureToken", true)
        }
    }

    fun reset(email: String) {
        identity("sendOobCode", credentials(email, "").put("requestType", "PASSWORD_RESET"))
    }

    fun register(email: String, password: String) {
        require(password.isNotEmpty())
        val result = identity("signUp", credentials(email, password))
        verify(result.getString("idToken"))
    }

    private fun verify(idToken: String) {
        identity("sendOobCode", JSONObject().put("requestType", "VERIFY_EMAIL").put("idToken", idToken))
    }

    private fun authenticate(email: String, password: String): JSONObject {
        require(password.isNotEmpty())
        return identity("signInWithPassword", credentials(email, password))
    }

    fun signIn(email: String, password: String): Boolean {
        check(session == null)
        val auth = authenticate(email, password)
        val idToken = auth.getString("idToken")
        val user = identity("lookup", JSONObject().put("idToken", idToken)).getJSONArray("users").getJSONObject(0)
        check(user.getString("localId") == auth.getString("localId"))
        if (!user.optBoolean("emailVerified")) {
            verify(idToken)
            return false
        }
        token = idToken
        session = VerifiedSession(user.getString("localId"))
        return true
    }

    private fun call(idToken: String, request: JSONObject) =
        post("5001/demo-cybersentinel/us-central1/account", JSONObject().put("data", request), idToken)

    fun deleteAccount(email: String, password: String): Boolean {
        val auth = authenticate(email, password)
        check(auth.getString("localId") == requireNotNull(session).uid)
        val reply = call(auth.getString("idToken"), JSONObject().put("op", "deleteAccount").put("confirm", true))
        return reply.optJSONObject("result")?.opt("deleted") == true
    }

    // Only an explicit rejection from the account service revokes this session.
    // Timeouts, revision conflicts and missing individual summaries must not.
    private fun authorizedCall(request: JSONObject): JSONObject {
        val reply = call(requireNotNull(token), request)
        when (reply.optJSONObject("error")?.optString("status")) {
            "UNAUTHENTICATED", "PERMISSION_DENIED" -> {
                signOut()
                throw IllegalStateException("Session rejected")
            }
        }
        return reply
    }

    fun fetch(request: JSONObject): JSONObject = authorizedCall(request).getJSONObject("result")

    override fun start(session: VerifiedSession, request: JSONObject, complete: (SyncResult) -> Unit): () -> Unit {
        check(session === this.session)
        val reply = try {
            authorizedCall(request)
        } catch (_: IOException) {
            complete(SyncResult.RETRYABLE)
            return {}
        }
        val result = reply.optJSONObject("result")
        val expected = request.optJSONObject("summary")?.getInt("revision")
        val accepted = result != null && result.length() == 1 &&
            (if (expected == null) result.opt("deleted") == true else result.opt("revision") == expected)
        complete(when {
            accepted -> SyncResult.ACCEPTED
            reply.optJSONObject("error")?.optString("status") == "ABORTED" -> SyncResult.CONFLICT
            reply.optJSONObject("error")?.optString("status") in setOf("UNAVAILABLE", "DEADLINE_EXCEEDED") ->
                SyncResult.RETRYABLE
            else -> SyncResult.FAILED
        })
        return {}
    }
}
