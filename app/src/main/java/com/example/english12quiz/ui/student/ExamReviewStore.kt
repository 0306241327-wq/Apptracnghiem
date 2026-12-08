package com.example.english12quiz.ui.student

import android.content.Context
import com.example.english12quiz.data.model.ExamOption
import com.example.english12quiz.data.model.ExamQuestion
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class ReviewQuestion(
    val id: String,
    val text: String,
    val options: List<ExamOption>,
    val correctKey: String,
    val selectedKey: String?
)

data class ExamReview(
    val quizId: String,
    val title: String,
    val timeUp: Boolean,
    val questions: List<ReviewQuestion>
)

object ExamReviewStore {

    private fun file(context: Context, resultId: String): File {
        require(resultId.isNotBlank() && resultId.all { it.isLetterOrDigit() || it == '-' || it == '_' }) {
            "Mã lượt làm bài không hợp lệ"
        }
        return File(context.filesDir, "exam_review_$resultId.json")
    }

    fun save(
        context: Context,
        resultId: String,
        title: String,
        questions: List<ExamQuestion>,
        answers: Map<String, String>,
        timeUp: Boolean,
        quizId: String = ""
    ) {
        val rows = JSONArray()
        questions.forEach { q ->
            require(q.options.size == 4) { "Câu hỏi ${q.id} thiếu đáp án" }
            val optionArray = JSONArray()
            q.options.forEach { option ->
                optionArray.put(JSONObject().apply {
                    put("key", option.key)
                    put("text", option.text)
                })
            }
            rows.put(JSONObject().apply {
                put("id", q.id)
                put("text", q.text)
                put("options", optionArray)
                put("correctKey", q.correctAnswer)
                put("selectedKey", answers[q.id] ?: "")
            })
        }
        val data = JSONObject().apply {
            put("quizId", quizId)
            put("title", title)
            put("timeUp", timeUp)
            put("questions", rows)
        }
        file(context, resultId).writeText(data.toString(), Charsets.UTF_8)
    }

    fun load(context: Context, resultId: String): ExamReview {
        val root = JSONObject(file(context, resultId).readText(Charsets.UTF_8))
        val rows = root.getJSONArray("questions")
        val questions = (0 until rows.length()).map { index ->
            val q = rows.getJSONObject(index)
            val options = q.getJSONArray("options")
            ReviewQuestion(
                id = q.getString("id"),
                text = q.getString("text"),
                options = (0 until options.length()).map { i ->
                    val item = options.getJSONObject(i)
                    ExamOption(item.getString("key"), item.getString("text"))
                },
                correctKey = q.getString("correctKey"),
                selectedKey = q.optString("selectedKey").takeIf { it.isNotBlank() }
            )
        }
        return ExamReview(
            quizId = root.optString("quizId", ""),
            title = root.getString("title"),
            timeUp = root.optBoolean("timeUp", false),
            questions = questions
        )
    }
}