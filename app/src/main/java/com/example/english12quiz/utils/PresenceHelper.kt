package com.example.english12quiz.utils

import android.os.Handler
import android.os.Looper
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

object PresenceHelper {

    private const val HEARTBEAT_INTERVAL_MS = 30_000L
    private const val ONLINE_TIMEOUT_MS = 90_000L

    private val handler = Handler(Looper.getMainLooper())
    private var isTracking = false

    private val heartbeatRunnable = object : Runnable {
        override fun run() {
            if (!isTracking) return
            updatePresence(isOnline = true)
            handler.postDelayed(this, HEARTBEAT_INTERVAL_MS)
        }
    }

    fun startTracking() {
        if (FirebaseAuth.getInstance().currentUser == null) return
        isTracking = true
        handler.removeCallbacks(heartbeatRunnable)
        updatePresence(isOnline = true)
        handler.postDelayed(heartbeatRunnable, HEARTBEAT_INTERVAL_MS)
    }

    fun stopTracking() {
        isTracking = false
        handler.removeCallbacks(heartbeatRunnable)
        updatePresence(isOnline = false)
    }

    fun markOfflineNow(uid: String?, onComplete: () -> Unit = {}) {
        isTracking = false
        handler.removeCallbacks(heartbeatRunnable)
        val targetUid = uid?.takeIf { it.isNotBlank() }
            ?: FirebaseAuth.getInstance().currentUser?.uid.orEmpty()

        if (targetUid.isBlank()) {
            onComplete()
            return
        }

        val now = Timestamp.now()
        FirebaseFirestore.getInstance()
            .collection("users")
            .document(targetUid)
            .set(
                mapOf(
                    "isOnline" to false,
                    "lastSeen" to now,
                    "lastActiveAt" to now
                ),
                SetOptions.merge()
            )
            .addOnCompleteListener { onComplete() }
    }

    fun isUserOnline(doc: DocumentSnapshot): Boolean {
        val onlineFlag = doc.getBoolean("isOnline") ?: false
        if (!onlineFlag) return false

        val lastTs = doc.getTimestamp("lastActiveAt")
            ?: doc.getTimestamp("lastSeen")
            ?: return false

        val diffMs = System.currentTimeMillis() - lastTs.toDate().time
        return diffMs in 0..ONLINE_TIMEOUT_MS
    }

    fun formatStatusText(doc: DocumentSnapshot, isEnglish: Boolean = false): String {
        if (isUserOnline(doc)) return "Online"

        val lastTs = doc.getTimestamp("lastSeen")
            ?: doc.getTimestamp("lastActiveAt")
            ?: doc.getTimestamp("updatedAt")
            ?: return "Offline"

        val diffSec = ((System.currentTimeMillis() - lastTs.toDate().time) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 60L -> if (isEnglish) "Offline just now" else "Offline vừa xong"
            diffSec < 3600L -> {
                val mins = diffSec / 60L
                if (isEnglish) "Offline ${mins}m ago" else "Offline $mins phút trước"
            }
            diffSec < 86400L -> {
                val hours = diffSec / 3600L
                if (isEnglish) "Offline ${hours}h ago" else "Offline $hours giờ trước"
            }
            else -> {
                val days = diffSec / 86400L
                if (isEnglish) "Offline ${days}d ago" else "Offline $days ngày trước"
            }
        }
    }

    private fun updatePresence(isOnline: Boolean) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        val now = Timestamp.now()
        FirebaseFirestore.getInstance()
            .collection("users")
            .document(uid)
            .set(
                mapOf(
                    "isOnline" to isOnline,
                    "lastSeen" to now,
                    "lastActiveAt" to now
                ),
                SetOptions.merge()
            )
    }
}