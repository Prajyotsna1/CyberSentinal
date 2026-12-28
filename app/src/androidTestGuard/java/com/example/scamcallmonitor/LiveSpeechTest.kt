package com.example.scamcallmonitor

import android.os.*
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.detection.check.Level
import com.example.scamcallmonitor.media.*
import com.example.scamcallmonitor.pilot.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.nio.file.Files

/** Explicit opt-in. Only synthetic bundled inputs, aggregate timings, no call or transcript logs. */
class LiveSpeechTest {
    private val test = InstrumentationRegistry.getInstrumentation()
    private val app = test.targetContext
    private val pack get() = ScamCallApplication.instance.speech
    private val power get() = app.getSystemService(PowerManager::class.java)
    private val battery get() = app.getSystemService(BatteryManager::class.java)
    private val args get() = InstrumentationRegistry.getArguments()

    private fun clip(name: String): ShortArray {
        val audio = test.context.assets.open("audio/$name-16.wav").use(AudioFile::read)
        return try { audio.data.copyOf(audio.count) } finally { audio.data.fill(0) }
    }

    private fun report(line: String) {
        test.sendStatus(0, Bundle().apply { putString("stream", "\n$line\n") })
    }

    @Test fun benchmark() {
        val repeats = args.getString("liveBenchmark")?.toIntOrNull() ?: return
        require(repeats in 2..200)
        val mode = args.getString("speechPath", "paired")
        require(mode in listOf("file", "call", "paired"))
        val clips = listOf(clip("en"), clip("control"))
        val cached = WindowDecoder()
        val reference = mutableMapOf<Int, SpeechDraft>()
        val elapsed = SystemClock::elapsedRealtime
        val rows = mutableListOf<String>()
        fun measure(label: String, n: Int, run: () -> Unit) {
            val charge = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
            val before = android.os.Process.getElapsedCpuTime()
            val start = elapsed()
            run()
            val duration = elapsed() - start
            val cpu = android.os.Process.getElapsedCpuTime() - before
            rows += "speech,$label,$n,$duration,$cpu,${Debug.getPss()},${power.currentThermalStatus},$charge,${battery.isCharging}"
        }
        try {
            val model = app.noBackupFilesDir.resolve("speech/model")
            if (mode == "paired") {
                measure("verify", 0) { check(pack.current() == SpeechModel.Tiny) }
                measure("load", 0) { FileSpeech.Model(model, SpeechModel.Tiny).close() }
            }
            measure("start", 0) {}
            if (mode != "file") measure("prepare", 0) { cached.prepare() }
            repeat(repeats) { i ->
                val k = i % clips.size
                // Balance execution order separately for each clip.
                val paths = listOf("file", "call").filter { mode == "paired" || mode == it }
                for (path in if (i % 4 in 1..2) paths.reversed() else paths) {
                    lateinit var draft: SpeechDraft
                    measure(path, i) {
                        draft = if (path == "file") decodeWindow(clips[k], Spoken.EN)
                            else cached.decode(clips[k], Spoken.EN)
                    }
                    assertTrue(draft.spans.all { it.text.none(Char::isDigit) })
                    assertTrue(reference.getOrPut(k) { draft } == draft)
                }
            }
            measure("finish", 0) {}
            if (mode != "paired") return
            for (seconds in listOf(8, 12, 20)) {
                val samples = ShortArray(16_000 * seconds) { i ->
                    val pair = clips[0].size + clips[1].size
                    val offset = i % pair
                    if (offset < clips[0].size) clips[0][offset] else clips[1][offset - clips[0].size]
                }
                try {
                    lateinit var result: SpeechDraft
                    measure("long", seconds) {
                        result = cached.decode(samples, Spoken.EN)
                    }
                    assertEquals(seconds * 100, result.duration)
                    assertTrue(result.spans.all { it.text.none(Char::isDigit) })
                    // A fast return with missing speech is a failure. Keep the independent
                    // file read outside the live timing and never print either draft.
                    assertTrue(result == decodeWindow(samples, Spoken.EN))
                } finally { samples.fill(0) }
            }
        } finally {
            measure("release", 0) { cached.close() }
            clips.forEach { it.fill(0) }
            report("speech,path,index,wallMs,cpuMs,pssKiB,thermal,chargeUAh,charging")
            rows.forEach(::report)
        }
    }

    /** Feed the production queue, timing out on its real clock. No phone or control handle. */
    @Test fun realtimeQueue() {
        assumeTrue(args.getString("liveQueue") == "yes")
        runBlocking {
            for (fixture in listOf("en", "control")) {
                val pcm = clip(fixture)
                val windows = SpeechWindows()
                val now = SystemClock::elapsedRealtime
                val done = CompletableDeferred<Long>()
                var finalAt = 0L
                var warning: Level? = null
                var highWater = 0
                val stream = PilotStream(this, now, { done.completeExceptionally(AssertionError(it.name)) },
                    onFinal = { speech, _, captured -> if (speech.endpoint) finalAt = captured }
                ) { alert, _, queued ->
                    highWater = maxOf(highWater, queued)
                    if (alert != null) warning = alert.level
                    if (finalAt > 0 && queued == 0) done.complete(now() - finalAt)
                }
                WindowDecoder().use { reader ->
                    try {
                        reader.prepare()
                        val began = now()
                        // 100 ms remote blocks plus enough trailing silence to finish the turn.
                        repeat((pcm.size + 1599) / 1600 + 5) { i ->
                            delay(began + 100L * (i + 1) - now())
                            val start = 1600 * i
                            val block = ShortArray(1600)
                            if (start < pcm.size) pcm.copyInto(block, 0, start, minOf(start + 1600, pcm.size))
                            stream.offer(AudioPair(start.toLong(), ShortArray(1600), block) { samples ->
                                val window = windows.append(samples, start + 1600L, reader::preview)
                                    ?: return@AudioPair null
                                try {
                                    val draft = runInterruptible { reader.decode(window.pcm, Spoken.EN) }
                                    windows.accept(window, draft)
                                } finally { window.pcm.fill(0) }
                            })
                        }
                        val ms = withTimeout(2500) { done.await() }
                        assertTrue(ms in 0 until 2000L)
                        if (fixture == "en") assertEquals(Level.DANGER, warning) else assertNull(warning)
                        report("queue,$fixture,$ms,$highWater")
                    } finally {
                        stream.close()
                        windows.reset()
                        pcm.fill(0)
                    }
                }
            }
        }
    }

    @Test fun loadOnceInvalidationAndCancellation() {
        assumeTrue(args.getString("liveLifecycle") == "yes")
        val temp = Files.createTempDirectory(app.cacheDir.toPath(), "call-reader").toFile()
        val fixture = app.noBackupFilesDir.resolve("speech/model")
        val copy = temp.resolve("model")
        val local = SpeechPack(temp, app.assets) { _, _ -> false }
        val pcm = clip("en")
        try {
            fixture.copyTo(copy)
            WindowDecoder(local).use { session ->
                session.prepare()
                // Independent of the on-disk file after loading. A fresh reader must authenticate.
                assertTrue(copy.delete())
                assertTrue(session.decode(pcm, Spoken.EN) == session.decode(pcm, Spoken.EN))
                WindowDecoder(local).use { next ->
                    assertThrows(IllegalArgumentException::class.java) { next.prepare() }
                }
                assertTrue(local.remove(SpeechModel.Tiny))
                assertFalse(session.current)
                assertThrows(IllegalStateException::class.java) { session.decode(pcm, Spoken.EN) }
            }
            fixture.copyTo(copy)
            val session = WindowDecoder(local)
            session.prepare()
            try {
                runBlocking {
                    val started = CompletableDeferred<Unit>()
                    val job = launch(Dispatchers.Default) {
                        runInterruptible {
                            started.complete(Unit)
                            session.decode(pcm, Spoken.EN)
                        }
                        fail("Cancelled decode was published")
                    }
                    started.await()
                    delay(25)
                    job.cancel()
                    session.close()
                    job.join()
                    assertTrue(job.isCancelled)
                }
            } finally { session.close() }
            assertThrows(IllegalStateException::class.java) { session.decode(pcm, Spoken.EN) }
            WindowDecoder(local).use { assertTrue(it.decode(pcm, Spoken.EN).spans.isNotEmpty()) }
        } finally {
            pcm.fill(0)
            temp.deleteRecursively()
        }
    }
}
