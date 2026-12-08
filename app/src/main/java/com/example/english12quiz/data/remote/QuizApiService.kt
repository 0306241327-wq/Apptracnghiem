package com.example.english12quiz.data.remote

import com.example.english12quiz.data.model.Question
import com.example.english12quiz.data.model.Quiz
import com.example.english12quiz.data.repository.ManagedUser
import com.example.english12quiz.data.repository.QuizStats
import com.example.english12quiz.data.repository.TopicItem
import retrofit2.Call
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

data class ApiUserDto(
    val uid: String = "",
    val fullName: String = "",
    val email: String = "",
    val role: String = "student"
)

data class AuthResponse(
    val success: Boolean = false,
    val message: String? = null,
    val token: String? = null,
    val userId: String? = null,
    val user: ApiUserDto? = null
)

data class BasicIdResponse(
    val success: Boolean = false,
    val id: String? = null,
    val message: String? = null
)

data class ApiTopicStat(
    val topicName: String = "",
    val quizCount: Int = 0,
    val attemptCount: Int = 0,
    val avgScore: Double = 0.0,
    val highestScore: Double = 0.0
)

data class SubmitResultRequest(
    val quizId: String,
    val quizTitle: String,
    val topicName: String,
    val rankingEnabled: Boolean,
    val teacherUid: String,
    val userId: String,
    val userName: String,
    val score: Double,
    val correctCount: Int,
    val wrongCount: Int,
    val unansweredCount: Int,
    val totalQuestions: Int,
    val answeredCount: Int,
    val durationSeconds: Long,
    val timeUp: Boolean
)

data class AddCommentRequest(
    val parentId: String? = null,
    val topicName: String,
    val userId: String,
    val userName: String,
    val userRole: String = "student",
    val rating: Int,
    val content: String
)

data class ToggleLikeRequest(
    val userId: String
)

data class ToggleLikeResponse(
    val success: Boolean = false,
    val liked: Boolean = false,
    val likeCount: Int = 0
)

data class ReportCommentRequest(
    val userId: String,
    val userName: String,
    val reason: String
)

data class ApiQuizResultDto(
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
    val submittedAt: Long = 0L
)

data class ApiQuizCommentDto(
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
    val createdAt: Long = 0L
)

interface QuizApiService {

    @POST("api/auth/login")
    fun login(@Body body: Map<String, String>): Call<AuthResponse>

    @POST("api/auth/register")
    fun register(@Body body: Map<String, String>): Call<AuthResponse>

    @GET("api/quizzes")
    fun getLiveQuizzes(): Call<List<Quiz>>

    @GET("api/teacher/quizzes")
    fun getTeacherQuizzes(): Call<List<Quiz>>

    @GET("api/quizzes/{quizId}")
    fun getQuizById(@Path("quizId") quizId: String): Call<Quiz>

    @POST("api/quizzes")
    fun saveQuiz(@Body quiz: Quiz): Call<BasicIdResponse>

    @PUT("api/quizzes/{quizId}/status")
    fun updateQuizStatus(
        @Path("quizId") quizId: String,
        @Body body: Map<String, String>
    ): Call<BasicIdResponse>

    @DELETE("api/quizzes/{quizId}")
    fun deleteQuiz(@Path("quizId") quizId: String): Call<BasicIdResponse>

    @GET("api/quizzes/{quizId}/questions")
    fun getQuestions(@Path("quizId") quizId: String): Call<List<Question>>

    @POST("api/quizzes/{quizId}/questions")
    fun addQuestion(
        @Path("quizId") quizId: String,
        @Body question: Question
    ): Call<BasicIdResponse>

    @PUT("api/quizzes/{quizId}/questions/{questionId}")
    fun updateQuestion(
        @Path("quizId") quizId: String,
        @Path("questionId") questionId: String,
        @Body question: Question
    ): Call<BasicIdResponse>

    @DELETE("api/quizzes/{quizId}/questions/{questionId}")
    fun deleteQuestion(
        @Path("quizId") quizId: String,
        @Path("questionId") questionId: String
    ): Call<BasicIdResponse>

    @POST("api/results")
    fun submitResult(@Body result: SubmitResultRequest): Call<BasicIdResponse>

    @GET("api/results")
    fun getAllResults(): Call<List<ApiQuizResultDto>>

    @GET("api/results/user/{userId}")
    fun getResultsByUser(@Path("userId") userId: String): Call<List<ApiQuizResultDto>>

    @GET("api/results/quiz/{quizId}")
    fun getResultsByQuiz(@Path("quizId") quizId: String): Call<List<ApiQuizResultDto>>

    @GET("api/quizzes/{quizId}/stats")
    fun getQuizStats(@Path("quizId") quizId: String): Call<QuizStats>

    @GET("api/quizzes/{quizId}/comments")
    fun getQuizComments(
        @Path("quizId") quizId: String,
        @Query("userId") userId: String = ""
    ): Call<List<ApiQuizCommentDto>>

    @POST("api/quizzes/{quizId}/comments")
    fun addQuizComment(
        @Path("quizId") quizId: String,
        @Body body: AddCommentRequest
    ): Call<BasicIdResponse>

    @POST("api/comments/{commentId}/like")
    fun toggleCommentLike(
        @Path("commentId") commentId: String,
        @Body body: ToggleLikeRequest
    ): Call<ToggleLikeResponse>

    @POST("api/comments/{commentId}/report")
    fun reportComment(
        @Path("commentId") commentId: String,
        @Body body: ReportCommentRequest
    ): Call<BasicIdResponse>

    @GET("api/topics")
    fun getTopics(): Call<List<TopicItem>>

    @POST("api/topics")
    fun saveTopic(@Body body: Map<String, String>): Call<BasicIdResponse>

    @DELETE("api/topics/{id}")
    fun deleteTopic(@Path("id") id: String): Call<BasicIdResponse>

    @GET("api/users")
    fun getAllUsers(): Call<List<ManagedUser>>

    @PUT("api/users/{uid}/role")
    fun updateUserRole(
        @Path("uid") uid: String,
        @Body body: Map<String, String>
    ): Call<BasicIdResponse>

    @PUT("api/users/{uid}/lock")
    fun setUserLocked(
        @Path("uid") uid: String,
        @Body body: Map<String, Boolean>
    ): Call<BasicIdResponse>

    @GET("api/stats/topics")
    fun getTopicStatistics(): Call<List<ApiTopicStat>>
}