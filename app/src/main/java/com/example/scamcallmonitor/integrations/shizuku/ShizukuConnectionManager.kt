/*
 * ScamCallMonitor: Live Cellular Call Audio Capture Prototype
 * Adapted from ShizuCallRecorder (GPL-3.0)
 */

package com.example.scamcallmonitor.integrations.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.example.scamcallmonitor.BuildConfig
import com.example.scamcallmonitor.IShellService
import com.example.scamcallmonitor.services.shell.ShellService
import com.example.scamcallmonitor.utils.AppLogger
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuProvider
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class ShizukuConnectionManager(
    private val context: Context,
    private val onBinderDied: () -> Unit = {}
) {

    companion object {
        private const val PERMISSION_REQUEST_CODE = 44882

        fun isAvailable(): Boolean {
            return try {
                Shizuku.pingBinder()
            } catch (e: Exception) {
                AppLogger.w("SHIZUKU", "Shizuku unavailable: ${e.message}")
                false
            }
        }

        fun hasPermission(context: Context? = null): Boolean {
            return try {
                if (isAvailable()) {
                    Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
                } else {
                    context?.checkSelfPermission(ShizukuProvider.PERMISSION) == PackageManager.PERMISSION_GRANTED
                }
            } catch (e: Exception) {
                AppLogger.e("SHIZUKU", "Error checking Shizuku permission: ${e.message}")
                false
            }
        }

        fun requestPermission() {
            if (!hasPermission()) {
                Shizuku.requestPermission(PERMISSION_REQUEST_CODE)
            }
        }

        suspend fun waitForServer(timeoutMillis: Long = 10000, pollIntervalMillis: Long = 250): Boolean {
            val startTime = System.currentTimeMillis()
            while (System.currentTimeMillis() - startTime < timeoutMillis) {
                if (isAvailable()) return true
                delay(pollIntervalMillis)
            }
            AppLogger.w("SHIZUKU", "Timed out waiting for Shizuku server.")
            return false
        }
    }

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        val version = context.packageManager.getPackageInfo(context.packageName, 0).longVersionCode.toInt()
        Shizuku.UserServiceArgs(ComponentName(context.packageName, ShellService::class.java.name))
            .daemon(false)
            .processNameSuffix("ShellService")
            .debuggable(BuildConfig.DEBUG)
            .version(version)
    }

    private var serviceConnection: ServiceConnection? = null

    suspend fun getShellService(): IShellService = suspendCancellableCoroutine { continuation ->
        if (!isAvailable()) {
            continuation.resumeWithException(IllegalStateException("Shizuku server is not running."))
            return@suspendCancellableCoroutine
        }

        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder?) {
                if (binder != null) {
                    val proxy = IShellService.Stub.asInterface(binder)
                    AppLogger.i("SHIZUKU", "ShellService bound successfully via Shizuku!")
                    proxy.setLogCallback(AppLogger.callback, false)

                    if (continuation.isActive) {
                        continuation.resume(proxy)
                    }
                } else {
                    val e = IllegalStateException("Shizuku returned null IBinder")
                    AppLogger.e("SHIZUKU", "Service connected with null binder")
                    if (continuation.isActive) continuation.resumeWithException(e)
                }
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                AppLogger.w("SHIZUKU", "ShellService disconnected unexpectedly.")
                unbind()
                if (continuation.isActive) {
                    continuation.resumeWithException(IllegalStateException("ShellService disconnected."))
                } else {
                    onBinderDied()
                }
            }
        }

        this.serviceConnection = connection

        fun bindInternal() {
            try {
                AppLogger.i("SHIZUKU", "Binding ShellService via Shizuku...")
                Shizuku.bindUserService(userServiceArgs, connection)
            } catch (e: Exception) {
                AppLogger.e("SHIZUKU", "Failed to bind ShellService: ${e.message}", e)
                if (continuation.isActive) continuation.resumeWithException(e)
            }
        }

        val permissionListener = object : Shizuku.OnRequestPermissionResultListener {
            override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                if (requestCode == PERMISSION_REQUEST_CODE) {
                    Shizuku.removeRequestPermissionResultListener(this)
                    if (grantResult == PackageManager.PERMISSION_GRANTED) {
                        AppLogger.i("SHIZUKU", "Permission granted; proceeding with bind.")
                        bindInternal()
                    } else {
                        AppLogger.w("SHIZUKU", "Shizuku permission denied by user.")
                        if (continuation.isActive) {
                            continuation.resumeWithException(SecurityException("Shizuku permission denied."))
                        }
                    }
                }
            }
        }

        if (hasPermission()) {
            bindInternal()
        } else {
            AppLogger.i("SHIZUKU", "Requesting Shizuku permission...")
            Shizuku.addRequestPermissionResultListener(permissionListener)
            Shizuku.requestPermission(PERMISSION_REQUEST_CODE)
        }

        continuation.invokeOnCancellation {
            Shizuku.removeRequestPermissionResultListener(permissionListener)
        }
    }

    fun unbind() {
        val conn = serviceConnection
        if (conn != null) {
            try {
                if (isAvailable()) {
                    Shizuku.unbindUserService(userServiceArgs, conn, false)
                    AppLogger.i("SHIZUKU", "ShellService unbound.")
                }
            } catch (e: Exception) {
                AppLogger.e("SHIZUKU", "Error unbinding ShellService: ${e.message}", e)
            }
            serviceConnection = null
        }
    }
}
