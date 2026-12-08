package com.example.english12quiz.ui.teacher

import android.app.Activity
import android.os.Bundle
import com.example.english12quiz.data.repository.ResultRepository
import com.example.english12quiz.ui.UiKit

/** Bảng điểm và thống kê chi tiết của một bộ. */
class TeacherResultsActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val quizId = intent.getStringExtra("QUIZ_ID").orEmpty()
        val title = intent.getStringExtra("QUIZ_TITLE").orEmpty()
        val root = UiKit.screen(this, "Thống kê: $title")
        if (quizId.isBlank()) {
            UiKit.toast(this, "Thiếu mã đề")
            finish()
            return
        }
        ResultRepository().getByQuiz(quizId) { result ->
            if (isFinishing || isDestroyed) return@getByQuiz
            result.onSuccess { list ->
                if (list.isEmpty()) {
                    root.addView(UiKit.text(this, "Chưa có học sinh nào nộp bài."))
                    return@onSuccess
                }
                val avg = list.map { it.score }.average()
                val highest = list.maxOf { it.score }
                val lowest = list.minOf { it.score }
                val passCount = list.count { it.score >= 5.0 }

                val summaryCard = UiKit.card(this)
                summaryCard.addView(UiKit.text(this, "Tổng quan bộ đề", 16f, bold = true))
                summaryCard.addView(
                    UiKit.text(
                        this,
                        "Số lượt thi: ${list.size} • Đạt (>=5đ): $passCount/${list.size}\n" +
                                "Điểm TB: ${UiKit.formatScore(avg)} • Cao nhất: ${UiKit.formatScore(highest)} • Thấp nhất: ${UiKit.formatScore(lowest)}",
                        14f
                    )
                )
                root.addView(summaryCard)

                list.forEachIndexed { index, submission ->
                    val card = UiKit.card(this)
                    card.addView(
                        UiKit.text(
                            this,
                            "${index + 1}. ${submission.userName.ifBlank { "(ẩn danh)" }}",
                            17f,
                            bold = true
                        )
                    )
                    val details = "Điểm ${UiKit.formatScore(submission.score)}/10 • " +
                            "đúng ${submission.correctCount}/${submission.totalQuestions}" +
                            if (submission.timeUp) " • hết giờ" else ""
                    card.addView(UiKit.text(this, details, 15f))
                    card.addView(UiKit.text(this, UiKit.formatDate(submission.submittedAt), 13f))
                    root.addView(card)
                }
            }.onFailure {
                UiKit.toast(this, "Không tải được kết quả: ${it.message}")
            }
        }
    }
}