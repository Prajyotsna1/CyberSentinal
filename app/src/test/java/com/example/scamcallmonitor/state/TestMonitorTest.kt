package com.example.scamcallmonitor.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class TestMonitorTest {
    private class FakePhone : CallStateSource {
        override var supported = true
        override var permissionGranted = false
        var deniedOnSubscribe = false
        var listener: ((Boolean) -> Unit)? = null
        override fun observe(onCall: (Boolean) -> Unit): () -> Unit {
            if (deniedOnSubscribe) throw SecurityException()
            check(listener == null)
            listener = onCall
            return { listener = null }
        }
    }

    private val phone = FakePhone()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private var consent = false
    private val monitor = TestMonitor(phone, false, { consent = it }).apply { resume() }
    private val demo get() = monitor.demo

    @After fun finish() = scope.cancel()

    private fun play() = demo.startSimulationScenario(
        DemoScenario.ADVICE, listOf(Speaker.CALLER to "Synthetic line"), scope
    )

    @Test fun p03_anExistingGrantDoesNotOptIn() {
        phone.permissionGranted = true
        monitor.refresh()
        assertEquals(TestStatus.OFF, monitor.status.value)
        assertNull(phone.listener)
    }

    @Test fun p03_missingPermissionThenNoAudioThenStopRejectsQueuedEvents() {
        monitor.setConsent(true)
        assertTrue(consent)
        assertEquals(TestStatus.NEEDS_PERMISSION, monitor.status.value)
        assertNull(phone.listener)
        phone.permissionGranted = true
        monitor.refresh()
        assertEquals(TestStatus.NO_VERIFIED_AUDIO, monitor.status.value)
        val late = checkNotNull(phone.listener)
        play()
        monitor.setConsent(false)
        assertFalse(consent)
        assertEquals(UiMonitorState(), demo.state.value)
        assertNull(phone.listener)
        monitor.refresh()
        assertEquals(TestStatus.OFF, monitor.status.value)
        play()
        late(true)
        assertTrue(demo.state.value.isSimulation)
        monitor.setConsent(true)
        play()
        late(true)
        assertTrue(demo.state.value.isSimulation)
    }

    @Test fun p03_deniedDuringRegistrationOrRevokedDuringUse() {
        phone.permissionGranted = true
        phone.deniedOnSubscribe = true
        monitor.setConsent(true)
        assertEquals(TestStatus.NEEDS_PERMISSION, monitor.status.value)
        phone.deniedOnSubscribe = false
        monitor.refresh()
        play()
        phone.permissionGranted = false
        checkNotNull(phone.listener)(true)
        assertEquals(UiMonitorState(), demo.state.value)
        assertEquals(TestStatus.NEEDS_PERMISSION, monitor.status.value)
        assertNull(phone.listener)
        phone.supported = false
        monitor.refresh()
        assertEquals(TestStatus.UNAVAILABLE, monitor.status.value)
    }

    @Test fun b03_busyPhoneBlocksDemoAndInterruptsPlaybackWithoutMutatingLiveState() {
        phone.permissionGranted = true
        monitor.setConsent(true)
        val call = checkNotNull(phone.listener)
        play()
        assertTrue(demo.state.value.isSimulation)
        assertFalse(demo.callBusy.value)
        call(true)
        play()
        assertEquals(UiMonitorState(), demo.state.value)
        demo.stop()
        play()
        assertEquals(UiMonitorState(), demo.state.value)
        call(false)
        play()
        assertTrue(demo.state.value.transcriptHistory.isEmpty())
        monitor.pause()
        assertEquals(UiMonitorState(), demo.state.value)
        assertNull(phone.listener)
        assertEquals(UiMonitorState(), demo.state.value)
    }

    @Test fun p03_delayedGrantWhilePausedWaitsForForegroundAndCannotRestoreWithdrawnConsent() {
        monitor.setConsent(true)
        monitor.pause()
        phone.permissionGranted = true
        monitor.refresh()
        assertNull(phone.listener)
        monitor.resume()
        val first = checkNotNull(phone.listener)
        monitor.pause()
        monitor.setConsent(false)
        monitor.refresh()
        monitor.resume()
        first(true)
        assertFalse(demo.callBusy.value)
        assertNull(phone.listener)
        assertEquals(TestStatus.OFF, monitor.status.value)
    }

    @Test fun p03_lostServiceDoesNotLeaveAStaleBusyState() {
        val failing = object : CallStateSource {
            override val supported = true
            override val permissionGranted = true
            override fun observe(onCall: (Boolean) -> Unit): () -> Unit {
                onCall(true)
                return { throw SecurityException() }
            }
        }
        val m = TestMonitor(failing, true, {})
        m.resume()
        assertTrue(m.demo.callBusy.value)
        m.setConsent(false)
        assertFalse(m.demo.callBusy.value)
        assertEquals(TestStatus.OFF, m.status.value)
    }
}
