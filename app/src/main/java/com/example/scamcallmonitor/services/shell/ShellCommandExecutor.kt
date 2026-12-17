/*
 * ScamCallMonitor: Live Cellular Call Audio Capture Prototype
 * Adapted from ShizuCallRecorder (GPL-3.0)
 */

package com.example.scamcallmonitor.services.shell

import com.example.scamcallmonitor.utils.AppLogger

class ShellCommandExecutor {

    fun grantAppOpByPackage(packageName: String, opName: String, userProfileId: Int): Boolean {
        return execute("appops", "set", "--user", userProfileId.toString(), packageName, opName, "allow")
    }

    fun grantAppOpByUid(uid: Int, opName: String, userProfileId: Int): Boolean {
        return execute("appops", "set", "--user", userProfileId.toString(), "--uid", uid.toString(), opName, "allow")
    }

    /** Only these modes are accepted, so the shell command can never carry arbitrary input. */
    private val allowedModes = setOf("allow", "ignore", "default")

    fun setAppOpModeByPackage(packageName: String, opName: String, mode: String, userProfileId: Int): Boolean {
        if (mode !in allowedModes) {
            AppLogger.e("SHELL_SERVICE", "Rejected app-op mode '$mode'")
            return false
        }
        return execute("appops", "set", "--user", userProfileId.toString(), packageName, opName, mode)
    }

    fun grantRole(packageName: String, roleName: String, userProfileId: Int): Boolean {
        return execute("cmd", "role", "add-role-holder", "--user", userProfileId.toString(), roleName, packageName)
    }

    private fun execute(vararg command: String): Boolean {
        return try {
            AppLogger.i("SHELL_SERVICE", "Executing command: ${command.joinToString(" ")}")
            val process = ProcessBuilder(*command).start()
            val exitCode = process.waitFor()
            val inputOutput = process.inputStream.bufferedReader().readText().trim()
            val errorOutput = process.errorStream.bufferedReader().readText().trim()

            if (exitCode == 0 && errorOutput.isEmpty()) {
                AppLogger.i("SHELL_SERVICE", "Command executed successfully.")
                true
            } else {
                AppLogger.e("SHELL_SERVICE", "Command failed (Exit $exitCode). Output: $inputOutput, Error: $errorOutput")
                false
            }
        } catch (e: Exception) {
            AppLogger.e("SHELL_SERVICE", "Exception executing command: ${command.joinToString(" ")}", e)
            false
        }
    }
}
