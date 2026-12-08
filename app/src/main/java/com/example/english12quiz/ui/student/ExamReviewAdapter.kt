package com.example.english12quiz.ui.student

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.english12quiz.R

class ExamReviewAdapter (
    private val questions: List<ReviewQuestion>
) : RecyclerView.Adapter <ExamReviewAdapter.Holder> () {

    class Holder (view: View) : RecyclerView.ViewHolder (view) {
        val title: TextView = view.findViewById (R.id.tvReviewQuestion)
        val status: TextView = view.findViewById (R.id.tvReviewStatus)
        val options: List<TextView> = listOf (
            view.findViewById (R.id.tvReviewOptionA),
            view.findViewById (R.id.tvReviewOptionB),
            view.findViewById (R.id.tvReviewOptionC),
            view.findViewById (R.id.tvReviewOptionD)
        )
        val selected: TextView = view.findViewById (R.id.tvReviewSelected)
        val correct: TextView = view.findViewById (R.id.tvReviewCorrect)
    }

    override fun onCreateViewHolder (parent: ViewGroup, viewType: Int): Holder {
        val view = LayoutInflater.from (parent.context)
            .inflate (R.layout.item_exam_review_question, parent, false)
        return Holder (view)
    }

    override fun onBindViewHolder (holder: Holder, position: Int) {
        val question = questions [position]
        val isCorrect = question.selectedKey == question.correctKey
        val isSkipped = question.selectedKey == null

        holder.title.text = "Câu ${position + 1}: ${question.text}"
        holder.status.text = when {
            isSkipped -> "CHƯA TRẢ LỜI"
            isCorrect -> "ĐÚNG ✓"
            else -> "SAI ✗"
        }
        holder.status.setTextColor (
            when {
                isSkipped -> Color.rgb (110, 116, 128)
                isCorrect -> Color.rgb (21, 128, 77)
                else -> Color.rgb (190, 36, 36)
            }
        )

        val labels = listOf ("A", "B", "C", "D")
        question.options.forEachIndexed { index, option ->
            val selected = option.key == question.selectedKey
            val correct = option.key == question.correctKey
            val suffix = when {
                correct && selected -> "   ✓ Bạn chọn đúng"
                correct -> "   ✓ Đáp án đúng"
                selected -> "   ✗ Bạn đã chọn"
                else -> ""
            }

            holder.options [index].apply {
                text = "${labels[index]}. ${option.text}$suffix"
                setBackgroundColor (
                    when {
                        correct -> Color.rgb (229, 247, 235)
                        selected -> Color.rgb (255, 231, 231)
                        else -> Color.rgb (244, 246, 250)
                    }
                )
                setTextColor (
                    when {
                        correct -> Color.rgb (21, 128, 77)
                        selected -> Color.rgb (186, 38, 38)
                        else -> Color.rgb (30, 53, 88)
                    }
                )
            }
        }

        fun displayAnswer (key: String?): String {
            if (key == null) return "Chưa trả lời"
            val index = question.options.indexOfFirst { it.key == key }
            if (index < 0) return "Không xác định"
            return "${labels [index]}. ${question.options[index].text}"
        }

        holder.selected.text = "Bạn đã chọn: ${displayAnswer(question.selectedKey)}"
        holder.correct.text = "Đáp án đúng: ${displayAnswer(question.correctKey)}"
    }

    override fun getItemCount (): Int = questions.size
}
