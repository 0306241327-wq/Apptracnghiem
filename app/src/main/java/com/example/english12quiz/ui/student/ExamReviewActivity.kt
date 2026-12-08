package com.example.english12quiz.ui.student

import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.english12quiz.R

class ExamReviewActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_RESULT_ID = "EXAM_REVIEW_RESULT_ID"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_exam_review)

        findViewById<Button>(R.id.btnReviewBackHome).apply {
            text = "Quay lại điểm số"
            setOnClickListener { finish() }
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = finish()
        })

        val resultId = intent.getStringExtra(EXTRA_RESULT_ID).orEmpty()
        val review = runCatching {
            ExamReviewStore.load(this, resultId)
        }.getOrElse { error ->
            AlertDialog.Builder(this)
                .setTitle("Không mở được bài xem lại")
                .setMessage("Không đọc được dữ liệu xem lại: ${error.localizedMessage}")
                .setPositiveButton("Quay lại") { _, _ -> finish() }
                .setCancelable(false)
                .show()
            return
        }

        findViewById<TextView>(R.id.tvReviewQuizTitle).text = review.title
        findViewById<TextView>(R.id.tvReviewHeading).text =
            if (review.timeUp) "Hết giờ — Xem lại bài làm" else "Xem lại bài làm"

        val correct = review.questions.count { it.selectedKey == it.correctKey }
        val skipped = review.questions.count { it.selectedKey == null }
        val wrong = review.questions.size - correct - skipped
        findViewById<TextView>(R.id.tvReviewSummary).text =
            "Đúng: $correct   •   Sai: $wrong   •   Bỏ trống: $skipped"

        findViewById<RecyclerView>(R.id.rvReviewQuestions).apply {
            layoutManager = LinearLayoutManager(this@ExamReviewActivity)
            adapter = ExamReviewAdapter(review.questions)
        }
    }
}