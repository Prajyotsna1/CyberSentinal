package com.example.scamcallmonitor.pilot

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal enum class Coverage { INVITED, CONSENT, CHECKING, STOPPED, ENDED }
internal data class Readiness(
    val route: String,
    val activeOneToOne: Boolean,
    val channelsVerified: Boolean,
    val modelReady: Boolean,
    val foregroundAlerts: Boolean
) {
    fun failure(): Loss? = when {
        !activeOneToOne -> Loss.INELIGIBLE
        route.isBlank() -> Loss.ROUTE
        !channelsVerified -> Loss.ONE_SIDE
        !modelReady -> Loss.MODEL
        !foregroundAlerts -> Loss.ALERTS
        else -> null
    }
}

internal data class PilotStatus(
    val coverage: Coverage = Coverage.INVITED,
    val loss: Loss? = null,
    val warning: Warning? = null,
    val alerts: Int = 0,
    val pending: Int = 0
)

internal interface PilotEndpoint {
    val status: StateFlow<PilotStatus>
    fun agree(check: Readiness)
    fun verify(check: Readiness)
    fun withdraw()
    fun tick()
    fun keep()
    fun receive(frame: AudioPair)
    fun end()
}

/** Process-local, one-use invitation. The two endpoint references are separate capabilities.
 * No phone address, remote identity or network transport is accepted by this fixture. */
internal class PilotCall(
    private val scope: CoroutineScope,
    private val now: () -> Long
) {
    private val expires = now() + 60_000
    private val host = Endpoint()
    val caller: PilotEndpoint get() = host
    private val invited = Endpoint()
    private val endpoints = listOf(host, invited)

    fun join(): PilotEndpoint? {
        if (now() >= expires || caller.status.value.coverage != Coverage.INVITED) return null
        endpoints.forEach { it.update(PilotStatus(Coverage.CONSENT)) }
        return invited
    }

    private fun stop(loss: Loss) {
        for (side in endpoints) {
            val current = side.status.value.coverage
            if (current != Coverage.ENDED && current != Coverage.STOPPED) {
                side.update(PilotStatus(Coverage.STOPPED, loss))
            }
        }
    }

    /** Both sides run on a single serialized dispatcher in this offline transport. */
    private inner class Endpoint : PilotEndpoint {
        private val mutable = MutableStateFlow(PilotStatus())
        override val status = mutable.asStateFlow()
        var consent: Readiness? = null
        var stream: PilotStream? = null

        internal fun update(value: PilotStatus) {
            if (value.coverage == Coverage.ENDED || value.coverage == Coverage.STOPPED) {
                consent = null
                stream?.close()
                stream = null
            }
            mutable.value = value
        }

        override fun agree(check: Readiness) {
            if (status.value.coverage != Coverage.CONSENT || consent != null) return
            check.failure()?.let { return stop(it) }
            consent = check
            if (endpoints.all { it.consent != null }) {
                endpoints.forEach { side ->
                    side.stream = PilotStream(scope, now, ::stop) { warning, count, pending ->
                        if (side.status.value.coverage == Coverage.CHECKING) {
                            side.update(PilotStatus(Coverage.CHECKING, warning = warning, alerts = count, pending = pending))
                        }
                    }
                    side.update(PilotStatus(Coverage.CHECKING))
                }
            }
        }

        override fun verify(check: Readiness) {
            val previous = consent ?: return
            check.failure()?.let { return stop(it) }
            if (previous.route != check.route) stop(Loss.ROUTE)
        }

        override fun withdraw() = stop(if (consent == null) Loss.DECLINED else Loss.WITHDRAWN)
        override fun tick() { stream?.tick() }
        override fun keep() { stream?.dismiss() }

        override fun receive(frame: AudioPair) {
            val active = stream
            if (active == null) frame.erase() else active.offer(frame)
        }

        override fun end() {
            // Finish immediately. The only summary is the already displayed warning count.
            endpoints.forEach { it.update(PilotStatus(Coverage.ENDED, alerts = it.status.value.alerts)) }
        }
    }
}
