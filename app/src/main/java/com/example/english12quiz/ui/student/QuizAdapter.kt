package com.example.english12quiz.ui.student

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.english12quiz.R
import com.example.english12quiz.data.model.Quiz
import java.util.Locale

class QuizAdapter(
    private val items: MutableList<Quiz> = mutableListOf(),
    private var favoriteIds: Set<String> = emptySet(),
    private val onToggleFavorite: ((Quiz) -> Unit)? = null,
    private val onClick: (Quiz) -> Unit
) : RecyclerView.Adapter<QuizAdapter.QuizViewHolder>() {

    // Lưu thống kê thật theo từng quizId: Pair(số_lượt_làm, điểm_trung_bình)
    private var userStatsMap: Map<String, Pair<Int, Double>> = emptyMap()

    class QuizViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val tvTopicName: TextView = view.findViewById(R.id.tvTopicName)
        val tvQuizTitle: TextView = view.findViewById(R.id.tvQuizTitle)
        val tvQuizMeta: TextView = view.findViewById(R.id.tvQuizMeta)
        val tvStatus: TextView = view.findViewById(R.id.tvStatus)
        val tvPracticeLabel: TextView = view.findViewById(R.id.tvPracticeLabel)
        val btnStartQuiz: Button = view.findViewById(R.id.btnStartQuiz)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): QuizViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_student_quiz, parent, false)
        return QuizViewHolder(view)
    }

    override fun onBindViewHolder(holder: QuizViewHolder, position: Int) {
        val ctx = holder.itemView.context
        val quiz = items[position]
        val isFav = favoriteIds.contains(quiz.id)
        val isNew = quiz.createdAt > 0L &&
                (System.currentTimeMillis() - quiz.createdAt) <= 7L * 24 * 3600 * 1000L

        holder.tvTopicName.text = buildString {
            append(quiz.topicName)
            append(" • ${quiz.difficulty}")
            if (isNew) append(" • [MỚI]")
        }

        val favMark = if (isFav) "♥ " else "♡ "
        holder.tvQuizTitle.text = "$favMark${quiz.title}"
        holder.tvQuizTitle.setOnClickListener {
            onToggleFavorite?.invoke(quiz) ?: onClick(quiz)
        }

        val duration = quiz.durationMinutes ?: 0
        val attempts = quiz.maxAttempts?.let {
            ctx.getString(R.string.quiz_attempts, it)
        } ?: ctx.getString(R.string.unlimited_attempts)

        val baseMeta = ctx.getString(
            R.string.quiz_meta_format,
            quiz.questionCount,
            duration,
            attempts
        )

        val realStat = userStatsMap[quiz.id]
        val attemptCount = realStat?.first ?: quiz.attemptCount
        val avgScore = realStat?.second ?: quiz.avgScore

        val statsMeta = String.format(
            Locale.US,
            "\nĐã làm: %d lượt • Điểm TB: %.1f",
            attemptCount,
            avgScore
        )
        holder.tvQuizMeta.text = baseMeta + statsMeta

        holder.tvStatus.text = if (isFav) "Đã thích ♥" else quiz.status
        holder.tvStatus.setOnClickListener {
            onToggleFavorite?.invoke(quiz)
        }

        holder.tvPracticeLabel.text = if (quiz.rankingEnabled) {
            ctx.getString(R.string.mode_ranked_short)
        } else {
            ctx.getString(R.string.mode_practice_short)
        }

        holder.btnStartQuiz.setOnClickListener { onClick(quiz) }
        holder.itemView.setOnClickListener { onClick(quiz) }
    }

    override fun getItemCount(): Int = items.size

    fun submitData(newItems: List<Quiz>, newFavorites: Set<String> = favoriteIds) {
        items.clear()
        items.addAll(newItems)
        favoriteIds = newFavorites
        notifyDataSetChanged()
    }

    fun updateStats(newStats: Map<String, Pair<Int, Double>>) {
        userStatsMap = newStats
        notifyDataSetChanged()
    }
}