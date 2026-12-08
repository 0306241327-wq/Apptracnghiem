package com.example.english12quiz.ui.student

import android.os.CountDownTimer
import android.os.SystemClock
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.example.english12quiz.data.model.ExamQuestion
import com.example.english12quiz.data.repository.FirestoreExamRepository
import com.example.english12quiz.data.repository.LoadedExam
import com.example.english12quiz.data.repository.SubmittedExam

data class ExamSubmissionSummary(
    val resultId: String,
    val quizId: String,
    val quizTitle: String,
    val topicName: String,
    val score: Double,
    val correctCount: Int,
    val totalQuestions: Int,
    val answeredCount: Int,
    val durationSeconds: Long,
    val timeUp: Boolean
)

/** CountDownTimer nằm trong ViewModel, nên xoay màn hình không đặt lại giờ. */
data class ExamUiState(
    val loading: Boolean = false,
    val title: String = "",
    val questions: List<ExamQuestion> = emptyList(),
    val answers: Map<String, String> = emptyMap(),
    val remainingMillis: Long? = null,
    val submitting: Boolean = false,
    val completed: SubmittedExam? = null,
    val summary: ExamSubmissionSummary? = null,
    val error: String? = null
)

class ExamViewModel(
    private val repository: FirestoreExamRepository
) : ViewModel() {
    private val _state = MutableLiveData(ExamUiState())
    val state: LiveData<ExamUiState> = _state

    private var loadedQuizId: String? = null
    private var exam: LoadedExam? = null
    private val answers = mutableMapOf<String, String>()
    private var timer: CountDownTimer? = null
    private var startedAtElapsed: Long = 0L
    private var deadlineElapsed: Long? = null
    private var submitted = false
    private var resultId: String? = null

    fun openExam(quizId: String) {
        if (loadedQuizId == quizId) return
        loadedQuizId = quizId
        _state.value = ExamUiState(loading = true)

        repository.loadExam(quizId) { result ->
            result.onSuccess { loaded ->
                exam = loaded
                answers.clear()
                startedAtElapsed = SystemClock.elapsedRealtime()
                val duration = loaded.quiz.durationMinutes?.takeIf { it > 0 }
                deadlineElapsed = duration?.let {
                    startedAtElapsed + it * 60_000L
                }
                _state.value = ExamUiState(
                    title = loaded.quiz.title,
                    questions = loaded.questions,
                    remainingMillis = duration?.toLong()?.times(60_000L)
                )
                startCountdown()
            }.onFailure { error ->
                _state.value = ExamUiState(
                    error = "Không tải được bài thi: ${error.localizedMessage}"
                )
            }
        }
    }

    fun retryLoad(quizId: String) {
        if (exam != null) return
        loadedQuizId = null
        openExam(quizId)
    }

    fun selectAnswer(questionId: String, optionKey: String) {
        if (submitted || _state.value?.submitting == true) return
        if (optionKey !in listOf("A", "B", "C", "D")) return
        if (exam?.questions?.none { it.id == questionId } != false) return
        answers[questionId] = optionKey
        _state.value = _state.value?.copy(answers = answers.toMap())
    }

    fun checkTime() {
        if (exam == null || submitted) return
        val deadline = deadlineElapsed ?: return
        val remaining = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        _state.value = _state.value?.copy(remainingMillis = remaining)
        if (remaining == 0L) submit(timeUp = true)
    }

    private fun startCountdown() {
        timer?.cancel()
        val deadline = deadlineElapsed ?: return
        val remaining = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        if (remaining == 0L) {
            submit(timeUp = true)
            return
        }
        timer = object : CountDownTimer(remaining, 500L) {
            override fun onTick(millisUntilFinished: Long) {
                val left = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                _state.value = _state.value?.copy(remainingMillis = left)
                if (left == 0L) submit(timeUp = true)
            }

            override fun onFinish() {
                _state.value = _state.value?.copy(remainingMillis = 0L)
                submit(timeUp = true)
            }
        }.start()
    }

    /** Chặn nhấn nộp liên tục; có thể thử lại cùng resultId nếu lưu thất bại. */
    fun submit(timeUp: Boolean = false) {
        val currentExam = exam ?: return
        if (submitted || _state.value?.submitting == true) return
        timer?.cancel()
        val effectiveTimeUp = timeUp ||
                (deadlineElapsed?.let { SystemClock.elapsedRealtime() >= it } == true)
        _state.value = _state.value?.copy(submitting = true, error = null)

        val elapsedSeconds = if (startedAtElapsed > 0L) {
            ((SystemClock.elapsedRealtime() - startedAtElapsed) / 1_000L).coerceAtLeast(1L)
        } else 0L

        val total = currentExam.questions.size
        val correct = currentExam.questions.count { q -> answers[q.id] == q.correctAnswer }
        val answered = answers.size
        val score = if (total > 0) (correct * 10.0) / total else 0.0

        val id = resultId ?: repository.newResultId().also { resultId = it }
        repository.submitExam(currentExam, answers.toMap(), effectiveTimeUp, id) { result ->
            result.onSuccess { saved ->
                submitted = true
                val summary = ExamSubmissionSummary(
                    resultId = saved.resultId,
                    quizId = currentExam.quiz.id,
                    quizTitle = saved.quizTitle.ifBlank { currentExam.quiz.title },
                    topicName = currentExam.quiz.topicName,
                    score = score,
                    correctCount = correct,
                    totalQuestions = total,
                    answeredCount = answered,
                    durationSeconds = elapsedSeconds,
                    timeUp = saved.timeUp
                )
                _state.value = _state.value?.copy(
                    submitting = false,
                    completed = saved,
                    summary = summary,
                    error = null
                )
            }.onFailure { error ->
                _state.value = _state.value?.copy(
                    submitting = false,
                    error = "Chưa lưu được bài: ${error.localizedMessage}. Hãy thử nộp lại."
                )
            }
        }
    }

    override fun onCleared() {
        timer?.cancel()
        super.onCleared()
    }
}

class ExamViewModelFactory(
    private val repository: FirestoreExamRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ExamViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return ExamViewModel(repository) as T
        }
        throw IllegalArgumentException("Không biết ViewModel: $modelClass")
    }
}