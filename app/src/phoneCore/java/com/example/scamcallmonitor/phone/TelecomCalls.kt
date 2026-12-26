package com.example.scamcallmonitor.phone

import android.app.role.RoleManager
import android.os.Handler
import android.os.Looper
import android.telecom.Call
import android.telecom.InCallService
import android.telecom.VideoProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Guard and the device Phone build supply an InCallService. Manual controls are independent of detection.
 */
internal class TelecomCalls(
    private val owner: InCallService,
    private val scope: CoroutineScope,
    private val metadataChanged: () -> Unit = {},
    private val eligible: (Call) -> Boolean
) : CallProvider<Call> {
    override fun read(call: Call): CallState? {
        if (owner.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_DIALER) != true ||
            owner.calls.none { it === call } || !eligible(call)) return null
        val details = call.details
        val phase = when (details.state) {
            Call.STATE_RINGING, Call.STATE_SIMULATED_RINGING -> Phase.RINGING
            Call.STATE_SELECT_PHONE_ACCOUNT -> Phase.SELECT_ACCOUNT
            Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_PULLING_CALL -> Phase.DIALING
            Call.STATE_ACTIVE -> Phase.ACTIVE
            Call.STATE_HOLDING -> Phase.HELD
            Call.STATE_DISCONNECTING -> Phase.DISCONNECTING
            Call.STATE_DISCONNECTED -> Phase.ENDED
            else -> Phase.OTHER
        }
        return CallState(phase, details.can(Call.Details.CAPABILITY_HOLD),
            emergency = details.hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL),
            callback = details.hasProperty(Call.Details.PROPERTY_EMERGENCY_CALLBACK_MODE),
            participant = call.parent != null,
            canSeparate = details.can(Call.Details.CAPABILITY_SEPARATE_FROM_CONFERENCE),
            canRemove = details.can(Call.Details.CAPABILITY_DISCONNECT_FROM_CONFERENCE),
            canMerge = details.can(Call.Details.CAPABILITY_MERGE_CONFERENCE),
            canSwap = details.can(Call.Details.CAPABILITY_SWAP_CONFERENCE))
    }

    override fun watch(call: Call, changed: () -> Unit): () -> Unit {
        val callback = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) = changed()
            override fun onDetailsChanged(call: Call, details: Call.Details) {
                changed()
                metadataChanged()
            }
            override fun onChildrenChanged(call: Call, children: List<Call>) {
                changed()
                metadataChanged()
            }
            override fun onParentChanged(call: Call, parent: Call?) {
                changed()
                metadataChanged()
            }
            override fun onCallDestroyed(call: Call) = changed()
            override fun onConferenceableCallsChanged(call: Call, calls: List<Call>) = metadataChanged()
        }
        call.registerCallback(callback, Handler(Looper.getMainLooper()))
        return { call.unregisterCallback(callback) }
    }

    override fun send(call: Call, control: Control, digit: Char?) {
        check(read(call)?.permits(control) == true)
        when (control) {
            Control.ANSWER -> call.answer(VideoProfile.STATE_AUDIO_ONLY)
            Control.DECLINE -> call.reject(Call.REJECT_REASON_DECLINED)
            Control.HOLD -> call.hold()
            Control.RESUME -> call.unhold()
            Control.END -> call.disconnect()
            Control.TONE -> {
                call.playDtmfTone(requireNotNull(digit))
                scope.launch {
                    try { delay(150) } finally { runCatching { call.stopDtmfTone() } }
                }
            }
        }
    }
}
