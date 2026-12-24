package com.example.scamcallmonitor.state

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The preview observes only busy/idle, never audio, numbers, SMS or call history. */
internal interface CallStateSource {
    val setupAvailable: Boolean get() = true
    val supported: Boolean
    val permissionGranted: Boolean
    fun observe(onCall: (Boolean) -> Unit): () -> Unit
}

internal enum class TestStatus { OFF, UNAVAILABLE, NEEDS_PERMISSION, NO_VERIFIED_AUDIO }

/** Lifecycle, permission results and the telephony listener all run on the main thread. */
internal class TestMonitor(
    private val source: CallStateSource,
    optedIn: Boolean,
    private val persist: (Boolean) -> Unit,
    val demo: DemoPlayer = DemoPlayer()
) {
    val setupAvailable get() = source.setupAvailable
    private var consent = optedIn && source.setupAvailable
    private var foreground = false
    private var generation = 0L
    private var unsubscribe: (() -> Unit)? = null
    private val current = MutableStateFlow(if (consent) TestStatus.UNAVAILABLE else TestStatus.OFF)
    val status = current.asStateFlow()

    fun setConsent(enabled: Boolean) {
        if (!setupAvailable) return
        consent = enabled
        persist(enabled)
        refresh()
    }

    fun resume() {
        foreground = true
        refresh()
    }

    fun pause() {
        foreground = false
        detach()
    }

    private fun detach() {
        generation++
        val stop = unsubscribe
        unsubscribe = null
        demo.stop()
        demo.onCallChanged(false)
        // A lost telephony service must not prevent withdrawal or a return to Home.
        try {
            stop?.invoke()
        } catch (_: RuntimeException) {
            // The old listener is already invalidated by generation.
        }
    }

    /** A permission result can arrive between onPause and onResume. It cannot opt in or resume. */
    fun refresh() {
        detach()
        current.value = when {
            !consent -> TestStatus.OFF
            !foreground -> TestStatus.UNAVAILABLE
            else -> subscribe()
        }
    }

    private fun subscribe(): TestStatus {
        val session = generation
        return try {
            if (!source.supported) return TestStatus.UNAVAILABLE
            if (!source.permissionGranted) return TestStatus.NEEDS_PERMISSION
            val stop = source.observe { busy ->
                if (generation == session && foreground && consent) {
                    val granted = runCatching { source.permissionGranted }.getOrDefault(false)
                    if (granted) {
                        demo.onCallChanged(busy)
                    } else {
                        detach()
                        current.value = TestStatus.NEEDS_PERMISSION
                    }
                }
            }
            // A source may report a revocation synchronously during registration.
            if (session != generation) {
                stop()
                current.value
            } else {
                unsubscribe = stop
                TestStatus.NO_VERIFIED_AUDIO
            }
        } catch (_: SecurityException) {
            TestStatus.NEEDS_PERMISSION
        } catch (_: IllegalStateException) {
            TestStatus.UNAVAILABLE
        } catch (_: UnsupportedOperationException) {
            TestStatus.UNAVAILABLE
        }
    }
}
