package com.example.scamcallmonitor

import com.example.scamcallmonitor.phone.*
import org.junit.Assert.*
import org.junit.Test

class SimRiskTest {
    @Test fun exactAppIdsAndNoGuessing() {
        assertEquals(AppKind.PAYMENT, watchedApps["com.phonepe.app"])
        assertEquals(AppKind.AUTHENTICATOR, watchedApps["com.azure.authenticator"])
        assertEquals(AppKind.SUPPORT, watchedApps["com.teamviewer.quicksupport.market"])
        assertNull(watchedApps["com.phonepe.app.extra"])
        assertNull(watchedApps["com.android.settings"])
        assertNull(SimRisk().observe(emptySet()))
    }

    @Test fun overlappingQueriesWarnOnceAndEscalateInEitherOrder() {
        for ((kind, expected) in listOf(AppKind.PAYMENT to AppRisk.PAYMENT,
            AppKind.AUTHENTICATOR to AppRisk.AUTHENTICATOR)) {
            val risk = SimRisk()
            assertEquals(expected, risk.observe(setOf(kind)))
            assertNull(risk.observe(setOf(kind)))
            assertEquals(AppRisk.COMBINED, risk.observe(setOf(kind, AppKind.SUPPORT)))
            assertNull(risk.observe(setOf(AppKind.SUPPORT)))
            assertNull(risk.observe(AppKind.entries.toSet()))
            val next = SimRisk()
            assertEquals(AppRisk.SUPPORT, next.observe(setOf(AppKind.SUPPORT)))
            assertEquals(AppRisk.COMBINED, next.observe(setOf(kind)))
            assertEquals(AppRisk.COMBINED, SimRisk().observe(setOf(kind, AppKind.SUPPORT)))
        }
    }

    @Test fun separateCodeAndPaymentRemindersDoNotImplyRemoteSupport() {
        val risk = SimRisk()
        assertEquals(AppRisk.AUTHENTICATOR, risk.observe(setOf(AppKind.AUTHENTICATOR)))
        assertEquals(AppRisk.PAYMENT, risk.observe(setOf(AppKind.AUTHENTICATOR, AppKind.PAYMENT)))
        assertNull(risk.observe(setOf(AppKind.PAYMENT)))
        assertEquals(AppRisk.PAYMENT, risk.latest)
        assertNull(SimRisk().latest)
    }

    @Test fun onlyOrdinaryIncomingOrActiveLinesMayBeChecked() {
        for (phase in Phase.entries) {
            val view = CallView(1L, CallState(phase))
            assertEquals(phase == Phase.RINGING || phase == Phase.ACTIVE, view.canCheckSim())
            assertFalse(view.copy(state = view.state.copy(emergency = true)).canCheckSim())
            assertFalse(view.copy(state = view.state.copy(callback = true)).canCheckSim())
            assertFalse(view.copy(state = view.state.copy(participant = true)).canCheckSim())
            assertFalse(view.copy(request = Request.WAITING).canCheckSim())
        }
    }

    @Test fun usageWindowCannotReachEarlierCallsOrFollowClockJumps() {
        val window = CallWindow(50_000, 1000)
        assertEquals(50_000L, window.since(50_020, 1020))
        assertEquals(56_000L, window.since(60_000, 11_000))
        assertNull(window.since(49_999, 1001))
        assertNull(window.since(60_000, 1100))
        assertNull(window.since(54_000, 13_000))
    }
}
