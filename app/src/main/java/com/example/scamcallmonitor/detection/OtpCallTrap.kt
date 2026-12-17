/*
 * CyberSentinel: OTP-during-call trap.
 *
 * Signal: an OTP SMS arrives *while* the user is on a call with a number that is not in their
 * contacts. Scammers trigger a real OTP (bank, UPI, WhatsApp) and then ask the victim to read it
 * out. This needs no call audio and no network - only the SMS broadcast plus call state.
 */

package com.example.scamcallmonitor.detection

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Telephony
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat
import com.example.scamcallmonitor.alerts.ScamAlertNotificationManager
import com.example.scamcallmonitor.alerts.ScamOverlayManager
import com.example.scamcallmonitor.alerts.SpokenAlertManager
import com.example.scamcallmonitor.alerts.SpokenMessage
import com.example.scamcallmonitor.state.MonitorStateManager
import com.example.scamcallmonitor.utils.AppLogger

/** Manifest-registered receiver for android.provider.Telephony.SMS_RECEIVED. */
class OtpCallTrapReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (parts.isEmpty()) return

        // Multi-part SMS arrive as several PDUs; join them back together.
        val body = parts.joinToString("") { it.messageBody.orEmpty() }
        val sender = parts.first().displayOriginatingAddress.orEmpty()

        OtpCallTrap.onSmsReceived(context, sender, body)
    }
}

object OtpCallTrap {

    const val TACTIC = "OTP Harvesting (OTP received during call)"
    private const val TRAP_SCORE = 90

    fun onSmsReceived(context: Context, sender: String, body: String) {
        if (!com.example.scamcallmonitor.cloud.AuthRepository.isProtectionActive()) return // logged out: OTP guard off
        val otp = OtpDetector.analyze(body) ?: return
        AppLogger.i("OTP_TRAP", "OTP-like SMS from $sender (code ${otp.maskedCode})")

        if (!isInCall(context)) {
            AppLogger.d("OTP_TRAP", "No call in progress; OTP SMS ignored.")
            return
        }

        val callerNumber = MonitorStateManager.state.value.callNumber
        if (isSavedContact(context, callerNumber)) {
            AppLogger.i("OTP_TRAP", "Caller $callerNumber is a saved contact; not raising OTP trap.")
            return
        }

        trigger(context, callerNumber, sender, otp)
    }

    /** Raises the trap. Public so the System Core screen can demo it without a real SMS. */
    fun trigger(
        context: Context,
        callerNumber: String,
        smsSender: String,
        otp: OtpSmsInfo,
        recordThreat: Boolean = true
    ) {
        val appCtx = context.applicationContext
        val caller = callerNumber.takeIf { it.isNotBlank() && it != "Unknown Number" } ?: "an unknown number"

        val whatFor = buildString {
            if (otp.purpose != null) append("This code is for ${otp.purpose}")
            if (otp.amount != null) append(if (isEmpty()) "This code approves ${otp.amount}" else " (${otp.amount})")
            if (isNotEmpty()) append(".")
        }
        val reasons = listOfNotNull(
            "OTP SMS from $smsSender arrived during a call with $caller",
            otp.amount?.let { "Code authorises a payment of $it" },
            otp.purpose?.let { "Code is for $it" }
        )
        val explanation = "A one-time code arrived while you are on a call with $caller. " +
            "Scammers trigger a real OTP and then ask you to read it out. " +
            "No bank, courier, police or company ever needs this code. $whatFor".trim()

        // 1. Feed the threat model (records the incident in the history log at call end).
        if (recordThreat) MonitorStateManager.updateScamEvaluation(
            isScam = true,
            score = TRAP_SCORE,
            tactic = TACTIC,
            reasons = reasons,
            explanation = explanation,
            urgency = "HIGH"
        )

        // 2. OTP-specific floating warning over the dialer (replaces the generic one if shown).
        ScamOverlayManager.showOtpAlert(appCtx, otp.maskedCode, smsSender, callerNumber)

        // 3. Spoken warning in Hindi / Marathi / English.
        SpokenAlertManager.speak(appCtx, SpokenMessage.OTP_DURING_CALL)

        // 4. Heads-up notification + vibration (also works if overlay permission is missing).
        ScamAlertNotificationManager.triggerScamAlert(
            context = appCtx,
            scamScore = TRAP_SCORE,
            tactic = TACTIC,
            explanation = explanation,
            phoneNumber = callerNumber,
            showOverlay = false,
            spokenMessage = null
        )
    }

    /** True if any call (ringing, active or on hold) is in progress. */
    fun isInCall(context: Context): Boolean {
        val state = MonitorStateManager.state.value
        if (state.isCallActive) return true

        // InCallService may not be bound (e.g. AppOp not granted) - ask the platform directly.
        val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        if (audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_RINGTONE) return true

        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            try {
                val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
                @Suppress("DEPRECATION")
                return tm.callState != TelephonyManager.CALL_STATE_IDLE
            } catch (_: SecurityException) {}
        }
        return false
    }

    /** Unknown or unresolvable numbers are treated as NOT saved (fail safe = warn). */
    private fun isSavedContact(context: Context, number: String): Boolean {
        if (number.isBlank() || !number.any { it.isDigit() }) return false
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false

        return try {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup._ID), null, null, null)
                ?.use { it.moveToFirst() } ?: false
        } catch (e: Exception) {
            AppLogger.w("OTP_TRAP", "Contact lookup failed: ${e.message}")
            false
        }
    }
}
