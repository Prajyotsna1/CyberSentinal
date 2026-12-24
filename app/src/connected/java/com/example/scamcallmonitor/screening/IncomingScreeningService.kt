package com.example.scamcallmonitor.screening

import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.SystemClock
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Validate country codes and national lengths using Android's numbering metadata. */
internal fun validRuleNumber(input: String): String? {
    val canonical = internationalNumber(input.trim()) ?: return null
    return canonical.takeIf { PhoneNumberUtils.formatNumberToE164(it, "ZZ") == it }
}

internal fun Context.incomingNumber(raw: String): String? {
    val phone = getSystemService(TelephonyManager::class.java) ?: return null
    if (raw != raw.trim()) return null
    val canonical = if (raw.startsWith("+")) validRuleNumber(raw) else {
        // Accept Indian national mobile presentation only on an unambiguous local SIM.
        if (!raw.matches(Regex("[6-9][0-9]{9}")) || phone.activeModemCount != 1 ||
            phone.networkCountryIso != "in" || phone.simCountryIso != "in") return null
        validRuleNumber("+91$raw")
    } ?: return null
    if (phone.isEmergencyNumber(raw) || phone.isEmergencyNumber(canonical)) return null
    return canonical
}

class IncomingScreeningService : CallScreeningService() {
    private val watchdog = Executors.newSingleThreadScheduledExecutor()
    private val worker = Executors.newSingleThreadExecutor()

    private var boundAt: Long? = null

    override fun onBind(intent: Intent): IBinder? {
        boundAt = SystemClock.elapsedRealtime()
        return super.onBind(intent)
    }

    override fun onScreenCall(details: Call.Details) {
        val start = boundAt ?: SystemClock.elapsedRealtime()
        boundAt = null
        if (details.callDirection != Call.Details.DIRECTION_INCOMING) return
        val deadline = start + 1_500
        val reply = ScreeningReply(deadline, SystemClock::elapsedRealtime) { block ->
            // Leave system call log and notifications at their defaults.
            respondToCall(details, CallResponse.Builder()
                .setDisallowCall(block).setRejectCall(block).build())
        }
        val remaining = deadline - SystemClock.elapsedRealtime()
        if (remaining <= 0) return reply.finish(false)
        val timeout = watchdog.schedule({ reply.finish(false) }, remaining, TimeUnit.MILLISECONDS)
        worker.execute {
            try {
                val handle = details.handle ?: return@execute
                // Android filters restricted presentations and emergency callback mode upstream.
                // Some platforms omit presentation and property fields. Reject explicit exceptions.
                if (handle.scheme != "tel" || handle.fragment != null || details.connectTimeMillis > 0 ||
                    details.handlePresentation !in listOf(0, TelecomManager.PRESENTATION_ALLOWED) ||
                    details.hasProperty(Call.Details.PROPERTY_EMERGENCY_CALLBACK_MODE) ||
                    details.hasProperty(Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL)) return@execute
                val number = incomingNumber(handle.schemeSpecificPart ?: return@execute) ?: return@execute
                ScreeningStore(applicationContext).screen(number, reply)
            } catch (_: Exception) {
                // Invalid handles, unavailable services, locked storage and failed reads all allow.
            } finally {
                reply.finish(false)
                timeout.cancel(false)
            }
        }
    }

    override fun onDestroy() {
        worker.shutdownNow()
        // Already scheduled fallbacks must run even if a lookup was interrupted.
        watchdog.shutdown()
        super.onDestroy()
    }
}
