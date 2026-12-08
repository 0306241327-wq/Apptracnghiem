package com.example.english12quiz.ui.student

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.english12quiz.R
import com.example.english12quiz.data.model.ExamQuestion

class ExamQuestionAdapter (
    private val onSelected: (questionId: String, originalOptionKey: String) -> Unit
) : RecyclerView.Adapter <ExamQuestionAdapter.Holder> () {

    private var items: List <ExamQuestion> = emptyList ()
    private var selected: Map <String, String> = emptyMap ()

    fun showQuestions (value: List <ExamQuestion>, answers: Map <String, String>) {
        items = value
        selected = answers
        notifyDataSetChanged ()
    }

    /** Cập nhật dữ liệu mà không vẽ lại toàn bộ RecyclerView mỗi giây. */
    fun updateAnswers (value: Map<String, String>) {
        selected = value
    }

    class Holder (view: View) : RecyclerView.ViewHolder (view) {
        val question: TextView = view.findViewById (R.id.tvExamQuestion)
        val group: RadioGroup = view.findViewById (R.id.rgExamAnswers)
        val buttons: List <RadioButton> = listOf(
            view.findViewById (R.id.rbExamA),
            view.findViewById (R.id.rbExamB),
            view.findViewById (R.id.rbExamC),
            view.findViewById (R.id.rbExamD)
        )
    }

    override fun onCreateViewHolder (parent: ViewGroup, viewType: Int): Holder {
        val root = LayoutInflater.from (parent.context)
            .inflate (R.layout.item_exam_question, parent, false)
        return Holder (root)
    }

    override fun onBindViewHolder (holder: Holder, position: Int) {
        val q = items [position]
        holder.question.text = "Câu ${position + 1}: ${q.text}"
        holder.group.setOnCheckedChangeListener(null)

        q.options.forEachIndexed { index, option ->
            holder.buttons [index].text = "${'A' + index}. ${option.text}"
        }

        val selectedIndex = q.options.indexOfFirst {
            it.key == selected [q.id]
        }
        holder.group.clearCheck ()
        if (selectedIndex >= 0) {
            holder.group.check(holder.buttons [selectedIndex].id)
        }

        holder.group.setOnCheckedChangeListener { _, checkedId ->
            val index = holder.buttons.indexOfFirst { it.id == checkedId }
            if (index >= 0) onSelected (q.id, q.options [index].key)
        }
    }

    override fun getItemCount (): Int = items.size
}
