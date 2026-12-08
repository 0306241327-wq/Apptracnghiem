package com.example.english12quiz.ui.teacher

import android.app.AlertDialog
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import com.example.english12quiz.R
import com.example.english12quiz.data.importer.QuestionImportParser
import com.example.english12quiz.data.model.Question
import com.example.english12quiz.data.repository.FirebaseQuestionImportRepository
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors

class ImportQuestionsActivity : ComponentActivity () {
    private val repository = FirebaseQuestionImportRepository ()
    private val ioExecutor = Executors.newSingleThreadExecutor ()

    private lateinit var btnChoose: Button
    private lateinit var btnImport: Button
    private lateinit var tvFile: TextView
    private lateinit var tvPreview: TextView
    private lateinit var tvProgress: TextView

    private var questions: List<Question> = emptyList ()
    private var importing = false
    private var quizId: String = ""

    private val chooseDocument = registerForActivityResult (
        ActivityResultContracts.OpenDocument ()
    ) { uri: Uri? ->
        if (uri != null && !importing) readSelectedFile (uri)
    }

    override fun onCreate (savedInstanceState: Bundle?) {
        super.onCreate (savedInstanceState)
        setContentView (R.layout.activity_import_questions)

        quizId = intent.getStringExtra("QUIZ_ID").orEmpty ()
        if (quizId.isBlank ()) {
            Toast.makeText (this, "Thiếu mã đề thi", Toast.LENGTH_LONG).show()
            finish ()
            return
        }
        btnChoose = findViewById (R.id.btnChooseQuestionFile)
        btnImport = findViewById (R.id.btnImportQuestionsNow)
        tvFile = findViewById (R.id.tvSelectedQuestionFile)
        tvPreview = findViewById (R.id.tvQuestionImportPreview)
        tvProgress = findViewById (R.id.tvQuestionImportProgress)
        findViewById <TextView> (R.id.tvImportQuizTitle).text =
            intent.getStringExtra ("QUIZ_TITLE").orEmpty()
        findViewById <Button> (R.id.btnImportBack).setOnClickListener {
            if (importing) showMessage("Đang nhập câu hỏi, không nên rời màn hình")
            else finish()
        }

        btnImport.isEnabled = false
        btnChoose.setOnClickListener {
            chooseDocument.launch (arrayOf("*/*"))
        }
        btnImport.setOnClickListener { confirmImport () }
        onBackPressedDispatcher.addCallback (this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed () {
                if (importing) showMessage("Đang nhập câu hỏi, không nên rời màn hình")
                else finish()
            }
        })
    }

    private fun readSelectedFile (uri: Uri) {
        val fileName = queryFileName (uri)
        if (!fileName.endsWith (".csv", true) && !fileName.endsWith(".xlsx", true)) {
            showMessage ("Chỉ hỗ trợ Excel .xlsx hoặc CSV .csv; file .xls hãy lưu lại thành .xlsx")
            return
        }
        btnChoose.isEnabled = false
        btnImport.isEnabled = false
        questions = emptyList ()
        tvFile.text = "Đang đọc: $fileName"
        tvPreview.text = ""
        ioExecutor.execute {
            val result = runCatching {
                val bytes = contentResolver.openInputStream (uri)?.use { input ->
                    val out = ByteArrayOutputStream ()
                    val buffer = ByteArray (8192)
                    while (true) {
                        val count = input.read (buffer)
                        if (count == -1) break
                        if (out.size() + count > QuestionImportParser.MAX_FILE_BYTES) {
                            throw IllegalArgumentException ("File lớn hơn 8 MB")
                        }
                        out.write(buffer, 0, count)
                    }
                    out.toByteArray ()
                } ?: throw IllegalStateException ("Không mở được file")
                QuestionImportParser.parse (fileName, bytes)
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                btnChoose.isEnabled = true
                result.onSuccess { parsed ->
                    questions = parsed
                    btnImport.isEnabled = true
                    tvFile.text = "Đã chọn: $fileName (${parsed.size} câu)"
                    tvPreview.text = parsed.take (3).mapIndexed { index, question ->
                        "${index + 1}. ${question.text.take (90)}\n" +
                            "Đáp án đúng: ${question.correctAnswer}"
                    }.joinToString ("\n\n") +
                        if (parsed.size > 3) "\n\n... và ${parsed.size - 3} câu khác" else ""
                    tvProgress.text = "Đã kiểm tra dữ liệu. Có thể nhập lên Firebase."
                }.onFailure { error ->
                    tvFile.text = "Không đọc được: $fileName"
                    tvPreview.text = error.message.orEmpty ()
                    tvProgress.text = "Hãy kiểm tra file và chọn lại."
                }
            }
        }
    }

    private fun confirmImport () {
        if (questions.isEmpty () || importing) return
        AlertDialog.Builder (this)
            .setTitle ("Nhập ${questions.size} câu hỏi?")
            .setMessage(
                "Thêm vào đề hiện tại và tăng questionCount tương ứng. " +
                    "Nếu nhập lại cùng file, các câu sẽ bị trùng. Bạn chắc chắn muốn nhập?"
            )
            .setNegativeButton ("Huỷ", null)
            .setPositiveButton ("Nhập") { _, _ -> startImport() }
            .show ()
    }

    private fun startImport () {
        importing = true
        btnChoose.isEnabled = false
        btnImport.isEnabled = false
        tvProgress.text = "Đang gửi 0/${questions.size} câu..."

        repository.importQuestions (
            quizId = quizId,
            questions = questions,
            onProgress = { saved, total ->
                if (!isFinishing && !isDestroyed) {
                    tvProgress.text = "Đã lưu $saved/$total câu hỏi"
                }
            },
            onComplete = { result ->
                if (!isFinishing && !isDestroyed) {
                    importing = false
                    result.onSuccess { count ->
                        tvProgress.text = "Đã nhập $count câu hỏi thành công!"
                        showMessage ("Đã thêm $count câu hỏi lên Firebase")
                        setResult(RESULT_OK)
                        finish()
                    }.onFailure { error ->
                        tvProgress.text = "Nhập chưa hoàn tất: ${error.message}"
                        btnChoose.isEnabled = true
                        btnImport.isEnabled = false
                        questions = emptyList ()
                        showMessage ("Nhập bị gián đoạn; xem số câu đã lưu ở màn hình.")
                    }
                }
            }
        )
    }

    private fun queryFileName (uri: Uri): String {
        return runCatching {
            contentResolver.query(uri, arrayOf (OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst ()) cursor.getString (0) else null
                }
        }.getOrNull () ?: uri.lastPathSegment.orEmpty ()
    }

    private fun showMessage (value: String) {
        Toast.makeText (this, value, Toast.LENGTH_LONG).show ()
    }

    override fun onDestroy () {
        ioExecutor.shutdownNow ()
        super.onDestroy ()
    }
}
