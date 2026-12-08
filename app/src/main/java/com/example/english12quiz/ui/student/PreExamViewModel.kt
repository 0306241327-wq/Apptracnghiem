package com.example.english12quiz.ui.student

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.english12quiz.data.model.Quiz
import com.example.english12quiz.data.repository.FirestoreQuizRepository
import com.example.english12quiz.data.repository.QuizComment
import com.example.english12quiz.data.repository.QuizStats
import com.example.english12quiz.data.repository.ResultRepository

data class PreExamUiState(
    val loading: Boolean = false,
    val quiz: Quiz? = null,
    val stats: QuizStats = QuizStats(),
    val comments: List<QuizComment> = emptyList(),
    val error: String? = null
)

class PreExamViewModel(
    private val repository: FirestoreQuizRepository,
    private val resultRepository: ResultRepository = ResultRepository()
) : ViewModel() {
    private val _state = MutableLiveData(PreExamUiState())
    val state: LiveData<PreExamUiState> = _state

    fun loadQuiz(quizId: String) {
        _state.value = PreExamUiState(loading = true)
        repository.getLiveQuiz(quizId) { result ->
            result.fold(
                onSuccess = { quiz ->
                    _state.value = PreExamUiState(quiz = quiz)
                    loadStatsAndComments(quizId)
                },
                onFailure = {
                    _state.value = PreExamUiState(
                        error = it.localizedMessage ?: "Không tải được thông tin đề thi"
                    )
                }
            )
        }
    }

    private fun loadStatsAndComments(quizId: String) {
        resultRepository.getQuizStats(quizId) { statsResult ->
            statsResult.onSuccess { stats ->
                _state.value = _state.value?.copy(stats = stats)
            }
        }
        resultRepository.getComments(quizId) { commentsResult ->
            commentsResult.onSuccess { comments ->
                _state.value = _state.value?.copy(comments = comments)
            }
        }
    }
}

class PreExamViewModelFactory(
    private val repository: FirestoreQuizRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(PreExamViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return PreExamViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel: $modelClass")
    }
}