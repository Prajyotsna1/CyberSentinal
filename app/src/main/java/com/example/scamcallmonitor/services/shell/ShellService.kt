/*
 * ScamCallMonitor: Live Cellular Call Audio Capture Prototype
 * Adapted from ShizuCallRecorder (GPL-3.0)
 */

package com.example.scamcallmonitor.services.shell

import android.content.Context
import android.os.ParcelFileDescriptor
import android.os.Process
import androidx.annotation.Keep
import com.example.scamcallmonitor.ILogCallback
import com.example.scamcallmonitor.IShellService
import com.example.scamcallmonitor.utils.AppLogger
import kotlin.system.exitProcess

/**
 * Privileged service executing inside Shizuku's shell environment (UID 2000).
 */
@Keep
class ShellService : IShellService.Stub {

    private val audioPipeline by lazy { ShellAudioPipeline() }
    private val commandExecutor by lazy { ShellCommandExecutor() }

    @Keep
    constructor() : this(null)

    @Keep
    constructor(context: Context?) {
        AppLogger.i(
            "SHELL_SERVICE",
            "=========================================\n" +
            "ShellService initialized in privileged process!\n" +
            "Running as UID=${Process.myUid()}\n" +
            "========================================="
        )
    }

    override fun setLogCallback(listener: ILogCallback, isRedactionEnabled: Boolean) {
        AppLogger.initAsRemote(listener, isRedactionEnabled)
    }

    override fun startRecording(
        audioSource: String,
        audioCodec: String,
        audioBitRate: Int,
        serverPath: String,
        isDebuggingModeEnabled: Boolean
    ): ParcelFileDescriptor? {
        return audioPipeline.startCapture(audioSource, audioCodec, audioBitRate, serverPath, isDebuggingModeEnabled)
    }

    override fun stopRecording() {
        audioPipeline.stopCapture()
    }

    override fun grantAppOpByPackage(packageName: String, opName: String, userProfileId: Int): Boolean {
        return commandExecutor.grantAppOpByPackage(packageName, opName, userProfileId)
    }

    override fun grantAppOpByUid(uid: Int, opName: String, userProfileId: Int): Boolean {
        return commandExecutor.grantAppOpByUid(uid, opName, userProfileId)
    }

    override fun setAppOpModeByPackage(packageName: String, opName: String, mode: String, userProfileId: Int): Boolean {
        return commandExecutor.setAppOpModeByPackage(packageName, opName, mode, userProfileId)
    }

    override fun grantRole(packageName: String, roleName: String, userProfileId: Int): Boolean {
        return commandExecutor.grantRole(packageName, roleName, userProfileId)
    }

    override fun destroy() {
        AppLogger.i("SHELL_SERVICE", "ShellService.destroy() called by Shizuku; exiting process.")
        stopRecording()
        exitProcess(0)
    }
}
