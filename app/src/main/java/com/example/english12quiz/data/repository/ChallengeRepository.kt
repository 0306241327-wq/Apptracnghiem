package com.example.english12quiz.data.repository

import com.example.english12quiz.data.model.Question
import com.example.english12quiz.data.model.Quiz
import com.example.english12quiz.data.remote.RetrofitClient
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import kotlin.random.Random

data class QuizChallenge(
    val id: String = "",
    val roomCode: String = "",
    val isRandomMatch: Boolean = false,
    val quizId: String = "",
    val quizTitle: String = "",
    val topicName: String = "",
    val totalQuestions: Int = 0,
    val durationMinutes: Int = 15,
    val questionOrder: List<String> = emptyList(),
    val challengerId: String = "",
    val challengerName: String = "",
    val opponentId: String = "",
    val opponentName: String = "",
    val challengerAnswered: Int = 0,
    val challengerScore: Double = 0.0,
    val challengerDone: Boolean = false,
    val challengerDuration: Long = 0L,
    val opponentAnswered: Int = 0,
    val opponentScore: Double = 0.0,
    val opponentDone: Boolean = false,
    val opponentDuration: Long = 0L,
    val status: String = "WAITING",
    val createdAtSeconds: Long = 0L
)

class ChallengeRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    private fun parseChallenge(doc: DocumentSnapshot): QuizChallenge? {
        if (!doc.exists()) return null
        return runCatching {
            val rawCreated = doc.get("createdAt")
            val createdSec = when (rawCreated) {
                is Timestamp -> rawCreated.seconds
                is Number -> {
                    val v = rawCreated.toLong()
                    if (v > 1_000_000_000_000L) v / 1000L else v
                }
                else -> (doc.get("createdAtSeconds") as? Number)?.toLong() ?: 0L
            }

            val rawOrder = (doc.get("questionOrder") as? List<*>)
                ?.mapNotNull { it?.toString()?.takeIf { s -> s.isNotBlank() } }
                ?: emptyList()

            QuizChallenge(
                id = doc.id,
                roomCode = doc.getString("roomCode").orEmpty(),
                isRandomMatch = doc.getBoolean("isRandomMatch") ?: false,
                quizId = doc.getString("quizId").orEmpty(),
                quizTitle = doc.getString("quizTitle").orEmpty(),
                topicName = doc.getString("topicName").orEmpty(),
                totalQuestions = (doc.get("totalQuestions") as? Number)?.toInt() ?: rawOrder.size,
                durationMinutes = ((doc.get("durationMinutes") as? Number)?.toInt() ?: 15).coerceAtLeast(1),
                questionOrder = rawOrder,
                challengerId = doc.getString("challengerId").orEmpty(),
                challengerName = doc.getString("challengerName").orEmpty(),
                opponentId = doc.getString("opponentId").orEmpty(),
                opponentName = doc.getString("opponentName").orEmpty(),
                challengerAnswered = (doc.get("challengerAnswered") as? Number)?.toInt() ?: 0,
                challengerScore = (doc.get("challengerScore") as? Number)?.toDouble() ?: 0.0,
                challengerDone = doc.getBoolean("challengerDone") ?: false,
                challengerDuration = (doc.get("challengerDuration") as? Number)?.toLong() ?: 0L,
                opponentAnswered = (doc.get("opponentAnswered") as? Number)?.toInt() ?: 0,
                opponentScore = (doc.get("opponentScore") as? Number)?.toDouble() ?: 0.0,
                opponentDone = doc.getBoolean("opponentDone") ?: false,
                opponentDuration = (doc.get("opponentDuration") as? Number)?.toLong() ?: 0L,
                status = doc.getString("status").orEmpty().ifBlank { "WAITING" },
                createdAtSeconds = createdSec
            )
        }.getOrNull()
    }

    fun findOrCreateRandomMatch(
        liveQuizzes: List<Quiz>,
        preferredQuiz: Quiz? = null,
        callback: (Result<QuizChallenge>) -> Unit
    ) {
        val user = auth.currentUser
        if (user == null) {
            callback(Result.failure(IllegalStateException("Bạn chưa đăng nhập")))
            return
        }
        val playableQuizzes = liveQuizzes.filter { it.questionCount > 0 }.ifEmpty { liveQuizzes }
        if (playableQuizzes.isEmpty()) {
            callback(Result.failure(IllegalStateException("Hiện chưa có bộ đề nào đang mở")))
            return
        }

        val liveQuizIds = playableQuizzes.map { it.id }.toSet()
        val minCreatedSec = (System.currentTimeMillis() / 1000L) - 180L

        db.collection("challenges")
            .whereEqualTo("status", "WAITING")
            .get()
            .addOnSuccessListener { snap ->
                val candidates = snap.documents
                    .mapNotNull { parseChallenge(it) }
                    .filter { ch ->
                        ch.isRandomMatch &&
                                ch.status == "WAITING" &&
                                ch.opponentId.isBlank() &&
                                ch.challengerId != user.uid &&
                                ch.createdAtSeconds >= minCreatedSec &&
                                liveQuizIds.contains(ch.quizId) &&
                                (preferredQuiz == null || ch.quizId == preferredQuiz.id)
                    }
                    .sortedBy { it.createdAtSeconds }

                val targetRoom = candidates.firstOrNull()
                if (targetRoom != null) {
                    joinRoomById(targetRoom.id) { joinRes ->
                        joinRes.onSuccess { joined ->
                            callback(Result.success(joined))
                        }.onFailure {
                            val fallbackQuiz = preferredQuiz ?: playableQuizzes.random()
                            createOnlineRoom(
                                quizId = fallbackQuiz.id,
                                quizTitle = fallbackQuiz.title,
                                topicName = fallbackQuiz.topicName,
                                durationMinutes = fallbackQuiz.durationMinutes ?: 15,
                                shuffleQuestions = fallbackQuiz.shuffleQuestions,
                                isRandomMatch = true,
                                callback = callback
                            )
                        }
                    }
                } else {
                    val chosenQuiz = preferredQuiz ?: playableQuizzes.random()
                    createOnlineRoom(
                        quizId = chosenQuiz.id,
                        quizTitle = chosenQuiz.title,
                        topicName = chosenQuiz.topicName,
                        durationMinutes = chosenQuiz.durationMinutes ?: 15,
                        shuffleQuestions = chosenQuiz.shuffleQuestions,
                        isRandomMatch = true,
                        callback = callback
                    )
                }
            }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

    fun createOnlineRoom(
        quizId: String,
        quizTitle: String,
        topicName: String,
        durationMinutes: Int,
        shuffleQuestions: Boolean,
        isRandomMatch: Boolean = false,
        callback: (Result<QuizChallenge>) -> Unit
    ) {
        val user = auth.currentUser
        if (user == null) {
            callback(Result.failure(IllegalStateException("Bạn chưa đăng nhập")))
            return
        }

        val myName = user.displayName?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore("@")
            ?: "Học sinh"

        RetrofitClient.api.getQuestions(quizId).enqueue(object : Callback<List<Question>> {
            override fun onResponse(
                call: Call<List<Question>>,
                response: Response<List<Question>>
            ) {
                if (!response.isSuccessful) {
                    callback(Result.failure(IllegalStateException("Không tải được câu hỏi (${response.code()})")))
                    return
                }
                val rawIds = response.body().orEmpty()
                    .map { it.id }
                    .filter { it.isNotBlank() }

                if (rawIds.isEmpty()) {
                    callback(Result.failure(IllegalStateException("Bộ đề này chưa có câu hỏi")))
                    return
                }

                val orderedIds = if (shuffleQuestions) rawIds.shuffled() else rawIds
                val docRef = db.collection("challenges").document()
                val roomCode = Random.nextInt(100000, 999999).toString()
                val now = Timestamp.now()

                val challenge = QuizChallenge(
                    id = docRef.id,
                    roomCode = roomCode,
                    isRandomMatch = isRandomMatch,
                    quizId = quizId,
                    quizTitle = quizTitle,
                    topicName = topicName,
                    totalQuestions = orderedIds.size,
                    durationMinutes = durationMinutes.coerceAtLeast(1),
                    questionOrder = orderedIds,
                    challengerId = user.uid,
                    challengerName = myName,
                    status = "WAITING",
                    createdAtSeconds = now.seconds
                )

                val data = hashMapOf(
                    "id" to challenge.id,
                    "roomCode" to challenge.roomCode,
                    "isRandomMatch" to isRandomMatch,
                    "quizId" to challenge.quizId,
                    "quizTitle" to challenge.quizTitle,
                    "topicName" to challenge.topicName,
                    "totalQuestions" to challenge.totalQuestions,
                    "durationMinutes" to challenge.durationMinutes,
                    "questionOrder" to challenge.questionOrder,
                    "challengerId" to challenge.challengerId,
                    "challengerName" to challenge.challengerName,
                    "opponentId" to "",
                    "opponentName" to "",
                    "challengerAnswered" to 0,
                    "challengerScore" to 0.0,
                    "challengerDone" to false,
                    "challengerDuration" to 0L,
                    "opponentAnswered" to 0,
                    "opponentScore" to 0.0,
                    "opponentDone" to false,
                    "opponentDuration" to 0L,
                    "status" to "WAITING",
                    "createdAt" to now
                )

                docRef.set(data)
                    .addOnSuccessListener { callback(Result.success(challenge)) }
                    .addOnFailureListener { callback(Result.failure(it)) }
            }

            override fun onFailure(call: Call<List<Question>>, t: Throwable) {
                callback(Result.failure(IllegalStateException("Lỗi kết nối API: ${t.message}")))
            }
        })
    }

    fun joinRoomByCode(roomCode: String, callback: (Result<QuizChallenge>) -> Unit) {
        val user = auth.currentUser
        if (user == null) {
            callback(Result.failure(IllegalStateException("Bạn chưa đăng nhập")))
            return
        }
        val cleanCode = roomCode.trim()
        if (cleanCode.length != 6) {
            callback(Result.failure(IllegalArgumentException("Mã phòng phải gồm 6 chữ số")))
            return
        }

        db.collection("challenges")
            .whereEqualTo("roomCode", cleanCode)
            .get()
            .addOnSuccessListener { snap ->
                val doc = snap.documents
                    .mapNotNull { parseChallenge(it) }
                    .firstOrNull { it.status == "WAITING" || it.challengerId == user.uid || it.opponentId == user.uid }

                if (doc == null) {
                    callback(Result.failure(IllegalStateException("Không tìm thấy phòng đang chờ với mã #$cleanCode")))
                    return@addOnSuccessListener
                }
                joinRoomById(doc.id, callback)
            }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

    fun joinRoomById(challengeId: String, callback: (Result<QuizChallenge>) -> Unit) {
        val user = auth.currentUser
        if (user == null) {
            callback(Result.failure(IllegalStateException("Bạn chưa đăng nhập")))
            return
        }

        val docRef = db.collection("challenges").document(challengeId)
        db.runTransaction { tx ->
            val snap = tx.get(docRef)
            val ch = parseChallenge(snap)
                ?: throw IllegalStateException("Phòng thách đấu không tồn tại")

            if (ch.challengerId == user.uid || ch.opponentId == user.uid) {
                return@runTransaction ch
            }
            if (ch.status != "WAITING" || ch.opponentId.isNotBlank()) {
                throw IllegalStateException("Phòng này đã đủ người hoặc đã bắt đầu")
            }

            val myName = user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore("@")
                ?: "Học sinh"

            tx.update(
                docRef,
                mapOf(
                    "opponentId" to user.uid,
                    "opponentName" to myName,
                    "status" to "STARTING"
                )
            )
            ch.copy(
                opponentId = user.uid,
                opponentName = myName,
                status = "STARTING"
            )
        }.addOnSuccessListener { updated ->
            callback(Result.success(updated))
        }.addOnFailureListener { err ->
            callback(Result.failure(err))
        }
    }

    fun observeRoom(
        challengeId: String,
        onUpdate: (QuizChallenge?) -> Unit
    ): ListenerRegistration {
        return db.collection("challenges").document(challengeId)
            .addSnapshotListener { snap, _ ->
                if (snap != null && snap.exists()) {
                    onUpdate(parseChallenge(snap))
                } else {
                    onUpdate(null)
                }
            }
    }

    fun markPlaying(challengeId: String) {
        db.collection("challenges").document(challengeId)
            .update("status", "PLAYING")
    }

    fun cancelRoom(challengeId: String) {
        db.collection("challenges").document(challengeId)
            .update("status", "CANCELLED")
    }

    fun updateLiveProgress(
        challengeId: String,
        isChallenger: Boolean,
        answeredCount: Int,
        liveScore: Double
    ) {
        val updates = if (isChallenger) {
            mapOf(
                "challengerAnswered" to answeredCount,
                "challengerScore" to liveScore
            )
        } else {
            mapOf(
                "opponentAnswered" to answeredCount,
                "opponentScore" to liveScore
            )
        }
        db.collection("challenges").document(challengeId).update(updates)
    }

    fun submitPlayerResult(
        challengeId: String,
        isChallenger: Boolean,
        answeredCount: Int,
        finalScore: Double,
        durationSeconds: Long,
        onComplete: () -> Unit
    ) {
        val docRef = db.collection("challenges").document(challengeId)
        db.runTransaction { tx ->
            val snap = tx.get(docRef)
            val ch = parseChallenge(snap) ?: return@runTransaction null
            val bothDone = if (isChallenger) ch.opponentDone else ch.challengerDone

            val updates = mutableMapOf<String, Any>(
                if (isChallenger) "challengerAnswered" to answeredCount else "opponentAnswered" to answeredCount,
                if (isChallenger) "challengerScore" to finalScore else "opponentScore" to finalScore,
                if (isChallenger) "challengerDone" to true else "opponentDone" to true,
                if (isChallenger) "challengerDuration" to durationSeconds else "opponentDuration" to durationSeconds
            )
            if (bothDone) {
                updates["status"] = "FINISHED"
            }
            tx.update(docRef, updates)
            null
        }.addOnCompleteListener { onComplete() }
    }

    fun loadOnlineRooms(callback: (Result<List<QuizChallenge>>) -> Unit) {
        val uid = auth.currentUser?.uid
        if (uid == null) {
            callback(Result.failure(IllegalStateException("Bạn chưa đăng nhập")))
            return
        }

        val tenMinutesAgo = (System.currentTimeMillis() / 1000L) - 600L

        db.collection("challenges")
            .get()
            .addOnSuccessListener { snap ->
                val result = runCatching {
                    snap.documents.mapNotNull { parseChallenge(it) }
                        .filter { ch ->
                            if (ch.roomCode.isBlank() || ch.status == "CANCELLED") return@filter false
                            val isWaitingOpen = ch.status == "WAITING" &&
                                    ch.opponentId.isBlank() &&
                                    ch.createdAtSeconds >= tenMinutesAgo
                            val isMyMatch = ch.challengerId == uid || ch.opponentId == uid
                            isWaitingOpen || isMyMatch
                        }
                        .sortedByDescending { it.createdAtSeconds }
                }
                callback(result)
            }
            .addOnFailureListener { callback(Result.failure(it)) }
    }
}