package com.example.scamcallmonitor

import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.media.AudioFile
import com.example.scamcallmonitor.pilot.*
import com.example.scamcallmonitor.detection.check.Level
import com.example.scamcallmonitor.ui.check
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class PeerDeviceTest {
    private val mode get() = InstrumentationRegistry.getArguments().getString("paired")
    private fun AccessibilityNodeInfo.shows(label: String): Boolean {
        if (isVisibleToUser && text?.contains(label) == true) return true
        return (0 until childCount).any { getChild(it)?.shows(label) == true }
    }

    @Test fun syntheticCallDetectsOnlyAfterCalibration() {
        if (mode != "consent") return
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val near = assets.open("near.wav").use(AudioFile::read)
        runBlocking(Dispatchers.Main) {
            var calibrated = false
            var stopped: Loss? = null
            var result: Warning? = null
            val stream = CallAudio(this, true, {}, { calibrated = true }, { stopped = it }) { alert, _, _ ->
                result = alert
            }
            suspend fun play(name: String) {
                val remote = assets.open(name).use(AudioFile::read)
                try {
                    for (first in 0 until remote.count step 1600) {
                        val local = ByteBuffer.allocate(3200).order(ByteOrder.LITTLE_ENDIAN)
                        val other = ByteBuffer.allocate(3200).order(ByteOrder.LITTLE_ENDIAN)
                        repeat(1600) { i ->
                            local.putShort(near.data[(first + i) % near.count])
                            other.putShort(remote.data[first + i])
                        }
                        stream.samples(true, local.apply { rewind() }, 16, 16000, 1, 1600)
                        stream.samples(false, other.apply { rewind() }, 16, 16000, 1, 1600)
                        delay(100)
                        stream.tick()
                        assertNull(stopped)
                    }
                } finally { remote.data.fill(0) }
            }
            try {
                play("far.wav")
                withTimeout(2100) { while (!calibrated && stopped == null) delay(20) }
                assertNull(stopped)
                assertNull(result)
                stream.verify()
                play("demand.wav")
                withTimeout(2100) { while (result == null && stopped == null) delay(20) }
                assertNull(stopped)
                assertEquals(Level.DANGER, result?.level)
                stream.dismiss()
                assertNull(result)
            } finally {
                stream.close()
                near.data.fill(0)
            }
        }
    }

    @Test fun syntheticRemotePhrasesWithTiny() {
        if (mode != "consent") return
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        for ((name, phrase) in listOf("near.wav" to FIRST_PHRASE, "far.wav" to SECOND_PHRASE)) {
            val audio = assets.open(name).use(AudioFile::read)
            val samples = audio.data.copyOf(audio.count)
            try {
                assertEquals(phrase.lowercase().trimEnd('.'),
                    recognizeUtterance(samples).lowercase().trim().trimEnd('.', '?', '!'))
            } finally {
                samples.fill(0)
                audio.data.fill(0)
            }
        }
    }

    @Test fun pcmDownmixAndVoiceBoundaries() {
        for (rate in listOf(8000, 16000, 32000, 44100, 48000)) {
            val buffer = ChannelBuffer()
            var blocks = 0
            val full = rate / 10
            for (frames in listOf(37, full - 37)) {
                val data = ByteBuffer.allocate(frames * 2).order(ByteOrder.LITTLE_ENDIAN)
                repeat(frames) { data.putShort(-540) }
                data.rewind()
                buffer.append(data, 16, rate, 1, frames) { pcm ->
                    blocks++
                    assertEquals(1600, pcm.size)
                    assertTrue(pcm.all { it.toInt() == -540 })
                }
            }
            assertEquals(1, blocks)
        }
        val source = ChannelBuffer()
        val speech = SpeechWindows()
        var frames = 0
        var result: ShortArray? = null
        for (i in 1..70) {
            val input = ByteBuffer.allocate(1920).order(ByteOrder.LITTLE_ENDIAN)
            if (i <= 30) repeat(480) { input.putShort(500).putShort(1500) }
            input.rewind()
            source.append(input, 16, 48000, 2, 480) {
                frames++
                assertEquals(1600, it.size)
                assertTrue(it.all { sample -> sample.toInt() == if (i <= 30) 1000 else 0 })
                result = speech.append(it, frames * 1600L, true)?.pcm
            }
        }
        assertEquals(7, frames)
        assertEquals(11200, result?.size)
        assertThrows(IllegalArgumentException::class.java) {
            source.append(ByteBuffer.allocate(2), 16, 48000, 1, 480) { fail() }
        }
    }

    @Test fun invitationFormatIsRestricted() {
        for (bad in listOf("", "A", "C" + "1".repeat(32), "A" + "a".repeat(31), "Ahttps://example.invalid"))
            assertFalse(Invitation.valid(bad))
    }

    @Test fun pairedEmulators() {
        if (mode == null) return
        check(Build.HARDWARE in listOf("ranchu", "goldfish"))
        val file = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir.resolve("test-invite")
        val code = try { file.readText() } finally { file.delete() }
        val invite = Invitation(code)
        val voice = TestVoice(InstrumentationRegistry.getInstrumentation().targetContext.assets)
        VoicePeer.emulatorInput = voice
        fun await(label: String, ready: (PeerView) -> Boolean) {
            val deadline = SystemClock.elapsedRealtime() + 35000
            while (true) {
                val state = PeerService.view.value
                if (ready(state)) return
                if (state.link in listOf(Link.FAILED, Link.ENDED) || (state.stopped != null && label != "end") ||
                        SystemClock.elapsedRealtime() > deadline)
                    fail("Failed at $label, phase ${state.link}, stop ${state.stopped}")
                Thread.sleep(20)
            }
        }
        ActivityScenario.launch(PeerActivity::class.java).use { activity ->
            activity.onActivity { PeerService.join(it, invite) }
            try {
                await("active") { it.link == Link.TALKING && it.route != null }
                assertFalse(PeerService.view.value.calibrated)
                if (mode != "yes" && mode != "decline") {
                    if (!invite.host) {
                        await("first vote") { it.peerConsent }
                        val waiting = PeerService.view.value
                        assertFalse(waiting.localConsent)
                        assertFalse(waiting.receivingAudio)
                        assertFalse(waiting.calibrated)
                        assertNull(waiting.warning)
                    }
                    val chosen = when (mode) {
                        "mismatch" -> if (invite.host) Spoken.EN else Spoken.HI
                        "hindi" -> Spoken.HI
                        "marathi" -> Spoken.MR
                        "hinglish" -> Spoken.MIXED
                        else -> Spoken.EN
                    }
                    activity.onActivity { PeerService.current!!.agree(chosen) }
                    if (mode != "mismatch") {
                        await("both votes") { it.localLanguage == chosen && it.peerLanguage == chosen }
                        await("paired audio") { it.receivingAudio }
                    }
                    assertFalse(PeerService.view.value.calibrated)
                }
                if (mode == "death") {
                    if (invite.host) {
                        Thread.sleep(500)
                        check(PeerService.view.value.receivingAudio)
                        file.resolveSibling("test-death").writeText("ready")
                        android.os.Process.killProcess(android.os.Process.myPid())
                        fail("Expected the test process to exit")
                    }
                    await("transport loss") { it.stopped == Loss.GAP || it.link != Link.TALKING }
                    val after = PeerService.view.value
                    assertFalse(after.receivingAudio || after.peerConsent || after.localConsent)
                    assertNull(after.warning)
                    await("end") { it.link == Link.FAILED || it.link == Link.ENDED }
                    return@use
                }
                if (mode == "transfer" || mode == "advice") {
                    Thread.sleep(850)
                    val until = SystemClock.elapsedRealtime() + 14000
                    var repeatAt = 0L
                    while (SystemClock.elapsedRealtime() < until) {
                        val status = PeerService.view.value
                        if (status.calibrated || status.stopped != null || status.link != Link.TALKING) break
                        if ((invite.host || status.heardOther) && !status.heardMe && SystemClock.elapsedRealtime() >= repeatAt) {
                            voice.say(if (invite.host) "near.wav" else "far.wav")
                            repeatAt = SystemClock.elapsedRealtime() + 3700
                        }
                        Thread.sleep(50)
                    }
                    await("both calibration phrases") { it.calibrated }
                    Thread.sleep(400)
                    voice.say(when {
                        invite.host -> "near.wav"
                        mode == "transfer" -> "demand.wav"
                        else -> "advice.wav"
                    })
                    if (invite.host) {
                        if (mode == "transfer") {
                            val started = SystemClock.elapsedRealtime()
                            val levels = mutableListOf<Level>()
                            await("remote transfer") {
                                if (it.warnings > levels.size) {
                                    assertEquals(levels.size + 1, it.warnings)
                                    levels += requireNotNull(it.warning).level
                                }
                                it.warning?.level == Level.DANGER
                            }
                            // The two sentences can finalize together or separately.
                            assertTrue(levels == listOf(Level.DANGER) || levels == listOf(Level.CAUTION, Level.DANGER))
                            assertTrue(PeerService.view.value.warning!!.bypassWarning)
                            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
                            val strings = com.example.scamcallmonitor.ui.AppLanguageState.strings(
                                InstrumentationRegistry.getInstrumentation().targetContext)
                            await("visible warning") {
                                val root = automation.rootInActiveWindow
                                root != null && root.shows(strings.check.danger) && root.shows(PilotStrings(strings).keep)
                            }
                            val observed = SystemClock.elapsedRealtime()
                            var lastVoice = 0L
                            activity.onActivity { lastVoice = PeerService.current!!.lastVoiceMs }
                            assertTrue(lastVoice > started)
                            val elapsed = observed - lastVoice
                            android.util.Log.i("FixtureTiming", "syntheticVisibleMs=$elapsed")
                            assertTrue(elapsed in 0..5000)
                            activity.onActivity { PeerService.current!!.keep() }
                        } else {
                            Thread.sleep(6600)
                            activity.onActivity { assertTrue(PeerService.current!!.processedSpeech) }
                            assertEquals(0, PeerService.view.value.warnings)
                        }
                        assertNull(PeerService.view.value.warning)
                    }
                }
                if (invite.host) {
                    Thread.sleep(300)
                    when (mode) {
                        "mismatch" -> Unit
                        "background" -> activity.onActivity { it.moveTaskToBack(true) }
                        "hold" -> activity.onActivity {
                            val call = PeerService.current!!
                            call.pauseMedia()
                            assertEquals(Link.HELD, PeerService.view.value.link)
                            call.resumeMedia()
                        }
                        "mute" -> activity.onActivity { PeerService.current!!.mute() }
                        "route" -> activity.onActivity {
                            val state = PeerService.view.value
                            val current = requireNotNull(state.route)
                            val target = state.endpoints.firstOrNull { it.identifier != current.identifier }
                            if (target != null) PeerService.current!!.select(target)
                            else {
                                // Some emulator images expose only a speaker. Exercise a
                                // replacement of the same type with a new Telecom identity.
                                PeerService.current!!.endpointChanged(androidx.core.telecom.CallEndpointCompat(
                                    "Synthetic", current.type, android.os.ParcelUuid(java.util.UUID.randomUUID())))
                            }
                        }
                        else -> activity.onActivity {
                            PeerService.current!!.stopAnalysis(if (mode == "decline") Loss.DECLINED else Loss.WITHDRAWN)
                        }
                    }
                }
                val loss = when {
                    mode == "mismatch" -> Loss.LANGUAGE
                    mode == "decline" -> Loss.DECLINED
                    !invite.host -> Loss.WITHDRAWN
                    mode == "background" -> Loss.ALERTS
                    mode == "mute" -> Loss.ONE_SIDE
                    mode == "hold" -> Loss.INELIGIBLE
                    mode == "route" -> Loss.ROUTE
                    else -> Loss.WITHDRAWN
                }
                await("peer stop") { it.stopped == loss }
                assertEquals(Link.TALKING, PeerService.view.value.link)
                assertFalse(PeerService.view.value.localConsent)
                assertFalse(PeerService.view.value.peerConsent)
                assertFalse(PeerService.view.value.receivingAudio)
                activity.onActivity { assertFalse(PeerService.current!!.processedSpeech) }
                assertNull(PeerService.view.value.warning)
                if (!invite.host) {
                    Thread.sleep(1000)
                    activity.onActivity { requireNotNull(PeerService.current).end() }
                }
                await("end") { it.link == Link.ENDED }
            } finally {
                VoicePeer.emulatorInput = null
                voice.clear()
                InstrumentationRegistry.getInstrumentation().runOnMainSync { PeerService.current?.end() }
            }
        }
    }
}

class PeerRestartTest {
    @Test fun newProcessHasNoCallAndNoVotes() {
        val file = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir.resolve("test-death")
        org.junit.Assume.assumeTrue(file.exists())
        assertEquals("ready", file.readText())
        file.delete()
        assertNull(PeerService.current)
        assertEquals(PeerView(), PeerService.view.value)
        ActivityScenario.launch(PeerActivity::class.java).use {
            it.onActivity { assertEquals(PeerView(), PeerService.view.value) }
        }
    }
}
