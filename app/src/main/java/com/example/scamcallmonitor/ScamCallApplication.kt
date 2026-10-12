/*
 * ScamCallMonitor: Live Cellular Call Audio Capture Prototype
 */

package com.example.scamcallmonitor

import android.app.Application
import com.example.scamcallmonitor.utils.AppLogger

class ScamCallApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLogger.i("APPLICATION", "ScamCallApplication started.")
    }
}
