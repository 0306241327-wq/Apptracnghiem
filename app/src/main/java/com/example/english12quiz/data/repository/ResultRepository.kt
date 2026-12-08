package com.example.english12quiz.data.repository

import com.example.english12quiz.data.remote.AddCommentRequest
import com.example.english12quiz.data.remote.ApiQuizCommentDto
import com.example.english12quiz.data.remote.ApiQuizResultDto
import com.example.english12quiz.data.remote.BasicIdResponse
import com.example.english12quiz.data.remote.ReportCommentRequest
import com.example.english12quiz.data.remote.RetrofitClient
import com.example.english12quiz.data.remote.ToggleLikeRequest
import com.example.english12quiz.data.remote.ToggleLikeResponse
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

data class QuizResult(
    val id: String = "",
    val quizId: String = "",
    val quizTitle: String = "",
    val topicName: String = "",
    val teacherUid: String = "",
    val userId: String = "",
    val userName: String = "",
    val score: Double = 0.0,
    val correctCount: Int = 0,
    val wrongCount: Int = 0,
    val unansweredCount: Int = 0,
    val totalQuestions: Int = 0,
    val answeredCount: Int = 0,
    val durationSeconds: Long = 0L,
    val rankingEnabled: Boolean = false,
    val timeUp: Boolean = false,
    val submittedAt: Timestamp? = null
)

data class QuizComment(
    val id: String = "",
    val quizId: String = "",
    val parentId: String = "",
    val topicName: String = "",
    val userId: String = "",
    val userName: String = "",
    val userRole: String = "student",
    val rating: Int = 5,
    val content: String = "",
    val likeCount: Int = 0,
    val isLiked: Boolean = false,
    val reportCount: Int = 0,
    val createdAt: Timestamp? = null
)

data class QuizStats(
    val attemptCount: Int = 0,
    val avgScore: Double = 0.0,
    val highestScore: Double = 0.0,
    val lowestScore: Double = 0.0
)

class ResultRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance(),
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {
    private fun toTimestamp(rawTime: Long): Timestamp? {
        if (rawTime <= 0L) return null
        val sec = if (rawTime > 1_000_000_000_000L) rawTime / 1000L else rawTime
        return Timestamp(sec, 0)
    }

    private fun ApiQuizResultDto.toModel(): QuizResult = QuizResult(
        id = id,
        quizId = quizId,
        quizTitle = quizTitle,
        topicName = topicName,
        teacherUid = teacherUid,
        userId = userId,
        userName = userName,
        score = score,
        correctCount = correctCount,
        wrongCount = wrongCount,
        unansweredCount = unansweredCount,
        totalQuestions = totalQuestions,
        answeredCount = answeredCount,
        durationSeconds = durationSeconds,
        rankingEnabled = rankingEnabled,
        timeUp = timeUp,
        submittedAt = toTimestamp(submittedAt)
    )

    private fun ApiQuizCommentDto.toModel(): QuizComment = QuizComment(
        id = id,
        quizId = quizId,
        parentId = parentId,
        topicName = topicName,
        userId = userId,
        userName = userName,
        userRole = userRole,
        rating = rating,
        content = content,
        likeCount = likeCount,
        isLiked = isLiked,
        reportCount = reportCount,
        createdAt = toTimestamp(createdAt)
    )

    fun getByQuiz(quizId: String, callback: (Result<List<QuizResult>>) -> Unit) {
        if (auth.currentUser == null) {
            callback(Result.failure(IllegalStateException("Bạn chưa đăng nhập")))
            return
        }

        RetrofitClient.api.getResultsByQuiz(quizId).enqueue(object : Callback<List<ApiQuizResultDto>> {
            override fun onResponse(
                call: Call<List<ApiQuizResultDto>>,
                response: Response<List<ApiQuizResultDto>>
            ) {
                if (response.isSuccessful) {
                    val list = response.body().orEmpty()
                        .map { it.toModel() }
                        .sortedByDescending { it.score }
                    callback(Result.success(list))
                } else {
                    callback(Result.failure(Exception("Lỗi tải kết quả (${response.code()})")))
                }
            }

            override fun onFailure(call: Call<List<ApiQuizResultDto>>, t: Throwable) {
                callback(Result.failure(Exception("Lỗi kết nối API: ${t.message}")))
            }
        })
    }

    fun getQuizStats(quizId: String, callback: (Result<QuizStats>) -> Unit) {
        RetrofitClient.api.getQuizStats(quizId).enqueue(object : Callback<QuizStats> {
            override fun onResponse(call: Call<QuizStats>, response: Response<QuizStats>) {
                if (response.isSuccessful) {
                    callback(Result.success(response.body() ?: QuizStats()))
                } else {
                    callback(Result.failure(Exception("Lỗi tải thống kê (${response.code()})")))
                }
            }

            override fun onFailure(call: Call<QuizStats>, t: Throwable) {
                callback(Result.failure(Exception("Lỗi kết nối API: ${t.message}")))
            }
        })
    }

    fun getByCurrentUser(callback: (Result<List<QuizResult>>) -> Unit) {
        val uid = auth.currentUser?.uid
        if (uid == null) {
            callback(Result.failure(IllegalStateException("Bạn chưa đăng nhập")))
            return
        }

        RetrofitClient.api.getResultsByUser(uid).enqueue(object : Callback<List<ApiQuizResultDto>> {
            override fun onResponse(
                call: Call<List<ApiQuizResultDto>>,
                response: Response<List<ApiQuizResultDto>>
            ) {
                if (response.isSuccessful) {
                    val list = response.body().orEmpty()
                        .map { it.toModel() }
                        .sortedByDescending { it.submittedAt?.seconds ?: 0L }
                    callback(Result.success(list))
                } else {
                    callback(Result.failure(Exception("Lỗi tải lịch sử làm bài (${response.code()})")))
                }
            }

            override fun onFailure(call: Call<List<ApiQuizResultDto>>, t: Throwable) {
                callback(Result.failure(Exception("Lỗi kết nối API: ${t.message}")))
            }
        })
    }

    fun getLeaderboard(
        topicName: String? = null,
        period: String = "ALL",
        callback: (Result<List<QuizResult>>) -> Unit
    ) {
        val nowSeconds = System.currentTimeMillis() / 1000L
        val minSeconds = when (period) {
            "WEEK" -> nowSeconds - 7L * 24 * 3600
            "MONTH" -> nowSeconds - 30L * 24 * 3600
            else -> 0L
        }

        RetrofitClient.api.getAllResults().enqueue(object : Callback<List<ApiQuizResultDto>> {
            override fun onResponse(
                call: Call<List<ApiQuizResultDto>>,
                response: Response<List<ApiQuizResultDto>>
            ) {
                if (!response.isSuccessful) {
                    callback(Result.failure(Exception("Lỗi tải bảng xếp hạng (${response.code()})")))
                    return
                }

                val rawResults = response.body().orEmpty()
                    .map { it.toModel() }
                    .filter { r ->
                        val topicMatch = topicName.isNullOrBlank() ||
                                topicName.equals("Tất cả", ignoreCase = true) ||
                                r.topicName.equals(topicName, ignoreCase = true)
                        val timeMatch = (r.submittedAt?.seconds ?: nowSeconds) >= minSeconds
                        topicMatch && timeMatch
                    }

                val cur = auth.currentUser
                val leaderboard = rawResults
                    .groupBy { it.userId.ifBlank { it.userName } }
                    .map { (_, userResults) ->
                        val newestResult = userResults.maxByOrNull { it.submittedAt?.seconds ?: 0L }!!
                        val best = userResults.maxByOrNull { it.score }!!
                        val resolvedName = if (cur != null && best.userId == cur.uid && !cur.displayName.isNullOrBlank()) {
                            cur.displayName!!
                        } else {
                            newestResult.userName.takeIf { it.isNotBlank() } ?: best.userName
                        }
                        best.copy(
                            userName = resolvedName,
                            score = userResults.sumOf { it.score }
                        )
                    }
                    .sortedByDescending { it.score }

                callback(Result.success(leaderboard))
            }

            override fun onFailure(call: Call<List<ApiQuizResultDto>>, t: Throwable) {
                callback(Result.failure(Exception("Lỗi kết nối API: ${t.message}")))
            }
        })
    }

    fun getComments(quizId: String, callback: (Result<List<QuizComment>>) -> Unit) {
        val uid = auth.currentUser?.uid.orEmpty()
        RetrofitClient.api.getQuizComments(quizId, uid).enqueue(object : Callback<List<ApiQuizCommentDto>> {
            override fun onResponse(
                call: Call<List<ApiQuizCommentDto>>,
                response: Response<List<ApiQuizCommentDto>>
            ) {
                if (response.isSuccessful) {
                    val list = response.body().orEmpty()
                        .map { it.toModel() }
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                    callback(Result.success(list))
                } else {
                    callback(Result.failure(Exception("Lỗi tải bình luận (${response.code()})")))
                }
            }

            override fun onFailure(call: Call<List<ApiQuizCommentDto>>, t: Throwable) {
                callback(Result.failure(Exception("Lỗi kết nối API: ${t.message}")))
            }
        })
    }

    fun addComment(
        quizId: String,
        topicName: String,
        rating: Int,
        content: String,
        parentId: String? = null,
        callback: (Result<Unit>) -> Unit
    ) {
        val user = auth.currentUser
        val safeRating = rating.coerceIn(1, 5)
        val cleanContent = content.trim()
        val displayName = user?.displayName?.takeIf { it.isNotBlank() }
            ?: user?.email?.substringBefore("@") ?: "Học sinh"

        val body = AddCommentRequest(
            parentId = parentId,
            topicName = topicName,
            userId = user?.uid ?: "0",
            userName = displayName,
            rating = safeRating,
            content = cleanContent
        )

        RetrofitClient.api.addQuizComment(quizId, body).enqueue(object : Callback<BasicIdResponse> {
            override fun onResponse(call: Call<BasicIdResponse>, response: Response<BasicIdResponse>) {
                if (response.isSuccessful) {
                    callback(Result.success(Unit))
                } else {
                    callback(Result.failure(Exception("Gửi đánh giá thất bại (${response.code()})")))
                }
            }

            override fun onFailure(call: Call<BasicIdResponse>, t: Throwable) {
                callback(Result.failure(Exception("Lỗi kết nối API: ${t.message}")))
            }
        })
    }

    fun toggleCommentLike(commentId: String, callback: (Result<ToggleLikeResponse>) -> Unit) {
        val uid = auth.currentUser?.uid ?: "0"
        RetrofitClient.api.toggleCommentLike(commentId, ToggleLikeRequest(uid))
            .enqueue(object : Callback<ToggleLikeResponse> {
                override fun onResponse(
                    call: Call<ToggleLikeResponse>,
                    response: Response<ToggleLikeResponse>
                ) {
                    val body = response.body()
                    if (response.isSuccessful && body != null) {
                        callback(Result.success(body))
                    } else {
                        callback(Result.failure(Exception("Lỗi thao tác thích (${response.code()})")))
                    }
                }

                override fun onFailure(call: Call<ToggleLikeResponse>, t: Throwable) {
                    callback(Result.failure(Exception("Lỗi kết nối API: ${t.message}")))
                }
            })
    }

    fun reportComment(commentId: String, reason: String, callback: (Result<Unit>) -> Unit) {
        val user = auth.currentUser
        val displayName = user?.displayName?.takeIf { it.isNotBlank() }
            ?: user?.email?.substringBefore("@") ?: "Người dùng"

        val body = ReportCommentRequest(
            userId = user?.uid ?: "0",
            userName = displayName,
            reason = reason
        )

        RetrofitClient.api.reportComment(commentId, body)
            .enqueue(object : Callback<BasicIdResponse> {
                override fun onResponse(
                    call: Call<BasicIdResponse>,
                    response: Response<BasicIdResponse>
                ) {
                    if (response.isSuccessful) {
                        callback(Result.success(Unit))
                    } else {
                        callback(Result.failure(Exception("Gửi báo cáo thất bại (${response.code()})")))
                    }
                }

                override fun onFailure(call: Call<BasicIdResponse>, t: Throwable) {
                    callback(Result.failure(Exception("Lỗi kết nối API: ${t.message}")))
                }
            })
    }
}