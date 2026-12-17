/*
 * ScamCallMonitor: BroadcastReceiver for scam alert notification actions
 */

package com.example.scamcallmonitor.services.call

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.scamcallmonitor.alerts.ScamAlertNotificationManager
import com.example.scamcallmonitor.state.MonitorStateManager
import com.example.scamcallmonitor.utils.AppLogger

class ScamCallActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_CUT_CALL = "com.example.scamcallmonitor.ACTION_CUT_CALL"
        const val ACTION_DISMISS_ALERT = "com.example.scamcallmonitor.ACTION_DISMISS_ALERT"
    }

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        AppLogger.i("SCAM_ALERT", "Received action: $action")

        when (action) {
            ACTION_CUT_CALL -> {
                AppLogger.w("SCAM_ALERT", "User triggered CUT CALL from scam notification.")
                CallHangUp.endActiveCall(context)
                ScamAlertNotificationManager.dismissAlert(context)
            }

            ACTION_DISMISS_ALERT -> {
                AppLogger.i("SCAM_ALERT", "User acknowledged scam alert notification (OK).")
                ScamAlertNotificationManager.dismissAlert(context)
            }
        }
    }
}
