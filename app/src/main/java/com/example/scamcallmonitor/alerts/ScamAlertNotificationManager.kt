/*
 * ScamCallMonitor: Emergency Scam Alert Notification & Haptics Manager
 */

package com.example.scamcallmonitor.alerts

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Build
import android.os.CombinedVibration
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.example.scamcallmonitor.MainActivity
import com.example.scamcallmonitor.services.call.ScamCallActionReceiver
import com.example.scamcallmonitor.utils.AppLogger

object ScamAlertNotificationManager {

    private const val CHANNEL_ID = "emergency_scam_alert_channel"
    private const val CHANNEL_NAME = "Emergency Scam Call Alerts"
    private const val NOTIFICATION_ID = 9999

    // Urgent haptic pattern: pause 0ms, vibrate 500ms, pause 200ms, vibrate 500ms, pause 200ms, vibrate 700ms
    private val VIBRATION_PATTERN = longArrayOf(0, 500, 200, 500, 200, 700)

    fun createNotificationChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "High-priority heads-up alerts when active call is detected as a fraudulent scam"
            enableVibration(true)
            vibrationPattern = VIBRATION_PATTERN
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            setBypassDnd(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun triggerScamAlert(
        context: Context,
        scamScore: Int,
        tactic: String,
        explanation: String,
        phoneNumber: String = "",
        showOverlay: Boolean = true,
        spokenMessage: SpokenMessage? = SpokenMessage.SCAM_CALL
    ) {
        AppLogger.w("SCAM_ALERT", "Triggering Emergency Scam Alert! Score=$scamScore% Tactic='$tactic'")
        createNotificationChannel(context)

        // 1. Trigger immediate hardware vibration
        triggerVibration(context)

        // 1b. Floating card over the dialer + spoken warning (user is in the phone app, not ours)
        if (showOverlay) {
            ScamOverlayManager.showScamAlert(context, scamScore, tactic, phoneNumber)
        }
        spokenMessage?.let { SpokenAlertManager.speak(context, it) }

        // 2. Intent to open MainActivity on notification click
        val contentIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            0,
            contentIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // 3. Action button: "🔴 Cut Call"
        val cutCallIntent = Intent(context, ScamCallActionReceiver::class.java).apply {
            action = ScamCallActionReceiver.ACTION_CUT_CALL
        }
        val cutCallPendingIntent = PendingIntent.getBroadcast(
            context,
            1,
            cutCallIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // 4. Action button: "✓ OK / Dismiss"
        val dismissIntent = Intent(context, ScamCallActionReceiver::class.java).apply {
            action = ScamCallActionReceiver.ACTION_DISMISS_ALERT
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            context,
            2,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val callerTag = if (phoneNumber.isNotBlank()) " from $phoneNumber" else ""
        val tacticTag = if (tactic.isNotBlank()) tactic else "Phishing / Fraud"
        val summaryText = if (explanation.isNotBlank()) explanation else "High probability of social engineering or fraud."

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle("⚠️ SCAM CALL DETECTED ($scamScore% RISK)")
            .setContentText("Incoming call$callerTag flagged for $tacticTag. Tap Cut Call to hang up.")
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText("Incoming call$callerTag is suspected of fraudulent activity ($scamScore% threat score).\n\n" +
                            "Tactic: $tacticTag\n" +
                            "Details: $summaryText\n\n" +
                            "Press 'Cut Call' below to hang up immediately.")
            )
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVibrate(VIBRATION_PATTERN)
            .setContentIntent(contentPendingIntent)
            .setAutoCancel(false)
            .setOngoing(true)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "🔴 CUT CALL",
                cutCallPendingIntent
            )
            .addAction(
                android.R.drawable.ic_menu_info_details,
                "✓ OK (DISMISS)",
                dismissPendingIntent
            )
            .build()

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, notification)
    }

    fun dismissAlert(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.cancel(NOTIFICATION_ID)
        stopVibration(context)
        ScamOverlayManager.dismiss(context)
        SpokenAlertManager.stop()
        AppLogger.i("SCAM_ALERT", "Scam alert notification dismissed.")
    }

    private fun triggerVibration(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                val effect = VibrationEffect.createWaveform(VIBRATION_PATTERN, -1)
                vibratorManager?.vibrate(CombinedVibration.createParallel(effect))
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                val effect = VibrationEffect.createWaveform(VIBRATION_PATTERN, -1)
                vibrator?.vibrate(effect)
            }
        } catch (e: Exception) {
            AppLogger.e("SCAM_ALERT", "Error triggering vibration: ${e.message}", e)
        }
    }

    private fun stopVibration(context: Context) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vibratorManager?.defaultVibrator?.cancel()
            } else {
                @Suppress("DEPRECATION")
                val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                vibrator?.cancel()
            }
        } catch (e: Exception) {
            AppLogger.d("SCAM_ALERT", "Error stopping vibration: ${e.message}")
        }
    }
}
