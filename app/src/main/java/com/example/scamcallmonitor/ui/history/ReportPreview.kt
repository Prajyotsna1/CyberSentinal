package com.example.scamcallmonitor.ui.history

import android.content.ClipData
import android.content.Intent
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.core.graphics.withTranslation
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.example.scamcallmonitor.detection.PaymentIntent
import com.example.scamcallmonitor.history.CheckSummary
import com.example.scamcallmonitor.media.ReportProvider
import com.example.scamcallmonitor.ui.*
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream
import java.math.BigDecimal

/** Preview and PDF consume exactly the same allowlisted lines. No identifiers, quotes or input URLs. */
internal class Report(summary: CheckSummary, strings: AppStrings) {
    val lines = buildList {
        val copy = SummaryStrings(strings)
        add("CyberSentinel")
        add(copy.estimate + " · " + strings.level(summary))
        summary.readings.forEachIndexed { index, row ->
            val first = if (index == 0) copy.first + " · " else ""
            add(first + copy.origin(row) + " " + row.item + " · " + copy.label(row.kind))
        }
        if (summary.hasPayment) {
            val label = when (summary.expectation) {
                PaymentIntent.PAY -> strings.payment.pay
                PaymentIntent.RECEIVE -> strings.payment.receive
                PaymentIntent.UNSURE -> strings.payment.unsure
            }
            add(copy.yours + " · " + label)
            summary.confirmedPaise?.let { add(copy.amount + " · ₹" + BigDecimal.valueOf(it, 2).toPlainString()) }
        }
    }

    fun pdf(): ByteArray {
        val document = PdfDocument()
        return try {
            render(document)
            ByteArrayOutputStream().use { document.writeTo(it); it.toByteArray() }
        } finally {
            document.close()
        }
    }

    private fun render(document: PdfDocument) {
        var pageNumber = 0
        fun page() = document.startPage(PdfDocument.PageInfo.Builder(595, 842, ++pageNumber).create())
        var current = page()
        var y = 48
        try {
            lines.forEachIndexed { index, line ->
                val paint = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = if (index == 0) 23f else 14f
                    typeface = if (index <= 1) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    color = when (index) {
                        0 -> 0xff12397f.toInt()
                        1 -> 0xff111f40.toInt()
                        else -> 0xff253650.toInt()
                    }
                }
                val layout = StaticLayout.Builder.obtain(line, 0, line.length, paint, 499)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL).build()
                if (y + layout.height > 794) {
                    document.finishPage(current)
                    current = page()
                    y = 48
                }
                current.canvas.withTranslation(48f, y.toFloat()) { layout.draw(this) }
                y += layout.height + 14
            }
        } finally {
            document.finishPage(current)
        }
    }
}

internal fun sharePdf(uri: Uri) = Intent(Intent.ACTION_SEND).apply {
    type = "application/pdf"
    putExtra(Intent.EXTRA_STREAM, uri)
    clipData = ClipData.newRawUri("CyberSentinel.pdf", uri)
    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
}

@Composable
internal fun ReportPreview(summary: CheckSummary, edit: () -> Unit, cancel: () -> Unit) {
    val strings = LocalStrings.current
    val copy = remember(strings) { SummaryStrings(strings) }
    val report = remember(summary, strings) { Report(summary, strings) }
    val scope = rememberCoroutineScope()
    val reports = ReportProvider.reports
    var uri by remember { mutableStateOf<Uri?>(null) }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun clear() {
        uri?.let(reports::revoke)
        uri = null
        busy = false
    }
    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { clear() }
    DisposableEffect(report) { onDispose { clear() } }
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(copy.preview, Modifier.semantics { heading(); paneTitle = copy.preview },
            style = MaterialTheme.typography.headlineSmall)
        Text(copy.expiry, style = MaterialTheme.typography.bodyMedium, color = CsColors.TextSecondary)
        Column(Modifier.fillMaxWidth().glassPanel().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            report.lines.forEachIndexed { index, line ->
                when (index) {
                    0 -> SectionTitle(line, Icons.Outlined.PictureAsPdf)
                    1 -> Text(line, style = MaterialTheme.typography.titleMedium)
                    else -> {
                        HorizontalDivider()
                        Text(line, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
        if (failed) Text(copy.shareFailure, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, color = CsColors.Danger)
        OutlinedButton(edit, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text(strings.change)
        }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        GlowButton(copy.sharePdf, icon = Icons.Outlined.Share, onClick = {
            if (!busy) {
                busy = true
                failed = false
                scope.launch {
                    try {
                        val bytes = withContext(Dispatchers.Default) { report.pdf() }
                        val file = reports.publish(bytes)
                        uri = file
                        chooser.launch(Intent.createChooser(sharePdf(file), null))
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        clear()
                        failed = true
                    }
                }
            }
        }, enabled = !busy)
        TextButton(cancel, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(strings.cancel) }
    }
}
