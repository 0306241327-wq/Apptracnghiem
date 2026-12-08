package com.example.english12quiz.data.repository

import com.example.english12quiz.data.model.Question
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source

class FirebaseQuestionImportRepository {
    private val db = FirebaseFirestore.getInstance ()
    private val auth = FirebaseAuth.getInstance ()

    private val chunkSize = 15

    fun importQuestions (
        quizId: String,
        questions: List <Question>,
        onProgress: (saved: Int, total: Int) -> Unit,
        onComplete: (Result <Int>) -> Unit
    ) {
        val userId = auth.currentUser?.uid
        if (userId == null || quizId.isBlank () || questions.isEmpty ()) {
            onComplete(Result.failure (IllegalArgumentException ("Thiếu đăng nhập, mã đề hoặc câu hỏi")))
            return
        }
        val quizRef = db.collection ("quizzes").document (quizId)
        quizRef.get (Source.SERVER)
            .addOnSuccessListener { document ->
                if (!document.exists ()) {
                    onComplete(Result.failure (IllegalStateException ("Đề thi không tồn tại")))
                    return@addOnSuccessListener
                }
                if (document.getString ("ownerId") != userId) {
                    onComplete(Result.failure (SecurityException("Bạn không phải giáo viên sở hữu đề này")))
                    return@addOnSuccessListener
                }
                fun uploadNext (start: Int) {
                    if (start >= questions.size) {
                        onComplete(Result.success (questions.size))
                        return
                    }
                    val chunk = questions.drop (start).take (chunkSize)
                    val batch = db.batch ()
                    chunk.forEach { question ->
                        val ref = quizRef.collection ("questions").document()
                        batch.set (ref, question.copy (id = ref.id))
                    }
                    // Cập nhật count nguyên tử CÙNG lô thêm câu hỏi.
                    batch.update(quizRef, "questionCount", FieldValue.increment(chunk.size.toLong()))
                    batch.commit()
                        .addOnSuccessListener {
                            val saved = start + chunk.size
                            onProgress (saved, questions.size)
                            uploadNext (saved)
                        }
                        .addOnFailureListener { error ->
                            onComplete(Result.failure (IllegalStateException(
                                "Đã lưu $start/${questions.size} câu. Các câu đã lưu KHÔNG bị hoàn tác. " +
                                    "Đừng nhập lại toàn bộ file để tránh bị trùng. " +
                                    "Lỗi: ${error.message}", error
                            )))
                        }
                }
                uploadNext (0)
            }
            .addOnFailureListener { error -> onComplete(Result.failure (error)) }
    }
}
