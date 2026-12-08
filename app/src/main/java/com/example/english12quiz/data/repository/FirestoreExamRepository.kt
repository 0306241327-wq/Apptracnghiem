package com.example.english12quiz.data.repository

import android.os.SystemClock
import com.example.english12quiz.data.model.ExamOption
import com.example.english12quiz.data.model.ExamQuestion
import com.example.english12quiz.data.model.Question
import com.example.english12quiz.data.model.Quiz
import com.example.english12quiz.data.remote.BasicIdResponse
import com.example.english12quiz.data.remote.RetrofitClient
import com.example.english12quiz.data.remote.SubmitResultRequest
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import java.util.Random
import java.util.UUID

data class LoadedExam(
    val quiz: Quiz,
    val questions: List<ExamQuestion>
)

data class SubmittedExam(
    val resultId: String,
    val quizTitle: String,
    val score: Double,
    val correctCount: Int,
    val wrongCount: Int,
    val unansweredCount: Int,
    val totalQuestions: Int,
    val answeredCount: Int,
    val durationSeconds: Long,
    val timeUp: Boolean
)

class FirestoreExamRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    companion object {
        private val examStartElapsedMs = mutableMapOf<String, Long>()
    }

    fun loadExam(quizId: String, callback: (Result<LoadedExam>) -> Unit) {
        if (quizId.isBlank()) {
            callback(Result.failure(IllegalArgumentException("Thiếu mã đề thi")))
            return
        }
        if (auth.currentUser == null) {
            callback(Result.failure(IllegalStateException("Bạn chưa đăng nhập")))
            return
        }

        RetrofitClient.api.getQuizById(quizId).enqueue(object : Callback<Quiz> {
            override fun onResponse(call: Call<Quiz>, response: Response<Quiz>) {
                val parsed = response.body()
                if (!response.isSuccessful || parsed == null) {
                    callback(Result.failure(IllegalStateException("Không tìm thấy đề thi trên server")))
                    return
                }
                if (!parsed.status.trim().equals(Quiz.LIVE, ignoreCase = true)) {
                    callback(Result.failure(IllegalStateException("Đề thi chưa được mở")))
                    return
                }
                val quiz = parsed.copy(id = parsed.id.ifBlank { quizId })

                RetrofitClient.api.getQuestions(quizId).enqueue(object : Callback<List<Question>> {
                    override fun onResponse(
                        call: Call<List<Question>>,
                        qResponse: Response<List<Question>>
                    ) {
                        if (!qResponse.isSuccessful) {
                            callback(Result.failure(IllegalStateException("Lỗi tải câu hỏi (${qResponse.code()})")))
                            return
                        }
                        callback(runCatching {
                            val rawQuestions = qResponse.body().orEmpty()
                            // Tạo bộ sinh ngẫu nhiên riêng biệt cho từng thiết bị & từng lượt thi
                            val deviceRandom = Random(
                                System.nanoTime() xor UUID.randomUUID().mostSignificantBits
                            )
                            val optionKeys = listOf("A", "B", "C", "D")

                            val questions = rawQuestions.map { question ->
                                if (question.text.isBlank() ||
                                    question.correctAnswer !in optionKeys ||
                                    listOf(question.optionA, question.optionB, question.optionC, question.optionD)
                                        .any { it.isBlank() }
                                ) {
                                    throw IllegalStateException("Dữ liệu câu hỏi ${question.id} không hợp lệ")
                                }

                                // Tráo ngẫu nhiên 4 phương án và gán lại nhãn A, B, C, D theo thứ tự mới
                                val shuffledPairs = listOf(
                                    "A" to question.optionA,
                                    "B" to question.optionB,
                                    "C" to question.optionC,
                                    "D" to question.optionD
                                ).shuffled(deviceRandom)

                                val shuffledOptions = shuffledPairs.mapIndexed { index, pair ->
                                    ExamOption(optionKeys[index], pair.second)
                                }
                                val newCorrectIndex = shuffledPairs.indexOfFirst {
                                    it.first == question.correctAnswer
                                }
                                val newCorrectAnswer = if (newCorrectIndex in optionKeys.indices) {
                                    optionKeys[newCorrectIndex]
                                } else {
                                    question.correctAnswer
                                }

                                ExamQuestion(
                                    id = question.id,
                                    text = question.text,
                                    options = shuffledOptions,
                                    correctAnswer = newCorrectAnswer
                                )
                            }

                            if (questions.isEmpty()) {
                                throw IllegalStateException("Đề thi chưa có câu hỏi")
                            }
                            examStartElapsedMs[quiz.id] = SystemClock.elapsedRealtime()

                            // Luôn tráo thứ tự câu hỏi trên mỗi thiết bị
                            LoadedExam(
                                quiz = quiz,
                                questions = questions.shuffled(deviceRandom)
                            )
                        })
                    }

                    override fun onFailure(call: Call<List<Question>>, t: Throwable) {
                        callback(Result.failure(Exception("Lỗi kết nối API: ${t.message}")))
                    }
                })
            }

            override fun onFailure(call: Call<Quiz>, t: Throwable) {
                callback(Result.failure(Exception("Lỗi kết nối API: ${t.message}")))
            }
        })
    }

    fun submitExam(
        exam: LoadedExam,
        selected: Map<String, String>,
        timeUp: Boolean,
        resultId: String,
        durationSeconds: Long = -1L,
        callback: (Result<SubmittedExam>) -> Unit
    ) {
        val user = auth.currentUser
        if (user == null) {
            callback(Result.failure(IllegalStateException("Phiên đăng nhập đã hết")))
            return
        }

        val total = exam.questions.size
        val answered = exam.questions.count { !selected[it.id].isNullOrBlank() }
        val correct = exam.questions.count { q ->
            val chosen = selected[q.id]
            !chosen.isNullOrBlank() && chosen == q.correctAnswer
        }
        val unanswered = (total - answered).coerceAtLeast(0)
        val wrong = (answered - correct).coerceAtLeast(0)
        val score = kotlin.math.round(correct * 1000.0 / total) / 100.0

        val startMs = examStartElapsedMs.remove(exam.quiz.id)
        val actualDurationSeconds = when {
            durationSeconds >= 0L -> durationSeconds
            startMs != null -> ((SystemClock.elapsedRealtime() - startMs) / 1000L).coerceAtLeast(1L)
            else -> 0L
        }

        val displayName = user.displayName?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore('@')
            ?: "Học sinh"

        val request = SubmitResultRequest(
            quizId = exam.quiz.id,
            quizTitle = exam.quiz.title,
            topicName = exam.quiz.topicName,
            rankingEnabled = exam.quiz.rankingEnabled,
            teacherUid = exam.quiz.ownerId,
            userId = user.uid,
            userName = displayName,
            score = score,
            correctCount = correct,
            wrongCount = wrong,
            unansweredCount = unanswered,
            totalQuestions = total,
            answeredCount = answered,
            durationSeconds = actualDurationSeconds,
            timeUp = timeUp
        )

        RetrofitClient.api.submitResult(request).enqueue(object : Callback<BasicIdResponse> {
            override fun onResponse(call: Call<BasicIdResponse>, response: Response<BasicIdResponse>) {
                if (response.isSuccessful) {
                    val savedId = response.body()?.id?.takeIf { it.isNotBlank() } ?: resultId
                    callback(
                        Result.success(
                            SubmittedExam(
                                resultId = savedId,
                                quizTitle = exam.quiz.title,
                                score = score,
                                correctCount = correct,
                                wrongCount = wrong,
                                unansweredCount = unanswered,
                                totalQuestions = total,
                                answeredCount = answered,
                                durationSeconds = actualDurationSeconds,
                                timeUp = timeUp
                            )
                        )
                    )
                } else {
                    callback(Result.failure(Exception("Lưu kết quả thất bại (${response.code()})")))
                }
            }

            override fun onFailure(call: Call<BasicIdResponse>, t: Throwable) {
                callback(Result.failure(Exception("Lỗi kết nối API: ${t.message}")))
            }
        })
    }

    fun newResultId(): String = UUID.randomUUID().toString()
}