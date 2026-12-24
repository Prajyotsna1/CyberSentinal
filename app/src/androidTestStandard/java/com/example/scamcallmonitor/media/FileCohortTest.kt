package com.example.scamcallmonitor.media

import android.os.Bundle
import android.os.SystemClock
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.detection.check.*
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import org.junit.Test

/** Blind, unedited measurement. No labels, filenames from outside the run directory or user packs. */
class FileCohortTest {
    @Test fun scoreStagedFiles() {
        val args = InstrumentationRegistry.getArguments()
        val run = args.getString("fileCohort") ?: return
        require(Regex("cohort-[0-9a-f]{32}").matches(run))
        val runner = InstrumentationRegistry.getInstrumentation()
        val app = runner.targetContext
        val root = File(app.cacheDir, run)
        val language = requireNotNull(args.getString("reader"))
        val files = requireNotNull(root.listFiles()).filter { it.name != "pack" }
        require(files.isNotEmpty() && files.all { Regex("[1-9][0-9]{0,5}").matches(it.name) && it.isFile })
        val staged = root.resolve("pack")
        val ocr = OcrPack(root.resolve("ocr"), ScreenshotReader::selfTest)
        val speech = SpeechPack(root.resolve("speech"), app.assets) { file, model ->
            FileSpeech.selfTest(file, model, app.assets)
        }
        val source = if (language == "ocr") Source.OCR else Source.RECORDING
        val version = if (source == Source.OCR) {
            check(staged.inputStream().use(ocr::install))
            EnglishPack.VERSION
        } else {
            val model = when (language) {
                "en" -> listOf(SpeechModel.Tiny, SpeechModel.Base).single { staged.length() == it.bytes }
                "hi", "hi-Latn" -> SpeechModel.Hindi
                "mr" -> SpeechModel.Marathi
                else -> error("Unknown language")
            }
            if (staged.exists()) check(staged.inputStream().use { speech.install(model, it) })
            check(speech.current(model) == model && speech.available(language))
            model.version
        }
        for (file in files.sortedBy { it.name.toInt() }) {
            val start = SystemClock.elapsedRealtime()
            val level = try {
                val draft = file.inputStream().use {
                    if (source == Source.OCR) ScreenshotReader.read(ocr, it) else speech.read(it, language)
                }
                val text = when (draft) {
                    is SpeechDraft -> draft.reviewedText()
                    is ScreenshotDraft -> draft.text
                    null -> null
                }
                val cues = text?.let { MediaText.confirmed(it, source) }
                val evidence = MediaText.evidence(Ticket("trial", 1, source, 0), cues,
                    audioGap = (draft as? SpeechDraft)?.incomplete == true)
                Detector.evaluate(listOf(evidence)).level
            } catch (cancelled: InterruptedIOException) {
                throw cancelled
            } catch (_: IOException) {
                Level.UNABLE
            } catch (_: IllegalArgumentException) {
                Level.UNABLE
            }
            val elapsed = SystemClock.elapsedRealtime() - start
            runner.sendStatus(0, Bundle().apply {
                putString("stream", "\n" + file.name + "," + version + "," + level + "," + elapsed + "\n")
            })
        }
    }
}
