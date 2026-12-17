/*
 * CyberSentinel: Spoken alerts in Hindi / Marathi / English via Android TextToSpeech.
 * First-time and rural users may not read English text on screen, so warnings are spoken aloud.
 */

package com.example.scamcallmonitor.alerts

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.scamcallmonitor.utils.AppLogger
import java.util.Locale

enum class AlertLanguage(val code: String, val displayName: String, val locale: Locale) {
    HINDI("hi", "हिंदी", Locale.forLanguageTag("hi-IN")),
    MARATHI("mr", "मराठी", Locale.forLanguageTag("mr-IN")),
    ENGLISH("en", "English", Locale.forLanguageTag("en-IN"));

    companion object {
        fun fromCode(code: String?) = entries.firstOrNull { it.code == code } ?: HINDI
    }
}

enum class SpokenMessage(private val hi: String, private val mr: String, private val en: String) {
    OTP_DURING_CALL(
        hi = "सावधान! आपको अभी ओटीपी आया है। इस कॉल पर कोई यह कोड मांग सकता है। ओटीपी किसी को मत बताओ। फ़ोन काट दो।",
        mr = "सावधान! तुम्हाला आत्ताच ओटीपी आला आहे. या कॉलवर कोणी हा कोड मागू शकतो. ओटीपी कोणालाही सांगू नका. फोन कट करा.",
        en = "Warning! You just received an OTP. Someone on this call may ask for this code. Never share your OTP. Hang up."
    ),
    SCAM_CALL(
        hi = "सावधान! यह कॉल धोखाधड़ी हो सकती है। कोई ओटीपी, पिन या पैसे मत दो। फ़ोन काट दो।",
        mr = "सावधान! हा कॉल फसवणुकीचा असू शकतो. ओटीपी, पिन किंवा पैसे देऊ नका. फोन कट करा.",
        en = "Warning! This call may be a scam. Do not share any OTP, PIN or money. Hang up."
    );

    fun textFor(lang: AlertLanguage) = when (lang) {
        AlertLanguage.HINDI -> hi
        AlertLanguage.MARATHI -> mr
        AlertLanguage.ENGLISH -> en
    }
}

/**
 * Recognises our own spoken warning when the call recording picks it up
 * (seen on a real test call: "This call may be a scam. Do not share any of-"), so it is not
 * shown as the caller's words or fed back into detection. Pure Kotlin for unit tests.
 */
object OwnWarningFilter {
    private val warningWordSets: List<Set<String>> by lazy {
        SpokenMessage.entries.flatMap { msg -> AlertLanguage.entries.map { tokenize(msg.textFor(it)).toSet() } }
    }

    fun matches(transcript: String): Boolean {
        val words = tokenize(transcript)
        if (words.size < 3) return false
        return warningWordSets.any { warning -> words.count { it in warning } >= words.size * 0.6 }
    }

    private fun tokenize(text: String): List<String> =
        text.lowercase().split(Regex("[^\\p{L}\\p{N}\\p{M}]+")).filter { it.isNotBlank() }
}

object SpokenAlertManager {
    private const val PREFS = "cybersentinel_alert_prefs"
    private const val KEY_LANG = "spoken_alert_language"
    private const val KEY_ENABLED = "spoken_alert_enabled"

    private const val UTTERANCE_ID = "cs_alert"
    private const val LEAD_IN_SILENCE_MS = 300L
    private const val MAX_SPEECH_MS = 15_000L   // safety net if the engine never reports completion
    private const val ECHO_GRACE_MS = 500L

    @Volatile private var speakingSinceMs = 0L
    @Volatile private var lastSpeechEndMs = 0L

    private val mainHandler = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var isReady = false
    private var pending: SpokenMessage? = null

    fun isOwnWarning(transcript: String): Boolean = OwnWarningFilter.matches(transcript)

    fun getLanguage(context: Context): AlertLanguage =
        AlertLanguage.fromCode(prefs(context).getString(KEY_LANG, AlertLanguage.HINDI.code))

    fun setLanguage(context: Context, lang: AlertLanguage) {
        prefs(context).edit().putString(KEY_LANG, lang.code).apply()
        // Force re-init so the new locale is applied.
        mainHandler.post { shutdown() }
    }

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
        if (!enabled) stop()
    }

    /** Speaks [message] in the user's chosen language. Safe to call from any thread. */
    fun speak(context: Context, message: SpokenMessage) {
        val appCtx = context.applicationContext
        if (!isEnabled(appCtx)) return
        mainHandler.post {
            val engine = tts
            if (engine != null && isReady) {
                speakNow(appCtx, engine, message)
                return@post
            }
            pending = message
            if (engine == null) {
                tts = TextToSpeech(appCtx) { status ->
                    mainHandler.post { onInit(appCtx, status) }
                }
            }
        }
    }

    /**
     * True while our warning is playing (or just finished). Its audio is in the call recording, so
     * LiveAudioConsumer drops audio during this window instead of transcribing our own voice and
     * garbling the caller's words with it.
     */
    fun isSpeakingOrJustSpoke(now: Long = System.currentTimeMillis()): Boolean {
        val since = speakingSinceMs
        if (since > 0 && now - since < MAX_SPEECH_MS) return true
        return now - lastSpeechEndMs < ECHO_GRACE_MS
    }

    private fun markDone() {
        if (speakingSinceMs > 0) lastSpeechEndMs = System.currentTimeMillis()
        speakingSinceMs = 0L
    }

    fun stop() {
        mainHandler.post {
            pending = null
            tts?.stop()
            markDone()
        }
    }

    private fun onInit(context: Context, status: Int) {
        val engine = tts ?: return
        if (status != TextToSpeech.SUCCESS) {
            AppLogger.e("SPOKEN_ALERT", "TextToSpeech init failed (status=$status)")
            shutdown()
            return
        }
        isReady = true
        engine.setAudioAttributes(
            AudioAttributes.Builder()
                // Voice-communication usage keeps the warning in the earpiece during a call.
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
        )
        engine.setSpeechRate(0.9f)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { if (utteranceId == UTTERANCE_ID) markDone() }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { markDone() }
            override fun onError(utteranceId: String?, errorCode: Int) { markDone() }
        })
        pending?.let { speakNow(context, engine, it) }
        pending = null
    }

    private fun speakNow(context: Context, engine: TextToSpeech, message: SpokenMessage) {
        var lang = getLanguage(context)
        val result = engine.setLanguage(lang.locale)
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            AppLogger.w("SPOKEN_ALERT", "TTS voice for ${lang.locale} unavailable; falling back to English.")
            lang = AlertLanguage.ENGLISH
            engine.setLanguage(lang.locale)
        }
        val text = message.textFor(lang)
        AppLogger.i("SPOKEN_ALERT", "Speaking ${message.name} in ${lang.code}")
        // Spoken ONCE: the warning is captured by the call recording and overlaps the caller's words,
        // so it is kept short. A brief lead-in silence stops the first word being clipped while
        // audio routing settles mid-call (previously handled by repeating the whole message).
        speakingSinceMs = System.currentTimeMillis()
        engine.playSilentUtterance(LEAD_IN_SILENCE_MS, TextToSpeech.QUEUE_FLUSH, "cs_alert_lead")
        engine.speak(text, TextToSpeech.QUEUE_ADD, null, UTTERANCE_ID)
    }

    private fun shutdown() {
        tts?.shutdown()
        tts = null
        isReady = false
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
