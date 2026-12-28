package com.example.scamcallmonitor.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.scamcallmonitor.accounts.*
import com.example.scamcallmonitor.history.CheckSummary
import java.time.Instant

@Composable
private fun Action(label: String, ready: Boolean, click: () -> Unit) {
    OutlinedButton(onClick = click, enabled = ready,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(label) }
}

@Composable
private fun Status(account: AccountViewModel) {
    if (account.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (account.notice.isNotEmpty()) Text(account.notice,
        Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

@Composable
internal fun AccountResetNotice() {
    val copy = AccountStrings(LocalStrings.current)
    Text(copy.reset, color = CsColors.Warn)
}

@Composable
internal fun AccountSettings() {
    val copy = AccountStrings(LocalStrings.current)
    val account = viewModel<AccountViewModel>()
    var chosen by remember(account.signedIn) { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().glassPanel()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(copy.account, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            Text(copy.intro)
            if (!account.signedIn) {
                if (!chosen) GlowButton(copy.choose, { chosen = true }, enabled = !account.busy)
                Action(copy.offline, !account.busy) { chosen = false }
                if (chosen) Credentials(account, false)
            } else {
                SignedIn(account)
            }
            Status(account)
        }
    }
}

@Composable
private fun Credentials(account: AccountViewModel, deleting: Boolean) {
    val copy = AccountStrings(LocalStrings.current)
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val ready = !account.busy && email.endsWith("@example.invalid")
    val valid = ready && password.length in 6..256
    com.example.scamcallmonitor.PrivateEditor {
        OutlinedTextField(email, { email = it.take(128) }, Modifier.fillMaxWidth(),
            label = { Text(copy.email) }, singleLine = true, enabled = !account.busy,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
        OutlinedTextField(password, { password = it.take(256) }, Modifier.fillMaxWidth(),
            label = { Text(copy.password) }, singleLine = true, enabled = !account.busy,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
    }
    if (deleting) {
        Action(copy.erase, valid) {
            account.delete(email, password)
            password = ""
        }
    } else {
        Action(copy.login, valid) {
            account.signIn(email, password)
            password = ""
        }
        Action(copy.register, valid) {
            account.register(email, password)
            password = ""
        }
        Action(copy.resetPassword, ready) {
            account.reset(email)
            password = ""
        }
    }
}

@Composable
private fun SignedIn(account: AccountViewModel) {
    val copy = AccountStrings(LocalStrings.current)
    var deleting by remember { mutableStateOf(false) }
    val ready = !account.busy
    if (deleting) {
        Text(copy.consequence)
        Credentials(account, true)
        Action(copy.cancelDeletion, ready) { deleting = false }
        return
    }
    Text(copy.scope)
    if (!account.enabled) {
        Action(copy.enable, ready, account::enable)
    } else {
        Action(copy.disable, true) { account.disable(false) }
        Text(copy.withdraw)
        for (change in account.changes) {
            val kind = if (change.deletion) copy.deletion else copy.summary
            Text("$kind · ${change.id} · v${change.revision} · ${copy.status(change.status)}")
            if (change.status == SyncStatus.PENDING) Action("${copy.retryChange} ${change.id}", ready) { account.retry(change.id) }
        }
        Action(copy.list, ready) { account.list() }
        for (item in account.page?.items.orEmpty()) {
            Action("${copy.reviewItem} ${item.id} · v${item.revision}\n${Instant.ofEpochMilli(item.savedAt)}", ready) {
                account.inspect(item)
            }
        }
        account.page?.after?.let { cursor -> Action(copy.next, ready) { account.list(cursor) } }
        account.remote?.let { record ->
            var removing by remember(record) { mutableStateOf(false) }
            Fields(record)
            Text(copy.local)
            Action(copy.importCopy, ready) { account.importCopy(record) }
            if (removing) {
                Action(copy.confirm, ready) { account.remove(record) }
                Action(copy.cancel, ready) { removing = false }
            } else Action(copy.remove, ready) { removing = true }
        }
    }
    Action(copy.logout, true) { account.disable(true) }
    Action(copy.deleteAccount, ready) { deleting = true }
}

@Composable
private fun Fields(record: SyncSummary) {
    val copy = AccountStrings(LocalStrings.current)
    Text(copy.fields, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
    Text(record.fields().toString(2), style = MaterialTheme.typography.bodyMedium)
    Text("${copy.expires} ${Instant.ofEpochMilli(record.expiresAt)}")
}

@Composable
internal fun SyncChoice(row: CheckSummary) {
    val copy = AccountStrings(LocalStrings.current)
    val account = viewModel<AccountViewModel>()
    if (!account.enabled || row.readings.any { it.audioGap || it.kind.localOnly }) return
    val revision = account.revision(row)
    var reviewing by remember(row, revision) { mutableStateOf(false) }
    var include by remember(row, revision) { mutableStateOf(false) }
    HorizontalDivider()
    val state = account.changes.find { it.id == row.id }
    if (state != null) Text("${copy.cloud} · ${copy.status(state.status)}")
    if (revision == null) {
        Text(copy.pending)
    } else if (!reviewing) {
        Action(copy.review, !account.busy) { reviewing = true }
    } else {
        Text(copy.saved)
        val amount = row.confirmedPaise?.takeIf { it <= 9_007_199_254_740_991L }
        if (amount != null) {
            Action(if (include) copy.exclude else copy.amount(amount), !account.busy) { include = !include }
        }
        val approved = amount.takeIf { include }
        Fields(SyncSummary.review(row, revision, approved))
        Action(copy.upload, !account.busy) {
            account.upload(row, revision, approved)
            include = false
            reviewing = false
        }
        Action(copy.cancelSync, !account.busy) { include = false; reviewing = false }
    }
    Status(account)
}
