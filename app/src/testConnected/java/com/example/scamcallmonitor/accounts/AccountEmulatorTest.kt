package com.example.scamcallmonitor.accounts

import com.example.scamcallmonitor.detection.PaymentIntent
import com.example.scamcallmonitor.detection.check.Kind
import com.example.scamcallmonitor.detection.check.Source
import com.example.scamcallmonitor.history.CheckSummary
import com.example.scamcallmonitor.history.Reading
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.net.HttpURLConnection
import java.net.URI
import java.util.UUID

/** Test process only. No HTTP implementation, endpoint or credentials in any APK. */
class AccountEmulatorTest {
    private val auth = "http://127.0.0.1:9099"
    private val functions = "http://127.0.0.1:5001/demo-cybersentinel/us-central1/account"

    private fun request(url: String, body: JSONObject? = null, token: String? = null): JSONObject {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 5000
            connection.readTimeout = 30000
            token?.let { connection.setRequestProperty("Authorization", "Bearer $it") }
            body?.let {
                connection.setRequestProperty("Content-Type", "application/json")
                connection.doOutput = true
                connection.outputStream.use { stream -> stream.write(it.toString().toByteArray()) }
            }
            val response = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
            return JSONObject(response.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    private fun call(token: String, data: JSONObject) = request(functions, JSONObject().put("data", data), token)

    @Test fun verifiedPasswordLoginAndExplicitRoundTripWithASecondClient() {
        fun identity(action: String, body: JSONObject) =
            request("$auth/identitytoolkit.googleapis.com/v1/accounts:$action?key=demo", body)

        val email = UUID.randomUUID().toString() + "@example.invalid"
        val credentials = JSONObject().put("email", email).put("password", UUID.randomUUID().toString())
            .put("returnSecureToken", true)
        val signup = identity("signUp", credentials)
        val unverified = signup.getString("idToken")
        identity("sendOobCode", JSONObject().put("requestType", "VERIFY_EMAIL").put("idToken", unverified))
        val codes = request("$auth/emulator/v1/projects/demo-cybersentinel/oobCodes").getJSONArray("oobCodes")
        val code = (0 until codes.length()).map { codes.getJSONObject(it) }.single { it.getString("email") == email }
        identity("update", JSONObject().put("oobCode", code.getString("oobCode")))
        fun signIn() = identity("signInWithPassword", credentials).getString("idToken")
        val first = signIn()
        val second = signIn()
        val login = VerifiedSession(signup.getString("localId"))
        val session = SummarySync({ login }, SyncGateway { owner, command, done ->
            assertSame(owner, login)
            val reply = call(first, command)
            val result = reply.getJSONObject("result")
            if (command.getString("op") == "delete") assertTrue(result.getBoolean("deleted"))
            else assertEquals(command.getJSONObject("summary").getInt("revision"), result.getInt("revision"))
            done(SyncResult.ACCEPTED)
            return@SyncGateway {}
        })
        val secondLogin = VerifiedSession(login.uid)
        val recipient = SummarySync({ secondLogin }, SyncGateway { _, _, _ ->
            error("Unexpected upload")
        })
        try {
            val saved = CheckSummary(UUID.randomUUID(), System.currentTimeMillis() - 5000,
                listOf(Reading(1, Source.QR, Kind.PAYMENT_REQUEST)), PaymentIntent.RECEIVE, 125)
            assertTrue(session.enable(1))
            val review = session.review(saved, 1)!!
            assertTrue(review.approve())
            assertTrue(session.dispatch(saved.id))
            assertEquals(SyncStatus.SYNCED, session.status(saved.id))
            assertNull(recipient.selectImport(saved.id, 1))
            assertTrue(recipient.enable(1))
            val read = recipient.selectImport(saved.id, 1)!!.request()!!
            val fields = call(second, read).getJSONObject("result").getJSONObject("summary")
            val remote = SyncSummary.parse(fields, System.currentTimeMillis())
            assertNull(remote.paise)
            assertEquals(saved.expiresAt, remote.expiresAt)
            assertTrue(session.review(saved, 2, 125)!!.approve())
            session.dispatch(saved.id)
            assertEquals(SyncStatus.SYNCED, session.status(saved.id))
            val updated = call(second, read).getJSONObject("result").getJSONObject("summary")
            assertEquals(125L, SyncSummary.parse(updated, System.currentTimeMillis()).paise)
            assertTrue(session.reviewDeletion(remote)!!.approve())
            session.dispatch(saved.id)
            assertEquals(SyncStatus.SYNCED, session.status(saved.id))
            assertEquals("NOT_FOUND", call(second, read).getJSONObject("error").getString("status"))
        } finally {
            session.disable()
            recipient.disable()
            val delete = JSONObject().put("op", "deleteAccount").put("confirm", true)
            assertTrue(call(first, delete).getJSONObject("result").getBoolean("deleted"))
        }
    }
}
