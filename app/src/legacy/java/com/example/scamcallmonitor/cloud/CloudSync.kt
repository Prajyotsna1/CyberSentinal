/*
 * CyberSentinel: cloud backup of scam incidents in Cloud Firestore.
 *
 * Layout:  users/{uid}                 -> profile (name, gmail, phone, timestamps)
 *          users/{uid}/incidents/{id}  -> one document per ScamIncident (same id as on the phone)
 *
 * The phone (ScamHistoryRepository / SharedPreferences) stays the source of truth: it keeps working
 * offline and while logged out. Cloud writes are queued by Firestore's offline cache and sent when
 * online. Nothing here ever deletes local data except the user deleting a record themselves.
 */

package com.example.scamcallmonitor.cloud

import android.content.Context
import com.example.scamcallmonitor.BuildConfig
import com.example.scamcallmonitor.history.ScamHistoryRepository
import com.example.scamcallmonitor.history.ScamIncident
import com.example.scamcallmonitor.utils.AppLogger
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.CollectionReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

object CloudSync {
    private const val TAG = "CLOUD_SYNC"
    private const val BATCH_LIMIT = 400 // Firestore allows 500 writes per batch

    /** Built-in sample incidents (shown on an empty history) are never uploaded. */
    fun isSample(incident: ScamIncident) = incident.id.startsWith("sample_")

    /** Signed in AND finished registration (phone verified). Null otherwise or without Firebase. */
    private fun activeUid(): String? {
        if (!BuildConfig.FIREBASE_CONFIGURED) return null
        val user = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull() ?: return null
        return if (user.phoneNumber.isNullOrBlank()) null else user.uid
    }

    private fun incidents(uid: String): CollectionReference =
        FirebaseFirestore.getInstance().collection("users").document(uid).collection("incidents")

    fun toMap(i: ScamIncident): Map<String, Any> = mapOf(
        "id" to i.id,
        "timestampMs" to i.timestampMs,
        "dateTimeFormatted" to i.dateTimeFormatted,
        "phoneNumber" to i.phoneNumber,
        "durationFormatted" to i.durationFormatted,
        "scamType" to i.scamType,
        "scamScore" to i.scamScore,
        "urgencyLevel" to i.urgencyLevel,
        "explanation" to i.explanation,
        "tacticsUsed" to i.tacticsUsed,
        "transcriptSnippet" to i.transcriptSnippet,
        "timeline" to com.example.scamcallmonitor.detection.ScamTimeline.toMaps(i.timeline),
    )

    fun fromMap(id: String, m: Map<String, Any?>): ScamIncident = ScamIncident(
        id = id,
        timestampMs = (m["timestampMs"] as? Number)?.toLong() ?: System.currentTimeMillis(),
        dateTimeFormatted = m["dateTimeFormatted"] as? String ?: "",
        phoneNumber = m["phoneNumber"] as? String ?: "Unknown Number",
        durationFormatted = m["durationFormatted"] as? String ?: "0m 0s",
        scamType = m["scamType"] as? String ?: "Voice Phishing",
        scamScore = (m["scamScore"] as? Number)?.toInt() ?: 80,
        urgencyLevel = m["urgencyLevel"] as? String ?: "HIGH",
        explanation = m["explanation"] as? String ?: "",
        tacticsUsed = (m["tacticsUsed"] as? List<*>)?.mapNotNull { it as? String }.orEmpty(),
        transcriptSnippet = m["transcriptSnippet"] as? String ?: "",
        timeline = com.example.scamcallmonitor.detection.ScamTimeline.fromMaps(m["timeline"] as? List<*>),
    )

    /** Called after every local save. Fire-and-forget; Firestore retries when back online. */
    fun onSaved(incident: ScamIncident) {
        if (isSample(incident)) return
        val uid = activeUid() ?: return
        incidents(uid).document(incident.id).set(toMap(incident))
            .addOnFailureListener { AppLogger.w(TAG, "Upload of ${incident.id} failed: ${it.message}") }
    }

    /** The user deleted a record on the phone: remove it from their cloud copy too. */
    fun onDeleted(id: String) {
        val uid = activeUid() ?: return
        incidents(uid).document(id).delete()
            .addOnFailureListener { AppLogger.w(TAG, "Cloud delete of $id failed: ${it.message}") }
    }

    /** The user tapped "Clear all" in Call logs. */
    fun onCleared() {
        val uid = activeUid() ?: return
        incidents(uid).get().addOnSuccessListener { snap ->
            snap.documents.chunked(BATCH_LIMIT).forEach { chunk ->
                val batch = FirebaseFirestore.getInstance().batch()
                chunk.forEach { batch.delete(it.reference) }
                batch.commit()
            }
        }
    }

    data class SyncResult(val uploaded: Int, val downloaded: Int)

    /**
     * Two-way merge, never deleting anything: every local record is uploaded, and records that exist
     * only in the cloud (e.g. from another phone) are added to this phone.
     */
    suspend fun syncAll(context: Context): SyncResult {
        val uid = activeUid() ?: return SyncResult(0, 0)
        val db = FirebaseFirestore.getInstance()
        val local = ScamHistoryRepository.getAll(context).filterNot(::isSample)

        local.chunked(BATCH_LIMIT).forEach { chunk ->
            val batch = db.batch()
            chunk.forEach { batch.set(incidents(uid).document(it.id), toMap(it)) }
            batch.commit().await()
        }

        val cloud = incidents(uid).get().await().documents.mapNotNull { doc ->
            doc.data?.let { fromMap(doc.id, it) }
        }
        val added = ScamHistoryRepository.mergeFromCloud(context, cloud)
        AppLogger.i(TAG, "Synced: uploaded ${local.size}, added ${added} from cloud")
        return SyncResult(local.size, added)
    }

    /** Writes / refreshes users/{uid}. */
    suspend fun saveProfile(uid: String, name: String, email: String, phone: String, createdAtMs: Long?) {
        val data = mutableMapOf<String, Any>(
            "name" to name,
            "email" to email,
            "phone" to phone,
            "lastSyncAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
        )
        if (createdAtMs != null) data["createdAt"] = com.google.firebase.Timestamp(java.util.Date(createdAtMs))
        FirebaseFirestore.getInstance().collection("users").document(uid).set(data, SetOptions.merge()).await()
    }
}
