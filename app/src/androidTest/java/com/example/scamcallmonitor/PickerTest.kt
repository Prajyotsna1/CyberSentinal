package com.example.scamcallmonitor

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.core.app.ActivityOptionsCompat
import com.example.scamcallmonitor.detection.QrPicker
import com.example.scamcallmonitor.ui.*
import com.example.scamcallmonitor.ui.help.help
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class PickerTest {
    @get:Rule val ui = createComposeRule()
    private val s = AppStrings.EN
    private val uri = Uri.parse("content://example.invalid/only")
    private var launched = 0
    private var opens = 0
    private var help = false
    private val owner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>,
                                        input: I, options: ActivityOptionsCompat?) {
                launched = requestCode
            }
        }
    }

    private fun render(share: SharedInput? = null, image: ByteArray? = null): StateRestorationTester {
        val restoration = StateRestorationTester(ui)
        restoration.setContent {
            SaffronTheme {
                CompositionLocalProvider(LocalStrings provides s, LocalActivityResultRegistryOwner provides owner) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        ScamCheckCard(onHelp = { help = true }, share = share, openImage = {
                            opens++
                            image?.inputStream() ?: throw SecurityException("Revoked temporary test grant")
                        })
                    }
                }
            }
        }
        return restoration
    }

    private fun pick() {
        ui.onNodeWithText(s.payment.pickQr).performScrollTo().performClick()
        assertNotEquals(0, launched)
    }

    private fun result(code: Int) = ui.runOnIdle {
        owner.activityResultRegistry.dispatchResult(launched, code, Intent().setData(uri))
    }

    @Test fun q01_q02_q04_q06_sharedMessageAndDecodedQrRequireConfirmationAndUndoCleanly() {
        val share = SharedInput.from(Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "Enter your UPI PIN to receive a refund"))
        val image = qrFixture("upi://pay?pa=fixture@invalid&am=2000&cu=INR", 1,
            android.graphics.Bitmap.CompressFormat.PNG).readBytes()
        render(share, image)
        fun tap(label: String) = ui.onNodeWithText(label).performScrollTo().performClick()
        ui.waitUntil(5000) { ui.onAllNodesWithText(s.check.pin).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText(s.check.shared).assertExists()
        tap(s.check.add)
        pick()
        result(Activity.RESULT_OK)
        ui.waitUntil(5000) { ui.onAllNodesWithText(s.check.confirm).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText(s.payment.receive).assertDoesNotExist()
        ui.onNodeWithText(s.check.pin).assertExists()
        ui.onNodeWithText("fixture@invalid", substring = true).assertDoesNotExist()
        tap(s.check.confirm)
        tap(s.payment.receive)
        ui.onNodeWithText("₹2,000.00").assertExists()
        ui.onNodeWithText(s.payment.stop).assertExists()
        ui.onNodeWithText(s.check.qr).assertExists()
        tap(s.payment.pay)
        ui.onNodeWithText(s.payment.stop).assertDoesNotExist()
        ui.onNodeWithText(s.check.pin).assertExists()
        tap(s.check.undo)
        ui.onNodeWithText("₹2,000.00").assertDoesNotExist()
        ui.onNodeWithText(s.check.qr, substring = true).assertDoesNotExist()
        ui.onNodeWithText(s.check.pin).assertExists()
        tap(s.payment.newCheck)
        ui.onNodeWithText(s.check.pin).assertDoesNotExist()
        ui.onNode(hasSetTextAction()).assertExists()
        assertEquals(1, opens)
    }

    @Test fun q05_cancelThenRevokedGrantLeavesManualHelp() {
        render()
        pick()
        result(Activity.RESULT_CANCELED)
        ui.onNode(hasSetTextAction()).assertExists()
        assertEquals(0, opens)
        pick()
        result(Activity.RESULT_OK)
        ui.waitUntil(5000) { ui.onAllNodesWithText(s.payment.invalid).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(1, opens)
        ui.onNodeWithText(s.check.unable).assertExists()
        ui.onNodeWithText(s.help.title).performScrollTo().performClick()
        assertTrue(help)
    }

    @Test fun u03_q06_cancelRestoresThePickerInsideTheLinkEditor() {
        render()
        ui.onNode(hasSetTextAction()).performTextInput("Tell me your OTP immediately")
        ui.onNodeWithText(s.checkButton).performScrollTo().performClick()
        ui.waitUntil(5000) { ui.onAllNodesWithText(s.check.danger).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText(s.check.add).performScrollTo().performClick()
        pick()
        result(Activity.RESULT_CANCELED)
        ui.onNodeWithText(s.payment.pickQr).assertIsDisplayed().assertIsFocused()
        ui.onNodeWithText(s.check.danger).assertExists()
        ui.onNodeWithText(s.cancel).performScrollTo().performClick()
        ui.onNodeWithText(s.check.add).assertExists()
        assertEquals(0, opens)
    }

    @Test fun q05_q06_savedStateDuringPickerCannotRestoreEvidenceOrAcceptALateGrant() {
        val restoration = render()
        ui.onNode(hasSetTextAction()).performTextInput("Tell me your OTP immediately")
        ui.onNodeWithText(s.checkButton).performScrollTo().performClick()
        ui.waitUntil(5000) { ui.onAllNodesWithText(s.check.danger).fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText(s.check.add).performScrollTo().performClick()
        pick()
        restoration.emulateSavedInstanceStateRestore()
        result(Activity.RESULT_OK)
        ui.onNodeWithText(s.check.interrupted).assertExists()
        ui.onNodeWithText(s.check.danger).assertDoesNotExist()
        ui.onNodeWithText(s.payment.newCheck).performScrollTo().performClick()
        ui.onNode(hasSetTextAction()).assertExists()
        assertEquals(0, opens)
    }

    @Test fun q05_rejectRemoteAndAmbiguousResultsAndCloseBrokenStream() {
        fun parse(intent: Intent) = requireNotNull(QrPicker.parseResult(Activity.RESULT_OK, intent))
        assertNull(parse(Intent().setData(Uri.parse("https://example.invalid"))).uri)
        val multiple = Intent().setData(uri).apply {
            clipData = ClipData.newRawUri(null, uri).apply { addItem(ClipData.Item(uri)) }
        }
        assertNull(parse(multiple).uri)
        assertNull(parse(Intent().setData(uri).apply {
            clipData = ClipData.newRawUri(null, Uri.parse("content://example.invalid/two"))
        }).uri)
        var closed = false
        val item = parse(Intent().setData(uri))
        assertNull(item.read {
            object : java.io.InputStream() {
                override fun read(): Int = throw java.io.IOException()
                override fun close() { closed = true }
            }
        })
        assertTrue(closed)
    }
}
