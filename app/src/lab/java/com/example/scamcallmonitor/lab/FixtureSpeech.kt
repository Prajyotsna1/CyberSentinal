package com.example.scamcallmonitor.lab

import com.example.scamcallmonitor.ScamCallApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext

/** Only fixed synthetic WAVs in the Lab APK can enter this path. */
internal enum class Clip { NEAR, FAR, DEMAND, ADVICE }

internal object FixtureSpeech {
    suspend fun read(clip: Clip): String = runInterruptible(Dispatchers.IO) {
        val app = ScamCallApplication.instance
        app.assets.open("exercise/${clip.name.lowercase()}.wav").use { input ->
            val draft = app.speech.read(input, "en")
            require(!draft.incomplete)
            draft.reviewedText()
        }
    }

    suspend fun check(route: Route, audio: Boolean): RouteProbe = withContext(Dispatchers.Default) {
        val base = RouteProbe.scripted(route)
        if (!audio) return@withContext base
        val pack = try {
            runInterruptible(Dispatchers.IO) { ScamCallApplication.instance.speech.current() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (pack == null) return@withContext base.copy(pack = false)
        try {
            base.copy(near = phrase(Clip.NEAR), far = phrase(Clip.FAR))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            base.copy(decoder = false)
        }
    }

    private suspend fun phrase(clip: Clip) = read(clip).lowercase().trim().trimEnd('.', '!', '?')
}
