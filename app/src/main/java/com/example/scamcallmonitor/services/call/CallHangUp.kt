/*
 * CyberSentinel: End the current cellular call, with a fallback when the InCallService is not bound.
 */

package com.example.scamcallmonitor.services.call

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.telecom.TelecomManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.example.scamcallmonitor.utils.AppLogger

object CallHangUp {

    /** Returns true if a call was ended. Must be called on the main thread (shows a Toast). */
    @SuppressLint("MissingPermission")
    fun endActiveCall(context: Context): Boolean {
        // 1. Preferred: Telecom InCallService handle (works when CyberSentinel is bound to the call).
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S &&
            InCallDetectionService.disconnectCurrentCall()
        ) {
            toast(context, "📵 Call disconnected")
            return true
        }

        // 2. Fallback: TelecomManager.endCall() with ANSWER_PHONE_CALLS (deprecated but still honoured).
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            try {
                val telecom = context.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
                @Suppress("DEPRECATION")
                if (telecom.endCall()) {
                    toast(context, "📵 Call disconnected")
                    return true
                }
            } catch (e: Exception) {
                AppLogger.e("CALL_STATE", "TelecomManager.endCall failed: ${e.message}", e)
            }
        }

        toast(context, "Could not end the call automatically — press the red button in your dialer.")
        return false
    }

    private fun toast(context: Context, msg: String) {
        Toast.makeText(context.applicationContext, msg, Toast.LENGTH_LONG).show()
    }
}
