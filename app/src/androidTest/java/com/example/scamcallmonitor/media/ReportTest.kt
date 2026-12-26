package com.example.scamcallmonitor.media

import android.app.Activity
import android.content.Intent
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.detection.PaymentIntent
import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.history.*
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.history.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.FileNotFoundException

class ReportTest {
    @get:Rule val ui = createComposeRule()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val s = AppStrings.EN
    private val copy = SummaryStrings(s)
    private val state = CheckState(0, items = listOf(
        EvidenceReader.read("Tell me your OTP 784301 now", "one", Source.TEXT, 0),
        EvidenceReader.read("upi://pay?pa=fixture@invalid&am=2000", "two", Source.TEXT, 0)
    ), intent = PaymentIntent.RECEIVE)
    private val draft = requireNotNull(CheckSummary.fromCheck(state))

    @Test fun m04_onlySelectedLabelsBecomeAReadablePdfAndOldHandlesExpire() {
        var now = 0L
        val lease = ReportLease(context) { now }
        val data = ByteArray(80) { 42 }
        val first = lease.publish(data)
        val next = lease.publish(ByteArray(32))
        assertTrue(data.all { it == 0.toByte() })
        assertThrows(FileNotFoundException::class.java) { lease.size(first) }
        lease.revoke(first)
        now = ReportLease.LIFETIME - 1
        assertEquals(32L, lease.size(next))
        now++
        assertThrows(FileNotFoundException::class.java) { lease.read(next, 0, 4, ByteArray(4)) }
        val row = draft.reviewed(draft.readings.filter { it.item == 1 }.toSet(), draft.expectation, 200000)
        for (strings in listOf(s, AppStrings.HI, AppStrings.MR, AppStrings.HINGLISH)) {
            val report = Report(row, strings)
            for (raw in listOf("784301", "fixture", "upi:", "2000", "Tell me", "@invalid", draft.id.toString()))
                assertFalse(report.lines.joinToString().contains(raw))
            val pdf = report.pdf()
            val uri = ReportProvider.reports.publish(pdf)
            try {
                val resolver = context.contentResolver
                assertThrows(FileNotFoundException::class.java) { resolver.openFileDescriptor(uri, "w") }
                val fd = requireNotNull(resolver.openFileDescriptor(uri, "r"))
                val reader = PdfRenderer(fd)
                try { assertEquals(1, reader.pageCount) } finally { reader.close() }
            } finally {
                ReportProvider.reports.revoke(uri)
            }
            assertThrows(FileNotFoundException::class.java) { context.contentResolver.openInputStream(uri) }
        }
    }

    @Test fun m04_previewEditCancelAndChooserReturnNeverSaveOrKeepAccess() {
        var launched = 0
        var file: Uri? = null
        var closed = false
        val owner = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>,
                                            input: I, options: ActivityOptionsCompat?) {
                    val chooser = input as Intent
                    assertEquals(Intent.ACTION_CHOOSER, chooser.action)
                    @Suppress("DEPRECATION")
                    val send = requireNotNull(chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT))
                    assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, send.flags)
                    assertEquals("application/pdf", send.type)
                    assertEquals(setOf(Intent.EXTRA_STREAM), send.extras?.keySet())
                    file = requireNotNull(send.clipData).getItemAt(0).uri
                    launched = requestCode
                }
            }
        }
        ui.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides s, LocalActivityResultRegistryOwner provides owner) {
                    ReviewSummary(draft, 200000, { closed = true }) { error("Save must not run") }
                }
            }
        }
        fun tap(text: String) = ui.onNodeWithText(text).performScrollTo().performClick()
        tap(copy.preview)
        ui.onNodeWithText("2000", substring = true).assertDoesNotExist()
        assertEquals(0, launched)
        tap(s.change)
        ui.onNodeWithText(copy.label(Kind.PAYMENT_REQUEST), substring = true).performScrollTo().performClick()
        tap(copy.preview)
        ui.onNodeWithText(copy.label(Kind.PAYMENT_REQUEST), substring = true).assertDoesNotExist()
        tap(copy.sharePdf)
        ui.waitUntil(5000) { launched != 0 }
        val uri = requireNotNull(file)
        assertTrue(ReportProvider.reports.size(uri) > 0)
        ui.runOnIdle { owner.activityResultRegistry.dispatchResult(launched, Activity.RESULT_CANCELED, null) }
        assertThrows(FileNotFoundException::class.java) { ReportProvider.reports.size(uri) }
        tap(s.cancel)
        assertTrue(closed)
    }
}
