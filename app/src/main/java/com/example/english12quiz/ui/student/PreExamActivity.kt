package com.example.english12quiz.ui.student

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import com.example.english12quiz.R
import com.example.english12quiz.data.model.Quiz
import com.example.english12quiz.data.repository.FirestoreQuizRepository
import com.example.english12quiz.data.repository.QuizComment
import com.example.english12quiz.data.repository.QuizStats
import com.example.english12quiz.data.repository.ResultRepository
import java.util.Locale

class PreExamActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_QUIZ_ID = "QUIZ_ID"
    }

    private lateinit var viewModel: PreExamViewModel
    private lateinit var btnStart: Button
    private val resultRepo = ResultRepository()
    private var currentQuiz: Quiz? = null
    private var isFirstResume = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_pre_exam)

        findViewById<TextView>(R.id.btnPreExamBack).setOnClickListener { finish() }

        btnStart = findViewById(R.id.btnStartExam)
        btnStart.isEnabled = false

        val quizId = intent.getStringExtra(EXTRA_QUIZ_ID).orEmpty()
        if (quizId.isBlank()) {
            findViewById<TextView>(R.id.tvPreExamError).apply {
                text = getString(R.string.missing_quiz_id)
                visibility = View.VISIBLE
            }
            return
        }

        viewModel = ViewModelProvider(
            this,
            PreExamViewModelFactory(FirestoreQuizRepository())
        )[PreExamViewModel::class.java]

        viewModel.state.observe(this) { state ->
            findViewById<ProgressBar>(R.id.progressPreExam).visibility =
                if (state.loading) View.VISIBLE else View.GONE

            val errorView = findViewById<TextView>(R.id.tvPreExamError)
            errorView.text = state.error.orEmpty()
            errorView.visibility = if (state.error != null) View.VISIBLE else View.GONE

            currentQuiz = state.quiz
            btnStart.isEnabled = !state.loading &&
                    state.quiz != null && state.quiz.questionCount > 0

            state.quiz?.let { bindQuiz(it, state.stats, state.comments) }
        }

        btnStart.setOnClickListener {
            val quiz = currentQuiz ?: return@setOnClickListener
            if (quiz.questionCount <= 0) return@setOnClickListener

            startActivity(
                Intent(this, DoExamActivity::class.java)
                    .putExtra(DoExamActivity.EXTRA_QUIZ_ID, quiz.id)
            )
        }
        viewModel.loadQuiz(quizId)
    }

    override fun onResume() {
        super.onResume()
        if (isFirstResume) {
            isFirstResume = false
            return
        }
        val quizId = intent.getStringExtra(EXTRA_QUIZ_ID).orEmpty()
        if (quizId.isNotBlank() && ::viewModel.isInitialized) {
            viewModel.loadQuiz(quizId)
        }
    }

    private fun showReplyDialog(quiz: Quiz, parentComment: QuizComment) {
        val input = EditText(this).apply {
            hint = "Nhập nội dung phản hồi cho ${parentComment.userName}..."
            minLines = 2
            setPadding(32, 24, 32, 24)
        }
        AlertDialog.Builder(this)
            .setTitle("Phản hồi đánh giá")
            .setView(input)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Gửi phản hồi") { _, _ ->
                val text = input.text.toString().trim()
                if (text.isEmpty()) {
                    Toast.makeText(this, "Vui lòng nhập nội dung phản hồi", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                resultRepo.addComment(
                    quizId = quiz.id,
                    topicName = quiz.topicName,
                    rating = 5,
                    content = text,
                    parentId = parentComment.id
                ) { res ->
                    res.onSuccess {
                        Toast.makeText(this, "Đã gửi phản hồi", Toast.LENGTH_SHORT).show()
                        viewModel.loadQuiz(quiz.id)
                    }.onFailure {
                        Toast.makeText(this, it.message ?: "Lỗi gửi phản hồi", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .show()
    }

    private fun showReportDialog(comment: QuizComment) {
        val reasons = arrayOf(
            "Ngôn từ không phù hợp / Xúc phạm",
            "Nội dung rác (Spam)",
            "Thông tin sai sự thật",
            "Vi phạm quy định cộng đồng"
        )
        var selectedIdx = 0
        AlertDialog.Builder(this)
            .setTitle("Báo cáo bình luận của ${comment.userName}")
            .setSingleChoiceItems(reasons, 0) { _, which -> selectedIdx = which }
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Gửi báo cáo") { _, _ ->
                resultRepo.reportComment(comment.id, reasons[selectedIdx]) { res ->
                    res.onSuccess {
                        Toast.makeText(this, "Đã gửi báo cáo tới quản trị viên", Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        Toast.makeText(this, it.message ?: "Lỗi gửi báo cáo", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .show()
    }

    private fun bindQuiz(quiz: Quiz, stats: QuizStats, comments: List<QuizComment>) {
        findViewById<TextView>(R.id.tvPreExamTitle).text = quiz.title
        findViewById<TextView>(R.id.tvPreExamTopic).text =
            "${quiz.topicName} • Độ khó: ${quiz.difficulty}"
        findViewById<TextView>(R.id.tvPreExamQuestionCount).text =
            getString(R.string.question_count_format, quiz.questionCount)
        findViewById<TextView>(R.id.tvPreExamDuration).text =
            quiz.durationMinutes?.let { getString(R.string.duration_minutes_format, it) }
                ?: getString(R.string.unlimited)
        findViewById<TextView>(R.id.tvPreExamAttempts).text =
            quiz.maxAttempts?.let { getString(R.string.quiz_attempts, it) }
                ?: getString(R.string.unlimited)
        findViewById<TextView>(R.id.tvPreExamRanking).text =
            if (quiz.rankingEnabled) getString(R.string.mode_ranked)
            else getString(R.string.mode_practice)
        findViewById<TextView>(R.id.tvPreExamShuffle).text =
            getString(R.string.shuffle_both)

        val descText = quiz.description.ifBlank { "Bộ đề luyện tập trắc nghiệm Tiếng Anh 12." }
        val baseHint = if (quiz.questionCount > 0) {
            getString(R.string.pre_exam_hint_ready)
        } else {
            getString(R.string.pre_exam_hint_empty)
        }

        val tvHint = findViewById<TextView>(R.id.tvPreExamHint)
        tvHint.text = "$descText\n$baseHint"

        val parentContainer = tvHint.parent as? LinearLayout ?: return
        parentContainer.findViewWithTag<View>("dynamic_stats_reviews")?.let {
            parentContainer.removeView(it)
        }

        val wrapper = LinearLayout(this).apply {
            tag = "dynamic_stats_reviews"
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 16, 0, 8) }
        }

        val statsCardBg = GradientDrawable().apply {
            setColor(Color.parseColor("#EEF4FF"))
            cornerRadius = 20f
            setStroke(2, Color.parseColor("#BFDBFE"))
        }
        val statsCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = statsCardBg
            setPadding(28, 22, 28, 22)
        }
        statsCard.addView(TextView(this).apply {
            text = "📊 Thống kê kết quả"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E3A8A"))
        })
        statsCard.addView(TextView(this).apply {
            text = if (stats.attemptCount > 0) {
                String.format(
                    Locale.US,
                    "Lượt đã làm: %d  •  Điểm TB: %.1f\nCao nhất: %.1f  •  Thấp nhất: %.1f",
                    stats.attemptCount, stats.avgScore, stats.highestScore, stats.lowestScore
                )
            } else {
                "Chưa có lượt làm nào. Hãy là người đầu tiên chinh phục đề này!"
            }
            textSize = 13f
            setTextColor(Color.parseColor("#334155"))
            setPadding(0, 8, 0, 0)
        })
        wrapper.addView(statsCard)

        val rootComments = comments.filter { it.parentId.isBlank() }
        val repliesByParent = comments.filter { it.parentId.isNotBlank() }
            .sortedBy { it.createdAt?.seconds ?: 0L }
            .groupBy { it.parentId }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(4, 24, 4, 12)
        }
        headerRow.addView(TextView(this).apply {
            text = "💬 Đánh giá & Bình luận"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0F172A"))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        })
        if (rootComments.isNotEmpty()) {
            val avgStars = rootComments.map { it.rating }.average()
            headerRow.addView(TextView(this).apply {
                text = String.format(Locale.US, "★ %.1f/5 (%d)", avgStars, rootComments.size)
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#D97706"))
            })
        }
        wrapper.addView(headerRow)

        if (rootComments.isEmpty()) {
            val emptyBg = GradientDrawable().apply {
                setColor(Color.parseColor("#F8FAFC"))
                cornerRadius = 18f
                setStroke(2, Color.parseColor("#E2E8F0"))
            }
            wrapper.addView(TextView(this).apply {
                text = "Chưa có đánh giá nào. Hoàn thành bài làm để gửi nhận xét đầu tiên!"
                textSize = 13f
                setTextColor(Color.parseColor("#64748B"))
                background = emptyBg
                setPadding(28, 24, 28, 24)
            })
        } else {
            rootComments.take(15).forEach { c ->
                val itemBg = GradientDrawable().apply {
                    setColor(Color.parseColor("#F8FAFC"))
                    cornerRadius = 18f
                    setStroke(2, Color.parseColor("#E2E8F0"))
                }
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = itemBg
                    setPadding(24, 20, 24, 20)
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { setMargins(0, 0, 0, 14) }
                }

                card.addView(buildCommentBodyView(quiz, c, isReply = false, rootComment = c))

                val childReplies = repliesByParent[c.id].orEmpty()
                if (childReplies.isNotEmpty()) {
                    val replyBoxBg = GradientDrawable().apply {
                        setColor(Color.parseColor("#EFF6FF"))
                        cornerRadius = 14f
                    }
                    val replyContainer = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        background = replyBoxBg
                        setPadding(20, 14, 20, 14)
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { setMargins(40, 12, 0, 0) }
                    }
                    childReplies.forEachIndexed { idx, r ->
                        replyContainer.addView(buildCommentBodyView(quiz, r, isReply = true, rootComment = c))
                        if (idx < childReplies.size - 1) {
                            replyContainer.addView(View(this).apply {
                                setBackgroundColor(Color.parseColor("#DBEAFE"))
                                layoutParams = LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT, 2
                                ).apply { setMargins(0, 10, 0, 10) }
                            })
                        }
                    }
                    card.addView(replyContainer)
                }

                wrapper.addView(card)
            }
        }

        val insertIdx = parentContainer.indexOfChild(tvHint) + 1
        parentContainer.addView(wrapper, insertIdx)
    }

    private fun buildCommentBodyView(
        quiz: Quiz,
        c: QuizComment,
        isReply: Boolean,
        rootComment: QuizComment
    ): LinearLayout {
        val block = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val topRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val isTeacher = c.userRole.equals("teacher", ignoreCase = true) ||
                c.userRole.equals("admin", ignoreCase = true)

        val initial = c.userName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "H"
        val avatarBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor(if (isTeacher) "#FEF3C7" else "#DBEAFE"))
        }
        val avatarSize = if (isReply) 44 else 56
        val avatarView = TextView(this).apply {
            text = initial
            textSize = if (isReply) 11f else 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor(if (isTeacher) "#B45309" else "#1D4ED8"))
            gravity = Gravity.CENTER
            background = avatarBg
            layoutParams = LinearLayout.LayoutParams(avatarSize, avatarSize).apply {
                setMargins(0, 0, 14, 0)
            }
        }

        val nameContainer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        nameContainer.addView(TextView(this).apply {
            text = c.userName.ifBlank { "Học sinh" }
            textSize = if (isReply) 13f else 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E293B"))
        })
        if (isTeacher) {
            val badgeBg = GradientDrawable().apply {
                setColor(Color.parseColor("#FEF3C7"))
                cornerRadius = 10f
            }
            nameContainer.addView(TextView(this).apply {
                text = "Giáo viên"
                textSize = 10f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.parseColor("#B45309"))
                background = badgeBg
                setPadding(12, 3, 12, 3)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(10, 0, 0, 0) }
            })
        }

        topRow.addView(avatarView)
        topRow.addView(nameContainer)

        if (!isReply) {
            val starsStr = "★".repeat(c.rating.coerceIn(1, 5)) + "☆".repeat(5 - c.rating.coerceIn(1, 5))
            val starView = TextView(this).apply {
                text = starsStr
                textSize = 13f
                setTextColor(Color.parseColor("#F59E0B"))
            }
            topRow.addView(starView)
        }
        block.addView(topRow)

        val leftIndent = if (isReply) 58 else 70
        block.addView(TextView(this).apply {
            text = c.content
            textSize = 13f
            setTextColor(Color.parseColor("#334155"))
            setPadding(leftIndent, 6, 0, 8)
        })

        // Thanh hành động: Thích • Phản hồi • Báo cáo
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(leftIndent, 2, 0, 0)
        }

        var likedState = c.isLiked
        var likeTotal = c.likeCount
        val btnLike = TextView(this).apply {
            text = if (likedState) "👍 Đã thích ($likeTotal)" else "👍 Thích ($likeTotal)"
            textSize = 12f
            setTypeface(null, if (likedState) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(Color.parseColor(if (likedState) "#2563EB" else "#64748B"))
            setPadding(0, 6, 28, 6)
            setOnClickListener {
                resultRepo.toggleCommentLike(c.id) { res ->
                    res.onSuccess { data ->
                        likedState = data.liked
                        likeTotal = data.likeCount
                        text = if (likedState) "👍 Đã thích ($likeTotal)" else "👍 Thích ($likeTotal)"
                        setTypeface(null, if (likedState) Typeface.BOLD else Typeface.NORMAL)
                        setTextColor(Color.parseColor(if (likedState) "#2563EB" else "#64748B"))
                    }
                }
            }
        }

        val btnReply = TextView(this).apply {
            text = "💬 Phản hồi"
            textSize = 12f
            setTextColor(Color.parseColor("#475569"))
            setPadding(0, 6, 28, 6)
            setOnClickListener { showReplyDialog(quiz, rootComment) }
        }

        val btnReport = TextView(this).apply {
            text = "🚩 Báo cáo"
            textSize = 12f
            setTextColor(Color.parseColor("#DC2626"))
            setPadding(0, 6, 12, 6)
            setOnClickListener { showReportDialog(c) }
        }

        actionRow.addView(btnLike)
        actionRow.addView(btnReply)
        actionRow.addView(btnReport)
        block.addView(actionRow)

        return block
    }
}