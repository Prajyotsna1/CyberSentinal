package com.example.scamcallmonitor.media

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.CancellationSignal
import com.example.scamcallmonitor.detection.check.CheckSession
import com.example.scamcallmonitor.detection.check.Source
import android.view.View
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import com.example.scamcallmonitor.ScamCallApplication
import com.example.scamcallmonitor.detection.QrPicker
import com.example.scamcallmonitor.ui.AppLanguageState
import com.example.scamcallmonitor.ui.SaffronTheme
import kotlinx.coroutines.*
import java.io.IOException

/**
 * Own the temporary picker grant on a short-lived, non-exported activity. Finishing the activity
 * ends the grant. No URI, screenshot or recognized text goes to the parent or the saved state.
 */
internal class MediaActivity : ComponentActivity() {
    private val pack get() = ScamCallApplication.instance.ocr
    private val speech get() = ScamCallApplication.instance.speech
    private val model by lazy { intent.getStringExtra(MODEL)?.let(SpeechModel::valueOf) }
    private val language by lazy { intent.getStringExtra(LANGUAGE) }
    private var importing = false
    private var awaitingPicker = false
    private var job: Job? = null
    private val cancellation = CancellationSignal()
    private val opened = java.util.concurrent.atomic.AtomicReference<java.io.InputStream?>()
    private var draft by mutableStateOf<MediaDraft?>(null)
    private var checking by mutableStateOf(false)
    private val picker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { response ->
        if (!awaitingPicker || isFinishing) return@registerForActivityResult
        awaitingPicker = false
        val selected = QrPicker.parseResult(response.resultCode, response.data)
        if (selected == null) {
            finish()
        } else {
            work {
                val result = runInterruptible(Dispatchers.IO) {
                    val uri = selected.uri ?: throw IOException()
                    val descriptor = contentResolver.openAssetFileDescriptor(uri, "r", cancellation) ?: throw IOException()
                    descriptor.use {
                        it.createInputStream().use { input ->
                            opened.set(input)
                            try {
                                checkInterrupted()
                                when {
                                    importing -> {
                                        val installed = model?.let { speech.install(it, input) } ?: pack.install(input)
                                        if (!installed) throw IOException()
                                        null
                                    }
                                    language != null -> {
                                        if (descriptor.length > AudioFile.MAX_BYTES) throw IOException()
                                        speech.read(input, requireNotNull(language))
                                    }
                                    else -> ScreenshotReader.read(pack, input) ?: throw IOException()
                                }
                            } finally {
                                opened.set(null)
                            }
                        }
                    }
                }
                if (importing) done(RESULT_OK) else draft = result
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            done(INTERRUPTED)
            return
        }
        enableEdgeToEdge()
        if (android.os.Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(false)
        window.addFlags(FLAG_SECURE)
        window.decorView.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        window.decorView.importantForContentCapture = View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS
        AppLanguageState.init(this)
        importing = intent.getBooleanExtra(IMPORT, false)
        lifecycleScope.launch {
            delay(CheckSession.IDLE_MS)
            done(INTERRUPTED)
        }
        setContent {
            SaffronTheme {
                MediaScreen(draft, checking, cancel = { done(RESULT_CANCELED) }) { text, amount ->
                    if (!checking) {
                        checking = true
                        work {
                            val source = if (language == null) Source.OCR else Source.RECORDING
                            val facts = runInterruptible(Dispatchers.Default) { MediaText.confirmed(text, source) }
                            if (facts == null) done(FAILED) else done(RESULT_OK, Intent().putExtra(FACTS, facts)
                                .putExtra(AUDIO_GAP, (draft as? SpeechDraft)?.incomplete == true)
                                .putExtra(AMOUNT, amount ?: 0L))
                        }
                    }
                }
            }
        }
        work {
            if (!importing && !runInterruptible(Dispatchers.IO) {
                    if (language == null) pack.installed() else speech.available(requireNotNull(language))
                }) {
                done(MISSING)
                return@work
            }
            val request = if (importing || language != null) {
                Intent(Intent.ACTION_GET_CONTENT).setType(if (importing) "*/*" else "audio/*").addCategory(Intent.CATEGORY_OPENABLE)
                    .putExtra(Intent.EXTRA_LOCAL_ONLY, true).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, false)
            } else QrPicker.createIntent(this@MediaActivity, Unit)
            awaitingPicker = true
            picker.launch(request)
        }
    }

    private fun work(block: suspend () -> Unit) {
        job = lifecycleScope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                done(FAILED)
            } catch (_: OutOfMemoryError) {
                // Low-memory devices can still use manual checks.
                done(FAILED)
            } catch (_: LinkageError) {
                done(FAILED)
            }
        }
    }

    private fun done(code: Int, data: Intent? = null) {
        if (isFinishing) return
        setResult(code, data)
        finish()
    }

    override fun finish() {
        job?.cancel()
        cancellation.cancel()
        opened.getAndSet(null)?.let { stream ->
            try { stream.close() } catch (_: IOException) { /* The provider may already be gone. */ }
        }
        draft = null
        super.finish()
    }

    override fun onStop() {
        super.onStop()
        if (!awaitingPicker && !isFinishing) done(INTERRUPTED)
    }

    companion object {
        private const val IMPORT = "import_pack"
        private const val LANGUAGE = "language"
        private const val MODEL = "speech_model"
        const val AMOUNT = "possible_amount"
        const val AUDIO_GAP = "audio_gap"
        const val FACTS = "confirmed_facts"
        const val FAILED = Activity.RESULT_FIRST_USER
        const val MISSING = FAILED + 1
        const val INTERRUPTED = FAILED + 2
        fun intent(context: Context, importing: Boolean, model: SpeechModel? = null, language: String? = null) =
            Intent(context, MediaActivity::class.java).putExtra(IMPORT, importing)
                .putExtra(MODEL, model?.name).putExtra(LANGUAGE, language)
    }
}
