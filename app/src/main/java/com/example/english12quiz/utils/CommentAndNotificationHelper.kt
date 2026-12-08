package com.example.english12quiz.utils

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.graphics.toColorInt
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import java.text.SimpleDateFormat
import java.util.Locale

object CommentAndNotificationHelper {

    private const val BELL_CONTAINER_TAG = "bell_notification_container"
    private const val POST_EXAM_COMMENT_BOX_TAG = "post_exam_comment_box"

    fun attachBellNextToLogout(activity: Activity, logoutButton: View): ListenerRegistration? {
        val currentUser = FirebaseAuth.getInstance().currentUser ?: return null
        val uid = currentUser.uid
        val parent = logoutButton.parent as? ViewGroup ?: return null

        parent.findViewWithTag<View>(BELL_CONTAINER_TAG)?.let { existing ->
            parent.removeView(existing)
        }

        val density = activity.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val bellWrapper = FrameLayout(activity).apply {
            tag = BELL_CONTAINER_TAG
            layoutParams = LinearLayout.LayoutParams(dp(42), dp(42)).apply {
                marginEnd = dp(8)
            }
            setOnClickListener {
                showNotificationsAndCommentsDialog(activity)
            }
        }

        val tvBell = TextView(activity).apply {
            text = "🔔"
            textSize = 18f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor("#33FFFFFF".toColorInt())
                cornerRadius = dp(12).toFloat()
            }
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val tvBadge = TextView(activity).apply {
            text = "0"
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            visibility = View.GONE
            setPadding(dp(4), dp(1), dp(4), dp(1))
            background = GradientDrawable().apply {
                setColor("#DC2626".toColorInt())
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END
            )
        }

        bellWrapper.addView(tvBell)
        bellWrapper.addView(tvBadge)

        val logoutIdx = parent.indexOfChild(logoutButton).coerceAtLeast(0)
        parent.addView(bellWrapper, logoutIdx)

        val db = FirebaseFirestore.getInstance()
        return db.collection("notifications")
            .whereEqualTo("recipientId", uid)
            .addSnapshotListener { snap, _ ->
                if (activity.isFinishing || activity.isDestroyed || snap == null) return@addSnapshotListener
                val unreadCount = snap.documents.count { it.getBoolean("isRead") != true }
                if (unreadCount > 0) {
                    tvBadge.visibility = View.VISIBLE
                    tvBadge.text = if (unreadCount > 99) "99+" else unreadCount.toString()
                } else {
                    tvBadge.visibility = View.GONE
                }
            }
    }

    fun attachPostExamCommentBox(
        activity: Activity,
        container: ViewGroup,
        quizId: String,
        quizTitle: String,
        score: Number = 0.0,
        teacherId: String = ""
    ) {
        if (quizId.isBlank() && quizTitle.isBlank()) return
        val density = activity.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        container.findViewWithTag<View>(POST_EXAM_COMMENT_BOX_TAG)?.let { existing ->
            container.removeView(existing)
        }

        val card = LinearLayout(activity).apply {
            tag = POST_EXAM_COMMENT_BOX_TAG
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = GradientDrawable().apply {
                setColor("#F8FAFC".toColorInt())
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), "#CBD5E1".toColorInt())
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(12)
                bottomMargin = dp(10)
            }
        }

        card.addView(TextView(activity).apply {
            text = "💬 Đánh giá & Bình luận về đề thi"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor("#1E3A8A".toColorInt())
        })

        val ratingOptions = listOf(
            "⭐⭐⭐⭐⭐ (5/5 - Rất hay)",
            "⭐⭐⭐⭐ (4/5 - Tốt)",
            "⭐⭐⭐ (3/5 - Bình thường)",
            "⭐⭐ (2/5 - Khó / Cần cải thiện)",
            "⭐ (1/5 - Chưa tốt)"
        )
        val spRating = Spinner(activity).apply {
            adapter = ArrayAdapter(
                activity,
                android.R.layout.simple_spinner_dropdown_item,
                ratingOptions
            )
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        card.addView(spRating)

        val edtComment = EditText(activity).apply {
            hint = "Nhập nhận xét của bạn về đề thi này..."
            textSize = 13f
            minLines = 2
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
        }
        card.addView(edtComment)

        val btnRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }

        val btnSubmit = TextView(activity).apply {
            text = "Gửi đánh giá"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                setColor("#1D4ED8".toColorInt())
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        }

        val btnViewAll = TextView(activity).apply {
            text = "Xem tất cả"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor("#1E3A8A".toColorInt())
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), "#93C5FD".toColorInt())
            }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener {
                showQuizCommentsDialog(activity, quizId, quizTitle)
            }
        }

        btnSubmit.setOnClickListener {
            val content = edtComment.text.toString().trim()
            if (content.isBlank()) {
                Toast.makeText(activity, "Vui lòng nhập nội dung nhận xét!", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val stars = (5 - spRating.selectedItemPosition).coerceIn(1, 5)
            btnSubmit.isEnabled = false
            btnSubmit.text = "Đang gửi..."

            notifyTeacherOnStudentComment(
                activity = activity,
                quizId = quizId,
                quizTitle = quizTitle,
                teacherId = teacherId,
                comment = content,
                rating = stars,
                score = score
            ) { success ->
                if (activity.isFinishing || activity.isDestroyed) return@notifyTeacherOnStudentComment
                btnSubmit.isEnabled = true
                btnSubmit.text = "Gửi đánh giá"
                if (success) {
                    edtComment.setText("")
                    Toast.makeText(activity, "✅ Đã gửi đánh giá tới Giáo viên!", Toast.LENGTH_SHORT).show()
                }
            }
        }

        btnRow.addView(btnSubmit)
        btnRow.addView(btnViewAll)
        card.addView(btnRow)
        container.addView(card)
    }

    fun notifyTeacherOnStudentComment(
        activity: Activity? = null,
        quizId: String = "",
        quizTitle: String = "",
        teacherId: String = "",
        studentName: String = "",
        comment: String = "",
        content: String = "",
        message: String = "",
        rating: Number = 5,
        score: Number = 0.0,
        onSuccess: ((Boolean) -> Unit)? = null,
        callback: ((Boolean) -> Unit)? = null,
        onComplete: (Boolean) -> Unit = {}
    ) {
        val db = FirebaseFirestore.getInstance()
        val user = FirebaseAuth.getInstance().currentUser
        val uid = user?.uid.orEmpty()
        val resolvedName = studentName.ifBlank {
            user?.displayName?.takeIf { it.isNotBlank() }
                ?: user?.email?.substringBefore("@")
                ?: "Học sinh"
        }
        val finalComment = comment.ifBlank { content.ifBlank { message } }.trim()
        val ratingInt = rating.toInt().coerceIn(0, 5)

        fun finishWith(ok: Boolean) {
            onSuccess?.invoke(ok)
            callback?.invoke(ok)
            onComplete(ok)
        }

        if (finalComment.isBlank()) {
            finishWith(false)
            return
        }

        fun extractOwnerId(doc: DocumentSnapshot?): String {
            if (doc == null || !doc.exists()) return ""
            return doc.getString("ownerId").orEmpty()
                .ifBlank { doc.getString("teacherId").orEmpty() }
                .ifBlank { doc.getString("createdBy").orEmpty() }
                .ifBlank { doc.getString("userId").orEmpty() }
        }

        fun saveCommentAndNotify(resolvedQuizId: String, ownerUid: String, resolvedQuizTitle: String) {
            val safeQuizId = resolvedQuizId.ifBlank { quizTitle.trim() }
            if (safeQuizId.isBlank()) {
                finishWith(false)
                return
            }

            val commentRef = db.collection("quiz_comments").document()
            val nowTs = Timestamp.now()
            val payload = mapOf(
                "id" to commentRef.id,
                "quizId" to safeQuizId,
                "quizTitle" to resolvedQuizTitle,
                "teacherId" to ownerUid,
                "ownerId" to ownerUid,
                "userId" to uid,
                "authorId" to uid,
                "userName" to resolvedName,
                "authorName" to resolvedName,
                "role" to "student",
                "content" to finalComment,
                "comment" to finalComment,
                "rating" to ratingInt,
                "score" to score.toDouble(),
                "createdAt" to nowTs
            )
            commentRef.set(payload, SetOptions.merge())
                .addOnSuccessListener {
                    if (ownerUid.isNotBlank() && ownerUid != uid) {
                        val starStr = if (ratingInt in 1..5) " (${"⭐".repeat(ratingInt)})" else ""
                        sendNotification(
                            recipientId = ownerUid,
                            senderName = resolvedName,
                            title = "💬 Bình luận mới ở đề: $resolvedQuizTitle",
                            message = "$resolvedName$starStr: \"$finalComment\"",
                            type = "QUIZ_COMMENT",
                            quizId = safeQuizId,
                            quizTitle = resolvedQuizTitle
                        )
                    }
                    finishWith(true)
                }
                .addOnFailureListener { e ->
                    if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
                        Toast.makeText(activity, "Lỗi gửi bình luận: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                    finishWith(false)
                }
        }

        if (quizId.isNotBlank()) {
            db.collection("quizzes").document(quizId).get()
                .addOnSuccessListener { qDoc ->
                    val ownerUid = teacherId.ifBlank { extractOwnerId(qDoc) }
                    val title = quizTitle.ifBlank { qDoc.getString("title") ?: "Đề kiểm tra" }
                    saveCommentAndNotify(quizId, ownerUid, title)
                }
                .addOnFailureListener {
                    saveCommentAndNotify(quizId, teacherId, quizTitle.ifBlank { "Đề kiểm tra" })
                }
        } else if (quizTitle.isNotBlank()) {
            db.collection("quizzes").whereEqualTo("title", quizTitle).limit(1).get()
                .addOnSuccessListener { snap ->
                    val qDoc = snap.documents.firstOrNull()
                    val resolvedId = qDoc?.id.orEmpty()
                    val ownerUid = teacherId.ifBlank { extractOwnerId(qDoc) }
                    saveCommentAndNotify(resolvedId, ownerUid, quizTitle)
                }
                .addOnFailureListener {
                    saveCommentAndNotify("", teacherId, quizTitle)
                }
        } else {
            finishWith(false)
        }
    }

    fun showNotificationsAndCommentsDialog(activity: Activity) {
        val currentUser = FirebaseAuth.getInstance().currentUser ?: return
        val uid = currentUser.uid
        val email = currentUser.email.orEmpty()
        val db = FirebaseFirestore.getInstance()
        val density = activity.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        var selectedTab = 0
        var notifDocs: List<DocumentSnapshot> = emptyList()
        var commentDocs: List<DocumentSnapshot> = emptyList()
        val mergedMap = linkedMapOf<String, DocumentSnapshot>()

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(8))
        }

        val tabRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(10))
        }

        val btnTabNotif = TextView(activity).apply {
            text = "🔔 Thông báo"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(9), dp(8), dp(9))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
        }

        val btnTabComments = TextView(activity).apply {
            text = "💬 Bình luận đề thi"
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(9), dp(8), dp(9))
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        tabRow.addView(btnTabNotif)
        tabRow.addView(btnTabComments)
        root.addView(tabRow)

        val listContainer = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        val scroll = ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(340)
            )
            addView(listContainer)
        }
        root.addView(scroll)

        val dateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())

        fun updateTabStyle() {
            val activeBg = GradientDrawable().apply {
                setColor("#1E3A8A".toColorInt())
                cornerRadius = dp(10).toFloat()
            }
            val inactiveBg = GradientDrawable().apply {
                setColor("#F3F4F6".toColorInt())
                cornerRadius = dp(10).toFloat()
            }
            btnTabNotif.background = if (selectedTab == 0) activeBg else inactiveBg
            btnTabNotif.setTextColor(if (selectedTab == 0) Color.WHITE else "#1F2937".toColorInt())

            btnTabComments.background = if (selectedTab == 1) activeBg else inactiveBg
            btnTabComments.setTextColor(if (selectedTab == 1) Color.WHITE else "#1F2937".toColorInt())
        }

        lateinit var renderList: () -> Unit

        fun updateNotifList() {
            if (activity.isFinishing || activity.isDestroyed) return
            notifDocs = mergedMap.values.sortedByDescending {
                it.getTimestamp("createdAt")?.seconds ?: 0L
            }
            btnTabNotif.text = "🔔 Thông báo (${notifDocs.size})"
            if (selectedTab == 0) renderList()
        }

        renderList = {
            listContainer.removeAllViews()
            if (selectedTab == 0) {
                if (notifDocs.isEmpty()) {
                    listContainer.addView(TextView(activity).apply {
                        text = "Chưa có thông báo nào."
                        textSize = 14f
                        setTextColor("#6B7280".toColorInt())
                        gravity = Gravity.CENTER
                        setPadding(0, dp(24), 0, dp(24))
                    })
                } else {
                    notifDocs.forEach { doc ->
                        val isRead = doc.getBoolean("isRead") == true
                        val title = doc.getString("title") ?: "Thông báo"
                        val message = doc.getString("message").orEmpty()
                        val sender = doc.getString("senderName").orEmpty()
                        val quizId = doc.getString("quizId").orEmpty()
                        val quizTitle = doc.getString("quizTitle") ?: "Đề thi"
                        val timeStr = doc.getTimestamp("createdAt")?.toDate()?.let { dateFormat.format(it) } ?: "Vừa xong"

                        val card = LinearLayout(activity).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(dp(12), dp(10), dp(12), dp(10))
                            background = GradientDrawable().apply {
                                setColor(if (isRead) "#F9FAFB".toColorInt() else "#EFF6FF".toColorInt())
                                cornerRadius = dp(12).toFloat()
                                setStroke(dp(1), if (isRead) "#E5E7EB".toColorInt() else "#93C5FD".toColorInt())
                            }
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ).apply { bottomMargin = dp(8) }
                            setOnClickListener {
                                if (!isRead) {
                                    doc.reference.update("isRead", true)
                                }
                                if (quizId.isNotBlank()) {
                                    showQuizCommentsDialog(activity, quizId, quizTitle)
                                } else {
                                    AlertDialog.Builder(activity)
                                        .setTitle(title)
                                        .setMessage(message.ifBlank { title })
                                        .setPositiveButton("Đóng", null)
                                        .show()
                                }
                            }
                        }

                        card.addView(TextView(activity).apply {
                            text = if (isRead) title else "🔵 $title"
                            textSize = 14f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor("#111827".toColorInt())
                        })

                        if (message.isNotBlank()) {
                            card.addView(TextView(activity).apply {
                                text = message
                                textSize = 13f
                                setTextColor("#374151".toColorInt())
                                setPadding(0, dp(4), 0, dp(4))
                            })
                        }

                        val metaRow = LinearLayout(activity).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            setPadding(0, dp(4), 0, 0)
                        }
                        val meta = if (sender.isNotBlank()) "$sender • $timeStr" else timeStr
                        metaRow.addView(TextView(activity).apply {
                            text = meta
                            textSize = 11f
                            setTextColor("#6B7280".toColorInt())
                            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        })
                        metaRow.addView(TextView(activity).apply {
                            text = "🗑️ Xóa"
                            textSize = 11f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor("#B91C1C".toColorInt())
                            setPadding(dp(8), dp(3), dp(8), dp(3))
                            background = GradientDrawable().apply {
                                setColor("#FEE2E2".toColorInt())
                                cornerRadius = dp(6).toFloat()
                            }
                            setOnClickListener {
                                doc.reference.delete()
                                    .addOnSuccessListener {
                                        mergedMap.remove(doc.id)
                                        updateNotifList()
                                        Toast.makeText(activity, "Đã xóa thông báo!", Toast.LENGTH_SHORT).show()
                                    }
                                    .addOnFailureListener { e ->
                                        Toast.makeText(activity, "Không xóa được: ${e.message}", Toast.LENGTH_SHORT).show()
                                    }
                            }
                        })
                        card.addView(metaRow)

                        if (quizId.isNotBlank()) {
                            card.addView(TextView(activity).apply {
                                text = "💬 Xem & trả lời bình luận trong đề →"
                                textSize = 12f
                                setTypeface(null, Typeface.BOLD)
                                setTextColor("#1D4ED8".toColorInt())
                                setPadding(0, dp(6), 0, 0)
                                setOnClickListener {
                                    if (!isRead) doc.reference.update("isRead", true)
                                    showQuizCommentsDialog(activity, quizId, quizTitle)
                                }
                            })
                        }

                        listContainer.addView(card)
                    }
                }
            } else {
                if (commentDocs.isEmpty()) {
                    listContainer.addView(TextView(activity).apply {
                        text = "Chưa có bình luận / đánh giá nào trong đề thi."
                        textSize = 14f
                        setTextColor("#6B7280".toColorInt())
                        gravity = Gravity.CENTER
                        setPadding(0, dp(24), 0, dp(24))
                    })
                } else {
                    commentDocs.forEach { doc ->
                        val quizId = doc.getString("quizId").orEmpty()
                        val quizTitle = doc.getString("quizTitle") ?: "Đề kiểm tra"
                        val authorName = doc.getString("userName")
                            ?: doc.getString("authorName")
                            ?: doc.getString("senderName")
                            ?: "Học sinh"
                        val content = doc.getString("content")
                            ?: doc.getString("comment")
                            ?: doc.getString("message")
                            ?: ""
                        val rating = doc.getLong("rating")?.toInt() ?: 0
                        val stars = if (rating in 1..5) " • " + "⭐".repeat(rating) else ""
                        val timeStr = doc.getTimestamp("createdAt")?.toDate()?.let { dateFormat.format(it) } ?: "Vừa xong"

                        val card = LinearLayout(activity).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(dp(12), dp(10), dp(12), dp(10))
                            background = GradientDrawable().apply {
                                setColor("#F8FAFC".toColorInt())
                                cornerRadius = dp(12).toFloat()
                                setStroke(dp(1), "#CBD5E1".toColorInt())
                            }
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ).apply { bottomMargin = dp(8) }
                        }

                        card.addView(TextView(activity).apply {
                            text = "📘 $quizTitle$stars"
                            textSize = 13f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor("#1E3A8A".toColorInt())
                        })

                        card.addView(TextView(activity).apply {
                            text = "$authorName ($timeStr):"
                            textSize = 12f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor("#374151".toColorInt())
                            setPadding(0, dp(4), 0, dp(2))
                        })

                        card.addView(TextView(activity).apply {
                            text = content
                            textSize = 13f
                            setTextColor("#111827".toColorInt())
                        })

                        if (quizId.isNotBlank()) {
                            card.addView(TextView(activity).apply {
                                text = "↩️ Mở bình luận đề & trả lời"
                                textSize = 12f
                                setTypeface(null, Typeface.BOLD)
                                setTextColor("#0F766E".toColorInt())
                                setPadding(0, dp(6), 0, 0)
                                setOnClickListener {
                                    showQuizCommentsDialog(activity, quizId, quizTitle)
                                }
                            })
                        }

                        listContainer.addView(card)
                    }
                }
            }
        }

        btnTabNotif.setOnClickListener {
            selectedTab = 0
            updateTabStyle()
            renderList()
        }
        btnTabComments.setOnClickListener {
            selectedTab = 1
            updateTabStyle()
            renderList()
        }
        updateTabStyle()

        listContainer.addView(TextView(activity).apply {
            text = "Đang tải thông báo và bình luận..."
            textSize = 13f
            setTextColor("#6B7280".toColorInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, dp(24))
        })

        db.collection("notifications")
            .whereEqualTo("recipientId", uid)
            .get()
            .addOnSuccessListener { snap ->
                snap.documents.forEach { mergedMap[it.id] = it }
                updateNotifList()
            }
            .addOnFailureListener { e ->
                if (activity.isFinishing || activity.isDestroyed) return@addOnFailureListener
                listContainer.removeAllViews()
                listContainer.addView(TextView(activity).apply {
                    text = "Không tải được thông báo: ${e.message}"
                    textSize = 13f
                    setTextColor("#B91C1C".toColorInt())
                })
            }

        if (email.isNotBlank()) {
            db.collection("notifications")
                .whereEqualTo("recipientEmail", email)
                .get()
                .addOnSuccessListener { snap ->
                    snap.documents.forEach { mergedMap[it.id] = it }
                    updateNotifList()
                }
        }

        db.collection("quizzes")
            .get()
            .addOnSuccessListener { quizSnap ->
                val myQuizIds = quizSnap.documents.filter { q ->
                    q.getString("ownerId") == uid ||
                            q.getString("teacherId") == uid ||
                            q.getString("createdBy") == uid
                }.map { it.id }.toSet()

                db.collection("quiz_comments")
                    .get()
                    .addOnSuccessListener { cSnap ->
                        if (activity.isFinishing || activity.isDestroyed) return@addOnSuccessListener
                        commentDocs = cSnap.documents.filter { d ->
                            val qId = d.getString("quizId").orEmpty()
                            val tId = d.getString("teacherId").orEmpty()
                            val oId = d.getString("ownerId").orEmpty()
                            val uId = d.getString("userId").orEmpty()
                            (myQuizIds.isNotEmpty() && myQuizIds.contains(qId)) || tId == uid || oId == uid || uId == uid
                        }.sortedByDescending {
                            it.getTimestamp("createdAt")?.seconds ?: 0L
                        }
                        btnTabComments.text = "💬 Bình luận (${commentDocs.size})"
                        if (selectedTab == 1) renderList()
                    }
            }

        val dialog = AlertDialog.Builder(activity)
            .setTitle("🔔 Thông báo & Bình luận đề thi")
            .setView(root)
            .setPositiveButton("ĐÃ ĐỌC TẤT CẢ") { _, _ ->
                val unread = notifDocs.filter { it.getBoolean("isRead") != true }
                if (unread.isNotEmpty()) {
                    val batch = db.batch()
                    unread.forEach { batch.update(it.reference, "isRead", true) }
                    batch.commit().addOnSuccessListener {
                        Toast.makeText(activity, "Đã đánh dấu đọc tất cả thông báo!", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNeutralButton("XÓA TẤT CẢ", null)
            .setNegativeButton("ĐÓNG", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.apply {
                setTextColor("#B91C1C".toColorInt())
                setOnClickListener {
                    if (notifDocs.isEmpty()) {
                        Toast.makeText(activity, "Không có thông báo nào để xóa!", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    AlertDialog.Builder(activity)
                        .setTitle("Xóa tất cả thông báo")
                        .setMessage("Bạn chắc chắn muốn xóa toàn bộ ${notifDocs.size} thông báo?")
                        .setPositiveButton("Xóa hết") { _, _ ->
                            val batch = db.batch()
                            notifDocs.take(450).forEach { batch.delete(it.reference) }
                            batch.commit()
                                .addOnSuccessListener {
                                    mergedMap.clear()
                                    updateNotifList()
                                    Toast.makeText(activity, "Đã xóa tất cả thông báo!", Toast.LENGTH_SHORT).show()
                                }
                                .addOnFailureListener { e ->
                                    Toast.makeText(activity, "Không xóa được: ${e.message}", Toast.LENGTH_SHORT).show()
                                }
                        }
                        .setNegativeButton("Hủy", null)
                        .show()
                }
            }
        }
        dialog.show()
    }

    fun showQuizCommentsDialog(activity: Activity, quizId: String, quizTitle: String) {
        val lookupKey = quizId.ifBlank { quizTitle.trim() }
        if (lookupKey.isBlank()) {
            Toast.makeText(activity, "Không xác định được mã đề thi", Toast.LENGTH_SHORT).show()
            return
        }
        val db = FirebaseFirestore.getInstance()
        val currentUser = FirebaseAuth.getInstance().currentUser
        val density = activity.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        var quizOwnerId = ""
        var replyTargetUserId = ""
        var replyTargetUserName = ""

        val root = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(8))
        }

        val listBox = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
        }
        val scroll = ScrollView(activity).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(290)
            )
            addView(listBox)
        }
        root.addView(scroll)

        val inputRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, 0)
        }
        val edtReply = EditText(activity).apply {
            hint = "Nhập bình luận hoặc phản hồi học sinh..."
            textSize = 13f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(8)
            }
        }
        val btnSend = TextView(activity).apply {
            text = "Gửi"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = GradientDrawable().apply {
                setColor("#1D4ED8".toColorInt())
                cornerRadius = dp(10).toFloat()
            }
        }
        inputRow.addView(edtReply)
        inputRow.addView(btnSend)
        root.addView(inputRow)

        val dateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())

        fun reloadComments() {
            listBox.removeAllViews()
            listBox.addView(TextView(activity).apply {
                text = "Đang tải bình luận..."
                textSize = 13f
                setTextColor("#6B7280".toColorInt())
            })

            db.collection("quiz_comments")
                .whereEqualTo("quizId", lookupKey)
                .get()
                .addOnSuccessListener { snap ->
                    if (activity.isFinishing || activity.isDestroyed) return@addOnSuccessListener
                    listBox.removeAllViews()
                    val docs = snap.documents.sortedBy {
                        it.getTimestamp("createdAt")?.seconds ?: 0L
                    }
                    if (docs.isEmpty()) {
                        listBox.addView(TextView(activity).apply {
                            text = "Chưa có bình luận nào cho đề thi này."
                            textSize = 13f
                            setTextColor("#6B7280".toColorInt())
                            setPadding(0, dp(16), 0, dp(16))
                        })
                        return@addOnSuccessListener
                    }

                    val myUid = currentUser?.uid.orEmpty()
                    val isAdminUser = currentUser?.email.equals("admin.english12@gmail.com", ignoreCase = true)

                    docs.forEach { d ->
                        val commentDocId = d.id
                        val commentUserId = d.getString("userId")
                            ?: d.getString("authorId")
                            ?: ""
                        val docTeacherId = d.getString("teacherId")
                            ?: d.getString("ownerId")
                            ?: ""
                        val author = d.getString("userName")
                            ?: d.getString("authorName")
                            ?: "Người dùng"
                        val role = d.getString("role").orEmpty()
                        val roleBadge = if (role.equals("teacher", true) || role.equals("admin", true)) " [Giáo viên]" else ""
                        val rating = d.getLong("rating")?.toInt() ?: 0
                        val stars = if (rating in 1..5) " • " + "⭐".repeat(rating) else ""
                        val content = d.getString("content") ?: d.getString("comment").orEmpty()
                        val timeStr = d.getTimestamp("createdAt")?.toDate()?.let { dateFormat.format(it) } ?: "Vừa xong"

                        val isQuizTeacher = myUid.isNotBlank() && (quizOwnerId == myUid || docTeacherId == myUid)
                        val isOwnComment = myUid.isNotBlank() && commentUserId == myUid
                        val canDelete = isQuizTeacher || isOwnComment || isAdminUser

                        val item = LinearLayout(activity).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(dp(10), dp(8), dp(10), dp(8))
                            background = GradientDrawable().apply {
                                setColor(if (roleBadge.isNotEmpty()) "#EFF6FF".toColorInt() else "#F3F4F6".toColorInt())
                                cornerRadius = dp(10).toFloat()
                            }
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ).apply { bottomMargin = dp(8) }
                        }
                        item.addView(TextView(activity).apply {
                            text = "$author$roleBadge$stars • $timeStr"
                            textSize = 11f
                            setTypeface(null, Typeface.BOLD)
                            setTextColor("#1E3A8A".toColorInt())
                        })
                        item.addView(TextView(activity).apply {
                            text = content
                            textSize = 13f
                            setTextColor("#111827".toColorInt())
                            setPadding(0, dp(3), 0, dp(6))
                        })

                        val actionRow = LinearLayout(activity).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.END
                        }

                        if (myUid.isNotBlank()) {
                            val btnReply = TextView(activity).apply {
                                text = "↩️ Phản hồi"
                                textSize = 11f
                                setTypeface(null, Typeface.BOLD)
                                setTextColor("#1D4ED8".toColorInt())
                                setPadding(dp(8), dp(4), dp(8), dp(4))
                                background = GradientDrawable().apply {
                                    setColor("#DBEAFE".toColorInt())
                                    cornerRadius = dp(6).toFloat()
                                }
                                setOnClickListener {
                                    replyTargetUserId = commentUserId
                                    replyTargetUserName = author
                                    edtReply.setText("@$author ")
                                    edtReply.requestFocus()
                                    edtReply.setSelection(edtReply.text.length)
                                    val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                                    imm?.showSoftInput(edtReply, InputMethodManager.SHOW_IMPLICIT)
                                }
                            }
                            actionRow.addView(btnReply)
                        }

                        if (canDelete) {
                            val btnDelete = TextView(activity).apply {
                                text = "🗑️ Xóa"
                                textSize = 11f
                                setTypeface(null, Typeface.BOLD)
                                setTextColor("#B91C1C".toColorInt())
                                setPadding(dp(8), dp(4), dp(8), dp(4))
                                background = GradientDrawable().apply {
                                    setColor("#FEE2E2".toColorInt())
                                    cornerRadius = dp(6).toFloat()
                                }
                                layoutParams = LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.WRAP_CONTENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT
                                ).apply { marginStart = dp(8) }
                                setOnClickListener {
                                    AlertDialog.Builder(activity)
                                        .setTitle("Xóa bình luận")
                                        .setMessage("Bạn chắc chắn muốn xóa bình luận của \"$author\"?")
                                        .setPositiveButton("Xóa") { _, _ ->
                                            db.collection("quiz_comments").document(commentDocId)
                                                .delete()
                                                .addOnSuccessListener {
                                                    Toast.makeText(activity, "Đã xóa bình luận!", Toast.LENGTH_SHORT).show()
                                                    reloadComments()
                                                }
                                                .addOnFailureListener { e ->
                                                    Toast.makeText(activity, "Không xóa được: ${e.message}", Toast.LENGTH_SHORT).show()
                                                }
                                        }
                                        .setNegativeButton("Hủy", null)
                                        .show()
                                }
                            }
                            actionRow.addView(btnDelete)
                        }

                        item.addView(actionRow)
                        listBox.addView(item)
                    }
                }
                .addOnFailureListener { e ->
                    listBox.removeAllViews()
                    listBox.addView(TextView(activity).apply {
                        text = "Lỗi tải bình luận: ${e.message}"
                        textSize = 13f
                        setTextColor("#B91C1C".toColorInt())
                    })
                }
        }

        btnSend.setOnClickListener {
            val text = edtReply.text.toString().trim()
            val user = currentUser ?: return@setOnClickListener
            if (text.isBlank()) return@setOnClickListener

            btnSend.isEnabled = false
            val senderName = user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore("@")
                ?: "Giáo viên"

            fun writeReply(ownerId: String) {
                val ref = db.collection("quiz_comments").document()
                val payload = mapOf(
                    "id" to ref.id,
                    "quizId" to lookupKey,
                    "quizTitle" to quizTitle.ifBlank { "Đề kiểm tra" },
                    "teacherId" to ownerId,
                    "ownerId" to ownerId,
                    "userId" to user.uid,
                    "authorId" to user.uid,
                    "userName" to senderName,
                    "authorName" to senderName,
                    "role" to if (ownerId.isNotBlank() && ownerId == user.uid) "teacher" else "student",
                    "content" to text,
                    "comment" to text,
                    "replyToUserId" to replyTargetUserId,
                    "replyToUserName" to replyTargetUserName,
                    "createdAt" to Timestamp.now()
                )
                ref.set(payload, SetOptions.merge())
                    .addOnSuccessListener {
                        if (replyTargetUserId.isNotBlank() && replyTargetUserId != user.uid) {
                            sendNotification(
                                recipientId = replyTargetUserId,
                                senderName = senderName,
                                title = "↩️ $senderName đã phản hồi bình luận của bạn",
                                message = "Ở đề \"${quizTitle.ifBlank { "Đề kiểm tra" }}\": \"$text\"",
                                type = "QUIZ_COMMENT_REPLY",
                                quizId = lookupKey,
                                quizTitle = quizTitle.ifBlank { "Đề kiểm tra" }
                            )
                        }
                        replyTargetUserId = ""
                        replyTargetUserName = ""
                        edtReply.setText("")
                        btnSend.isEnabled = true
                        reloadComments()
                    }
                    .addOnFailureListener { e ->
                        btnSend.isEnabled = true
                        Toast.makeText(activity, "Lỗi gửi bình luận: ${e.message}", Toast.LENGTH_SHORT).show()
                    }
            }

            if (quizOwnerId.isNotBlank()) {
                writeReply(quizOwnerId)
            } else if (quizId.isNotBlank()) {
                db.collection("quizzes").document(quizId).get()
                    .addOnSuccessListener { qDoc ->
                        quizOwnerId = qDoc.getString("ownerId").orEmpty()
                            .ifBlank { qDoc.getString("teacherId").orEmpty() }
                            .ifBlank { qDoc.getString("createdBy").orEmpty() }
                        writeReply(quizOwnerId)
                    }
                    .addOnFailureListener { writeReply("") }
            } else {
                writeReply("")
            }
        }

        if (quizId.isNotBlank()) {
            db.collection("quizzes").document(quizId).get()
                .addOnSuccessListener { qDoc ->
                    quizOwnerId = qDoc.getString("ownerId").orEmpty()
                        .ifBlank { qDoc.getString("teacherId").orEmpty() }
                        .ifBlank { qDoc.getString("createdBy").orEmpty() }
                    reloadComments()
                }
                .addOnFailureListener { reloadComments() }
        } else {
            reloadComments()
        }

        AlertDialog.Builder(activity)
            .setTitle("💬 Đánh giá & Bình luận: ${quizTitle.ifBlank { "Đề kiểm tra" }}")
            .setView(root)
            .setNegativeButton("Đóng", null)
            .show()
    }

    fun attachQuizCommentsSection(
        activity: Activity,
        container: ViewGroup,
        quizId: String,
        quizTitle: String,
        teacherId: String = ""
    ) {
        val density = activity.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val btnOpenComments = TextView(activity).apply {
            text = "💬 Xem & gửi bình luận / đánh giá đề thi"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(11), dp(14), dp(11))
            background = GradientDrawable().apply {
                setColor("#0F766E".toColorInt())
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(10)
                bottomMargin = dp(8)
            }
            setOnClickListener {
                showQuizCommentsDialog(activity, quizId, quizTitle)
            }
        }
        container.addView(btnOpenComments)
    }

    fun sendNotification(
        recipientId: String,
        senderName: String,
        title: String,
        message: String,
        type: String = "GENERAL",
        quizId: String = "",
        quizTitle: String = "",
        recipientEmail: String = ""
    ) {
        if (recipientId.isBlank() && recipientEmail.isBlank()) return
        val db = FirebaseFirestore.getInstance()
        val ref = db.collection("notifications").document()
        ref.set(
            mapOf(
                "id" to ref.id,
                "recipientId" to recipientId,
                "recipientEmail" to recipientEmail,
                "senderName" to senderName,
                "title" to title,
                "message" to message,
                "type" to type,
                "quizId" to quizId,
                "quizTitle" to quizTitle,
                "isRead" to false,
                "createdAt" to Timestamp.now()
            )
        )
    }
}