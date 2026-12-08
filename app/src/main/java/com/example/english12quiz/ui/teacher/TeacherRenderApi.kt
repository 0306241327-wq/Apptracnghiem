package com.example.english12quiz.ui.teacher

import okhttp3.OkHttpClient
import retrofit2.Call
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import java.util.concurrent.TimeUnit

data class RenderGenericResponse(
    val success: Boolean,
    val message: String? = null,
    val count: Int? = null
)

data class SyncStatsRequest(
    val totalQuizzes: Int,
    val totalQuestions: Int,
    val totalSubmissions: Int
)

data class BatchQuestionItem(
    val text: String,
    val optionA: String,
    val optionB: String,
    val optionC: String,
    val optionD: String,
    val correctAnswer: String
)

data class BatchQuestionsRequest(
    val questions: List<BatchQuestionItem>
)

interface TeacherRenderApi {

    @GET("api/teacher/profile")
    fun getOrInitProfile(
        @Header("x-teacher-id") teacherId: String,
        @Header("x-teacher-name") teacherName: String,
        @Header("x-teacher-email") teacherEmail: String
    ): Call<RenderGenericResponse>

    @POST("api/teacher/profile/sync-stats")
    fun syncStats(
        @Header("x-teacher-id") teacherId: String,
        @Body body: SyncStatsRequest
    ): Call<RenderGenericResponse>

    @POST("api/teacher/quizzes/{quizId}/questions/batch")
    fun syncBatchQuestions(
        @Header("x-teacher-id") teacherId: String,
        @Path("quizId") quizId: String,
        @Body body: BatchQuestionsRequest
    ): Call<RenderGenericResponse>

    companion object {
        private const val BASE_URL = "https://english12-render-api.onrender.com/"

        private val okHttpClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .connectTimeout(60, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .writeTimeout(60, TimeUnit.SECONDS)
                .build()
        }

        val instance: TeacherRenderApi by lazy {
            Retrofit.Builder()
                .baseUrl(BASE_URL)
                .client(okHttpClient)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(TeacherRenderApi::class.java)
        }
    }
}