package com.example.english12quiz.data.model

data class Question(
    val id: String = "",
    val topicName: String = "",
    val difficulty: String = DIFFICULTY_MEDIUM,
    val text: String = "",
    val optionA: String = "",
    val optionB: String = "",
    val optionC: String = "",
    val optionD: String = "",
    val correctAnswer: String = "A",
    val points: Double = 1.0
) {
    companion object {
        const val DIFFICULTY_EASY = "Dễ"
        const val DIFFICULTY_MEDIUM = "Trung bình"
        const val DIFFICULTY_HARD = "Khó"

        val DIFFICULTIES = listOf(
            DIFFICULTY_EASY,
            DIFFICULTY_MEDIUM,
            DIFFICULTY_HARD
        )
    }
}