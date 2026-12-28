package com.example.scamcallmonitor

import android.os.Build
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.media.AudioFile
import com.example.scamcallmonitor.pilot.*
import com.example.scamcallmonitor.detection.check.Kind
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

    // Compose exposes the button action and its label on separate virtual nodes.
    private fun AccessibilityNodeInfo.clickLabel(label: String): Boolean {
        if (isVisibleToUser && isClickable && shows(label))
            return performAction(AccessibilityNodeInfo.ACTION_CLICK)
        return (0 until childCount).any { getChild(it)?.clickLabel(label) == true }
    }

    @Test fun syntheticCallDetectsOnlyAfterCalibration() {
        if (mode != "consent") return
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val near = assets.open("exercise/near.wav").use(AudioFile::read)
        runBlocking(Dispatchers.Main) {
            var matches = 0
            var retries = 0
            var stopped: Loss? = null
            var result: Warning? = null
            val stream = CallAudio(this, true, {}, { matches++ }, { stopped = it }, retry = { retries++ }) { alert, _, _ ->
                result = alert
            }
            suspend fun play(name: String) {
                val remote = assets.open("exercise/$name").use(AudioFile::read)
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
                stream.verify() // A premature peer acknowledgement cannot skip the local check.
                play("near.wav") // A local echo cannot verify the remote phrase.
                withTimeout(2100) { while (retries == 0 && stopped == null) delay(20) }
                assertNull(stopped)
                assertEquals(0, matches)
                assertFalse(stream.processedSpeech)
                assertNull(result)
                stream.verify()
                play("far.wav")
                withTimeout(2100) { while (matches == 0 && stopped == null) delay(20) }
                assertNull(stopped)
                assertEquals(1, matches)
                // Extra speech while waiting for the other vote is never evidence.
                play("demand.wav")
                assertFalse(stream.processedSpeech)
                assertNull(result)
                assertEquals(1, retries)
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
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val clips = listOf("near.wav" to FIRST_PHRASE, "near-repeat.wav" to FIRST_PHRASE,
            "far.wav" to SECOND_PHRASE)
        for ((name, phrase) in clips) {
            val context = if (name == "near-repeat.wav") instrumentation.context else instrumentation.targetContext
            val audio = context.assets.open(if (name == "near-repeat.wav") name else "exercise/$name").use(AudioFile::read)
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
        for (i in 1..80) {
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
        assertEquals(8, frames)
        assertEquals(12800, result?.size)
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
        val invite = when {
            code == "A-DIRECT" -> PhonePair()
            code.startsWith("CS1:") -> PhonePair(PhoneTicket.parse(code))
            else -> Invitation(code)
        }
        val export = file.resolveSibling("direct-out")
        val trial = mode?.startsWith("auto-") == true
        // Calibration order belongs to the protocol. Either participant can be the
        // first voter, receive the test case, choose Keep and withdraw consent.
        val firstVoter = invite.host != (InstrumentationRegistry.getArguments().getString("reverse") == "yes")
        val voice = TestVoice(InstrumentationRegistry.getInstrumentation().targetContext.assets)
        VoicePeer.emulatorInput = voice
        fun await(label: String, ready: (PeerView) -> Boolean) {
            val deadline = SystemClock.elapsedRealtime() + 35000
            while (true) {
                val state = PeerService.view.value
                if (ready(state)) return
                if (state.link in listOf(Link.FAILED, Link.ENDED) || (state.stopped != null && label != "end") ||
                        SystemClock.elapsedRealtime() > deadline)
                    fail("Failed at $label, phase ${state.link}, stop ${state.stopped}, " +
                        "route ${state.routeName}, mode ${state.trial}, stage ${state.auto.stage}, reason ${state.auto.reason}, warnings ${state.warnings}")
                Thread.sleep(20)
            }
        }
        fun activeCall(): PeerService {
            val state = PeerService.view.value
            return checkNotNull(PeerService.current) { "Call released in ${state.link}, stop ${state.stopped}" }
        }
        ActivityScenario.launch(PeerActivity::class.java).use { activity ->
            val joining = SystemClock.elapsedRealtime()
            activity.onActivity { PeerService.join(it, invite) }
            try {
                if (code == "A-DIRECT") {
                    await("invitation") { PeerService.invitationCode.value != null }
                    val value = checkNotNull(PeerService.invitationCode.value)
                    val bitmap = inviteBitmap(value)
                    val pixels = IntArray(bitmap.width * bitmap.height)
                    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                    val source = com.google.zxing.RGBLuminanceSource(bitmap.width, bitmap.height, pixels)
                    val result = com.google.zxing.qrcode.QRCodeReader().decode(
                        com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(source)))
                    check(result.text == value)
                    val temp = export.resolveSibling("direct-temp")
                    temp.writeText(result.text)
                    check(temp.renameTo(export))
                }
                await("active") { it.link == Link.TALKING && it.route != null }
                assertNull(PeerService.invitationCode.value)
                android.util.Log.i("FixtureTiming", "syntheticJoinMs=${SystemClock.elapsedRealtime() - joining}")
                assertFalse(PeerService.view.value.calibrated)
                if (mode != "yes" && mode != "decline") {
                    if (!firstVoter) {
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
                    activity.onActivity { activeCall().agree(chosen) }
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
                if (trial || mode in listOf("transfer", "advice", "consent", "retry")) {
                    val calibrating = SystemClock.elapsedRealtime()
                    // Pace the lead-in on captured audio. A wall-clock sleep
                    // can elapse before a busy emulator has sent the silence.
                    val leadIn = voice.capturedFrames() + 13600 // 850 ms at 16 kHz
                    await("audio lead-in") { voice.capturedFrames() >= leadIn }
                    if (mode == "retry" && invite.host) {
                        // Deliberately read the other side's phrase. The listener
                        // must request a retry before we read the correct one.
                        voice.say("far.wav")
                        await("repeat request") {
                            assertFalse(it.heardMe || it.calibrated)
                            assertNull(it.warning)
                            it.repeatPhrase
                        }
                    }
                    val until = SystemClock.elapsedRealtime() + 14000
                    var repeated = false
                    while (SystemClock.elapsedRealtime() < until) {
                        val status = PeerService.view.value
                        if (status.calibrated || status.stopped != null || status.link != Link.TALKING) break
                        val requested = status.repeatPhrase && !repeated
                        if ((invite.host || status.heardOther) && !status.heardMe && voice.canRepeat(requested)) {
                            if (requested) {
                                assertFalse(status.calibrated)
                                assertNull(status.warning)
                                repeated = true
                            }
                            voice.say(when {
                                !invite.host -> "far.wav"
                                repeated -> "near-repeat.wav"
                                else -> "near.wav"
                            })
                        }
                        Thread.sleep(50)
                    }
                    await("both calibration phrases") { it.calibrated }
                    android.util.Log.i("FixtureTiming", "syntheticCalibrationMs=${SystemClock.elapsedRealtime() - calibrating}")
                    val calibrated = PeerService.view.value
                    assertTrue(calibrated.heardMe && calibrated.heardOther)
                    assertFalse(calibrated.repeatPhrase)
                    assertTrue(calibrated.localConsent && calibrated.peerConsent)
                    assertNull(calibrated.warning)
                    assertEquals(0, calibrated.warnings)
                }
                if (trial) {
                    val shadow = mode == "auto-shadow"
                    assertEquals(if (shadow) TrialMode.SHADOW else TrialMode.DISCONNECT, PeerService.view.value.trial)
                    if (firstVoter) {
                        assertEquals("speaker", PeerService.view.value.routeName)
                        await("eligible trial") { it.canArm }
                        activity.onActivity {
                            val call = activeCall()
                            assertEquals(EndStage.OFF, PeerService.view.value.auto.stage)
                            call.guide()
                            call.enable()
                            call.arm()
                            assertEquals(EndStage.ARMED, PeerService.view.value.auto.stage)
                        }
                        if (mode == "auto-overlap") {
                            Thread.sleep(1900)
                            voice.say("near.wav")
                        }
                        if (mode == "auto-advice" || mode == "auto-overlap") {
                            // These checks require a real decode. A quiet or stalled test cannot pass.
                            Thread.sleep(9000)
                            activity.onActivity { assertTrue(activeCall().processedSpeech) }
                            val checked = PeerService.view.value
                            assertTrue(checked.auto.stage in listOf(EndStage.ARMED, EndStage.CANCELLED))
                            if (mode == "auto-advice") assertNull(checked.warning)
                            else {
                                assertEquals(Level.DANGER, checked.warning?.level)
                                assertEquals(DisarmReason.AUDIO, checked.auto.reason)
                            }
                        } else {
                            await("visible countdown") {
                                assertNotEquals("Trial stopped before display, reason ${it.auto.reason}, warnings ${it.warnings}",
                                    EndStage.CANCELLED, it.auto.stage)
                                it.auto.stage == EndStage.COUNTING
                            }
                            val start = SystemClock.elapsedRealtime()
                            val strings = com.example.scamcallmonitor.ui.AppLanguageState.strings(
                                InstrumentationRegistry.getInstrumentation().targetContext)
                            val ui = InstrumentationRegistry.getInstrumentation().uiAutomation
                            await("visible controls") {
                                val root = ui.rootInActiveWindow
                                root != null && root.shows(strings.check.danger) && root.shows(PilotStrings(strings).keep) &&
                                    root.shows(PilotStrings(strings).stop) && root.shows(PilotStrings(strings).warning)
                            }
                            when (mode) {
                                "auto-end" -> {
                                    await("automatic end") { it.link == Link.ENDED }
                                    assertEquals(EndStage.CONFIRMED, PeerService.view.value.auto.stage)
                                    assertTrue(SystemClock.elapsedRealtime() - start >= 9950L)
                                    return@use
                                }
                                "auto-keep" -> {
                                    assertTrue("Keep must be actionable through accessibility",
                                        ui.rootInActiveWindow.clickLabel(PilotStrings(strings).keep))
                                    await("keep") { it.auto.stage == EndStage.KEPT }
                                    Thread.sleep(10500)
                                    assertEquals(EndStage.KEPT, PeerService.view.value.auto.stage)
                                }
                                "auto-shadow" -> {
                                    await("practice") { it.auto.stage == EndStage.WOULD_END }
                                    assertTrue(SystemClock.elapsedRealtime() - start >= 9950L)
                                }
                                "auto-stop" -> {
                                    await("withdrawal") { it.stopped == Loss.WITHDRAWN }
                                    assertEquals(EndStage.CANCELLED, PeerService.view.value.auto.stage)
                                }
                            }
                        }
                        assertEquals(Link.TALKING, PeerService.view.value.link)
                    } else {
                        assertFalse(PeerService.view.value.canArm)
                        Thread.sleep(2200)
                        voice.say(if (mode == "auto-advice") "advice.wav" else "demand.wav")
                        if (mode == "auto-stop") {
                            Thread.sleep(8200)
                            activity.onActivity { activeCall().stopAnalysis(Loss.WITHDRAWN) }
                        }
                        if (mode == "auto-end") {
                            await("peer hung up") { it.link == Link.ENDED }
                            assertNotEquals(EndStage.CONFIRMED, PeerService.view.value.auto.stage)
                            return@use
                        }
                    }
                }
                if (mode == "transfer" || mode == "advice") {
                    Thread.sleep(400)
                    voice.say(when {
                        firstVoter -> "near.wav"
                        mode == "transfer" -> "demand.wav"
                        else -> "advice.wav"
                    })
                    if (firstVoter) {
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
                            val warning = requireNotNull(PeerService.view.value.warning)
                            assertTrue(warning.bypassWarning)
                            assertTrue(Kind.SEND_MONEY in warning.demands)
                            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
                            val strings = com.example.scamcallmonitor.ui.AppLanguageState.strings(
                                InstrumentationRegistry.getInstrumentation().targetContext)
                            await("visible warning") {
                                val root = automation.rootInActiveWindow
                                root != null && root.shows(strings.check.danger) &&
                                    root.shows(PilotStrings(strings).warning) && root.shows(PilotStrings(strings).keep)
                            }
                            val observed = SystemClock.elapsedRealtime()
                            var lastVoice = 0L
                            activity.onActivity { lastVoice = activeCall().lastVoiceMs }
                            assertTrue(lastVoice > started)
                            val elapsed = observed - lastVoice
                            android.util.Log.i("FixtureTiming", "syntheticVisibleMs=$elapsed")
                            assertTrue(elapsed in 0..5000)
                            activity.onActivity { activeCall().keep() }
                        } else {
                            // Observe the entire negative case. A silent or stalled
                            // receiver cannot pass solely because it never warned.
                            val started = SystemClock.elapsedRealtime()
                            Thread.sleep(6600)
                            await("remote advice") { state ->
                                assertEquals(0, state.warnings)
                                var complete = false
                                activity.onActivity {
                                    val call = activeCall()
                                    complete = call.processedSpeech && call.lastVoiceMs > started
                                }
                                complete
                            }
                        }
                        assertNull(PeerService.view.value.warning)
                    }
                }
                if (firstVoter) {
                    Thread.sleep(300)
                    when (mode) {
                        "mismatch" -> Unit
                        "background" -> activity.onActivity { it.moveTaskToBack(true) }
                        "hold" -> activity.onActivity {
                            val call = activeCall()
                            call.pauseMedia()
                            assertEquals(Link.HELD, PeerService.view.value.link)
                            call.resumeMedia()
                        }
                        "mute" -> activity.onActivity { activeCall().mute() }
                        "route" -> activity.onActivity {
                            val state = PeerService.view.value
                            val current = requireNotNull(state.route)
                            val target = state.endpoints.firstOrNull { it.identifier != current.identifier }
                            if (target != null) activeCall().select(target)
                            else {
                                // Some emulator images expose only a speaker. Exercise a
                                // replacement of the same type with a new Telecom identity.
                                activeCall().endpointChanged(androidx.core.telecom.CallEndpointCompat(
                                    "Synthetic", current.type, android.os.ParcelUuid(java.util.UUID.randomUUID())))
                            }
                        }
                        else -> activity.onActivity {
                            activeCall().stopAnalysis(if (mode == "decline") Loss.DECLINED else Loss.WITHDRAWN)
                        }
                    }
                }
                val loss = when {
                    mode == "mismatch" -> Loss.LANGUAGE
                    mode == "decline" -> Loss.DECLINED
                    !firstVoter -> Loss.WITHDRAWN
                    mode == "background" -> Loss.ALERTS
                    mode == "mute" -> Loss.ONE_SIDE
                    mode == "hold" -> Loss.INELIGIBLE
                    mode == "route" -> Loss.ROUTE
                    else -> Loss.WITHDRAWN
                }
                await("peer stop") { it.stopped == loss }
                // Read the owner and its state in one main-thread turn. A failed peer
                // can already have torn down the call by the time this runs.
                activity.onActivity {
                    val stopped = PeerService.view.value
                    assertEquals(Link.TALKING, stopped.link)
                    assertEquals(loss, stopped.stopped)
                    assertFalse(stopped.localConsent || stopped.peerConsent || stopped.receivingAudio)
                    assertFalse(stopped.calibrated || stopped.heardMe || stopped.heardOther || stopped.repeatPhrase)
                    assertFalse(activeCall().processedSpeech)
                    assertNull(stopped.warning)
                }
                if (!firstVoter) {
                    Thread.sleep(1000)
                    activity.onActivity {
                        assertEquals(Link.TALKING, PeerService.view.value.link)
                        activeCall().end()
                    }
                }
                await("end") { it.link == Link.ENDED }
            } finally {
                export.delete()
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
