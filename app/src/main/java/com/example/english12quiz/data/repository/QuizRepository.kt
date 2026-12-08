package com.example.english12quiz.data.repository

import com.example.english12quiz.data.model.Quiz

interface QuizRepository {
    fun getAvailableQuizzes (callback: (Result<List<Quiz>>) -> Unit)
}
