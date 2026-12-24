package com.example.scamcallmonitor.lab

import android.graphics.Bitmap
import android.graphics.Color
import android.os.SystemClock
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.scamcallmonitor.detection.QrReader
import com.example.scamcallmonitor.detection.UpiRequest
import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.history.SummaryStrings
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Exercise the real QR reader in memory without opening a picker, a payment app or storage. */
private fun readFixture(): UpiRequest? {
    val size = 384
    val qr = QRCodeWriter().encode("upi://pay?pa=sample@invalid&am=2000&cu=INR", BarcodeFormat.QR_CODE, size, size)
    val pixels = IntArray(size * size) { if (qr[it % size, it / size]) Color.BLACK else Color.WHITE }
    val bitmap = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    val png = ByteArrayOutputStream()
    try {
        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, png)) return null
    } finally {
        bitmap.recycle()
    }
    return png.toByteArray().inputStream().use(QrReader::read)
}

@Composable
internal fun ExerciseQr(copy: ExerciseStrings, result: ExerciseResult) {
    if (Kind.SEND_MONEY !in result.cues) return
    val s = LocalStrings.current
    var open by remember(result) { mutableStateOf(false) }
    val button = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    if (!open) {
        OutlinedButton({ open = true }, modifier = button) { Text(copy.qr) }
        return
    }

    val session = remember { CheckSession(SystemClock::elapsedRealtime) }
    val check by session.state.collectAsState()
    val label = SummaryStrings(s).label(Kind.SEND_MONEY)
    DisposableEffect(session) { onDispose { session.clear() } }
    LaunchedEffect(session) {
        val ticket = session.begin(Source.QR) ?: return@LaunchedEffect
        val request = withContext(Dispatchers.Default) { readFixture() }
        session.finish(ticket, EvidenceReader.payment(ticket.itemId, Source.QR, ticket.atMs, request))
    }
    LaunchedEffect(check.lastActive) {
        delay((check.lastActive + CheckSession.IDLE_MS - SystemClock.elapsedRealtime()).coerceAtLeast(0))
        if (session.expire()) open = false
    }
    HorizontalDivider()
    Text(copy.qr, color = CsColors.Accent)
    val payment = check.payment
    when {
        check.items.isEmpty() -> LinearProgressIndicator(Modifier.fillMaxWidth())
        payment == null -> Text(s.payment.invalid)
        else -> {
            PaymentReview(payment, check.intent, session::select)
            DecisionPanel(check, listOf(s.check.qr, copy.linked).take(check.items.size))
            if (check.items.size == 2) {
                Text("${copy.linked} · $label")
                OutlinedButton(session::undo, modifier = button) { Text(s.check.undo) }
            } else {
                Text(copy.choose)
                var selected by remember { mutableStateOf(false) }
                FilterChip(selected, { selected = !selected }, label = { Text(label) }, modifier = Modifier.heightIn(min = 48.dp))
                Button({
                    if (!selected || session.expire()) return@Button
                    session.add()
                    val ticket = session.begin(Source.LIVE) ?: return@Button
                    val fact = Fact(ticket.itemId, Source.LIVE, Kind.SEND_MONEY, ticket.atMs)
                    session.finish(ticket, Evidence(ticket.itemId, Source.LIVE, listOf(fact)))
                    session.confirm()
                }, enabled = selected, modifier = button) { Text(s.check.confirm) }
            }
        }
    }
    TextButton({ open = false }, modifier = button) { Text(s.cancel) }
}
