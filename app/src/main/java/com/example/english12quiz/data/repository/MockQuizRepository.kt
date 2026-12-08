package com.example.english12quiz.data.repository

import com.example.english12quiz.data.model.Quiz

class MockQuizRepository : QuizRepository {
    override fun getAvailableQuizzes (callback: (Result<List<Quiz>>) -> Unit) {
        callback(Result.success (listOf(
            Quiz (
                id = "demo_grammar_1", topicName = "Ngữ pháp Tiếng Anh 12",
                title = "Ôn tập thì động từ", questionCount = 30,
                durationMinutes = 45, maxAttempts = 3, rankingEnabled = true,
                shuffleQuestions = true, shuffleAnswers = true
            ),
            Quiz (
                id = "demo_reading_1", topicName = "Đọc hiểu",
                title = "Reading Comprehension - Practice 01", questionCount = 20,
                durationMinutes = 30, maxAttempts = null, rankingEnabled = false
            ),
            Quiz (
                id = "demo_vocab_1", topicName = "Từ vựng",
                title = "Vocabulary: Education & Environment", questionCount = 25,
                durationMinutes = null, maxAttempts = null, rankingEnabled = false
            ),
            Quiz (
                id = "demo_phonetics_1", topicName = "Ngữ âm",
                title = "Pronunciation & Stress", questionCount = 15,
                durationMinutes = 20, maxAttempts = 2, rankingEnabled = true
            )
        )))
    }
}
