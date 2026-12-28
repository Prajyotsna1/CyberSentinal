package com.example.scamcallmonitor

import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import com.example.scamcallmonitor.detection.check.Level
import com.example.scamcallmonitor.media.AudioFile
import com.example.scamcallmonitor.pilot.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class SpeakerTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun decodedDemandAndWithdrawal() {
        check(Build.HARDWARE in listOf("goldfish", "ranchu"))
        SpeakerReader().use { reader ->
            val clip = context.assets.open("exercise/demand.wav").use(AudioFile::read)
            reader.prepare()
            val block = ShortArray(1600)
            try {
                repeat(6) { reader.append(block) }
                assertNull(reader.alert)
                for (index in 0 until clip.count step block.size) {
                    block.fill(0)
                    clip.data.copyInto(block, 0, index, minOf(index + block.size, clip.count))
                    reader.append(block)
                }
                block.fill(0)
                repeat(6) { reader.append(block) }
                assertEquals(Level.DANGER, reader.alert?.level)
                reader.accept(Speech(0, 160000, "Stop analysis", true))
                assertTrue(reader.withdrawn)
                assertNull(reader.alert)
                assertTrue(runCatching { reader.append(block) }.isFailure)
            } finally {
                clip.data.fill(0)
                block.fill(0)
            }
        }
    }

    @Test fun normalAdviceDoesNotTrigger() {
        SpeakerReader().use { reader ->
            reader.accept(Speech(0, 16000, "Never share your OTP", true))
            assertNull(reader.alert)
            reader.accept(Speech(16000, 32000, "Please share your screen", true))
            assertEquals(Level.CAUTION, reader.alert?.level)
        }
    }

    @Test fun silentEmulatorRecorderCanBeStopped() = runBlocking {
        check(Build.HARDWARE in listOf("goldfish", "ranchu"))
        val session = SpeakerSession(context)
        var updates = 0
        val result = withTimeout(12000) {
            session.listen { _, _, warning ->
                assertNull(warning)
                if (++updates == 3) session.stop()
            }
        }
        assertEquals(Listening.STOPPED, result)
        assertEquals(3, updates)
    }
}
