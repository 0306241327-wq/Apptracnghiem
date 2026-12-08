package com.example.english12quiz.ui.student

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.english12quiz.data.repository.AuthRepository
import com.example.english12quiz.data.repository.QuizRepository

class StudentHomeViewModelFactory (
    private val quizRepository: QuizRepository,
    private val authRepository: AuthRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create (modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom (StudentHomeViewModel::class.java)) {
            @Suppress ("UNCHECKED_CAST")
            return StudentHomeViewModel (quizRepository, authRepository) as T
        }
        throw IllegalArgumentException ("Unknown ViewModel: $modelClass")
    }
}
