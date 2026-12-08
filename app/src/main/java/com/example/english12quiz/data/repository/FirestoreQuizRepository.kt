package com.example.english12quiz.data.repository

import com.example.english12quiz.data.model.Quiz
import com.example.english12quiz.data.remote.RetrofitClient
import com.google.firebase.firestore.FirebaseFirestore
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class FirestoreQuizRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) : QuizRepository {

    private fun isQuizLive(status: String): Boolean {
        val normalized = status.trim()
        return normalized.equals(Quiz.LIVE, ignoreCase = true) ||
                normalized.equals("LIVE", ignoreCase = true)
    }

    // Lấy toàn bộ bộ đề giáo viên đã mở từ MySQL API.
    override fun getAvailableQuizzes(callback: (Result<List<Quiz>>) -> Unit) {
        RetrofitClient.api.getLiveQuizzes().enqueue(object : Callback<List<Quiz>> {
            override fun onResponse(call: Call<List<Quiz>>, response: Response<List<Quiz>>) {
                if (response.isSuccessful) {
                    val quizzes = response.body().orEmpty()
                        .filter { isQuizLive(it.status) }
                        .sortedWith(
                            compareByDescending<Quiz> { it.createdAt }
                                .thenBy { it.title.lowercase() }
                        )
                    callback(Result.success(quizzes))
                } else {
                    callback(Result.failure(Exception("Lỗi server (${response.code()})")))
                }
            }

            override fun onFailure(call: Call<List<Quiz>>, t: Throwable) {
                callback(Result.failure(Exception("Không kết nối được API: ${t.message}")))
            }
        })
    }

    // Lấy chi tiết bộ đề từ MySQL API khi mở màn hình Trước khi thi.
    fun getLiveQuiz(
        quizId: String,
        callback: (Result<Quiz>) -> Unit
    ) {
        if (quizId.isBlank()) {
            callback(Result.failure(IllegalArgumentException("Thiếu mã đề thi")))
            return
        }

        RetrofitClient.api.getQuizById(quizId).enqueue(object : Callback<Quiz> {
            override fun onResponse(call: Call<Quiz>, response: Response<Quiz>) {
                val quiz = response.body()
                if (!response.isSuccessful || quiz == null) {
                    val msg = if (response.code() == 404) {
                        "Đề thi không tồn tại"
                    } else {
                        "Lỗi tải đề thi (${response.code()})"
                    }
                    callback(Result.failure(IllegalStateException(msg)))
                    return
                }

                if (!isQuizLive(quiz.status)) {
                    callback(Result.failure(IllegalStateException("Đề thi chưa mở hoặc đã đóng")))
                    return
                }

                callback(Result.success(quiz.copy(id = quiz.id.ifBlank { quizId })))
            }

            override fun onFailure(call: Call<Quiz>, t: Throwable) {
                callback(Result.failure(Exception("Không kết nối được API: ${t.message}")))
            }
        })
    }
}