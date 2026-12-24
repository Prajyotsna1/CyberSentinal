package com.example.scamcallmonitor.accounts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.scamcallmonitor.ScamCallApplication
import com.example.scamcallmonitor.history.CheckSummary
import com.example.scamcallmonitor.ui.AppLanguageState
import com.example.scamcallmonitor.ui.AppStrings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/** No saved-state handle, credentials on disk, automatic fetching or background retries. */
internal class AccountViewModel : ViewModel() {
    private val copy get() = AccountStrings(AppStrings.forLanguage(AppLanguageState.language.value))
    private val app = ScamCallApplication.instance
    private val client = EmulatorAccount()
    private val sync = SummarySync({ client.session }, client, journal = EncryptedSyncJournal(app))
    private var pendingStop: Boolean? = null
    private var selection: SummarySync.ImportSelection? = null

    var signedIn by mutableStateOf(false)
        private set
    var enabled by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var notice by mutableStateOf("")
        private set
    var page by mutableStateOf<SummarySync.Page?>(null)
        private set
    var remote by mutableStateOf<SyncSummary?>(null)
        private set
    var changes by mutableStateOf(emptyList<SummarySync.State>())
        private set

    private fun run(failure: String = copy.error,
                    task: suspend () -> String) {
        if (busy) return
        notice = ""
        busy = true
        viewModelScope.launch {
            try {
                notice = task()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                notice = failure
            } finally {
                // dispatch can handle a failed write internally. Check the session
                // after every operation, including failures during import review.
                if (enabled && client.session == null) {
                    notice = try {
                        withContext(NonCancellable) { clear(false) }
                        "${copy.sessionEnded} ${copy.interrupted} ${copy.remain}"
                    } catch (_: Exception) {
                        copy.clearFailed
                    }
                }
                signedIn = client.session != null
                if (!signedIn) enabled = false
                changes = if (enabled) withContext(Dispatchers.IO) {
                    runCatching { sync.states() }.getOrDefault(emptyList())
                } else emptyList()
                val stop = pendingStop
                pendingStop = null
                busy = false
                if (stop != null) {
                    client.resumeAfterCancellation()
                    disable(stop)
                }
            }
        }
    }

    fun register(email: String, password: String) = run {
        withContext(Dispatchers.IO) { client.register(email, password) }
        copy.verify
    }

    fun reset(email: String) = run {
        withContext(Dispatchers.IO) { client.reset(email) }
        copy.passwordLink
    }

    fun signIn(email: String, password: String) = run {
        if (withContext(Dispatchers.IO) { client.signIn(email, password) })
            copy.signedIn
        else copy.unverified
    }

    fun enable() = run {
        enabled = withContext(Dispatchers.IO) { sync.enable(SummarySync.CONSENT) }
        check(enabled)
        copy.enabled
    }

    private suspend fun clear(signOut: Boolean): Int {
        enabled = false
        selection = null
        remote = null
        changes = emptyList()
        page = null
        if (signOut) client.signOut()
        return withContext(Dispatchers.IO) { sync.disable() }
    }

    fun disable(signOut: Boolean) {
        if (busy) {
            pendingStop = signOut || pendingStop == true
            client.cancel()
            return
        }
        run(copy.clearFailed) {
            val pending = clear(signOut)
            val result = if (signOut) copy.signedOut else copy.disabled
            val warning = if (pending > 0) copy.outstanding(pending) else
                copy.interrupted
            "$result $warning ${copy.remain}"
        }
    }

    fun delete(email: String, password: String) = run(copy.unconfirmed) {
        try {
            check(withContext(Dispatchers.IO) { client.deleteAccount(email, password) })
        } finally {
            clear(true)
        }
        copy.deleted
    }

    fun list(after: UUID? = null) = run {
        remote = null
        selection = null
        page = withContext(Dispatchers.IO) { requireNotNull(sync.list(after, client::fetch)) }
        if (page?.items?.isEmpty() == true) copy.empty else copy.select
    }

    fun inspect(item: SummarySync.Listed) = run {
        selection = null
        remote = null
        val (chosen, record) = withContext(Dispatchers.IO) {
            val chosen = requireNotNull(sync.selectImport(item.id, item.revision))
            val reply = client.fetch(requireNotNull(chosen.request()))
            val record = SyncSummary.parse(reply.getJSONObject("summary"), System.currentTimeMillis())
            check(record.revision == item.revision && record.id == item.id && record.savedAt == item.savedAt)
            chosen to record
        }
        selection = chosen
        remote = record
        copy.inspect
    }

    fun importCopy(record: SyncSummary) = run(copy.declined) {
        check(remote === record)
        val chosen = requireNotNull(selection)
        // Refetch on confirmation so an intervening deletion or edit cannot be imported.
        try {
            val fields = withContext(Dispatchers.IO) {
                client.fetch(requireNotNull(chosen.request())).getJSONObject("summary")
            }
            check(chosen.confirm(record, fields, app.history))
        } finally {
            forgetRemote()
        }
        copy.imported
    }

    fun revision(row: CheckSummary): Int? {
        val previous = changes.find { it.id == row.id }
        if (previous?.deletion == true || previous?.status == SyncStatus.PENDING) return null
        val inspected = remote?.takeIf { it.id == row.id && it.savedAt == row.savedAt }
        if (previous?.status == SyncStatus.CONFLICT && inspected == null) return null
        val latest = inspected?.revision ?: previous?.takeIf { it.status == SyncStatus.SYNCED }?.revision ?: 0
        return if (latest == Int.MAX_VALUE) null else latest + 1
    }

    private fun send(id: UUID): String {
        check(sync.dispatch(id))
        return when (sync.status(id)) {
            SyncStatus.SYNCED -> copy.synced
            SyncStatus.CONFLICT -> copy.conflict
            SyncStatus.PENDING -> copy.retry
            else -> copy.failed
        }
    }

    fun upload(row: CheckSummary, revision: Int, amount: Long?) = run {
        check(enabled && this.revision(row) == revision)
        withContext(Dispatchers.IO) {
            check(app.history.refresh() && row in app.history.state.value.rows)
            val review = requireNotNull(sync.review(row, revision, amount))
            check(review.approve())
            send(row.id)
        }.also { forgetRemote() }
    }

    fun retry(id: UUID) = run { withContext(Dispatchers.IO) { send(id) } }

    fun remove(record: SyncSummary) = run {
        check(remote === record)
        withContext(Dispatchers.IO) {
            check(requireNotNull(sync.reviewDeletion(record)).approve())
            send(record.id)
        }.also { forgetRemote() }
    }

    private fun forgetRemote() {
        remote = null
        selection = null
        page = null
    }

    override fun onCleared() {
        client.cancel()
        client.signOut()
    }
}
