package dev.cybersentinel.transcript

import android.content.Context
import com.example.scamcallmonitor.detection.check.*
import com.example.scamcallmonitor.media.*
import com.example.scamcallmonitor.pilot.IncompleteSpeech
import com.example.scamcallmonitor.pilot.SpeechWindows
import com.example.scamcallmonitor.pilot.voiced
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
                var recovering = false
                var quiet = 0
                fun gap() {
                    windows.reset()
                    items.clear()
                    recovering = true
                    quiet = 0
                    publish("preview", "Missed a long or unclear phrase. Waiting for a pause…")
                }
                try {
                    while (!closed) {
                        val pcm = frames.take()
                        end += pcm.size
                        // Never score a cut-off sentence or the tail of a missed negation.
                        val w = try {
                            if (recovering) {
                                quiet = if (pcm.voiced()) 0 else quiet + 1
                                if (quiet >= 5) {
                                    recovering = false
                                    publish("preview", "Resumed after a gap. Please repeat the missed phrase.")
                                }
                                continue
                            }
                            windows.append(pcm, end, frames.size < 4)
                        } catch (_: IncompleteSpeech) {
                            gap()
                            continue
                        } finally { pcm.fill(0) } ?: continue
                        try {
                            val draft = FileSpeech.english(model, w.pcm)
                            if (closed) break
                            if (!w.endpoint) {
                                val words = draft.spans.joinToString(" ") { it.text }
                                if (withdrawsConsent(words)) {
                                    publish("stop", "Consent withdrawn")
                                    break
                                }
                                publish("preview", words.take(350) + "…")
                            }
                            val speech = windows.accept(w, draft) ?: continue
                            if (withdrawsConsent(speech.text)) {
                                publish("stop", "Consent withdrawn")
                                break
                            }
                            // Bound repeated evaluation on long calls. The strongest alert stays pinned.
                            if (items.size >= 120) items.removeAt(0)
                            items += EvidenceReader.message(speech.text, "line$end", Source.LIVE, end / 16)
                            publish(Detector.evaluate(items).level.name, speech.text)
                        } catch (e: Exception) {
                            if (closed) break
                            if (!w.endpoint && e is IncompleteSpeech) gap()
                            if (w.endpoint) {
                                items.clear()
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
