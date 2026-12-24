package com.example.scamcallmonitor.accounts

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.ScamCallApplication
import com.example.scamcallmonitor.detection.PaymentIntent
import com.example.scamcallmonitor.detection.check.Kind
import com.example.scamcallmonitor.detection.check.Source
import com.example.scamcallmonitor.history.CheckSummary
import com.example.scamcallmonitor.history.Reading
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.history.ReviewSummary
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URL
import java.util.UUID

class AccountSandboxTest {
    @get:Rule val ui = createComposeRule()

    private fun verify(email: String) {
        fun local(path: String, data: JSONObject? = null): JSONObject {
            val connection = URL("http://127.0.0.1:9099/$path").openConnection(Proxy.NO_PROXY) as HttpURLConnection
            try {
                connection.connectTimeout = 5_000
                connection.readTimeout = 10_000
                connection.instanceFollowRedirects = false
                if (data != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json")
                    connection.outputStream.use { it.write(data.toString().encodeToByteArray()) }
                }
                return JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            } finally {
                connection.disconnect()
            }
        }
        val codes = local("emulator/v1/projects/demo-cybersentinel/oobCodes").getJSONArray("oobCodes")
        val code = (0 until codes.length()).map(codes::getJSONObject)
            .last { it.getString("email") == email && it.getString("requestType") == "VERIFY_EMAIL" }
        val result = local("identitytoolkit.googleapis.com/v1/accounts:update?key=demo",
            JSONObject().put("oobCode", code.getString("oobCode")))
        assertTrue(result.getBoolean("emailVerified"))
    }

    private fun waitFor(text: String) {
        ui.waitUntil(timeoutMillis = 35_000) {
            ui.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun tap(label: String) {
        waitFor(label)
        ui.onNodeWithText(label).performScrollTo().performClick()
    }

    private fun credentials(email: String, password: String) {
        val fields = ui.onAllNodes(hasSetTextAction())
        fields[0].performScrollTo().performTextReplacement(email)
        fields[1].performScrollTo().performTextReplacement(password)
    }

    // No credentials in instrumentation arguments, diagnostics or the APK.
    // The paired runner stages a different disposable identity for each run.
    @Test fun twoDevices() {
        val phase = InstrumentationRegistry.getArguments().getString("phase")
        org.junit.Assume.assumeNotNull(phase)
        val app = ScamCallApplication.instance
        val fixture = app.cacheDir.resolve("account-pair").readLines()
        val email = fixture[0]
        val password = fixture[1]
        val id = UUID.fromString(fixture[2])
        val client = EmulatorAccount()
        val sync = SummarySync({ client.session }, client, journal = EncryptedSyncJournal(app))
        val history = app.history
        try {
            if (phase == "create") {
                client.register(email, password)
                verify(email)
            }
            if (phase == "revoked") {
                assertThrows(EmulatorAccount.RejectedCredentials::class.java) { client.signIn(email, password) }
                assertTrue(runBlocking { history.refresh() })
                val local = history.state.value.rows.single { it.id == id }
                assertEquals(Source.IMPORTED, local.readings.single().source)
                assertTrue(runBlocking { history.delete(id) })
                return
            }
            assertTrue(client.signIn(email, password))
            assertNull(sync.list(null, client::fetch))
            assertTrue(sync.enable(1))
            when (phase) {
                "create" -> {
                    assertTrue(sync.list(null, client::fetch)!!.items.isEmpty())
                    val saved = CheckSummary(id, System.currentTimeMillis() - 10_000,
                        listOf(Reading(1, Source.QR, Kind.PAYMENT_REQUEST)), PaymentIntent.PAY, 125)
                    assertTrue(sync.review(saved, 1)!!.approve())
                    assertTrue(sync.dispatch(id))
                    assertEquals(SyncStatus.SYNCED, sync.status(id))
                }
                "import" -> {
                    val item = sync.list(null, client::fetch)!!.items.single()
                    assertEquals(id, item.id)
                    val selection = sync.selectImport(id, item.revision)!!
                    val fields = client.fetch(selection.request()!!).getJSONObject("summary")
                    assertFalse(fields.has("paise"))
                    val preview = SyncSummary.parse(fields, System.currentTimeMillis())
                    val refreshed = client.fetch(selection.request()!!).getJSONObject("summary")
                    assertTrue(runBlocking { selection.confirm(preview, refreshed, history) })
                    val local = history.state.value.rows.single { it.id == id }
                    assertEquals(item.savedAt + CheckSummary.RETENTION, local.expiresAt)
                    assertNull(local.confirmedPaise)
                }
                "delete" -> {
                    assertEquals(id, sync.list(null, client::fetch)!!.items.single().id)
                    assertTrue(client.deleteAccount(email, password))
                }
                else -> error("Unexpected phase")
            }
        } finally {
            sync.disable()
            client.signOut()
        }
    }

    @Test fun remoteDeletionInvalidatesTheOpenPreviewAndQueue() {
        val app = ScamCallApplication.instance
        val email = "${UUID.randomUUID()}@example.invalid"
        val password = UUID.randomUUID().toString()
        val other = EmulatorAccount()
        val current = ui.runOnIdle { AccountViewModel() }
        val draft = CheckSummary(UUID.randomUUID(), 0, listOf(Reading(1, Source.TEXT, Kind.SHARE_SCREEN)))
        fun perform(action: AccountViewModel.() -> Unit) {
            ui.runOnIdle { current.action() }
            ui.waitUntil(timeoutMillis = 35_000) { !current.busy }
        }
        assertTrue(runBlocking { app.history.save(draft) })
        try {
            other.register(email, password)
            verify(email)
            assertTrue(other.signIn(email, password))
            perform { signIn(email, password) }
            perform { enable() }
            val saved = app.history.state.value.rows.single { it.id == draft.id }
            perform { upload(saved, 1, null) }
            perform { list() }
            perform { inspect(requireNotNull(page).items.single()) }
            val preview = requireNotNull(current.remote)
            assertEquals(SyncStatus.SYNCED, current.changes.single().status)
            assertNotNull(EncryptedSyncJournal(app).read())
            assertTrue(other.deleteAccount(email, password))
            perform { importCopy(preview) }
            assertFalse(current.signedIn || current.enabled)
            assertNull(current.remote)
            assertNull(current.page)
            assertTrue(current.changes.isEmpty())
            assertNull(EncryptedSyncJournal(app).read())
            val copy = AccountStrings(AppStrings.forLanguage(AppLanguageState.language.value))
            assertTrue(current.notice.contains(copy.sessionEnded))
            assertTrue(runBlocking { app.history.refresh() })
            assertTrue(saved in app.history.state.value.rows)
        } finally {
            other.signOut()
            perform { disable(true) }
            runBlocking { app.history.delete(draft.id) }
        }
    }

    @Test fun localizedOfflineChoice() {
        var language by androidx.compose.runtime.mutableStateOf(AppStrings.EN)
        ui.setContent {
            SaffronTheme {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalStrings provides language,
                    androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
                        androidx.compose.ui.platform.LocalDensity.current.density, 2f)
                ) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { AccountSettings() }
                }
            }
        }
        for (locale in listOf(AppStrings.EN, AppStrings.HI, AppStrings.MR, AppStrings.HINGLISH)) {
            val labels = AccountStrings(locale)
            ui.runOnIdle { language = locale }
            tap(labels.choose)
            ui.onNodeWithText(labels.login).assertExists()
            tap(labels.offline)
            ui.onNodeWithText(labels.login).assertDoesNotExist()
        }
    }

    @Test fun explicitAccountAndReviewedSummary() {
        val copy = AccountStrings(AppStrings.forLanguage(AppLanguageState.language.value))
        val email = "${UUID.randomUUID()}@example.invalid"
        val password = UUID.randomUUID().toString()
        val history = ScamCallApplication.instance.history
        val draft = CheckSummary(UUID.randomUUID(), 0, listOf(Reading(1, Source.QR, Kind.PAYMENT_REQUEST)),
            PaymentIntent.RECEIVE, 125)
        assertTrue(runBlocking { history.save(draft) })
        val saved = history.state.value.rows.single { it.id == draft.id }
        var reviewing by androidx.compose.runtime.mutableStateOf(false)
        try {
            ui.setContent {
                SaffronTheme {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { AccountSettings() }
                    if (reviewing) ReviewSummary(saved, saved.confirmedPaise, { reviewing = false }, history::save)
                }
            }
            tap(copy.choose)
            tap(copy.offline)
            ui.onNodeWithText(copy.login).assertDoesNotExist()
            tap(copy.choose)
            credentials(email, password)
            tap(copy.register)
            waitFor(copy.verify)
            verify(email)
            tap(copy.resetPassword)
            waitFor(copy.passwordLink)
            credentials(email, password)
            tap(copy.login)
            waitFor(copy.signedIn)
            ui.onNodeWithText(copy.list).assertDoesNotExist()
            tap(copy.enable)
            waitFor(copy.enabled)
            ui.runOnIdle { reviewing = true }
            tap(copy.review)
            ui.onNodeWithText("\"paise\"", substring = true).assertDoesNotExist()
            tap(copy.amount(125))
            waitFor("\"paise\"")
            tap(copy.upload)
            waitFor("${copy.cloud} · ${copy.status(SyncStatus.SYNCED)}")
            ui.runOnIdle { reviewing = false }
            tap(copy.list)
            waitFor(copy.select)
            ui.onNodeWithText("${copy.reviewItem} ${saved.id}", substring = true).performScrollTo().performClick()
            waitFor(copy.importCopy)
            tap(copy.remove)
            tap(copy.confirm)
            waitFor("${copy.deletion} · ${saved.id} · v1 · ${copy.status(SyncStatus.SYNCED)}")
            tap(copy.disable)
            waitFor(copy.disabled)
            tap(copy.logout)
            waitFor(copy.signedOut)
            tap(copy.choose)
            credentials(email, password)
            tap(copy.login)
            waitFor(copy.signedIn)
            assertTrue(saved in history.state.value.rows)
            tap(copy.deleteAccount)
            credentials(email, password)
            tap(copy.erase)
            waitFor(copy.deleted)
            assertTrue(saved in history.state.value.rows)
        } finally {
            runBlocking { history.delete(saved.id) }
        }
    }
}
