/*
 * CyberSentinel: is the MANAGE_ONGOING_CALLS AppOp granted to us?
 *
 * Telecom only binds InCallDetectionService (our call detector) when this op is allowed. It is
 * granted through Shizuku ("Grant call access"), so the UI must read the real state instead of
 * always offering the button.
 */

package com.example.scamcallmonitor.services.call

import android.app.AppOpsManager
import android.content.Context
import android.os.Process
import com.example.scamcallmonitor.utils.AppLogger

object CallAccess {
    private const val OP_MANAGE_ONGOING_CALLS = "android:manage_ongoing_calls"

    fun isGranted(context: Context): Boolean = try {
        val appOps = context.getSystemService(AppOpsManager::class.java)
        appOps.unsafeCheckOpNoThrow(OP_MANAGE_ONGOING_CALLS, Process.myUid(), context.packageName) ==
            AppOpsManager.MODE_ALLOWED
    } catch (e: Exception) {
        AppLogger.w("CALL_STATE", "Could not read MANAGE_ONGOING_CALLS app-op: ${e.message}")
        false
    }
}
