package com.example.english12quiz.ui.student

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RatingBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.toColorInt
import com.example.english12quiz.R
import com.example.english12quiz.data.repository.ResultRepository
import com.example.english12quiz.utils.CommentAndNotificationHelper
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

class ExamResultActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_QUIZ_ID = "EXAM_QUIZ_ID"
        const val EXTRA_TOPIC_NAME = "EXAM_TOPIC_NAME"
        const val EXTRA_RESULT_ID = "EXAM_RESULT_ID"
        const val EXTRA_QUIZ_TITLE = "EXAM_QUIZ_TITLE"
        const val EXTRA_SCORE = "EXAM_SCORE"
        const val EXTRA_CORRECT = "EXAM_CORRECT"
        const val EXTRA_TOTAL = "EXAM_TOTAL"
        const val EXTRA_ANSWERED = "EXAM_ANSWERED"
        const val EXTRA_DURATION_SECONDS = "EXAM_DURATION_SECONDS"
        const val EXTRA_TIME_UP = "EXAM_TIME_UP"
    }

    private var mainContainer: LinearLayout? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_exam_result)

        val quizId = intent.getStringExtra(EXTRA_QUIZ_ID).orEmpty()
        val topicName = intent.getStringExtra(EXTRA_TOPIC_NAME).orEmpty()
        val resultId = intent.getStringExtra(EXTRA_RESULT_ID).orEmpty()
        val title = intent.getStringExtra(EXTRA_QUIZ_TITLE).orEmpty()
        val score = intent.getDoubleExtra(EXTRA_SCORE, 0.0)
        val correct = intent.getIntExtra(EXTRA_CORRECT, 0)
        val total = intent.getIntExtra(EXTRA_TOTAL, 0)
        val answered = intent.getIntExtra(EXTRA_ANSWERED, 0)
        val durationSec = intent.getLongExtra(EXTRA_DURATION_SECONDS, 0L)
        val timeUp = intent.getBooleanExtra(EXTRA_TIME_UP, false)

        val displayQuizTitle = title.ifBlank { topicName.ifBlank { "Đề kiểm tra" } }

        val wrong = (answered - correct).coerceAtLeast(0)
        val skipped = (total - answered).coerceAtLeast(0)
        val minutes = durationSec / 60
        val seconds = durationSec % 60
        val timeText = String.format(Locale.US, "%02d:%02d", minutes, seconds)

        findViewById<TextView>(R.id.tvResultTitle).text = title
        findViewById<TextView>(R.id.tvResultHeading).text =
            if (timeUp) getString(R.string.exam_result_time_up)
            else getString(R.string.exam_result_success)

        findViewById<TextView>(R.id.tvResultScore).text =
            getString(R.string.exam_result_score_format, score)

        findViewById<TextView>(R.id.tvResultSummary).text =
            "Đúng: $correct/$total  •  Sai: $wrong  •  Chưa làm: $skipped\nThời gian làm bài: $timeText"

        findViewById<TextView>(R.id.tvResultSummary).setOnClickListener {
            if (quizId.isNotBlank()) showRatingDialog(quizId, topicName, displayQuizTitle, score)
        }

        val btnBackHome = findViewById<Button>(R.id.btnBackHome)
        (btnBackHome.parent as? LinearLayout)?.let { container ->
            mainContainer = container

            if (resultId.isNotBlank()) {
                val btnReview = Button(this).apply {
                    text = "Xem chi tiết bài làm"
                    setOnClickListener {
                        startActivity(
                            Intent(this@ExamResultActivity, ExamReviewActivity::class.java)
                                .putExtra(ExamReviewActivity.EXTRA_RESULT_ID, resultId)
                        )
                    }
                }
                container.addView(btnReview, container.indexOfChild(btnBackHome))
            }

            if (quizId.isNotBlank()) {
                val btnRetry = Button(this).apply {
                    text = "Làm lại bộ đề"
                    setOnClickListener {
                        startActivity(
                            Intent(this@ExamResultActivity, DoExamActivity::class.java)
                                .putExtra(DoExamActivity.EXTRA_QUIZ_ID, quizId)
                        )
                        finish()
                    }
                }
                container.addView(btnRetry, container.indexOfChild(btnBackHome))

                val btnRate = Button(this).apply {
                    text = "★ Đánh giá & Bình luận bộ đề"
                    setOnClickListener { showRatingDialog(quizId, topicName, displayQuizTitle, score) }
                }
                container.addView(btnRate, container.indexOfChild(btnBackHome))

                val btnReportQuiz = Button(this).apply {
                    text = "🚩 Báo cáo đề thi (sai đáp án / lỗi câu hỏi)"
                    setOnClickListener { showReportQuizDialog(quizId, displayQuizTitle) }
                }
                container.addView(btnReportQuiz, container.indexOfChild(btnBackHome))

                CommentAndNotificationHelper.attachPostExamCommentBox(
                    activity = this,
                    container = container,
                    quizId = quizId,
                    quizTitle = displayQuizTitle,
                    score = score
                )
            }
        }

        btnBackHome.setOnClickListener { goHome() }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goHome()
        })
    }

    private fun showRatingDialog(quizId: String, topicName: String, quizTitle: String, score: Double) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(48, 28, 48, 12)
        }

        val subtitle = TextView(this).apply {
            text = "Mức độ hài lòng của bạn về nội dung câu hỏi"
            textSize = 13f
            setTextColor("#64748B".toColorInt())
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 16)
        }

        val tvStarLabel = TextView(this).apply {
            text = "5/5 sao — Xuất sắc, rất bổ ích!"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor("#D97706".toColorInt())
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 20)
        }

        val ratingBar = RatingBar(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            numStars = 5
            stepSize = 1f
            rating = 5f
            progressTintList = ColorStateList.valueOf("#F59E0B".toColorInt())
            secondaryProgressTintList = ColorStateList.valueOf("#FDE68A".toColorInt())
            setOnRatingBarChangeListener { _, value, _ ->
                tvStarLabel.text = when (value.toInt()) {
                    5 -> "5/5 sao — Xuất sắc, rất bổ ích!"
                    4 -> "4/5 sao — Đề hay, sát kiến thức"
                    3 -> "3/5 sao — Bình thường, tạm ổn"
                    2 -> "2/5 sao — Cần cải thiện thêm"
                    else -> "1/5 sao — Chưa đạt kỳ vọng"
                }
            }
        }

        val inputBoxBg = GradientDrawable().apply {
            setColor("#F8FAFC".toColorInt())
            cornerRadius = 20f
            setStroke(2, "#CBD5E1".toColorInt())
        }

        val edtComment = EditText(this).apply {
            hint = "Chia sẻ cảm nhận hoặc góp ý của bạn về bộ đề..."
            textSize = 14f
            minLines = 3
            gravity = Gravity.TOP or Gravity.START
            background = inputBoxBg
            setPadding(28, 24, 28, 24)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        layout.addView(subtitle)
        layout.addView(ratingBar)
        layout.addView(tvStarLabel)
        layout.addView(edtComment)

        AlertDialog.Builder(this)
            .setTitle("★ Đánh giá bộ đề")
            .setView(layout)
            .setPositiveButton("Gửi đánh giá") { _, _ ->
                val content = edtComment.text.toString().ifBlank { "Đề hay và sát kiến thức!" }
                val stars = ratingBar.rating.toInt()
                ResultRepository().addComment(
                    quizId = quizId,
                    topicName = topicName,
                    rating = stars,
                    content = content
                ) { res ->
                    res.onSuccess {
                        CommentAndNotificationHelper.notifyTeacherOnStudentComment(
                            quizId = quizId,
                            quizTitle = quizTitle,
                            score = score,
                            rating = stars,
                            content = content
                        ) {
                            mainContainer?.let { container ->
                                CommentAndNotificationHelper.attachPostExamCommentBox(
                                    activity = this,
                                    container = container,
                                    quizId = quizId,
                                    quizTitle = quizTitle,
                                    score = score
                                )
                            }
                        }
                        Toast.makeText(this, "Đã gửi đánh giá & thông báo cho Giáo viên!", Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        Toast.makeText(this, "Lỗi gửi đánh giá: ${it.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun showReportQuizDialog(quizId: String, quizTitle: String) {
        val reasons = arrayOf(
            "Sai đáp án câu hỏi",
            "Nội dung câu hỏi bị lỗi / thiếu dữ kiện",
            "Đề thi trùng lặp hoặc sai chủ đề",
            "Lý do khác"
        )
        var selectedIdx = 0

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(44, 20, 44, 8)
        }
        val edtNote = EditText(this).apply {
            hint = "Mô tả chi tiết câu bị lỗi (ví dụ: Sai đáp án câu 15)..."
            minLines = 2
        }
        layout.addView(edtNote)

        AlertDialog.Builder(this)
            .setTitle("🚩 Báo cáo đề: $quizTitle")
            .setSingleChoiceItems(reasons, 0) { _, which -> selectedIdx = which }
            .setView(layout)
            .setPositiveButton("Gửi báo cáo cho Admin") { _, _ ->
                val user = FirebaseAuth.getInstance().currentUser
                val reporterName = user?.displayName?.takeIf { it.isNotBlank() }
                    ?: user?.email?.substringBefore("@")
                    ?: "Học sinh"
                val detail = edtNote.text.toString().trim()
                val finalReason = if (detail.isNotBlank()) "${reasons[selectedIdx]} ($detail)" else reasons[selectedIdx]

                val db = FirebaseFirestore.getInstance()
                val ref = db.collection("quiz_reports").document()
                ref.set(
                    mapOf(
                        "id" to ref.id,
                        "quizId" to quizId,
                        "quizTitle" to quizTitle,
                        "reason" to finalReason,
                        "reporterId" to user?.uid.orEmpty(),
                        "reporterName" to reporterName,
                        "status" to "PENDING",
                        "createdAt" to Timestamp.now()
                    )
                ).addOnSuccessListener {
                    Toast.makeText(this, "Đã gửi báo cáo đề thi tới Admin!", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun goHome() {
        val homeIntent = Intent(this, StudentHomeActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(homeIntent)
        finish()
    }
}