package com.example.scamcallmonitor

import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.example.scamcallmonitor.state.CallStateSource
import com.example.scamcallmonitor.state.TestMonitor
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.help.HelpNow
import com.example.scamcallmonitor.ui.help.help
import com.example.scamcallmonitor.ui.help.callHelp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class HelpNowTest {
    @get:Rule val ui = createComposeRule()
    private val en = AppStrings.EN
    private val s = en.help
    private val launches = mutableListOf<Intent>()

    private fun help(strings: AppStrings = en, available: Boolean = true, withChecker: Boolean = false) {
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides strings) {
                    var visible by remember { mutableStateOf(!withChecker) }
                    if (withChecker) {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            ScamCheckCard(onHelp = { visible = true })
                        }
                    }
                    if (visible) HelpNow(onClose = { visible = false }, open = {
                        launches.add(it.intent())
                        available
                    })
                }
            }
        }
    }

    private fun tap(label: String) = ui.onNodeWithText(label).performScrollTo().performClick()

    @Test fun u01_b04_homeNeedsNoSetupAndMoneyLossTakesTwoTaps() {
        val denied = object : CallStateSource {
            override val permissionGranted = false
            override val supported = true
            override fun observe(onCall: (Boolean) -> Unit): () -> Unit = error("No permission")
        }
        val monitor = TestMonitor(denied, false, { error("No consent changes") })
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides en) { CyberSentinelApp(monitor) }
            }
        }
        listOf(en.navHome, en.navHistory, en.navTips, en.navSystem, en.checkTitle).forEach {
            ui.onNodeWithText(it).assertIsDisplayed()
        }
        ui.onNodeWithText(s.title).assertIsDisplayed().performClick()
        ui.onNodeWithText(s.loss).assertIsDisplayed().performClick()
        ui.onNodeWithText(s.dial).assertIsDisplayed()
        ui.onNodeWithText(s.bank).assertIsDisplayed()
    }

    @Test fun callHelpWorksWithoutRoleOrPhoneAccess() {
        val denied = object : CallStateSource {
            override val permissionGranted = false
            override val supported = false
            override fun observe(onCall: (Boolean) -> Unit): () -> Unit = error("No access")
        }
        val monitor = TestMonitor(denied, false, { error("Unexpected setup") })
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides en) { CyberSentinelApp(monitor) }
            }
        }
        tap(en.callHelp.title)
        ui.onNodeWithText(en.callHelp.note).assertIsDisplayed()
        tap(s.code.request)
        ui.onNodeWithText(s.code.action).assertIsDisplayed()
        ui.onNodeWithText(en.callHelp.leave).performScrollTo().assertIsDisplayed()
        ui.onNodeWithContentDescription(en.close).performClick()
        tap(s.title)
        ui.onNodeWithText(s.loss).assertIsDisplayed()
    }

    @Test fun r01_dialOnlyAfterTapWithFallbackAndNoSubmission() {
        help(available = false)
        tap(s.loss)
        tap(s.bank)
        ui.onNodeWithText(s.bankSteps).assertExists()
        assertTrue(launches.isEmpty())
        tap(s.dial)
        ui.onNodeWithText(s.noDialler).assertExists()
        assertEquals(Intent.ACTION_DIAL, launches.single().action)
        assertEquals("tel:1930", launches.single().dataString)
        tap(s.report)
        ui.onNodeWithText(s.noBrowser, substring = true).assertExists()
        assertEquals(Intent.ACTION_VIEW, launches.last().action)
        assertEquals("https://cybercrime.gov.in/", launches.last().dataString)
    }

    @Test fun r02_addAndRemoveExposuresWithoutDroppingUrgentActions() {
        help()
        tap(s.loss)
        tap(s.screen)
        ui.onNodeWithText(s.disconnect).assertIsDisplayed()
        ui.onNodeWithText(s.dial).assertIsDisplayed()
        ui.onNodeWithText(s.bank).assertIsDisplayed()
        tap(s.secret)
        ui.onNodeWithText(s.secure).assertExists()
        tap(s.screen)
        ui.onNodeWithText(s.disconnect).assertDoesNotExist()
        ui.onNodeWithText(s.dial).assertExists()
        assertTrue(launches.isEmpty())
    }

    @Test fun r03_onlyIndependentAddressesCanLeaveTheChecker() {
        help(withChecker = true)
        ui.onNode(hasSetTextAction()).performTextInput("Bank. Call 5550199 or visit https://example.invalid/fixture")
        tap(en.checkButton)
        ui.waitUntil(5000) { ui.onAllNodesWithText(s.title).fetchSemanticsNodes().isNotEmpty() }
        tap(s.title)
        tap(s.verify)
        ui.onNodeWithText(s.avoid).assertExists()
        ui.onNodeWithText(s.family).assertExists()
        ui.onNodeWithText(s.delivery).assertExists()
        assertTrue(launches.isEmpty())
        tap(s.directory)
        tap("SEBI Check")
        assertEquals(listOf("https://www.sancharsaathi.gov.in/", "https://investor.sebi.gov.in/qr-verification.html"),
            launches.map { it.dataString })
        assertTrue(launches.all { it.action == Intent.ACTION_VIEW && it.extras == null })
    }

    @Test fun u01_manualChoicesOfferAdviceAndRecoveryInHindi() {
        val hi = AppStrings.HI
        val h = hi.help
        help(hi)
        for (reason in listOf(h.code, h.payment, h.remote, h.threat, h.unsure)) {
            tap(reason.request)
            ui.onNodeWithText(reason.action).assertExists()
            ui.onNodeWithText(reason.reply, substring = true).assertExists()
            ui.onNodeWithText(h.verify).assertExists()
            tap(h.already)
            ui.onNodeWithText(h.recovery).assertExists()
            repeat(2) { ui.onNodeWithContentDescription(hi.back).performClick() }
        }
        assertTrue(launches.isEmpty())
    }

    @Test fun u01_unsupportedInputStillOffersHelpAndSkipInMarathi() {
        val mr = AppStrings.MR
        help(mr, withChecker = true)
        ui.onNode(hasSetTextAction()).performTextInput("upi://pay?pa=bad")
        tap(mr.checkButton)
        ui.onNodeWithText(mr.payment.invalid).assertExists()
        tap(mr.help.title)
        tap(mr.help.already)
        ui.onNodeWithText(mr.help.dial).assertExists()
        ui.onNodeWithText(mr.help.disconnect).assertExists()
        ui.onNodeWithText(mr.help.secure).assertExists()
        ui.onNodeWithText(mr.help.suspicious).assertExists()
        assertTrue(launches.isEmpty())
    }

    @Test fun q01_q02_helpKeepsThePaymentReviewAndItsCurrentExpectation() {
        help(withChecker = true)
        ui.onNode(hasSetTextAction()).performTextInput("upi://pay?pa=sample@bank&am=2000&cu=INR")
        tap(en.checkButton)
        tap(en.payment.receive)
        tap(s.title)
        tap(s.verify)
        ui.onNodeWithContentDescription(en.close).performClick()
        ui.onNodeWithText(en.payment.stop).assertExists()
        tap(en.payment.pay)
        ui.onNodeWithText(en.payment.stop).assertDoesNotExist()
        ui.onNodeWithText(en.payment.verify).assertExists()
        assertTrue(launches.isEmpty())
    }
}
