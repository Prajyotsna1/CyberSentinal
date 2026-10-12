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
    }
}
