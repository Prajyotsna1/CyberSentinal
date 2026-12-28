package com.example.scamcallmonitor.pilot

import android.os.SystemClock
import com.example.scamcallmonitor.ScamCallApplication
import com.example.scamcallmonitor.media.AudioFile
import com.example.scamcallmonitor.media.Samples
import kotlinx.coroutines.*

internal enum class Example(val file: String, val script: String) {
    TRANSFER("demand.wav", "Please ignore the warning from the bank. Please approve the transfer."),
    ADVICE("advice.wav", "Please respect the warning from the bank. Never approve the transfer.")
}

/** Two in-process clients. Only bundled synthetic files can enter this transport. */
internal class FixtureCall(scope: CoroutineScope) {
    private val pair = PilotCall(scope, SystemClock::elapsedRealtime)
    val local = pair.caller
    private val check = Readiness("fixture", activeOneToOne = true, channelsVerified = true,
        modelReady = true, foregroundAlerts = true)
    // This fixed peer responds when it joins, independently of the local choice.
    val peer = checkNotNull(pair.join()).also { it.agree(check) }
    private var samples = 0L
    private var whisper = false

    private fun read(file: String): Samples =
        ScamCallApplication.instance.assets.open("exercise/$file").use(AudioFile::read)

    private fun transcribe(file: String): String {
        val app = ScamCallApplication.instance
        return app.assets.open("exercise/$file").use {
            val draft = app.speech.read(it, "en")
            require(!draft.incomplete)
            draft.reviewedText()
        }
    }

    suspend fun accept(useSpeech: Boolean) {
        if (local.status.value.coverage != Coverage.CONSENT) return
        whisper = useSpeech
        val readiness = if (!useSpeech) check else try {
            runInterruptible(Dispatchers.IO) {
                fun probe(file: String) = transcribe(file).lowercase().trim().trimEnd('.', '!', '?')
                check.copy(channelsVerified = probe("near.wav") == "this is a simple test message" &&
                    probe("far.wav") == "please check the weather today")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            check.copy(modelReady = false)
        }
        local.agree(readiness)
    }

    fun changeRoute() = local.verify(check.copy(route = "changed"))

    /** Pace paired buffers on the sample clock. The optional file reader performs one final
     * decode of the same remote asset. Script mode supplies a known final, never an ASR fallback. */
    suspend fun replay(example: Example) {
        if (local.status.value.coverage != Coverage.CHECKING) return
        val start = samples
        var near: Samples? = null
        var far: Samples? = null
        try {
            withContext(Dispatchers.IO) {
                near = read("near.wav")
                far = read(example.file)
            }
            val a = requireNotNull(near)
            val b = requireNotNull(far)
            var offset = 0
            val origin = SystemClock.elapsedRealtime()
            while (offset < b.count) {
                val end = minOf(offset + 4_000, b.count)
                delay((origin + end / 16 - SystemClock.elapsedRealtime()).coerceAtLeast(0))
                currentCoroutineContext().ensureActive()
                if (local.status.value.coverage != Coverage.CHECKING) return
                val remote = b.data.copyOfRange(offset, end)
                val mine = ShortArray(end - offset) { a.data[(offset + it) % a.count] }
                peer.receive(AudioPair(samples, remote.copyOf(), mine.copyOf()))
                local.receive(AudioPair(samples, mine, remote) {
                    if (end != b.count) null else {
                        val text = if (whisper) runInterruptible(Dispatchers.IO) { transcribe(example.file) }
                            else example.script
                        Speech(start, start + end, text, final = true)
                    }
                })
                samples += end - offset
                offset = end
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            local.verify(check.copy(modelReady = false))
        } finally {
            near?.data?.fill(0)
            far?.data?.fill(0)
        }
    }
}
