package com.example.english12quiz.data.repository

import com.example.english12quiz.data.model.Quiz
import com.example.english12quiz.data.remote.RetrofitClient
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response

class ApiQuizRepository : QuizRepository {
    override fun getAvailableQuizzes(callback: (Result<List<Quiz>>) -> Unit) {
        RetrofitClient.api.getLiveQuizzes().enqueue(object : Callback<List<Quiz>> {
            override fun onResponse(call: Call<List<Quiz>>, response: Response<List<Quiz>>) {
                if (response.isSuccessful) {
                    callback(Result.success(response.body().orEmpty()))
                } else {
                    callback(Result.failure(Exception("Lỗi server (${response.code()})")))
                }
            }

            override fun onFailure(call: Call<List<Quiz>>, t: Throwable) {
                callback(Result.failure(Exception("Không kết nối được API: ${t.message}")))
            }
        })
    }
}