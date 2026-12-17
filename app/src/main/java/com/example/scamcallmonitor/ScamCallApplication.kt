/*
 * ScamCallMonitor: Live Cellular Call Audio Capture Prototype
 */

package com.example.scamcallmonitor

import android.app.Application
import com.example.scamcallmonitor.utils.AppLogger

class ScamCallApplication : Application() {

    companion object {
        lateinit var instance: ScamCallApplication
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        AppLogger.i("APPLICATION", "ScamCallApplication started.")
        com.example.scamcallmonitor.alerts.ScamAlertNotificationManager.createNotificationChannel(this)
        // Login state (Firebase) + background cloud backup if already signed in. No-op without google-services.json.
        com.example.scamcallmonitor.cloud.AuthRepository.init(this)
        // Load our on-device classifier off the main thread (JSON parse takes a few hundred ms).
        Thread({ com.example.scamcallmonitor.detection.ScamClassifierHolder.loadFromAssets(this) }, "classifier-load").start()
    }
}
