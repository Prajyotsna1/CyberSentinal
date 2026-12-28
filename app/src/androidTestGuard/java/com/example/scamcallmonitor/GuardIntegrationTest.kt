package com.example.scamcallmonitor

import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.*
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.gateway.*
import com.example.scamcallmonitor.phone.*
import com.example.scamcallmonitor.pilot.EndStage
import com.example.scamcallmonitor.screening.*
import com.example.scamcallmonitor.ui.SaffronTheme
import com.example.scamcallmonitor.ui.AppStrings
import com.example.scamcallmonitor.ui.LocalStrings
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import okhttp3.WebSocket
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule as TestRule
import org.junit.Test
import java.security.KeyStore
import java.security.cert.CertificateFactory
import javax.net.ssl.*

class GuardIntegrationTest {
    @get:TestRule val ui = createComposeRule()
    private val registry = InstrumentationRegistry.getInstrumentation()
    private val context = registry.targetContext

    @Test fun loopbackVoice() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("voice") in setOf("yes", "sim"))
        check(Build.HARDWARE in listOf("ranchu","goldfish"))
        val cert = context.cacheDir.resolve("guard-crt").inputStream().use {
            CertificateFactory.getInstance("X.509").generateCertificate(it)
        }
        val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null)
            setCertificateEntry("fixture", cert)
        }
        val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(store) }
        val tls = SSLContext.getInstance("TLS").apply { init(null, trust.trustManagers, null) }
        val client = Connection.client.newBuilder().sslSocketFactory(tls.socketFactory,
            trust.trustManagers.single() as X509TrustManager).build()
        val transport = WebSocket.Factory { request, listener ->
            client.newWebSocket(request.newBuilder().url("https://localhost:18443/device").build(), listener)
        }
        val cfg = Connection("https://voice.example.org", "a".repeat(64), "+12025550111", false)
        val sim = InstrumentationRegistry.getArguments().getString("voice") == "sim"
        var link = if (sim) null else RoutedCall(context, cfg, transport) { true }
        val code = context.cacheDir.resolve("guard-pin").readText()
        fun shown(text: String) = ui.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        try {
            if (sim) {
                Connection.save(context, cfg)
                answerSim(cfg.number)
            }
            ui.setContent {
                SaffronTheme {
                    CompositionLocalProvider(LocalStrings provides AppStrings.EN) {
                        Column {
                            if (!sim) GatewayPanel(requireNotNull(link), {}, {})
                            else {
                                val phone = PhoneService.bound.collectAsState().value ?: return@Column
                                val rows = phone.book.calls.collectAsState().value
                                val row = rows.singleOrNull()
                                val call = row?.let { phone.book.current(it) }
                                if (row != null && call != null) {
                                    LineProtection(phone, row, call, true,
                                        phone.metadata.collectAsState().value, connect = { saved, eligible ->
                                            RoutedCall(context, saved, transport, eligible).also { link = it }
                                        }) {}
                                }
                            }
                        }
                    }
                }
            }
            ui.waitUntil(10000) { shown("I agree, start checks") }
            ui.onNode(hasSetTextAction()).performTextInput(code)
            ui.onNodeWithText("I agree, start checks").performClick()
            val call = requireNotNull(link)
            ui.waitUntil(10000) { call.mode != null || call.state == LinkState.UNAVAILABLE }
            assertEquals(LinkState.LIVE, call.state)
            ui.waitUntil(4000) { shown("Automatic hangup · Off") }
            ui.onNodeWithText("Automatic hangup · Off").assertIsDisplayed().performClick()
            ui.onNodeWithText("Automatic hangup · I understand, enable").performClick()
            ui.onNodeWithText("Automatic hangup · Arm for this call").performClick()
            ui.waitUntil(3000) { call.auto.stage == EndStage.ARMED }
            val scenario = InstrumentationRegistry.getArguments().getString("scenario")
            if (scenario == "continuous") {
                val until = SystemClock.elapsedRealtime() + 25_500
                ui.waitUntil(28000) {
                    call.state != LinkState.LIVE || call.auto.counting || SystemClock.elapsedRealtime() >= until
                }
                assertEquals("Coverage lost: ${call.loss}", LinkState.LIVE, call.state)
                assertFalse(call.auto.counting)
                assertTrue(call.processedSpeech)
                assertNull(call.warning)
                ui.onNodeWithText("Stop analysis").performClick()
                assertEquals(LinkState.STOPPED, call.state)
            } else {
                val deadline = SystemClock.elapsedRealtime() + 14500
                ui.waitUntil(16000) {
                    call.auto.stage == EndStage.COUNTING || call.state != LinkState.LIVE ||
                        call.auto.stage == EndStage.CANCELLED || SystemClock.elapsedRealtime() >= deadline
                }
                assertEquals("Call ${call.state} ${call.loss}, decoded ${call.processedSpeech}, alert ${call.warning}, reason ${call.auto.reason}",
                    EndStage.COUNTING, call.auto.stage)
                ui.onNodeWithText("Keep call").assertIsDisplayed()
                ui.onNodeWithText("Stop analysis").assertIsDisplayed()
                ui.onNodeWithText("End now").assertIsDisplayed()
                if (scenario == "withdraw") {
                    ui.waitUntil(6000) { call.state != LinkState.LIVE }
                    assertEquals(LinkState.STOPPED, call.state)
                    assertEquals(EndStage.CANCELLED, call.auto.stage)
                    assertNull(call.warning)
                    ui.onNodeWithText("Consent withdrawn. Analysis stopped.").assertIsDisplayed()
                } else if (scenario == "keep") {
                    ui.onNodeWithText("Keep call").performClick()
                    assertEquals(EndStage.KEPT, call.auto.stage)
                    val after = SystemClock.elapsedRealtime() + 10500
                    ui.waitUntil(12000) { SystemClock.elapsedRealtime() > after }
                    assertEquals(LinkState.LIVE, call.state)
                    ui.onNodeWithText("Stop analysis").performClick()
                    assertEquals(LinkState.STOPPED, call.state)
                } else {
                    ui.waitUntil(15000) { call.state != LinkState.LIVE }
                    assertEquals("Call ${call.state}, reason ${call.auto.reason}", EndStage.CONFIRMED, call.auto.stage)
                    ui.onNodeWithText("Gateway call ended.").assertIsDisplayed()
                }
            }
            if (sim) {
                // Only the remote provider is targeted. The independent emulator call stays connected.
                val phone = requireNotNull(PhoneService.bound.value)
                registry.runOnMainSync {
                    val row = phone.book.calls.value.single()
                    assertEquals(Phase.ACTIVE, row.state.phase)
                    assertTrue(phone.book.tap(row, Control.END))
                }
                awaitPhase(null)
            }
        } finally {
            registry.runOnMainSync { link?.close() }
            if (sim) Connection.save(context, null)
        }
    }

    @Test fun configureDisposableScreening() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("sim") == "yes")
        check(Build.HARDWARE in listOf("ranchu","goldfish"))
        assertTrue(context.ownsPhone())
        assertEquals(Access.HELD, context.screeningAccess())
        val rules = Rules(true, true, mapOf("+16505550123" to Rule.BLOCK, "+16505550124" to Rule.ALLOW))
        assertEquals(rules, ScreeningStore(context).update { rules })
    }

    private fun awaitPhase(phase: Phase?) {
        val deadline = SystemClock.elapsedRealtime() + 18000
        while (PhoneService.bound.value?.book?.calls?.value?.singleOrNull()?.state?.phase != phase) {
            if (SystemClock.elapsedRealtime() > deadline) fail("Timed out at $phase")
            Thread.sleep(50)
        }
    }

    private fun answerSim(number: String): PhoneService {
        context.cacheDir.resolve("sim-ready").writeText("1")
        awaitPhase(Phase.RINGING)
        val phone = requireNotNull(PhoneService.bound.value)
        registry.runOnMainSync {
            val row = phone.book.calls.value.single()
            assertEquals(number, phone.book.current(row)?.details?.handle?.schemeSpecificPart)
            assertTrue(phone.book.tap(row, Control.ANSWER))
        }
        awaitPhase(Phase.ACTIVE)
        return phone
    }

    @Test fun answerAndDisconnectEmulatedSim() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("sim") == "yes")
        check(Build.HARDWARE in listOf("ranchu","goldfish"))
        val phone = answerSim("+16505550124")
        registry.runOnMainSync { assertTrue(phone.book.tap(phone.book.calls.value.single(), Control.END)) }
        awaitPhase(null)
        assertTrue(phone.book.calls.value.isEmpty())
    }
}
