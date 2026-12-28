package com.example.scamcallmonitor.screening

import android.app.role.RoleManager
import android.content.Context
import android.util.AtomicFile
import com.example.scamcallmonitor.BuildConfig
import com.example.scamcallmonitor.history.EncryptedFile

internal enum class Access { UNAVAILABLE, MISSING, HELD }

internal fun Context.screeningAccess(): Access = try {
    val roles = getSystemService(RoleManager::class.java)
    when {
        roles?.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING) != true -> Access.UNAVAILABLE
        roles.isRoleHeld(RoleManager.ROLE_CALL_SCREENING) -> Access.HELD
        else -> Access.MISSING
    }
} catch (_: RuntimeException) {
    Access.UNAVAILABLE
}

/** Shared by the settings UI and Telecom in the same process. Call only on a worker thread. */
internal class ScreeningStore(
    private val file: EncryptedFile,
    private val access: () -> Access
) {
    constructor(context: Context) : this(
        EncryptedFile(AtomicFile(context.noBackupFilesDir.resolve("screening.v1")), "cs.screening.v1"),
        context.applicationContext::screeningAccess
    )

    companion object {
        private val lock = Any()
        val revision = kotlinx.coroutines.flow.MutableStateFlow(0)
    }

    // A role grant is never a request to start rejecting calls. Disarm both switches on role loss.
    fun update(change: (Rules) -> Rules = { it }): Rules = synchronized(lock) {
        val previous = file.read()?.let { Rules.decode(it, BuildConfig.VERSION_CODE) } ?: Rules()
        val held = access() == Access.HELD
        val next = change(if (held) previous else previous.off()).let {
            if (held && access() == Access.HELD) it else it.off()
        }
        if (previous != next) {
            file.write(next.encode(BuildConfig.VERSION_CODE))
            revision.value++
        }
        next
    }

    fun screen(number: String, reply: ScreeningReply) = synchronized(lock) {
        val rules = update()
        reply.finish(rules.reject(number, eligible = true, roleHeld = access() == Access.HELD))
    }
}
