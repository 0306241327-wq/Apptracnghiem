package com.example.english12quiz.ui.teacher

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import com.example.english12quiz.R
import com.example.english12quiz.data.model.Quiz
import com.example.english12quiz.data.repository.ApiTeacherQuizRepository
import com.example.english12quiz.ui.UiKit
import com.google.firebase.auth.FirebaseAuth

class QuizFormActivity : Activity() {

    private val quizRepo = ApiTeacherQuizRepository()
    private val auth = FirebaseAuth.getInstance()

    private var existing: Quiz? = null
    private lateinit var etDescription: EditText
    private lateinit var spDifficulty: Spinner
    private lateinit var cbRankingEnabled: CheckBox

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_quiz_form)

        val quizId = intent.getStringExtra("QUIZ_ID").orEmpty()
        val tvFormTitle = findViewById<TextView>(R.id.tvFormTitle)
        val etTitle = findViewById<EditText>(R.id.etTitle)
        val etSubject = findViewById<EditText>(R.id.etSubject)
        val etDuration = findViewById<EditText>(R.id.etDuration)
        val spStatus = findViewById<Spinner>(R.id.spStatus)
        val btnSave = findViewById<Button>(R.id.btnSaveQuiz)

        tvFormTitle.text = if (quizId.isBlank()) "Tạo đề thi mới" else "Sửa thông tin đề"
        if (quizId.isNotBlank()) btnSave.text = "Cập nhật đề thi"

        findViewById<TextView>(R.id.btnBack).setOnClickListener { finish() }

        spStatus.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            Quiz.STATUSES
        )

        // Chèn thêm các trường bắt buộc (Mô tả, Độ khó, Chế độ thi xếp hạng)
        injectExtraQuizFields(btnSave)

        setupSubjectPicker(etSubject)

        if (quizId.isNotBlank()) {
            btnSave.isEnabled = false
            quizRepo.getQuiz(quizId) { result ->
                if (isFinishing || isDestroyed) return@getQuiz
                result.onSuccess { quiz ->
                    existing = quiz
                    etTitle.setText(quiz.title)
                    etSubject.setText(quiz.topicName)
                    etDescription.setText(quiz.description)
                    etDuration.setText(quiz.durationMinutes?.toString().orEmpty())
                    spDifficulty.setSelection(
                        Quiz.DIFFICULTIES.indexOf(quiz.difficulty).coerceAtLeast(1)
                    )
                    cbRankingEnabled.isChecked = quiz.rankingEnabled
                    spStatus.setSelection(Quiz.STATUSES.indexOf(quiz.status).coerceAtLeast(0))
                    btnSave.isEnabled = true
                }.onFailure { error ->
                    UiKit.toast(this, "Không tải được đề: ${error.message}")
                    finish()
                }
            }
        }

        btnSave.setOnClickListener {
            val title = etTitle.text.toString().trim()
            val topicName = etSubject.text.toString().trim()
            val description = etDescription.text.toString().trim()
            val difficulty = Quiz.DIFFICULTIES[spDifficulty.selectedItemPosition]
            val rankingEnabled = cbRankingEnabled.isChecked
            val duration = etDuration.text.toString().toIntOrNull() ?: 0
            val status = Quiz.STATUSES[spStatus.selectedItemPosition]
            val questionCount = existing?.questionCount ?: 0

            when {
                title.isEmpty() -> {
                    etTitle.error = "Nhập tên đề thi"
                    etTitle.requestFocus()
                    return@setOnClickListener
                }
                topicName.isEmpty() -> {
                    UiKit.toast(this, "Hãy chọn chủ đề / môn học")
                    return@setOnClickListener
                }
                duration <= 0 -> {
                    etDuration.error = "Thời gian phải lớn hơn 0"
                    etDuration.requestFocus()
                    return@setOnClickListener
                }
                status == Quiz.LIVE && questionCount == 0 -> {
                    UiKit.toast(this, "Đề chưa có câu hỏi. Chọn Upcoming rồi thêm câu hỏi trước.")
                    return@setOnClickListener
                }
            }

            val uid = auth.currentUser?.uid
            if (uid == null) {
                UiKit.toast(this, "Chưa đăng nhập")
                return@setOnClickListener
            }

            val quiz = Quiz(
                id = quizId,
                topicName = topicName,
                title = title,
                description = description,
                difficulty = difficulty,
                questionCount = questionCount,
                durationMinutes = duration,
                maxAttempts = existing?.maxAttempts,
                rankingEnabled = rankingEnabled,
                shuffleQuestions = existing?.shuffleQuestions ?: true,
                shuffleAnswers = existing?.shuffleAnswers ?: true,
                createdAt = existing?.createdAt ?: System.currentTimeMillis(),
                ownerId = uid,
                status = status
            )

            btnSave.isEnabled = false
            quizRepo.saveQuiz(quiz, uid) { result ->
                if (isFinishing || isDestroyed) return@saveQuiz
                btnSave.isEnabled = true

                result.onSuccess { newId ->
                    UiKit.toast(this, "Đã lưu đề thi")
                    if (quizId.isBlank()) {
                        startActivity(
                            Intent(this, QuestionFormActivity::class.java)
                                .putExtra("QUIZ_ID", newId)
                                .putExtra("QUIZ_TITLE", title)
                        )
                    }
                    finish()
                }.onFailure { error ->
                    UiKit.toast(this, "Lưu thất bại: ${error.message}")
                }
            }
        }
    }

    private fun injectExtraQuizFields(btnSave: Button) {
        val parent = btnSave.parent as? ViewGroup ?: return
        val insertIndex = parent.indexOfChild(btnSave)

        val extraBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 8, 0, 12)
        }

        etDescription = EditText(this).apply {
            hint = "Mô tả bộ đề (nội dung trọng tâm, lưu ý...)"
            minLines = 2
        }

        val diffRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 8, 0, 8)
            addView(TextView(this@QuizFormActivity).apply {
                text = "Độ khó bộ đề: "
                textSize = 15f
            })
            spDifficulty = Spinner(this@QuizFormActivity).apply {
                adapter = ArrayAdapter(
                    this@QuizFormActivity,
                    android.R.layout.simple_spinner_dropdown_item,
                    Quiz.DIFFICULTIES
                )
                setSelection(1)
            }
            addView(spDifficulty)
        }

        cbRankingEnabled = CheckBox(this).apply {
            text = "Tính điểm Bảng xếp hạng / Thi đấu (bỏ chọn = Luyện tập)"
            isChecked = true
        }

        extraBox.addView(etDescription)
        extraBox.addView(diffRow)
        extraBox.addView(cbRankingEnabled)
        parent.addView(extraBox, insertIndex)
    }

    private fun setupSubjectPicker(subjectInput: EditText) {
        subjectInput.keyListener = null
        subjectInput.isFocusable = false
        subjectInput.isClickable = true
        subjectInput.hint = "Chạm để chọn hoặc thêm chủ đề / môn học"
        subjectInput.setOnClickListener { showSubjectPicker(subjectInput) }
    }

    /** Kết hợp danh mục chủ đề từ Firestore (Mục 4) với bộ chủ đề Tiếng Anh 12 mặc định. */
    private fun showSubjectPicker(subjectInput: EditText) {
        val defaultSubjects = listOf(
            "Từ vựng Tiếng Anh 12",
            "Ngữ pháp Tiếng Anh 12",
            "Ngữ âm & Trọng âm",
            "Đọc hiểu (Reading Comprehension)",
            "Giao tiếp (Communication)",
            "Cụm động từ (Phrasal Verbs)",
            "Thành ngữ (Idioms)",
            "Mệnh đề quan hệ (Relative Clauses)",
            "Câu điều kiện (Conditional Sentences)",
            "Câu bị động (Passive Voice)",
            "Câu tường thuật (Reported Speech)",
            "Đề thi thử THPT Quốc Gia"
        )

        quizRepo.getTopics { res ->
            if (isFinishing || isDestroyed) return@getTopics
            val dynamicNames = res.getOrDefault(emptyList()).map { it.name }
            val merged = (dynamicNames + defaultSubjects).distinct()
            val options = (merged + "+ Thêm chủ đề mới...").toTypedArray()

            AlertDialog.Builder(this)
                .setTitle("Chọn chủ đề / môn học")
                .setItems(options) { _, which ->
                    if (which == options.lastIndex) {
                        promptAddNewTopic(subjectInput)
                    } else {
                        subjectInput.setText(options[which])
                    }
                }
                .setNegativeButton("Hủy", null)
                .show()
        }
    }

    private fun promptAddNewTopic(subjectInput: EditText) {
        val input = EditText(this).apply { hint = "Nhập tên chủ đề mới..." }
        AlertDialog.Builder(this)
            .setTitle("Thêm chủ đề mới")
            .setView(input)
            .setPositiveButton("Lưu") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotBlank()) {
                    quizRepo.saveTopic("", name, "") { res ->
                        res.onSuccess {
                            subjectInput.setText(name)
                            UiKit.toast(this, "Đã thêm chủ đề '$name'")
                        }.onFailure {
                            UiKit.toast(this, "Lỗi: ${it.message}")
                        }
                    }
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }
}