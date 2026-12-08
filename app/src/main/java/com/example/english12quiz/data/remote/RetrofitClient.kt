package com.example.english12quiz.data.remote

import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory

object RetrofitClient {
    // Dùng "http://10.0.2.2:3000/" nếu chạy bằng máy ảo Android Studio
    // Đổi thành "http://192.168.2.9:3000/" nếu cắm điện thoại thật qua Wi-Fi
    private const val BASE_URL = "https://english12-api.onrender.com/"

    val api: QuizApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(QuizApiService::class.java)
    }
}