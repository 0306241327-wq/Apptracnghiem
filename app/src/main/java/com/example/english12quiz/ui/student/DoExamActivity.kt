package com.example.english12quiz.ui.student

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.example.english12quiz.R
import com.example.english12quiz.data.model.ExamQuestion
import com.example.english12quiz.data.repository.FirestoreExamRepository
import com.example.english12quiz.utils.EdgeCaseHelper
import java.util.Locale

class DoExamActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_QUIZ_ID = "QUIZ_ID"
    }

    private lateinit var viewModel: ExamViewModel
    private lateinit var adapter: ExamQuestionAdapter
    private lateinit var layoutManager: LinearLayoutManager
    private lateinit var recyclerView: RecyclerView
    private lateinit var btnSubmit: Button
    private lateinit var progress: ProgressBar
    private lateinit var errorText: TextView
    private lateinit var btnRetry: Button
    private var btnPrev: Button? = null
    private var btnNext: Button? = null
    private var btnOverview: Button? = null
    private var shownQuestions: List<ExamQuestion> = emptyList()
    private var currentQuestionIndex = 0
    private var navigated = false
    private var quizId = ""
    private var lastShownError: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_do_exam)

        // Cảnh báo mất mạng real-time & hộp thoại xác nhận khi thoát giữa chừng
        EdgeCaseHelper.attachOfflineBanner(
            this,
            "⚠️ Mất mạng! Hãy giữ nguyên màn hình và nộp bài ngay khi có Wi-Fi/4G."
        )
        EdgeCaseHelper.attachExamExitGuard(this) { finish() }

        quizId = intent.getStringExtra(EXTRA_QUIZ_ID).orEmpty()
        if (quizId.isBlank()) {
            Toast.makeText(this, "Thiếu mã đề thi", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        viewModel = ViewModelProvider(
            this, ExamViewModelFactory(FirestoreExamRepository())
        )[ExamViewModel::class.java]

        btnSubmit = findViewById(R.id.btnSubmitExam)
        btnSubmit.visibility = View.GONE
        progress = findViewById(R.id.progressExam)
        errorText = findViewById(R.id.tvExamError)
        btnRetry = findViewById(R.id.btnRetryExam)
        adapter = ExamQuestionAdapter { questionId, optionKey ->
            viewModel.selectAnswer(questionId, optionKey)
        }

        layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        val snapHelper = PagerSnapHelper()

        recyclerView = findViewById<RecyclerView>(R.id.rvExamQuestions).apply {
            layoutManager = this@DoExamActivity.layoutManager
            adapter = this@DoExamActivity.adapter
            snapHelper.attachToRecyclerView(this)

            addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
                override fun onChildViewAttachedToWindow(view: View) {
                    if (view.layoutParams.width != ViewGroup.LayoutParams.MATCH_PARENT) {
                        view.layoutParams = view.layoutParams.apply {
                            width = ViewGroup.LayoutParams.MATCH_PARENT
                        }
                    }
                }

                override fun onChildViewDetachedFromWindow(view: View) = Unit
            })

            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrollStateChanged(rv: RecyclerView, newState: Int) {
                    if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                        val snapped = snapHelper.findSnapView(this@DoExamActivity.layoutManager) ?: return
                        val pos = this@DoExamActivity.layoutManager.getPosition(snapped)
                        if (pos != RecyclerView.NO_POSITION && pos != currentQuestionIndex) {
                            currentQuestionIndex = pos
                            updateNavigatorUi()
                        }
                    }
                }
            })
        }

        injectQuestionNavigatorBar()

        btnSubmit.setOnClickListener { confirmSubmit() }
        btnRetry.setOnClickListener { viewModel.retryLoad(quizId) }

        viewModel.state.observe(this) { state ->
            if (state.completed != null && !navigated) {
                navigated = true
                openResultAfterSubmit(state)
                return@observe
            }

            progress.visibility = if (state.loading || state.submitting) {
                View.VISIBLE
            } else View.GONE
            findViewById<TextView>(R.id.tvExamTitle).text = state.title
            findViewById<TextView>(R.id.tvExamProgress).text =
                "Đã chọn: ${state.answers.size}/${state.questions.size} câu"
            findViewById<TextView>(R.id.tvExamTimer).text =
                state.remainingMillis?.let { formatTime(it) } ?: "Không giới hạn"

            if (shownQuestions !== state.questions) {
                shownQuestions = state.questions
                currentQuestionIndex = 0
                adapter.showQuestions(state.questions, state.answers)
            } else {
                adapter.updateAnswers(state.answers)
            }
            updateNavigatorUi()

            errorText.text = state.error.orEmpty()
            errorText.visibility = if (state.error == null) View.GONE else View.VISIBLE
            if (!state.error.isNullOrBlank() && state.error != lastShownError) {
                lastShownError = state.error
                Toast.makeText(this, state.error, Toast.LENGTH_LONG).show()
            } else if (state.error.isNullOrBlank()) {
                lastShownError = null
            }

            btnRetry.visibility = if (!state.loading && state.questions.isEmpty() &&
                state.error != null) View.VISIBLE else View.GONE
            btnSubmit.isEnabled = state.questions.isNotEmpty() &&
                    !state.loading && !state.submitting
            btnSubmit.text = if (state.submitting) "Đang lưu kết quả..." else "Nộp bài"
        }
        viewModel.openExam(quizId)
    }

    private fun injectQuestionNavigatorBar() {
        val parent = recyclerView.parent as? ViewGroup ?: return
        val index = parent.indexOfChild(recyclerView)

        val navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16, 8, 16, 8)
            setBackgroundColor(Color.parseColor("#EEF3FF"))
        }

        val prevButton = Button(this).apply {
            text = "◀ Trước"
            textSize = 13f
            isAllCaps = false
            setOnClickListener {
                if (shownQuestions.isEmpty() || currentQuestionIndex <= 0) return@setOnClickListener
                currentQuestionIndex -= 1
                recyclerView.smoothScrollToPosition(currentQuestionIndex)
                updateNavigatorUi()
            }
        }
        btnPrev = prevButton

        val overviewBtn = Button(this).apply {
            text = "Tổng quan"
            textSize = 13f
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(8, 0, 8, 0)
            }
            setOnClickListener { showQuestionOverviewDialog() }
        }
        btnOverview = overviewBtn

        val nextButton = Button(this).apply {
            text = "Sau ▶"
            textSize = 13f
            isAllCaps = false
            setOnClickListener {
                if (shownQuestions.isEmpty() || currentQuestionIndex >= shownQuestions.size - 1) return@setOnClickListener
                currentQuestionIndex += 1
                recyclerView.smoothScrollToPosition(currentQuestionIndex)
                updateNavigatorUi()
            }
        }
        btnNext = nextButton

        navBar.addView(prevButton)
        navBar.addView(overviewBtn)
        navBar.addView(nextButton)
        parent.addView(navBar, index)
    }

    private fun updateNavigatorUi() {
        val total = shownQuestions.size
        if (total == 0) {
            btnOverview?.text = "Tổng quan"
            btnPrev?.isEnabled = false
            btnNext?.isEnabled = false
            btnSubmit.visibility = View.GONE
            return
        }
        val safeIdx = currentQuestionIndex.coerceIn(0, total - 1)
        currentQuestionIndex = safeIdx
        btnOverview?.text = "Câu ${safeIdx + 1}/$total • Tổng quan"
        btnPrev?.isEnabled = safeIdx > 0
        btnNext?.isEnabled = safeIdx < total - 1
        btnSubmit.visibility = if (safeIdx == total - 1) View.VISIBLE else View.GONE
    }

    private fun showQuestionOverviewDialog() {
        val state = viewModel.state.value ?: return
        if (state.questions.isEmpty()) return

        val answeredCount = state.answers.size
        val unansweredCount = state.questions.size - answeredCount

        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 20, 32, 16)
        }
        val legend = TextView(this).apply {
            text = "Đã trả lời: $answeredCount (Xanh)  •  Chưa trả lời: $unansweredCount (Xám)\nBấm vào số câu để chuyển nhanh:"
            textSize = 14f
            setPadding(0, 0, 0, 16)
        }
        wrapper.addView(legend)

        val grid = GridLayout(this).apply {
            columnCount = 5
        }
        var dialogRef: AlertDialog? = null

        state.questions.forEachIndexed { idx, q ->
            val isAnswered = state.answers.containsKey(q.id)
            val cell = Button(this).apply {
                text = "${idx + 1}"
                textSize = 13f
                setTextColor(if (isAnswered) Color.WHITE else Color.parseColor("#1E3558"))
                setBackgroundColor(
                    if (isAnswered) Color.parseColor("#2455E8") else Color.parseColor("#E2E8F0")
                )
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(6, 6, 6, 6)
                }
                setOnClickListener {
                    currentQuestionIndex = idx
                    recyclerView.scrollToPosition(idx)
                    updateNavigatorUi()
                    dialogRef?.dismiss()
                }
            }
            grid.addView(cell)
        }

        val scroll = ScrollView(this).apply { addView(grid) }
        wrapper.addView(scroll)

        dialogRef = AlertDialog.Builder(this)
            .setTitle("Tổng quan bài làm")
            .setView(wrapper)
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun openResultAfterSubmit(state: ExamUiState) {
        val saved = state.completed ?: return
        val summary = state.summary
        val writeResult = runCatching {
            ExamReviewStore.save(
                context = this,
                resultId = saved.resultId,
                title = saved.quizTitle,
                questions = state.questions,
                answers = state.answers,
                timeUp = saved.timeUp,
                quizId = quizId
            )
        }

        writeResult.onSuccess {
            val intent = Intent(this, ExamResultActivity::class.java).apply {
                putExtra(ExamResultActivity.EXTRA_QUIZ_ID, summary?.quizId ?: quizId)
                putExtra(ExamResultActivity.EXTRA_TOPIC_NAME, summary?.topicName.orEmpty())
                putExtra(ExamResultActivity.EXTRA_RESULT_ID, saved.resultId)
                putExtra(ExamResultActivity.EXTRA_QUIZ_TITLE, summary?.quizTitle ?: saved.quizTitle)
                putExtra(ExamResultActivity.EXTRA_SCORE, summary?.score ?: saved.score)
                putExtra(ExamResultActivity.EXTRA_CORRECT, summary?.correctCount ?: saved.correctCount)
                putExtra(ExamResultActivity.EXTRA_TOTAL, summary?.totalQuestions ?: saved.totalQuestions)
                putExtra(ExamResultActivity.EXTRA_ANSWERED, summary?.answeredCount ?: saved.answeredCount)
                putExtra(ExamResultActivity.EXTRA_DURATION_SECONDS, summary?.durationSeconds ?: saved.durationSeconds)
                putExtra(ExamResultActivity.EXTRA_TIME_UP, saved.timeUp)
            }
            startActivity(intent)
            finish()
        }.onFailure { error ->
            AlertDialog.Builder(this)
                .setTitle("Bài đã nộp thành công")
                .setMessage(
                    "Điểm đã được lưu, nhưng không lưu được dữ liệu xem lại trên máy: ${error.localizedMessage}"
                )
                .setPositiveButton("Thử lại") { _, _ -> openResultAfterSubmit(state) }
                .setNegativeButton("Về trang chủ") { _, _ ->
                    startActivity(Intent(this, StudentHomeActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    })
                    finish()
                }
                .setCancelable(false)
                .show()
        }
    }

    override fun onResume() {
        super.onResume()
        if (::viewModel.isInitialized) viewModel.checkTime()
    }

    private fun confirmSubmit() {
        val state = viewModel.state.value ?: return
        if (state.submitting || state.questions.isEmpty()) return

        if (!EdgeCaseHelper.isOnline(this)) {
            AlertDialog.Builder(this)
                .setTitle("⚠️ Không có kết nối mạng")
                .setMessage("Thiết bị đang mất Internet nên chưa thể gửi điểm lên hệ thống. Vui lòng bật lại Wi-Fi/4G rồi bấm Thử nộp lại.")
                .setNegativeButton("Đóng", null)
                .setPositiveButton("Thử nộp lại") { _, _ -> confirmSubmit() }
                .show()
            return
        }

        val unanswered = (state.questions.size - state.answers.size).coerceAtLeast(0)
        val message = if (unanswered > 0) {
            "⚠️ Cảnh báo: Bạn còn $unanswered/${state.questions.size} câu chưa trả lời!\n\nBạn có chắc chắn muốn nộp bài ngay?"
        } else {
            "Bạn đã trả lời đầy đủ ${state.answers.size}/${state.questions.size} câu. Bạn muốn nộp bài ngay?"
        }
        AlertDialog.Builder(this)
            .setTitle("Xác nhận nộp bài")
            .setMessage(message)
            .setNegativeButton("Làm tiếp", null)
            .setPositiveButton("Nộp bài") { _, _ -> viewModel.submit() }
            .show()
    }

    private fun formatTime(millis: Long): String {
        val seconds = (millis + 999L) / 1_000L
        val hours = seconds / 3_600L
        val minutes = (seconds % 3_600L) / 60L
        val secondPart = seconds % 60L
        return if (hours > 0) {
            String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, secondPart)
        } else {
            String.format(Locale.getDefault(), "%02d:%02d", minutes, secondPart)
        }
    }
}