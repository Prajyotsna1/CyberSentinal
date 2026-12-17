package com.example.scamcallmonitor;

import android.os.ParcelFileDescriptor;
import com.example.scamcallmonitor.ILogCallback;

interface IShellService {
    /**
     * Set the logger callback for inter-process logging.
     */
    void setLogCallback(
        ILogCallback appLoggerCallback,
        boolean isRedactionEnabled
    ) = 1;

    /**
     * Starts the audio-capture pipeline.
     *
     * @param audioSource        scrcpy audio_source parameter (e.g. "mic-voice-communication").
     * @param audioCodec         scrcpy audio_codec parameter (e.g. "opus", "aac").
     * @param audioBitRate       scrcpy audio_bit_rate in bps (e.g. 16000 for 16 kbps Opus).
     * @param serverPath         Absolute path to scrcpy-server.jar in shared storage.
     * @param isDebuggingModeEnabled When true, logs throughput every second.
     * @return The read-end ParcelFileDescriptor of the audio pipe, or null on failure.
     */
    ParcelFileDescriptor startRecording(
        String audioSource,
        String audioCodec,
        int audioBitRate,
        String serverPath,
        boolean isDebuggingModeEnabled
    ) = 2;

    /**
     * Stops the audio capture pipeline and releases all resources.
     */
    void stopRecording() = 3;

    /**
     * Grants an AppOp permission at the package level for a specific user profile.
     */
    boolean grantAppOpByPackage(String packageName, String opName, int userProfileId) = 4;

    /**
     * Grants an AppOp permission at the app UID level for a specific user profile.
     */
    boolean grantAppOpByUid(int uid, String opName, int userProfileId) = 5;

    /**
     * Grants a role to a package in a specific user profile.
     */
    boolean grantRole(String packageName, String roleName, int userProfileId) = 6;

    /**
     * Sets an AppOp mode at the package level. mode must be "allow", "ignore" or "default".
     */
    boolean setAppOpModeByPackage(String packageName, String opName, String mode, int userProfileId) = 7;

    /**
     * Called by Shizuku when it wants to shut down this user service.
     */
    void destroy() = 16777114;
}
