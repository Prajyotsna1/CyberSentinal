/*
 * ScamCallMonitor: Live Cellular Call Audio Capture Prototype
 * Adapted from ShizuCallRecorder (GPL-3.0)
 */

package com.example.scamcallmonitor.services.call

import android.content.Intent
import android.os.Build
import android.telecom.Call
import android.telecom.InCallService
import androidx.annotation.RequiresApi
import com.example.scamcallmonitor.services.monitor.LiveCallMonitorService
import com.example.scamcallmonitor.state.MonitorStateManager
import com.example.scamcallmonitor.utils.AppLogger

/**
 * InCallService implementation detecting active cellular calls via the Telecom framework.
 * On Android 12+, requires the MANAGE_ONGOING_CALLS AppOp granted via Shizuku.
 */
@RequiresApi(Build.VERSION_CODES.S)
class InCallDetectionService : InCallService() {

    companion object {
        private var activeCall: Call? = null

        fun disconnectCurrentCall(): Boolean {
            val call = activeCall
            if (call != null) {
                AppLogger.w("CALL_STATE", "Terminating active cellular call via Telecom Call.disconnect()")
                call.disconnect()
                return true
            }
            AppLogger.w("CALL_STATE", "No active Call registered in InCallDetectionService to disconnect")
            return false
        }
    }

    private var activeTrackedCall: Call? = null
    private var isPipelineTriggered = false

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            handleCallStateChanged(call, state)
        }
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        AppLogger.i("CALL_STATE", "Call added: ${call.details}")

        if (activeTrackedCall != null) {
            AppLogger.d("CALL_STATE", "Parallel call detected; ignoring.")
            return
        }

        activeTrackedCall = call
        activeCall = call
        call.registerCallback(callCallback)

        if (call.details.state == Call.STATE_ACTIVE) {
            handleCallStateChanged(call, Call.STATE_ACTIVE)
        }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        AppLogger.i("CALL_STATE", "Call removed: ${call.details}")

        if (call == activeTrackedCall) {
            releaseTrackedCall()
        }
    }

    private fun handleCallStateChanged(call: Call, state: Int) {
        if (call != activeTrackedCall) return
        val stateStr = callStateToString(state)
        AppLogger.i("CALL_STATE", "Call state changed to $stateStr ($state)")

        // Nothing is monitored or recorded until the user has logged in.
        if (!com.example.scamcallmonitor.cloud.AuthRepository.isProtectionActive() && state != Call.STATE_DISCONNECTED) {
            AppLogger.i("CALL_STATE", "Not logged in: call is not monitored.")
            return
        }

        val rawNumber = call.details.handle?.schemeSpecificPart
            ?: call.details.callerDisplayName?.takeIf { it.isNotBlank() }
            ?: call.details.gatewayInfo?.originalAddress?.schemeSpecificPart
            ?: "Unknown Number"

        if (state == Call.STATE_ACTIVE || state == Call.STATE_RINGING) {
            MonitorStateManager.updateCallStatus(active = true, number = rawNumber)
        }

        if (state == Call.STATE_ACTIVE) {
            if (isPipelineTriggered) return
            isPipelineTriggered = true

            AppLogger.i("CALL_STATE", "Cellular call is now ACTIVE ($rawNumber)! Starting LiveCallMonitorService...")

            val intent = Intent(this, LiveCallMonitorService::class.java).apply {
                action = LiveCallMonitorService.ACTION_START_MONITOR
                putExtra(LiveCallMonitorService.EXTRA_PHONE_NUMBER, rawNumber)
            }
            startForegroundService(intent)
        } else if (state == Call.STATE_DISCONNECTED) {
            releaseTrackedCall()
        }
    }

    private fun releaseTrackedCall() {
        val call = activeTrackedCall ?: return
        call.unregisterCallback(callCallback)

        if (isPipelineTriggered) {
            AppLogger.i("CALL_STATE", "Cellular call ENDED. Stopping LiveCallMonitorService...")
            val intent = Intent(this, LiveCallMonitorService::class.java).apply {
                action = LiveCallMonitorService.ACTION_STOP_MONITOR
            }
            startService(intent)
            isPipelineTriggered = false
        }

        MonitorStateManager.updateCallStatus(active = false, context = this)
        com.example.scamcallmonitor.alerts.ScamAlertNotificationManager.dismissAlert(this)
        activeCall = null
        activeTrackedCall = null
    }

    private fun callStateToString(state: Int): String {
        return when (state) {
            Call.STATE_NEW -> "NEW"
            Call.STATE_DIALING -> "DIALING"
            Call.STATE_RINGING -> "RINGING"
            Call.STATE_HOLDING -> "HOLDING"
            Call.STATE_ACTIVE -> "ACTIVE"
            Call.STATE_DISCONNECTED -> "DISCONNECTED"
            Call.STATE_SELECT_PHONE_ACCOUNT -> "SELECT_PHONE_ACCOUNT"
            else -> "STATE_$state"
        }
    }
}
