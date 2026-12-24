/*
 * ScamCallMonitor: Live Cellular Call Audio Capture Prototype
 * Adapted from ShizuCallRecorder (GPL-3.0)
 */

package com.example.scamcallmonitor.utils

import android.os.Process
import android.util.Log
import com.example.scamcallmonitor.ILogCallback

/**
 * Unified logging utility with support for remote IPC forwarding from the privileged ShellService.
 */
object AppLogger {

    private const val TAG_DEFAULT = "ScamCallMonitor"

    private var remoteCallback: ILogCallback? = null

    /**
     * Called by ShellService inside the privileged process to redirect its logs back to the app process.
     */
    fun initAsRemote(callback: ILogCallback, isRedactionEnabled: Boolean = false) {
        remoteCallback = callback
        i("AppLogger initialized in remote process (UID=${Process.myUid()})")
    }

    val callback: ILogCallback = object : ILogCallback.Stub() {
        override fun onLogEvent(level: String, tag: String, message: String, throwableStackTrace: String?) {
            val fullTag = if (tag.startsWith("SCM_")) tag else "SCM_$tag"
            when (level) {
                "V" -> Log.v(fullTag, message)
                "D" -> Log.d(fullTag, message)
                "I" -> Log.i(fullTag, message)
                "W" -> Log.w(fullTag, message)
                "E" -> Log.e(fullTag, message)
                else -> Log.i(fullTag, message)
            }
        }
    }

    fun v(tag: String, message: String) {
        Log.v(tag, message)
        dispatchRemote("V", tag, message)
    }

    fun d(tag: String, message: String) {
        Log.d(tag, message)
        dispatchRemote("D", tag, message)
    }

    fun i(tag: String, message: String) {
        Log.i(tag, message)
        dispatchRemote("I", tag, message)
    }

    fun w(tag: String, message: String, throwable: Throwable? = null) {
        Log.w(tag, message, throwable)
        dispatchRemote("W", tag, message, throwable)
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        Log.e(tag, message, throwable)
        dispatchRemote("E", tag, message, throwable)
    }

    // Overloads for default tag
    fun v(message: String) = v(TAG_DEFAULT, message)
    fun d(message: String) = d(TAG_DEFAULT, message)
    fun i(message: String) = i(TAG_DEFAULT, message)
    fun w(message: String, throwable: Throwable? = null) = w(TAG_DEFAULT, message, throwable)
    fun e(message: String, throwable: Throwable? = null) = e(TAG_DEFAULT, message, throwable)

    private fun dispatchRemote(level: String, tag: String, message: String, throwable: Throwable? = null) {
        val cb = remoteCallback ?: return
        try {
            val trace = throwable?.let { Log.getStackTraceString(it) }
            cb.onLogEvent(level, tag, message, trace)
        } catch (_: Exception) {
            // Ignored if binder died
        }
    }
}
