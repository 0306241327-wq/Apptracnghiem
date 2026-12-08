package com.example.english12quiz.data.repository

import com.example.english12quiz.data.model.Question
import com.example.english12quiz.data.model.Quiz
import com.example.english12quiz.data.remote.ApiTopicStat
import com.example.english12quiz.data.remote.BasicIdResponse
import com.example.english12quiz.data.remote.RetrofitClient
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class ApiTeacherQuizRepository {

    fun getQuizzesByOwner(ownerId: String, callback: (Result<List<Quiz>>) -> Unit) {
        RetrofitClient.api.getTeacherQuizzes().enqueue(object : Callback<List<Quiz>> {
            override fun onResponse(call: Call<List<Quiz>>, response: Response<List<Quiz>>) {
                if (response.isSuccessful) {
                    callback(Result.success(response.body().orEmpty()))
                } else {
                    callback(Result.failure(Exception("Lỗi tải đề (${response.code()})")))
                }
            }

            override fun onFailure(call: Call<List<Quiz>>, t: Throwable) {
                callback(Result.failure(Exception("Lỗi kết nối API: ${t.message}")))
            }
        })
    }

    fun getQuiz(quizId: String, callback: (Result<Quiz>) -> Unit) {
        RetrofitClient.api.getQuizById(quizId).enqueue(object : Callback<Quiz> {
            override fun onResponse(call: Call<Quiz>, response: Response<Quiz>) {
                val body = response.body()
                if (response.isSuccessful && body != null) {
                    callback(Result.success(body))
                } else {
                    callback(Result.failure(Exception("Không tìm thấy đề thi (${response.code()})")))
                }
            }

            override fun onFailure(call: Call<Quiz>, t: Throwable) {
                callback(Result.failure(Exception("Lỗi kết nối API: ${t.message}")))
            }
        })
    }

    fun saveQuiz(quiz: Quiz, ownerId: String, callback: (Result<String>) -> Unit) {
        val payload = quiz.copy(ownerId = ownerId)
        RetrofitClient.api.saveQuiz(payload).enqueue(object : Callback<BasicIdResponse> {
            override fun onResponse(call: Call<BasicIdResponse>, response: Response<BasicIdResponse>) {
                val id = response.body()?.id
                if (response.isSuccessful && !id.isNullOrBlank()) {
                    callback(Result.success(id))
                } else {
                    callback(Result.failure(Exception("Lưu đề thất bại (${response.code()})")))
                }
            }

            override fun onFailure(call: Call<BasicIdResponse>, t: Throwable) {
                callback(Result.failure(Exception("Lỗi kết nối API: ${t.message}")))
            }
        })
    }

    fun setStatus(quizId: String, status: String, callback: (Result<Unit>) -> Unit) {
        RetrofitClient.api.updateQuizStatus(quizId, mapOf("status" to status))
            .enqueue(simpleUnitCallback(callback))
    }

    fun deleteQuiz(quizId: String, callback: (Result<Unit>) -> Unit) {
        RetrofitClient.api.deleteQuiz(quizId).enqueue(simpleUnitCallback(callback))
    }

    fun getQuestions(quizId: String, withKey: Boolean = true, callback: (Result<List<Question>>) -> Unit) {
        RetrofitClient.api.getQuestions(quizId).enqueue(object : Callback<List<Question>> {
            override fun onResponse(call: Call<List<Question>>, response: Response<List<Question>>) {
                if (response.isSuccessful) {
                    callback(Result.success(response.body().orEmpty()))
                } else {
                    callback(Result.failure(Exception("Lỗi tải câu hỏi (${response.code()})")))
                }
            }

            override fun onFailure(call: Call<List<Question>>, t: Throwable) {
                callback(Result.failure(Exception("Lỗi kết nối API: ${t.message}")))
            }
        })
    }

    fun addQuestion(quizId: String, question: Question, callback: (Result<String>) -> Unit) {
        RetrofitClient.api.addQuestion(quizId, question).enqueue(object : Callback<BasicIdResponse> {
            override fun onResponse(call: Call<BasicIdResponse>, response: Response<BasicIdResponse>) {
                if (response.isSuccessful) {
                    callback(Result.success(response.body()?.id.orEmpty()))
                } else {
                    callback(Result.failure(Exception("Thêm câu hỏi thất bại (${response.code()})")))
                }
            }

            override fun onFailure(call: Call<BasicIdResponse>, t: Throwable) {
                callback(Result.failure(Exception("Lỗi kết nối API: ${t.message}")))
            }
        })
    }

    fun updateQuestion(quizId: String, question: Question, callback: (Result<Unit>) -> Unit) {
        RetrofitClient.api.updateQuestion(quizId, question.id, question)
            .enqueue(simpleUnitCallback(callback))
    }

    fun deleteQuestion(quizId: String, questionId: String, callback: (Result<Unit>) -> Unit) {
        RetrofitClient.api.deleteQuestion(quizId, questionId)
            .enqueue(simpleUnitCallback(callback))
    }

    fun getTopics(callback: (Result<List<TopicItem>>) -> Unit) {
        RetrofitClient.api.getTopics().enqueue(object : Callback<List<TopicItem>> {
            override fun onResponse(call: Call<List<TopicItem>>, response: Response<List<TopicItem>>) {
                if (response.isSuccessful) {
                    callback(Result.success(response.body().orEmpty()))
                } else {
                    callback(Result.failure(Exception("Lỗi tải chủ đề (${response.code()})")))
                }
            }

            override fun onFailure(call: Call<List<TopicItem>>, t: Throwable) {
                callback(Result.failure(Exception("Lỗi kết nối API: ${t.message}")))
            }
        })
    }

    fun saveTopic(topicId: String, name: String, description: String, callback: (Result<Unit>) -> Unit) {
        val body = mapOf("id" to topicId, "name" to name, "description" to description)
        RetrofitClient.api.saveTopic(body).enqueue(simpleUnitCallback(callback))
    }

    fun deleteTopic(topicId: String, callback: (Result<Unit>) -> Unit) {
        RetrofitClient.api.deleteTopic(topicId).enqueue(simpleUnitCallback(callback))
    }

    fun getAllUsers(callback: (Result<List<ManagedUser>>) -> Unit) {
        RetrofitClient.api.getAllUsers().enqueue(object : Callback<List<ManagedUser>> {
            override fun onResponse(call: Call<List<ManagedUser>>, response: Response<List<ManagedUser>>) {
                if (response.isSuccessful) {
                    callback(Result.success(response.body().orEmpty()))
                } else {
                    callback(Result.failure(Exception("Lỗi tải người dùng (${response.code()})")))
                }
            }

            override fun onFailure(call: Call<List<ManagedUser>>, t: Throwable) {
                callback(Result.failure(Exception("Lỗi kết nối API: ${t.message}")))
            }
        })
    }

    fun updateUserRole(uid: String, role: String, callback: (Result<Unit>) -> Unit) {
        RetrofitClient.api.updateUserRole(uid, mapOf("role" to role))
            .enqueue(simpleUnitCallback(callback))
    }

    fun setUserLocked(uid: String, isLocked: Boolean, callback: (Result<Unit>) -> Unit) {
        RetrofitClient.api.setUserLocked(uid, mapOf("isLocked" to isLocked))
            .enqueue(simpleUnitCallback(callback))
    }

    fun getTopicStatistics(ownerId: String, callback: (Result<List<ApiTopicStat>>) -> Unit) {
        RetrofitClient.api.getTopicStatistics().enqueue(object : Callback<List<ApiTopicStat>> {
            override fun onResponse(call: Call<List<ApiTopicStat>>, response: Response<List<ApiTopicStat>>) {
                if (response.isSuccessful) {
                    callback(Result.success(response.body().orEmpty()))
                } else {
                    callback(Result.failure(Exception("Lỗi tải thống kê (${response.code()})")))
                }
            }

            override fun onFailure(call: Call<List<ApiTopicStat>>, t: Throwable) {
                callback(Result.failure(Exception("Lỗi kết nối API: ${t.message}")))
            }
        })
    }

    private fun simpleUnitCallback(callback: (Result<Unit>) -> Unit) = object : Callback<BasicIdResponse> {
        override fun onResponse(call: Call<BasicIdResponse>, response: Response<BasicIdResponse>) {
            if (response.isSuccessful) {
                callback(Result.success(Unit))
            } else {
                callback(Result.failure(Exception("Thao tác thất bại (${response.code()})")))
            }
        }

        override fun onFailure(call: Call<BasicIdResponse>, t: Throwable) {
            callback(Result.failure(Exception("Lỗi kết nối API: ${t.message}")))
        }
    }
}