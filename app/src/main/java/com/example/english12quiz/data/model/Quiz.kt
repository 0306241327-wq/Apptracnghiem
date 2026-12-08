package com.example.english12quiz.data.model

data class Quiz(
    val id: String = "",
    val topicName: String = "",
    val title: String = "",
    val description: String = "",
    val difficulty: String = DIFFICULTY_MEDIUM,
    val questionCount: Int = 0,
    val durationMinutes: Int? = null,
    val maxAttempts: Int? = null,
    val rankingEnabled: Boolean = false,
    val shuffleQuestions: Boolean = false,
    val shuffleAnswers: Boolean = false,

    val attemptCount: Int = 0,
    val avgScore: Double = 0.0,
    val highestScore: Double = 0.0,
    val lowestScore: Double = 0.0,
    val ratingAvg: Double = 0.0,
    val ratingCount: Int = 0,
    val createdAt: Long = 0L,

    // Thông tin dành cho giáo viên
    val ownerId: String = "",
    val status: String = UPCOMING
) {
    val subject: String
        get() = topicName

    companion object {
        const val UPCOMING = "Upcoming"
        const val LIVE = "Live"
        const val COMPLETED = "Completed"

        const val DIFFICULTY_EASY = "Dễ"
        const val DIFFICULTY_MEDIUM = "Trung bình"
        const val DIFFICULTY_HARD = "Khó"

        val STATUSES = listOf(UPCOMING, LIVE, COMPLETED)
        val DIFFICULTIES = listOf(DIFFICULTY_EASY, DIFFICULTY_MEDIUM, DIFFICULTY_HARD)
    }
}