/*
 * ScamCallMonitor: Multimodal Gemini 1.5 Flash Audio Speech-to-Text & Scam Detection Engine
 * Zero audio leaves the phone except encrypted HTTPS to Google Gemini API. Zero disk storage.
 */

package com.example.scamcallmonitor.ai

import android.content.Context
import android.util.Base64
import com.example.scamcallmonitor.stt.PcmWavConverter
import com.example.scamcallmonitor.utils.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

data class GeminiResult(
    val transcript: String,
    val isScam: Boolean,
    val scamScore: Int,
    val scamTactic: String = "",
    val scamReasons: List<String>,
    val explanation: String = "",
    val urgency: String
)

class GeminiSpeechEngine(private val context: Context) {

    /** Model that last answered successfully; tried first so a dead model doesn't cost a round-trip per utterance. */
    @Volatile private var preferredModel: String? = null

    companion object {
        // gemini-3.5-flash-lite provides sub-2.5s multimodal audio transcription
        private val CANDIDATE_MODELS = listOf("gemini-3.5-flash-lite", "gemini-flash-latest")
        /**
         * Per-phase budget (connect, then read). On timeout the local STT/classifier result is used.
         * Was 2000ms: on a real call (2026-12-01) uploading ~3.5s of audio + transcription exceeded
         * that every time, so Gemini never produced a transcript. 6s still bounds the wait.
         */
        private const val TIMEOUT_MS = 6000
        private const val API_BASE_PREFIX = "https://generativelanguage.googleapis.com/v1beta/models/"
    }

    /**
     * Sends the 16kHz mono PCM speech chunk to Gemini Audio API.
     * Returns the verbatim transcription, scam risk assessment, tactic, and explanation.
     */
    suspend fun processAudioChunk(pcmSamples: ShortArray): GeminiResult? = withContext(Dispatchers.IO) {
        if (!GeminiApiKeyManager.isCloudActive(context)) return@withContext null
        val apiKey = GeminiApiKeyManager.getApiKey(context) ?: return@withContext null
        if (pcmSamples.isEmpty()) return@withContext null

        try {
            val startTime = System.currentTimeMillis()

            // 1. Convert to in-memory WAV
            val wavBytes = PcmWavConverter.pcmToWavBytes(pcmSamples, sampleRate = 16000)
            val base64Audio = Base64.encodeToString(wavBytes, Base64.NO_WRAP)

            // 2. Build Gemini Request Payload
            val promptText = "You are a real-time cellular phone call speech transcriber and cybersecurity scam detector. " +
                    "Listen to this phone call audio segment verbatim. " +
                    "1. Transcribe what is spoken word-for-word into English (or Hinglish if Hindi/English mixed). Do not output timestamps or audio markers. " +
                    "2. Accurately transcribe Indian English accents, Indian banking institutions (ICICI Bank, SBI, HDFC, Axis), courier/delivery terms (Flipkart, Amazon, FedEx, delivery PIN, cancellation code), and scam keywords (OTP, CVV, KYC, Aadhaar, PAN card, digital arrest, police). " +
                    "3. If no intelligible speech is heard or only silence/static, output transcript as an empty string. " +
                    "4. Assess if this speaker is attempting any scam or phishing. IMPORTANT: Delivery agents asking for an SMS code or cancellation PIN to reschedule a delivery is a classic scam tactic. Asking for OTPs, codes, passwords, card details, or demanding immediate money transfers are scams. " +
                    "5. If it is a scam, set scam_tactic to EXACTLY one of: 'Courier / Parcel Scam', 'Bank KYC / Account-Block Scam', 'Fake Police / Illegal Parcel Scam', 'Loan / Lottery / Refund Bait', 'Fake Job / Online Task Scam', 'Investment / Trading Scam'. " +
                    "A FedEx/DHL/courier call saying a parcel has illegal items, or offering to connect you to an officer, customs, police or CBI, is 'Fake Police / Illegal Parcel Scam' (the opening of a digital-arrest scam), NOT 'Courier / Parcel Scam'. 'Courier / Parcel Scam' is only for delivery fees, OTP/PIN or address tricks. If it is not a scam, set scam_tactic to an empty string. " +
                    "6. Provide a concise 1-2 sentence explanation of WHY this is a scam and the psychological manipulation tactic used. " +
                    "Respond with a single JSON object (NOT an array) with keys: " +
                    "\"transcript\" (string), \"is_scam\" (boolean), \"scam_score\" (integer 0-100), \"scam_tactic\" (string), \"scam_reasons\" (array of strings), \"explanation\" (string), \"urgency\" (string: LOW, MEDIUM, or HIGH)."

            val requestJson = JSONObject().apply {
                val contents = JSONArray().apply {
                    val contentObj = JSONObject().apply {
                        val parts = JSONArray().apply {
                            // Audio Part
                            put(JSONObject().apply {
                                put("inline_data", JSONObject().apply {
                                    put("mime_type", "audio/wav")
                                    put("data", base64Audio)
                                })
                            })
                            // Prompt Part
                            put(JSONObject().apply {
                                put("text", promptText)
                            })
                        }
                        put("parts", parts)
                    }
                    put(contentObj)
                }
                put("contents", contents)

                // Enforce JSON schema
                put("generationConfig", JSONObject().apply {
                    put("response_mime_type", "application/json")
                    put("temperature", 0.1)
                })
            }

            // 3. Send HTTP Request (with model fallback)
            var responseText: String? = null
            var responseCode = -1

            val modelsToTry = (listOfNotNull(preferredModel) + CANDIDATE_MODELS).distinct()
            for (model in modelsToTry) {
                val endpoint = URL("$API_BASE_PREFIX$model:generateContent?key=$apiKey")
                val conn = (endpoint.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    doOutput = true
                    doInput = true
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                }

                try {
                    OutputStreamWriter(conn.outputStream, "UTF-8").use { writer ->
                        writer.write(requestJson.toString())
                        writer.flush()
                    }

                    responseCode = conn.responseCode
                    val responseStream = if (responseCode in 200..299) conn.inputStream else conn.errorStream
                    responseText = BufferedReader(InputStreamReader(responseStream, "UTF-8")).use { it.readText() }
                } catch (e: java.net.SocketTimeoutException) {
                    AppLogger.w("GEMINI_STT", "Model $model exceeded ${TIMEOUT_MS}ms - using on-device result.")
                    conn.disconnect()
                    break
                } catch (e: Exception) {
                    AppLogger.w("GEMINI_STT", "Error calling model $model: ${e.message}")
                } finally {
                    conn.disconnect()
                }

                if (responseCode in 200..299) {
                    preferredModel = model
                    break
                } else {
                    AppLogger.w("GEMINI_STT", "Model $model returned HTTP $responseCode, trying next...")
                }
            }

            val latencyMs = System.currentTimeMillis() - startTime

            if (responseText == null || responseCode !in 200..299) {
                AppLogger.e("GEMINI_STT", "Gemini API HTTP $responseCode: $responseText")
                return@withContext null
            }

            // 4. Parse Response
            val root = JSONObject(responseText)
            val candidates = root.optJSONArray("candidates") ?: return@withContext null
            if (candidates.length() == 0) return@withContext null

            val candidate = candidates.getJSONObject(0)
            val content = candidate.optJSONObject("content") ?: return@withContext null
            val parts = content.optJSONArray("parts") ?: return@withContext null
            if (parts.length() == 0) return@withContext null

            var rawJsonText = parts.getJSONObject(0).optString("text", "{}").trim()
            // Clean up possible markdown wrappers
            if (rawJsonText.startsWith("```json")) {
                rawJsonText = rawJsonText.removePrefix("```json").removeSuffix("```").trim()
            } else if (rawJsonText.startsWith("```")) {
                rawJsonText = rawJsonText.removePrefix("```").removeSuffix("```").trim()
            }

            // Parse as JSONObject or JSONArray
            val parsedResult = try {
                if (rawJsonText.startsWith("[")) {
                    val arr = JSONArray(rawJsonText)
                    if (arr.length() > 0) arr.getJSONObject(0) else JSONObject()
                } else {
                    JSONObject(rawJsonText)
                }
            } catch (e: Exception) {
                AppLogger.e("GEMINI_STT", "Error parsing raw JSON text: $rawJsonText", e)
                return@withContext null
            }

            var transcript = parsedResult.optString("transcript", "").trim()
            // Filter timestamp noise if model returns timestamps on silence
            if (transcript.matches(Regex("^\\d{1,2}:\\d{2}(:\\d{2})?$"))) {
                transcript = ""
            }

            val isScam = parsedResult.optBoolean("is_scam", false)
            val scamScore = parsedResult.optInt("scam_score", 0)
            val scamTactic = parsedResult.optString("scam_tactic", "").trim()
            val explanation = parsedResult.optString("explanation", "").trim()
            val urgency = parsedResult.optString("urgency", "LOW")
            val scamReasons = mutableListOf<String>()
            val reasonsArr = parsedResult.optJSONArray("scam_reasons")
            if (reasonsArr != null) {
                for (i in 0 until reasonsArr.length()) {
                    scamReasons.add(reasonsArr.getString(i))
                }
            }

            AppLogger.i(
                "GEMINI_STT",
                "Gemini in ${latencyMs}ms | transcript=\"$transcript\" | isScam=$isScam | score=$scamScore | tactic=\"$scamTactic\" | reasons=$scamReasons"
            )

            GeminiResult(
                transcript = transcript,
                isScam = isScam,
                scamScore = scamScore,
                scamTactic = scamTactic,
                scamReasons = scamReasons,
                explanation = explanation,
                urgency = urgency
            )
        } catch (e: Exception) {
            AppLogger.e("GEMINI_STT", "Error calling Gemini API: ${e.message}", e)
            null
        }
    }
}
