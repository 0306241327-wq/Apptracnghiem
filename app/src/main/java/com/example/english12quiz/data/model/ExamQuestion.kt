package com.example.english12quiz.data.model

data class ExamOption (
    val key: String,
    val text: String
)

data class ExamQuestion (
    val id: String,
    val text: String,
    val options: List <ExamOption>,
    val correctAnswer: String
)
