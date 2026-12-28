package dev.cybersentinel.transcript

import android.content.Context
import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.media.*
import com.example.scamcallmonitor.pilot.SpeechWindows
import com.example.scamcallmonitor.pilot.withdrawsConsent
import java.io.File
import java.security.MessageDigest
import java.security.DigestInputStream
import java.util.concurrent.ArrayBlockingQueue
import kotlin.concurrent.thread

/** No audio files. Only finalized, masked English speech reaches the detector and storage. */
internal class LocalSpeech(private val screen: TestScreen) {
    private val frames = ArrayBlockingQueue<ShortArray>(24)
    @Volatile private var closed = false
    private val worker = thread(name = "local English test") {
        try {
            FileSpeech.Model(prepare(screen.applicationContext), SpeechModel.Tiny).use { model ->
                if (closed) return@thread
                screen.runOnUiThread { if (!closed) screen.modelReady() }
                val windows = SpeechWindows()
                val items = mutableListOf<Evidence>()
                var end = 0L
                try {
                    while (!closed) {
                        val pcm = frames.take()
                        end += pcm.size
                        val w = try { windows.append(pcm, end, true) } finally { pcm.fill(0) } ?: continue
                        try {
                            val draft = FileSpeech.english(model, w.pcm)
                            if (closed) break
                            if (!w.endpoint) {
                                val words = draft.spans.joinToString(" ") { it.text }
                                publish("preview", words.take(350) + "…")
                                continue
                            }
                            val speech = windows.accept(w, draft) ?: continue
                            if (withdrawsConsent(speech.text)) {
                                publish("stop", "Consent withdrawn")
                                break
                            }
                            items += EvidenceReader.message(speech.text, "line" + items.size, Source.LIVE, end / 16)
                            publish(Detector.evaluate(items).level.name, speech.text)
                        } catch (e: Exception) {
                            if (closed) break
                            if (w.endpoint) {
                                windows.reset()
                                publish("preview", "Couldn’t transcribe that phrase. Please repeat it.")
                            }
                        } finally { w.pcm.fill(0) }
                    }
                } finally { windows.reset() }
            }
        } catch (_: Exception) {
            if (!closed) publish("stop", "Speech check unavailable")
        } finally { while (true) (frames.poll() ?: break).fill(0) }
    }

    private fun publish(op: String, words: String) {
        screen.runOnUiThread { if (!closed) screen.display(op, words) }
    }
    fun offer(pcm: ShortArray) = !closed && frames.offer(pcm)
    fun close() {
        closed = true
        worker.interrupt()
        while (true) (frames.poll() ?: break).fill(0)
    }

    companion object {
        @Synchronized private fun prepare(ctx: Context): File {
            val model = File(ctx.noBackupFilesDir, "test-tiny.bin")
            val expected = SpeechModel.Tiny
            val digest = MessageDigest.getInstance("SHA-256")
            if (!model.exists()) {
                val staging = File(model.parentFile, "test-tiny.tmp")
                try {
                    ctx.assets.open("tiny.bin").use { source -> staging.outputStream().use { source.copyTo(it) } }
                    check(staging.renameTo(model))
                } finally { staging.delete() }
            }
            DigestInputStream(model.inputStream(), digest).use { stream ->
                val block = ByteArray(65536)
                while (stream.read(block) != -1) Unit
            }
            if (model.length() != expected.bytes || digest.digest().joinToString("") { "%02x".format(it) } != expected.sha) {
                model.delete()
                error("Unexpected speech model")
            }
            return model
        }
    }
}
