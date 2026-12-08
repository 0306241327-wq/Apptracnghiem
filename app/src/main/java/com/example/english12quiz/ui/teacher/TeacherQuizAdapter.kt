package com.example.english12quiz.ui.teacher

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.english12quiz.R
import com.example.english12quiz.data.model.Quiz

class TeacherQuizAdapter (
    private val quizzes: List <Quiz>,
    private val onManageQuestions: (Quiz) -> Unit,
    private val onViewResults: (Quiz) -> Unit,
    private val onMoreOptions: (Quiz) -> Unit
) : RecyclerView.Adapter <TeacherQuizAdapter.ViewHolder> () {

    class ViewHolder (view: View) : RecyclerView.ViewHolder (view) {
        val tvTitle: TextView = view.findViewById (R.id.tvQuizTitle)
        val tvSubject: TextView = view.findViewById (R.id.tvSubject)
        val tvInfo: TextView = view.findViewById (R.id.tvQuizInfo)
        val tvStatus: TextView = view.findViewById (R.id.tvStatus)
        val btnMore: TextView = view.findViewById (R.id.btnMore)
        val btnManageQuestions: Button = view.findViewById (R.id.btnManageQuestions)
        val btnViewResults: Button = view.findViewById (R.id.btnViewResults)
    }

    override fun onCreateViewHolder (parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from (parent.context)
            .inflate (R.layout.item_teacher_quiz, parent, false)
        return ViewHolder (view)
    }

    override fun onBindViewHolder (holder: ViewHolder, position: Int) {
        val quiz = quizzes [position]
        val ctx = holder.itemView.context
        holder.tvTitle.text = quiz.title
        holder.tvSubject.text = quiz.topicName
        holder.tvInfo.text = "${quiz.durationMinutes ?: 0} phút • ${quiz.questionCount} câu hỏi"
        holder.tvStatus.text = quiz.status

        val (textColor, backgroundColor) = when (quiz.status) {
            Quiz.LIVE -> Color.rgb (21, 128, 77) to Color.rgb (229, 247, 235)
            Quiz.COMPLETED -> Color.rgb (94, 102, 114) to Color.rgb (237, 240, 243)
            else -> Color.rgb (159, 95, 0) to Color.rgb (255, 246, 221)
        }
        holder.tvStatus.setTextColor (textColor)
        val badge = (holder.tvStatus.background?.mutate () as? GradientDrawable)
            ?: GradientDrawable ().apply {
                cornerRadius = 10 * ctx.resources.displayMetrics.density
            }
        badge.setColor (backgroundColor)
        holder.tvStatus.background = badge

        holder.btnManageQuestions.setOnClickListener { onManageQuestions(quiz) }
        holder.btnViewResults.setOnClickListener { onViewResults(quiz) }
        holder.btnMore.setOnClickListener { onMoreOptions(quiz) }
        holder.itemView.setOnClickListener { onMoreOptions(quiz) }
    }

    override fun getItemCount(): Int = quizzes.size
}
