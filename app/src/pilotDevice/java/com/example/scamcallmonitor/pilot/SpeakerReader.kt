package com.example.scamcallmonitor.pilot

import android.Manifest
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.SystemClock
import androidx.annotation.RequiresPermission
import com.example.scamcallmonitor.detection.check.*
import kotlinx.coroutines.*

/** A single acoustic input has no speaker identity. Never certify it as remote audio or end a call. */
internal class SpeakerReader : AutoCloseable {
    private val windows = SpeechWindows()
    private val decoder = WindowDecoder()
    private val evidence = ArrayDeque<Pair<Long, Evidence>>()
    private var end = 0L
    var phrases = 0
        private set
    var withdrawn = false
        private set
    var alert: Warning? = null
        private set

    fun prepare() = decoder.prepare()
    fun append(samples: ShortArray) {
        check(!withdrawn && decoder.current)
        end += samples.size
        val window = windows.append(samples, end, decoder::preview) ?: return
        val speech = try {
            windows.accept(window, decoder.decode(window.pcm, Spoken.EN))
        } finally { window.pcm.fill(0) }
        if (speech != null) accept(speech)
    }

    internal fun accept(speech: Speech) {
        check(!withdrawn && speech.final)
        if (withdrawsConsent(speech.text)) {
            withdrawn = true
            evidence.clear()
            alert = null
            return
        }
        check(speech.text.isNotBlank() && speech.text.length <= 4096)
        val now = speech.end / 16
        val item = EvidenceReader.message(speech.text, speech.end.toString(), Source.LIVE, now)
        check(item.limitation == null && item.facts.isNotEmpty())
        while (evidence.isNotEmpty() && now - evidence.first().first >= 60_000) evidence.removeFirst()
        check(evidence.size < 120)
        // Retain only bounded non-text indicators. Never keep a payment target or transcript.
        evidence.addLast(now to Evidence(item.id, Source.LIVE, item.facts.filter { it.confirmed }))
        phrases++
        val items = evidence.map { it.second }
        val result = Detector.evaluate(items)
        if (result.level < Level.CAUTION || result.level < (alert?.level ?: Level.CAUTION)) return
        val facts = items.flatMap { it.facts }.filter { it.id in result.factIds }
        alert = Warning(result.level, result.reason, facts.filter { it.stage == Stage.DEMAND }.map { it.kind }.toSet(),
            facts.any { it.kind == Kind.BYPASS_WARNING })
    }

    override fun close() {
        windows.reset()
        evidence.clear()
        decoder.close()
    }
}

internal enum class Listening { READY, LOADING, ACTIVE, STOPPED, PACK, FAILED }

/** One foreground session. Stop the recorder synchronously on pause, even during a native decode. */
internal class SpeakerSession(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private var recorder: AudioRecord? = null
    @Volatile private var stopped = false

    @Synchronized fun stop() {
        stopped = true
        recorder?.let { runCatching { it.stop() } }
    }

    @Synchronized private fun start(input: AudioRecord) {
        check(!stopped && audio.mode == AudioManager.MODE_NORMAL)
        input.startRecording()
        recorder = input
        check(input.recordingState == AudioRecord.RECORDSTATE_RECORDING)
    }

    @RequiresPermission(Manifest.permission.RECORD_AUDIO)
    suspend fun listen(update: (Boolean, Int, Warning?) -> Unit): Listening = withContext(Dispatchers.IO) {
        SpeakerReader().use { reader ->
            try { runInterruptible { reader.prepare() } }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { return@withContext Listening.PACK }
            ensureActive()
            val block = ShortArray(1600)
            val minimum = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
            check(minimum > 0)
            val input = AudioRecord(MediaRecorder.AudioSource.MIC, 16000, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(96_000, minimum))
            try {
                start(input)
                val started = SystemClock.elapsedRealtime()
                var received = 0L
                var sound = 0L
                while (isActive && !stopped && received < 900_000) {
                    check(audio.mode == AudioManager.MODE_NORMAL)
                    check(input.activeRecordingConfiguration?.isClientSilenced != true)
                    var offset = 0
                    while (offset < block.size) {
                        ensureActive()
                        val count = input.read(block, offset, block.size - offset)
                        check(count > 0)
                        offset += count
                    }
                    received += 100
                    if (block.voiced()) sound = received
                    runInterruptible { reader.append(block) }
                    block.fill(0)
                    if (reader.withdrawn || stopped) break
                    check(SystemClock.elapsedRealtime() - started - received < 2000)
                    withContext(Dispatchers.Main.immediate) {
                        if (!stopped) update(sound > 0 && received - sound < 900, reader.phrases, reader.alert)
                    }
                }
                Listening.STOPPED
            } finally {
                stop()
                block.fill(0)
                synchronized(this@SpeakerSession) { recorder = null }
                input.release()
            }
        }
    }
}
