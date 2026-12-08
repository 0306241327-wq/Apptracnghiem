package com.example.english12quiz.ui.teacher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import com.example.english12quiz.R
import com.example.english12quiz.data.model.Question
import com.example.english12quiz.data.model.Quiz
import com.example.english12quiz.data.repository.ApiTeacherQuizRepository
import com.google.firebase.firestore.FirebaseFirestoreException

class QuestionFormActivity : Activity() {

    private val quizRepo = ApiTeacherQuizRepository()

    private lateinit var quizId: String
    private lateinit var listContainer: LinearLayout
    private lateinit var tvQuestionCount: TextView
    private lateinit var spDifficulty: Spinner

    private var questionCount = 0
    private var quizTopicName = ""
    private var allQuestions: List<Question> = emptyList()
    private var filterDifficulty = "Tất cả"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_question_form)

        quizId = intent.getStringExtra("QUIZ_ID").orEmpty()
        if (quizId.isBlank()) {
            showToast("Thiếu mã đề thi")
            finish()
            return
        }

        findViewById<TextView>(R.id.tvQuizTitle).text =
            intent.getStringExtra("QUIZ_TITLE").orEmpty()

        tvQuestionCount = findViewById(R.id.tvQuestionCount)
        listContainer = findViewById(R.id.listContainer)

        findViewById<View>(R.id.btnBack).setOnClickListener { finish() }

        val etText = findViewById<EditText>(R.id.etQuestionText)
        val etA = findViewById<EditText>(R.id.etOptionA)
        val etB = findViewById<EditText>(R.id.etOptionB)
        val etC = findViewById<EditText>(R.id.etOptionC)
        val etD = findViewById<EditText>(R.id.etOptionD)
        val rgCorrect = findViewById<RadioGroup>(R.id.rgCorrect)
        val btnAdd = findViewById<Button>(R.id.btnAddQuestion)

        // Chèn Spinner chọn Mức độ khó cho câu hỏi ngay trước nút Thêm câu hỏi
        spDifficulty = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@QuestionFormActivity,
                android.R.layout.simple_spinner_dropdown_item,
                Question.DIFFICULTIES
            )
            setSelection(1) // Mặc định: Trung bình
        }
        (btnAdd.parent as? ViewGroup)?.let { formParent ->
            val idx = formParent.indexOfChild(btnAdd)
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 8, 0, 8)
                addView(TextView(this@QuestionFormActivity).apply {
                    text = "Mức độ khó: "
                    textSize = 14f
                })
                addView(spDifficulty)
            }
            formParent.addView(row, idx)
        }

        // Lấy thông tin chủ đề của bộ đề để gắn vào từng câu hỏi
        quizRepo.getQuiz(quizId) { res ->
            res.onSuccess { quizTopicName = it.topicName }
        }

        // THÊM CÂU HỎI
        btnAdd.setOnClickListener {
            val fields = listOf(etText, etA, etB, etC, etD)
            val empty = fields.firstOrNull { it.text.toString().isBlank() }
            if (empty != null) {
                empty.error = "Không được để trống"
                empty.requestFocus()
                return@setOnClickListener
            }

            val correct = when (rgCorrect.checkedRadioButtonId) {
                R.id.rbB -> "B"
                R.id.rbC -> "C"
                R.id.rbD -> "D"
                else -> "A"
            }
            val selectedDifficulty = Question.DIFFICULTIES[spDifficulty.selectedItemPosition]

            val question = Question(
                topicName = quizTopicName,
                difficulty = selectedDifficulty,
                text = etText.text.toString().trim(),
                optionA = etA.text.toString().trim(),
                optionB = etB.text.toString().trim(),
                optionC = etC.text.toString().trim(),
                optionD = etD.text.toString().trim(),
                correctAnswer = correct
            )

            quizRepo.addQuestion(quizId, question) { result ->
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    result.onSuccess {
                        fields.forEach { it.setText("") }
                        rgCorrect.check(R.id.rbA)
                        loadQuestions()
                        showToast("Đã thêm câu hỏi ($selectedDifficulty)")
                    }.onFailure { error ->
                        showToast("Thêm thất bại: ${error.message}")
                    }
                }
            }
        }

        // MỞ ĐỀ THI
        findViewById<Button>(R.id.btnPublishQuiz).setOnClickListener {
            if (questionCount == 0) {
                showToast("Hãy thêm ít nhất một câu hỏi")
                return@setOnClickListener
            }

            quizRepo.setStatus(quizId, Quiz.LIVE) { result ->
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    result.onSuccess {
                        showToast("Đề đã mở (Live)")
                        finish()
                    }.onFailure { error ->
                        showToast("Lỗi: ${error.message}")
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::quizId.isInitialized && quizId.isNotBlank()) {
            loadQuestions()
        }
    }

    private fun loadQuestions() {
        quizRepo.getQuestions(quizId, withKey = true) { result ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                result.onSuccess { questions ->
                    allQuestions = questions
                    render(questions)
                }.onFailure { error ->
                    showToast("Không tải được câu hỏi: ${error.message}")
                }
            }
        }
    }

    private fun render(questions: List<Question>) {
        questionCount = questions.size
        tvQuestionCount.text = "$questionCount câu hỏi"
        listContainer.removeAllViews()

        // NÚT NHẬP EXCEL / CSV
        val importButton = Button(this).apply {
            text = "Nhập Excel / CSV"
            setOnClickListener {
                startActivity(
                    Intent(this@QuestionFormActivity, ImportQuestionsActivity::class.java)
                        .putExtra("QUIZ_ID", quizId)
                        .putExtra("QUIZ_TITLE", intent.getStringExtra("QUIZ_TITLE").orEmpty())
                )
            }
        }
        listContainer.addView(importButton)

        // Bộ lọc câu hỏi theo Mức độ khó
        val filterOptions = listOf("Tất cả") + Question.DIFFICULTIES
        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 8, 0, 8)
            addView(TextView(this@QuestionFormActivity).apply {
                text = "Lọc mức độ: "
                textSize = 14f
            })
            val spFilter = Spinner(this@QuestionFormActivity).apply {
                adapter = ArrayAdapter(
                    this@QuestionFormActivity,
                    android.R.layout.simple_spinner_dropdown_item,
                    filterOptions
                )
                setSelection(filterOptions.indexOf(filterDifficulty).coerceAtLeast(0), false)
                onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                    override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                        val chosen = filterOptions[pos]
                        if (chosen != filterDifficulty) {
                            filterDifficulty = chosen
                            render(allQuestions)
                        }
                    }
                    override fun onNothingSelected(p: AdapterView<*>?) = Unit
                }
            }
            addView(spFilter)
        }
        listContainer.addView(filterRow)

        val displayed = if (filterDifficulty == "Tất cả") {
            questions
        } else {
            questions.filter { it.difficulty.equals(filterDifficulty, ignoreCase = true) }
        }

        if (displayed.isEmpty()) {
            listContainer.addView(
                TextView(this).apply {
                    text = "Chưa có câu hỏi nào phù hợp."
                    setTextColor(Color.GRAY)
                    setPadding(16, 20, 16, 20)
                }
            )
            return
        }

        val inflater = LayoutInflater.from(this)
        displayed.forEachIndexed { index, question ->
            val card = inflater.inflate(R.layout.item_teacher_question, listContainer, false)

            val topicTag = question.topicName.ifBlank { quizTopicName }.ifBlank { "Tiếng Anh 12" }
            card.findViewById<TextView>(R.id.tvQuestionTitle).text =
                "${index + 1}. [${question.difficulty} • $topicTag] ${question.text}"

            val options = mapOf(
                "A" to (card.findViewById<TextView>(R.id.tvOptionA) to "A. ${question.optionA}"),
                "B" to (card.findViewById<TextView>(R.id.tvOptionB) to "B. ${question.optionB}"),
                "C" to (card.findViewById<TextView>(R.id.tvOptionC) to "C. ${question.optionC}"),
                "D" to (card.findViewById<TextView>(R.id.tvOptionD) to "D. ${question.optionD}")
            )

            options.forEach { (letter, pair) ->
                val (tv, label) = pair
                if (letter == question.correctAnswer) {
                    tv.text = "$label ✓ (Đáp án đúng)"
                    tv.setBackgroundColor(Color.rgb(229, 247, 235))
                    tv.setTextColor(Color.rgb(21, 128, 77))
                } else {
                    tv.text = label
                    tv.setBackgroundColor(Color.TRANSPARENT)
                    tv.setTextColor(Color.rgb(30, 53, 88))
                }
            }

            // Chạm vào thẻ câu hỏi để Sửa câu hỏi / Mức độ khó
            card.setOnClickListener { showEditQuestionDialog(question) }

            val btnDelete = card.findViewById<View>(R.id.btnDeleteQuestion)
            btnDelete.isClickable = true
            btnDelete.setOnClickListener { confirmDeleteQuestion(question) }

            listContainer.addView(card)
        }
    }

    private fun showEditQuestionDialog(question: Question) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 20, 36, 8)
        }
        val edtQ = EditText(this).apply { setText(question.text); hint = "Nội dung câu hỏi" }
        val edtA = EditText(this).apply { setText(question.optionA); hint = "Đáp án A" }
        val edtB = EditText(this).apply { setText(question.optionB); hint = "Đáp án B" }
        val edtC = EditText(this).apply { setText(question.optionC); hint = "Đáp án C" }
        val edtD = EditText(this).apply { setText(question.optionD); hint = "Đáp án D" }

        val spDiff = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@QuestionFormActivity,
                android.R.layout.simple_spinner_dropdown_item,
                Question.DIFFICULTIES
            )
            setSelection(Question.DIFFICULTIES.indexOf(question.difficulty).coerceAtLeast(1))
        }

        val rg = RadioGroup(this).apply { orientation = RadioGroup.HORIZONTAL }
        listOf("A", "B", "C", "D").forEach { key ->
            val rb = RadioButton(this).apply {
                text = key
                tag = key
            }
            rg.addView(rb)
            if (key == question.correctAnswer) rg.check(rb.id)
        }

        layout.addView(edtQ)
        layout.addView(edtA)
        layout.addView(edtB)
        layout.addView(edtC)
        layout.addView(edtD)
        layout.addView(spDiff)
        layout.addView(rg)

        AlertDialog.Builder(this)
            .setTitle("Sửa câu hỏi")
            .setView(layout)
            .setPositiveButton("Lưu") { _, _ ->
                val chosenAns = (0 until rg.childCount)
                    .map { rg.getChildAt(it) as RadioButton }
                    .firstOrNull { it.isChecked }
                    ?.tag?.toString() ?: question.correctAnswer

                val updated = question.copy(
                    topicName = question.topicName.ifBlank { quizTopicName },
                    difficulty = Question.DIFFICULTIES[spDiff.selectedItemPosition],
                    text = edtQ.text.toString().trim().ifBlank { question.text },
                    optionA = edtA.text.toString().trim().ifBlank { question.optionA },
                    optionB = edtB.text.toString().trim().ifBlank { question.optionB },
                    optionC = edtC.text.toString().trim().ifBlank { question.optionC },
                    optionD = edtD.text.toString().trim().ifBlank { question.optionD },
                    correctAnswer = chosenAns
                )
                quizRepo.updateQuestion(quizId, updated) { res ->
                    runOnUiThread {
                        res.onSuccess {
                            showToast("Đã cập nhật câu hỏi")
                            loadQuestions()
                        }.onFailure { showToast("Lỗi: ${it.message}") }
                    }
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun confirmDeleteQuestion(question: Question) {
        if (question.id.isBlank()) {
            showError("Không thể xóa", "Câu hỏi chưa có ID Firestore hợp lệ.")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Xóa câu hỏi?")
            .setMessage("Bạn có chắc muốn xóa câu hỏi:\n\n" + question.text)
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Xóa") { _, _ -> deleteQuestionFromFirebase(question) }
            .show()
    }

    private fun deleteQuestionFromFirebase(question: Question) {
        showToast("Đang xóa câu hỏi...")
        quizRepo.deleteQuestion(quizId, question.id) { result ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                result.onSuccess {
                    showToast("Xóa câu hỏi thành công")
                    loadQuestions()
                }.onFailure { error ->
                    Log.e("DeleteQuestion", "Không xóa được quizId=$quizId, questionId=${question.id}", error)
                    val errorCode = (error as? FirebaseFirestoreException)?.code?.name ?: "UNKNOWN"
                    showError(
                        "Xóa câu hỏi thất bại",
                        "Mã lỗi: $errorCode\n\nChi tiết: ${error.message}"
                    )
                }
            }
        }
    }

    private fun showError(title: String, message: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton("Đóng", null)
            .show()
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }
}