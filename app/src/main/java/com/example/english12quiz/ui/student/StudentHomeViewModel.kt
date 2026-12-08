package com.example.english12quiz.ui.student

import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.english12quiz.data.model.Quiz
import com.example.english12quiz.data.repository.AuthRepository
import com.example.english12quiz.data.repository.QuizRepository

data class HomeUiState(
    val loading: Boolean = false,
    val allQuizzes: List<Quiz> = emptyList(),
    val quizzes: List<Quiz> = emptyList(),
    val topics: List<String> = listOf("Tất cả"),
    val searchQuery: String = "",
    val selectedTopic: String = "Tất cả",
    val selectedDifficulty: String = "Tất cả",
    val onlyFavorites: Boolean = false,
    val favoriteIds: Set<String> = emptySet(),
    val error: String? = null,
    val doneCount: Int = 0,
    val averageScore: Double = 0.0
)

class StudentHomeViewModel(
    private val quizRepository: QuizRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _state = MutableLiveData(HomeUiState())
    val state: LiveData<HomeUiState> = _state

    val displayName: String
        get() = authRepository.currentDisplayName() ?: "học sinh"

    fun setFavoriteIds(ids: Set<String>) {
        val current = _state.value ?: HomeUiState()
        _state.value = applyFilters(current.copy(favoriteIds = ids))
    }

    fun updateFilters(
        query: String? = null,
        topic: String? = null,
        difficulty: String? = null,
        onlyFavorites: Boolean? = null
    ) {
        val current = _state.value ?: HomeUiState()
        val updated = current.copy(
            searchQuery = query ?: current.searchQuery,
            selectedTopic = topic ?: current.selectedTopic,
            selectedDifficulty = difficulty ?: current.selectedDifficulty,
            onlyFavorites = onlyFavorites ?: current.onlyFavorites
        )
        _state.value = applyFilters(updated)
    }

    fun loadQuizzes() {
        val current = _state.value ?: HomeUiState()
        _state.value = current.copy(loading = true, error = null)

        quizRepository.getAvailableQuizzes { result ->
            val latest = _state.value ?: HomeUiState()
            _state.value = result.fold(
                onSuccess = { quizzes ->
                    val distinctTopics = listOf("Tất cả") + quizzes
                        .map { it.topicName.trim() }
                        .filter { it.isNotBlank() }
                        .distinct()
                        .sorted()
                    applyFilters(
                        latest.copy(
                            loading = false,
                            allQuizzes = quizzes,
                            topics = distinctTopics,
                            error = null
                        )
                    )
                },
                onFailure = { error ->
                    latest.copy(
                        loading = false,
                        error = error.localizedMessage ?: "Không tải được danh sách đề thi"
                    )
                }
            )
        }
    }

    private fun applyFilters(state: HomeUiState): HomeUiState {
        val q = state.searchQuery.trim().lowercase()
        val filtered = state.allQuizzes.filter { quiz ->
            val matchQuery = q.isEmpty() ||
                    quiz.title.lowercase().contains(q) ||
                    quiz.topicName.lowercase().contains(q)
            val matchTopic = state.selectedTopic == "Tất cả" ||
                    quiz.topicName.equals(state.selectedTopic, ignoreCase = true)
            val matchDifficulty = state.selectedDifficulty == "Tất cả" ||
                    quiz.difficulty.equals(state.selectedDifficulty, ignoreCase = true)
            val matchFav = !state.onlyFavorites || state.favoriteIds.contains(quiz.id)
            matchQuery && matchTopic && matchDifficulty && matchFav
        }
        return state.copy(quizzes = filtered)
    }

    fun logout() {
        authRepository.signOut()
    }
}