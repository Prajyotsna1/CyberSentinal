/*
 * ScamCallMonitor: Live Cellular Call Audio Capture Prototype
 */

package com.example.scamcallmonitor.services.monitor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.scamcallmonitor.IShellService
import com.example.scamcallmonitor.R
import com.example.scamcallmonitor.engine.LiveAudioCaptureEngine
import com.example.scamcallmonitor.integrations.shizuku.ShizukuConnectionManager
import com.example.scamcallmonitor.state.MonitorStateManager
import com.example.scamcallmonitor.utils.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

class LiveCallMonitorService : Service() {

    companion object {
        const val ACTION_START_MONITOR = "com.example.scamcallmonitor.START_MONITOR"
        const val ACTION_STOP_MONITOR  = "com.example.scamcallmonitor.STOP_MONITOR"
        const val EXTRA_PHONE_NUMBER   = "extra_phone_number"

        private const val NOTIFICATION_CHANNEL_ID = "live_call_monitor_channel"
        private const val NOTIFICATION_ID = 1001
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var shizukuManager: ShizukuConnectionManager
    private var shellService: IShellService? = null
    private var captureEngine: LiveAudioCaptureEngine? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()

        shizukuManager = ShizukuConnectionManager(this) {
            AppLogger.w("SHIZUKU", "Shizuku disconnected unexpectedly during monitor session.")
            stopCaptureAndSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val phoneNumber = intent?.getStringExtra(EXTRA_PHONE_NUMBER) ?: "Unknown"

        when (action) {
            ACTION_START_MONITOR -> {
                AppLogger.i("CALL_STATE", "LiveCallMonitorService starting capture for call ($phoneNumber)...")
                startForegroundNotification("Monitoring live call: $phoneNumber")

                serviceScope.launch {
                    try {
                        ShizukuConnectionManager.waitForServer()
                        val service = shizukuManager.getShellService()
                        shellService = service

                        val engine = LiveAudioCaptureEngine()
                        captureEngine = engine
                        engine.startCapturePipeline(this@LiveCallMonitorService, service)

                        AppLogger.i("CALL_STATE", "Capture pipeline running for active cellular call.")
                    } catch (e: SecurityException) {
                        AppLogger.e("SHIZUKU", "Shizuku permission denied: ${e.message}", e)
                        stopCaptureAndSelf()
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        AppLogger.e("SHELL_SERVICE", "Failed to start capture pipeline: ${e.message}", e)
                        stopCaptureAndSelf()
                    }
                }
            }

            ACTION_STOP_MONITOR -> {
                AppLogger.i("CALL_STATE", "LiveCallMonitorService received STOP action.")
                stopCaptureAndSelf()
            }
        }

        return START_NOT_STICKY
    }

    private fun stopCaptureAndSelf() {
        captureEngine?.release(shellService)
        captureEngine = null
        shizukuManager.unbind()
        shellService = null

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        AppLogger.i("CALL_STATE", "LiveCallMonitorService stopped.")
    }

    override fun onDestroy() {
        serviceScope.cancel()
        captureEngine?.release(shellService)
        shizukuManager.unbind()
        super.onDestroy()
    }

    private fun startForegroundNotification(content: String) {
        val notification = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("ScamCallMonitor Active")
            .setContentText(content)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            "Live Call Audio Monitor",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Notifications while live call audio capture is active"
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }
}
