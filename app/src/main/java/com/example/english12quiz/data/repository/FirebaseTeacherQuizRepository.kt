package com.example.english12quiz.data.repository

import com.example.english12quiz.data.model.Question
import com.example.english12quiz.data.model.Quiz
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

data class TopicItem(
    val id: String = "",
    val name: String = "",
    val description: String = ""
)

data class ManagedUser(
    val uid: String = "",
    val fullName: String = "",
    val email: String = "",
    val role: String = "student",
    val isLocked: Boolean = false
)

data class TopicStatSummary(
    val topicName: String,
    val quizCount: Int,
    val attemptCount: Int,
    val avgScore: Double,
    val highestScore: Double
)

class FirebaseTeacherQuizRepository {

    private val db = FirebaseFirestore.getInstance()
    private val auth = FirebaseAuth.getInstance()

    companion object {
        private const val STATUS_TOPIC_META = "TOPIC_META"
        private const val STATUS_USER_META = "USER_META"
    }

    fun getQuizzesByOwner(
        uid: String,
        callback: (Result<List<Quiz>>) -> Unit
    ) {
        db.collection("quizzes")
            .whereEqualTo("ownerId", uid)
            .get()
            .addOnSuccessListener { snapshot ->
                val result = runCatching {
                    snapshot.documents.mapNotNull { document ->
                        val status = document.getString("status").orEmpty()
                        if (status == STATUS_TOPIC_META || status == STATUS_USER_META) {
                            return@mapNotNull null
                        }
                        val quiz = document.toObject(Quiz::class.java)
                            ?: throw IllegalStateException("Không đọc được đề thi: ${document.id}")
                        quiz.copy(id = document.id)
                    }
                }
                callback(result)
            }
            .addOnFailureListener { error ->
                callback(Result.failure(error))
            }
    }

    fun setStatus(
        quizId: String,
        status: String,
        callback: (Result<Unit>) -> Unit
    ) {
        db.collection("quizzes")
            .document(quizId)
            .update("status", status)
            .addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener { error -> callback(Result.failure(error)) }
    }

    fun deleteQuiz(
        quizId: String,
        callback: (Result<Unit>) -> Unit
    ) {
        val quizRef = db.collection("quizzes").document(quizId)
        quizRef.collection("questions")
            .get()
            .addOnSuccessListener { snapshot ->
                if (snapshot.size() > 499) {
                    callback(Result.failure(IllegalStateException("Đề có quá nhiều câu hỏi để xóa một lần")))
                    return@addOnSuccessListener
                }
                val batch = db.batch()
                snapshot.documents.forEach { document -> batch.delete(document.reference) }
                batch.delete(quizRef)
                batch.commit()
                    .addOnSuccessListener { callback(Result.success(Unit)) }
                    .addOnFailureListener { error -> callback(Result.failure(error)) }
            }
            .addOnFailureListener { error -> callback(Result.failure(error)) }
    }

    fun getQuiz(
        quizId: String,
        callback: (Result<Quiz>) -> Unit
    ) {
        db.collection("quizzes")
            .document(quizId)
            .get()
            .addOnSuccessListener { document ->
                val result = runCatching {
                    val quiz = document.toObject(Quiz::class.java)
                        ?: throw IllegalStateException("Không tìm thấy đề thi")
                    quiz.copy(id = document.id)
                }
                callback(result)
            }
            .addOnFailureListener { error -> callback(Result.failure(error)) }
    }

    fun saveQuiz(
        quiz: Quiz,
        uid: String,
        callback: (Result<String>) -> Unit
    ) {
        val isNew = quiz.id.isBlank()
        val quizRef = if (isNew) {
            db.collection("quizzes").document()
        } else {
            db.collection("quizzes").document(quiz.id)
        }

        val createdTime = if (quiz.createdAt > 0L) quiz.createdAt else System.currentTimeMillis()
        val data: Map<String, Any?> = mapOf(
            "id" to quizRef.id,
            "ownerId" to uid,
            "topicName" to quiz.topicName,
            "title" to quiz.title,
            "description" to quiz.description,
            "difficulty" to quiz.difficulty,
            "questionCount" to quiz.questionCount,
            "durationMinutes" to quiz.durationMinutes,
            "maxAttempts" to quiz.maxAttempts,
            "rankingEnabled" to quiz.rankingEnabled,
            "shuffleQuestions" to quiz.shuffleQuestions,
            "shuffleAnswers" to quiz.shuffleAnswers,
            "createdAt" to createdTime,
            "status" to quiz.status
        )

        quizRef.set(data, SetOptions.merge())
            .addOnSuccessListener { callback(Result.success(quizRef.id)) }
            .addOnFailureListener { error -> callback(Result.failure(error)) }
    }

    fun getQuestions(
        quizId: String,
        withKey: Boolean,
        callback: (Result<List<Question>>) -> Unit
    ) {
        db.collection("quizzes")
            .document(quizId)
            .collection("questions")
            .get()
            .addOnSuccessListener { snapshot ->
                val result = runCatching {
                    snapshot.documents.map { document ->
                        val question = document.toObject(Question::class.java)
                            ?: throw IllegalStateException("Không đọc được câu hỏi: ${document.id}")
                        question.copy(
                            id = document.id,
                            correctAnswer = if (withKey) question.correctAnswer else ""
                        )
                    }
                }
                callback(result)
            }
            .addOnFailureListener { error -> callback(Result.failure(error)) }
    }

    fun addQuestion(
        quizId: String,
        question: Question,
        callback: (Result<Unit>) -> Unit
    ) {
        val quizRef = db.collection("quizzes").document(quizId)
        val questionRef = quizRef.collection("questions").document()

        db.runTransaction { transaction ->
            val quizSnapshot = transaction.get(quizRef)
            if (!quizSnapshot.exists()) {
                throw IllegalStateException("Không tìm thấy đề thi")
            }
            val currentCount = quizSnapshot.getLong("questionCount") ?: 0L
            val topicFromQuiz = quizSnapshot.getString("topicName").orEmpty()
            val newQuestion = question.copy(
                id = questionRef.id,
                topicName = question.topicName.ifBlank { topicFromQuiz }
            )
            transaction.set(questionRef, newQuestion)
            transaction.update(quizRef, "questionCount", currentCount + 1L)
            Unit
        }
            .addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener { error -> callback(Result.failure(error)) }
    }

    fun updateQuestion(
        quizId: String,
        question: Question,
        callback: (Result<Unit>) -> Unit
    ) {
        if (question.id.isBlank()) {
            callback(Result.failure(IllegalArgumentException("Thiếu ID câu hỏi")))
            return
        }
        db.collection("quizzes")
            .document(quizId)
            .collection("questions")
            .document(question.id)
            .set(question, SetOptions.merge())
            .addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener { error -> callback(Result.failure(error)) }
    }

    fun deleteQuestion(
        quizId: String,
        questionId: String,
        callback: (Result<Unit>) -> Unit
    ) {
        val quizRef = db.collection("quizzes").document(quizId)
        val questionRef = quizRef.collection("questions").document(questionId)

        db.runTransaction { transaction ->
            val quizSnapshot = transaction.get(quizRef)
            val questionSnapshot = transaction.get(questionRef)
            if (!quizSnapshot.exists()) {
                throw IllegalStateException("Không tìm thấy đề thi")
            }
            if (!questionSnapshot.exists()) {
                throw IllegalStateException("Không tìm thấy câu hỏi")
            }
            val currentCount = quizSnapshot.getLong("questionCount") ?: 0L
            transaction.delete(questionRef)
            transaction.update(quizRef, "questionCount", (currentCount - 1L).coerceAtLeast(0L))
            Unit
        }
            .addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener { error -> callback(Result.failure(error)) }
    }

    fun getTopics(callback: (Result<List<TopicItem>>) -> Unit) {
        db.collection("topics")
            .get()
            .addOnSuccessListener { snapshot ->
                val list = snapshot.documents.map { doc ->
                    TopicItem(
                        id = doc.id,
                        name = doc.getString("name").orEmpty(),
                        description = doc.getString("description").orEmpty()
                    )
                }.filter { it.name.isNotBlank() }
                if (list.isNotEmpty()) {
                    callback(Result.success(list.sortedBy { it.name.lowercase() }))
                } else {
                    loadTopicsFallback(callback)
                }
            }
            .addOnFailureListener {
                loadTopicsFallback(callback)
            }
    }

    private fun loadTopicsFallback(callback: (Result<List<TopicItem>>) -> Unit) {
        db.collection("quizzes")
            .get()
            .addOnSuccessListener { snapshot ->
                callback(runCatching {
                    val map = linkedMapOf<String, TopicItem>()

                    snapshot.documents.forEach { doc ->
                        if (doc.getString("status") == STATUS_TOPIC_META) {
                            val name = doc.getString("title").orEmpty().trim()
                            if (name.isNotBlank()) {
                                map[name.lowercase()] = TopicItem(
                                    id = doc.id,
                                    name = name,
                                    description = doc.getString("description").orEmpty()
                                )
                            }
                        }
                    }

                    snapshot.documents.forEach { doc ->
                        val st = doc.getString("status").orEmpty()
                        if (st != STATUS_TOPIC_META && st != STATUS_USER_META) {
                            val topic = doc.getString("topicName").orEmpty().trim()
                            if (topic.isNotBlank() && !map.containsKey(topic.lowercase())) {
                                map[topic.lowercase()] = TopicItem(
                                    id = "auto_$topic",
                                    name = topic,
                                    description = "Chủ đề từ bộ đề hiện có"
                                )
                            }
                        }
                    }

                    map.values.sortedBy { it.name.lowercase() }
                })
            }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

    fun saveTopic(
        topicId: String,
        name: String,
        description: String,
        callback: (Result<Unit>) -> Unit
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            callback(Result.failure(IllegalArgumentException("Tên chủ đề không được để trống")))
            return
        }
        val ref = if (topicId.isBlank() || topicId.startsWith("auto_")) {
            db.collection("topics").document()
        } else {
            db.collection("topics").document(topicId)
        }
        val data = mapOf(
            "id" to ref.id,
            "name" to cleanName,
            "description" to description.trim()
        )
        ref.set(data, SetOptions.merge())
            .addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener {
                val uid = auth.currentUser?.uid.orEmpty()
                val fallbackRef = if (topicId.isNotBlank() && !topicId.startsWith("auto_")) {
                    db.collection("quizzes").document(topicId)
                } else {
                    db.collection("quizzes").document("topic_meta_${cleanName.lowercase().hashCode()}")
                }
                val fallbackData = mapOf(
                    "id" to fallbackRef.id,
                    "ownerId" to uid,
                    "title" to cleanName,
                    "topicName" to cleanName,
                    "description" to description.trim(),
                    "status" to STATUS_TOPIC_META
                )
                fallbackRef.set(fallbackData, SetOptions.merge())
                    .addOnSuccessListener { callback(Result.success(Unit)) }
                    .addOnFailureListener { err -> callback(Result.failure(err)) }
            }
    }

    fun deleteTopic(topicId: String, callback: (Result<Unit>) -> Unit) {
        if (topicId.startsWith("auto_")) {
            callback(Result.success(Unit))
            return
        }
        db.collection("topics")
            .document(topicId)
            .delete()
            .addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener {
                db.collection("quizzes")
                    .document(topicId)
                    .delete()
                    .addOnSuccessListener { callback(Result.success(Unit)) }
                    .addOnFailureListener { err -> callback(Result.failure(err)) }
            }
    }

    fun getAllUsers(callback: (Result<List<ManagedUser>>) -> Unit) {
        db.collection("users")
            .get()
            .addOnSuccessListener { snapshot ->
                val result = runCatching {
                    snapshot.documents.map { doc ->
                        ManagedUser(
                            uid = doc.id,
                            fullName = doc.getString("fullName")
                                ?: doc.getString("name")
                                ?: "(Chưa đặt tên)",
                            email = doc.getString("email").orEmpty(),
                            role = doc.getString("role") ?: "student",
                            isLocked = doc.getBoolean("isLocked") ?: false
                        )
                    }.sortedBy { it.fullName.lowercase() }
                }
                callback(result)
            }
            .addOnFailureListener {
                loadUsersFallback(callback)
            }
    }

    private fun loadUsersFallback(callback: (Result<List<ManagedUser>>) -> Unit) {
        val currentUser = auth.currentUser
        val usersMap = linkedMapOf<String, ManagedUser>()

        if (currentUser != null) {
            usersMap[currentUser.uid] = ManagedUser(
                uid = currentUser.uid,
                fullName = currentUser.displayName?.takeIf { it.isNotBlank() }
                    ?: currentUser.email?.substringBefore("@") ?: "Giảng viên",
                email = currentUser.email.orEmpty(),
                role = "teacher",
                isLocked = false
            )
        }

        db.collection("results")
            .get()
            .addOnSuccessListener { resultSnap ->
                // Sắp xếp theo thời gian mới nhất để luôn lấy tên cập nhật mới nhất của học sinh
                val sortedDocs = resultSnap.documents.sortedByDescending {
                    it.getTimestamp("submittedAt")?.seconds ?: 0L
                }
                sortedDocs.forEach { doc ->
                    if (doc.getString("recordType") == "COMMENT") return@forEach
                    val studentId = doc.getString("userId").orEmpty()
                    if (studentId.isNotBlank() && !usersMap.containsKey(studentId)) {
                        val name = doc.getString("userName").orEmpty()
                            .ifBlank { "Học sinh #${studentId.take(5)}" }
                        usersMap[studentId] = ManagedUser(
                            uid = studentId,
                            fullName = name,
                            email = "ID: ${studentId.take(8)}...",
                            role = "student",
                            isLocked = false
                        )
                    }
                }

                db.collection("quizzes")
                    .whereEqualTo("status", STATUS_USER_META)
                    .get()
                    .addOnSuccessListener { metaSnap ->
                        metaSnap.documents.forEach { doc ->
                            val targetUid = doc.getString("title").orEmpty()
                            if (targetUid.isNotBlank()) {
                                val existingUser = usersMap[targetUid]
                                val savedRole = doc.getString("topicName").orEmpty()
                                    .ifBlank { existingUser?.role ?: "student" }
                                val savedLocked = doc.getBoolean("rankingEnabled")
                                    ?: existingUser?.isLocked ?: false
                                val savedName = doc.getString("description").orEmpty().trim()
                                    .ifBlank { existingUser?.fullName ?: "Người dùng #${targetUid.take(5)}" }
                                usersMap[targetUid] = ManagedUser(
                                    uid = targetUid,
                                    fullName = savedName,
                                    email = existingUser?.email ?: "ID: ${targetUid.take(8)}...",
                                    role = savedRole,
                                    isLocked = savedLocked
                                )
                            }
                        }
                        callback(Result.success(usersMap.values.sortedBy { it.fullName.lowercase() }))
                    }
                    .addOnFailureListener {
                        callback(Result.success(usersMap.values.sortedBy { it.fullName.lowercase() }))
                    }
            }
            .addOnFailureListener { callback(Result.failure(it)) }
    }

    fun updateUserRole(uid: String, newRole: String, callback: (Result<Unit>) -> Unit) {
        db.collection("users")
            .document(uid)
            .set(mapOf("role" to newRole), SetOptions.merge())
            .addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener {
                saveUserMetaFallback(uid = uid, role = newRole, isLocked = null, callback = callback)
            }
    }

    fun setUserLocked(uid: String, locked: Boolean, callback: (Result<Unit>) -> Unit) {
        db.collection("users")
            .document(uid)
            .set(mapOf("isLocked" to locked), SetOptions.merge())
            .addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener {
                saveUserMetaFallback(uid = uid, role = null, isLocked = locked, callback = callback)
            }
    }

    private fun saveUserMetaFallback(
        uid: String,
        role: String?,
        isLocked: Boolean?,
        callback: (Result<Unit>) -> Unit
    ) {
        val ownerUid = auth.currentUser?.uid.orEmpty()
        val docRef = db.collection("quizzes").document("user_meta_$uid")
        val data = mutableMapOf<String, Any>(
            "id" to docRef.id,
            "ownerId" to ownerUid,
            "title" to uid,
            "status" to STATUS_USER_META
        )
        if (role != null) data["topicName"] = role
        if (isLocked != null) data["rankingEnabled"] = isLocked

        docRef.set(data, SetOptions.merge())
            .addOnSuccessListener { callback(Result.success(Unit)) }
            .addOnFailureListener { err -> callback(Result.failure(err)) }
    }

    fun getTopicStatistics(
        ownerUid: String,
        callback: (Result<List<TopicStatSummary>>) -> Unit
    ) {
        getQuizzesByOwner(ownerUid) { quizRes ->
            quizRes.onFailure { callback(Result.failure(it)) }
            quizRes.onSuccess { quizzes ->
                db.collection("results")
                    .whereEqualTo("teacherUid", ownerUid)
                    .get()
                    .addOnSuccessListener { snapshot ->
                        val results = snapshot.documents
                            .filter { it.getString("recordType") != "COMMENT" }
                            .mapNotNull { doc -> doc.toObject(QuizResult::class.java) }
                        val quizTopicMap = quizzes.associate { it.id to it.topicName.ifBlank { "Chưa phân loại" } }
                        val groupedByTopic = quizzes.groupBy { it.topicName.ifBlank { "Chưa phân loại" } }

                        val summaries = groupedByTopic.map { (topic, topicQuizzes) ->
                            val topicQuizIds = topicQuizzes.map { it.id }.toSet()
                            val topicResults = results.filter {
                                it.quizId in topicQuizIds ||
                                        quizTopicMap[it.quizId] == topic ||
                                        it.topicName == topic
                            }
                            TopicStatSummary(
                                topicName = topic,
                                quizCount = topicQuizzes.size,
                                attemptCount = topicResults.size,
                                avgScore = if (topicResults.isEmpty()) 0.0 else topicResults.map { it.score }.average(),
                                highestScore = topicResults.maxOfOrNull { it.score } ?: 0.0
                            )
                        }.sortedByDescending { it.attemptCount }

                        callback(Result.success(summaries))
                    }
                    .addOnFailureListener { callback(Result.failure(it)) }
            }
        }
    }
}