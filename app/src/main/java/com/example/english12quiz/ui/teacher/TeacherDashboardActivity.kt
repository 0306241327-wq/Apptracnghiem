package com.example.english12quiz.ui.teacher

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.toColorInt
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.english12quiz.R
import com.example.english12quiz.data.model.Quiz
import com.example.english12quiz.data.repository.ApiTeacherQuizRepository
import com.example.english12quiz.data.repository.ManagedUser
import com.example.english12quiz.data.repository.TopicItem
import com.example.english12quiz.ui.auth.LoginActivity
import com.example.english12quiz.utils.CommentAndNotificationHelper
import com.example.english12quiz.utils.EdgeCaseHelper
import com.example.english12quiz.utils.PresenceHelper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.util.Locale

class TeacherDashboardActivity : AppCompatActivity() {
    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()
    private val quizRepo = ApiTeacherQuizRepository()
    private lateinit var rvQuizzes: RecyclerView
    private lateinit var tvEmpty: TextView
    private lateinit var tvTotal: TextView
    private lateinit var tvLive: TextView
    private lateinit var tvUpcoming: TextView
    private lateinit var tvCompleted: TextView

    private var allTeacherQuizzes: List<Quiz> = emptyList()
    private var currentSearchQuery: String = ""
    private var selectedStatusFilter: String = "ALL"
    private var defaultEmptyText: CharSequence = ""
    private val statusChipViews = mutableMapOf<String, TextView>()
    private var notifListener: ListenerRegistration? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_teacher_dashboard)

        EdgeCaseHelper.attachOfflineBanner(this)

        rvQuizzes = findViewById(R.id.rvTeacherQuizzes)
        tvEmpty = findViewById(R.id.tvEmptyState)
        defaultEmptyText = tvEmpty.text
        tvTotal = findViewById(R.id.tvTotalQuizzes)
        tvLive = findViewById(R.id.tvLiveQuizzes)
        tvUpcoming = findViewById(R.id.tvUpcomingQuizzes)
        tvCompleted = findViewById(R.id.tvCompletedQuizzes)
        rvQuizzes.layoutManager = LinearLayoutManager(this)
        rvQuizzes.isNestedScrollingEnabled = false

        val btnCreate = findViewById<Button>(R.id.btnCreateQuiz)
        btnCreate.setOnClickListener {
            startActivity(Intent(this, QuizFormActivity::class.java))
        }

        injectAdminToolbar(btnCreate)
        injectSearchAndFilterBar()

        findViewById<Button>(R.id.btnOpenTeacherProfile).setOnClickListener {
            startActivity(Intent(this, TeacherProfileActivity::class.java))
        }

        val btnLogout = findViewById<Button>(R.id.btnLogout)
        btnLogout.setOnClickListener {
            PresenceHelper.markOfflineNow(auth.currentUser?.uid) {
                auth.signOut()
                goToLogin()
            }
        }

        notifListener?.remove()
        notifListener = CommentAndNotificationHelper.attachBellNextToLogout(this, btnLogout)
    }

    override fun onDestroy() {
        notifListener?.remove()
        super.onDestroy()
    }

    private fun injectSearchAndFilterBar() {
        val parent = rvQuizzes.parent as? ViewGroup ?: return
        val insertIndex = parent.indexOfChild(rvQuizzes)

        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 4, 0, 14)
        }

        val searchBoxBg = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = 24f
            setStroke(2, "#CBD5E1".toColorInt())
        }

        val searchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = searchBoxBg
            setPadding(24, 6, 16, 6)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val btnClearSearch = TextView(this).apply {
            text = "✕"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor("#64748B".toColorInt())
            setPadding(16, 8, 12, 8)
            visibility = View.GONE
        }

        val edtSearch = EditText(this).apply {
            hint = "🔍 Tìm kiếm đề thi theo tên hoặc chủ đề..."
            textSize = 14f
            setTextColor("#1E3558".toColorInt())
            setHintTextColor("#94A3B8".toColorInt())
            background = null
            setSingleLine(true)
            setPadding(0, 14, 8, 14)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    currentSearchQuery = s?.toString().orEmpty()
                    btnClearSearch.visibility = if (currentSearchQuery.isNotEmpty()) View.VISIBLE else View.GONE
                    applyFilterAndRender()
                }
            })
        }

        btnClearSearch.setOnClickListener {
            edtSearch.setText("")
        }

        searchRow.addView(edtSearch)
        searchRow.addView(btnClearSearch)
        wrapper.addView(searchRow)

        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            isBaselineAligned = false
            setPadding(0, 12, 0, 0)
        }

        val filterOptions = listOf(
            "ALL" to "Tất cả",
            Quiz.LIVE to "Live",
            Quiz.UPCOMING to "Upcoming",
            Quiz.COMPLETED to "Completed"
        )

        statusChipViews.clear()
        filterOptions.forEachIndexed { idx, (key, label) ->
            val chip = TextView(this).apply {
                text = label
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(12, 12, 12, 12)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < filterOptions.lastIndex) setMargins(0, 0, 8, 0)
                }
                setOnClickListener {
                    selectedStatusFilter = key
                    updateStatusChipsUi()
                    applyFilterAndRender()
                }
            }
            statusChipViews[key] = chip
            filterRow.addView(chip)
        }

        wrapper.addView(filterRow)
        parent.addView(wrapper, insertIndex)
        updateStatusChipsUi()
    }

    private fun updateStatusChipsUi() {
        statusChipViews.forEach { (key, chip) ->
            val selected = key == selectedStatusFilter
            val bg = GradientDrawable().apply {
                cornerRadius = 20f
                if (selected) {
                    setColor("#2455E8".toColorInt())
                } else {
                    setColor("#EEF2FF".toColorInt())
                    setStroke(1, "#CBD5E1".toColorInt())
                }
            }
            chip.background = bg
            chip.setTextColor(if (selected) Color.WHITE else "#1E3558".toColorInt())
        }
    }

    private fun injectAdminToolbar(anchorButton: Button) {
        val parent = anchorButton.parent as? ViewGroup ?: return
        val index = parent.indexOfChild(anchorButton) + 1
        val density = resources.displayMetrics.density
        val btnHeight = (54 * density).toInt()
        val padH = (6 * density).toInt()
        val padV = (4 * density).toInt()
        val gap = (6 * density).toInt()

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            isBaselineAligned = false
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (8 * density).toInt(), 0, (4 * density).toInt())
        }

        fun createToolbarButton(label: String, addEndMargin: Boolean, onClick: () -> Unit): Button {
            return Button(this).apply {
                text = label
                textSize = 11.5f
                maxLines = 2
                gravity = Gravity.CENTER
                setPadding(padH, padV, padH, padV)
                layoutParams = LinearLayout.LayoutParams(0, btnHeight, 1f).apply {
                    if (addEndMargin) setMargins(0, 0, gap, 0)
                }
                setOnClickListener { onClick() }
            }
        }

        val btnTopics = createToolbarButton("📚 Chủ đề", true) { openTopicManagerDialog() }
        val btnUsers = createToolbarButton("👥 Tài khoản", true) { openUserManagerDialog() }
        val btnStats = createToolbarButton("📊 Thống kê", false) { openTopicStatsDialog() }

        bar.addView(btnTopics)
        bar.addView(btnUsers)
        bar.addView(btnStats)
        parent.addView(bar, index)
    }

    private fun openTopicManagerDialog() {
        quizRepo.getTopics { res ->
            if (isFinishing || isDestroyed) return@getTopics
            res.onFailure { toast("Lỗi tải chủ đề: ${it.message}") }
            res.onSuccess { topics ->
                val items = topics.map { "${it.name}${if (it.description.isNotBlank()) " — ${it.description}" else ""}" }
                    .toTypedArray()

                AlertDialog.Builder(this)
                    .setTitle("Quản lý danh mục chủ đề (${topics.size})")
                    .setItems(items) { _, index ->
                        showEditOrDeleteTopicDialog(topics[index])
                    }
                    .setPositiveButton("+ Thêm chủ đề") { _, _ ->
                        showEditOrDeleteTopicDialog(null)
                    }
                    .setNegativeButton("Đóng", null)
                    .show()
            }
        }
    }

    private fun showEditOrDeleteTopicDialog(topic: TopicItem?) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 20, 40, 8)
        }
        val edtName = EditText(this).apply {
            hint = "Tên chủ đề / môn học"
            setText(topic?.name.orEmpty())
        }
        val edtDesc = EditText(this).apply {
            hint = "Mô tả ngắn (không bắt buộc)"
            setText(topic?.description.orEmpty())
        }
        layout.addView(edtName)
        layout.addView(edtDesc)

        val builder = AlertDialog.Builder(this)
            .setTitle(if (topic == null) "Thêm chủ đề mới" else "Sửa chủ đề")
            .setView(layout)
            .setPositiveButton("Lưu") { _, _ ->
                quizRepo.saveTopic(
                    topicId = topic?.id.orEmpty(),
                    name = edtName.text.toString(),
                    description = edtDesc.text.toString()
                ) { res ->
                    res.onSuccess {
                        toast("Đã lưu chủ đề")
                        openTopicManagerDialog()
                    }.onFailure { toast("Lỗi: ${it.message}") }
                }
            }
            .setNegativeButton("Hủy", null)

        if (topic != null) {
            builder.setNeutralButton("Xóa chủ đề") { _, _ ->
                quizRepo.deleteTopic(topic.id) { res ->
                    res.onSuccess {
                        toast("Đã xóa chủ đề")
                        openTopicManagerDialog()
                    }.onFailure { toast("Lỗi xóa: ${it.message}") }
                }
            }
        }
        builder.show()
    }

    private fun openUserManagerDialog() {
        val currentUid = auth.currentUser?.uid.orEmpty()
        quizRepo.getAllUsers { res ->
            if (isFinishing || isDestroyed) return@getAllUsers
            res.onFailure { toast("Lỗi tải danh sách người dùng: ${it.message}") }
            res.onSuccess { users ->
                if (users.isEmpty()) {
                    toast("Chưa có tài khoản người dùng nào trên hệ thống.")
                    return@onSuccess
                }
                val labels = users.map { u ->
                    val isSelf = u.uid == currentUid
                    val statusTag = when {
                        isSelf -> "[Tài khoản của bạn]"
                        u.isLocked -> "[ĐÃ KHÓA]"
                        else -> "[Hoạt động]"
                    }
                    val roleTag = if (u.role.equals("teacher", true) || u.role.equals("admin", true)) {
                        "Giáo viên/Admin"
                    } else {
                        "Học sinh"
                    }
                    "${u.fullName} ($roleTag) $statusTag\n${u.email}"
                }.toTypedArray()

                AlertDialog.Builder(this)
                    .setTitle("Quản lý tài khoản người dùng (${users.size})")
                    .setItems(labels) { _, idx ->
                        val selectedUser = users[idx]
                        if (selectedUser.uid == currentUid) {
                            toast("Bạn không thể tự thay đổi quyền hoặc khóa tài khoản của chính mình!")
                        } else {
                            showUserActionDialog(selectedUser)
                        }
                    }
                    .setNegativeButton("Đóng", null)
                    .show()
            }
        }
    }

    private fun showUserActionDialog(user: ManagedUser) {
        if (user.uid == auth.currentUser?.uid) {
            toast("Bạn không thể tự thay đổi quyền hoặc khóa tài khoản của chính mình!")
            return
        }

        val isTeacher = user.role.equals("teacher", ignoreCase = true) || user.role.equals("admin", ignoreCase = true)
        val toggleRoleLabel = if (isTeacher) "Chuyển quyền thành Học sinh (student)" else "Cấp quyền Giáo viên/Admin (teacher)"
        val toggleLockLabel = if (user.isLocked) "Mở khóa tài khoản" else "Khóa tài khoản"

        AlertDialog.Builder(this)
            .setTitle("${user.fullName} (${user.email})")
            .setItems(arrayOf(toggleRoleLabel, toggleLockLabel)) { _, which ->
                when (which) {
                    0 -> {
                        val nextRole = if (isTeacher) "student" else "teacher"
                        quizRepo.updateUserRole(user.uid, nextRole) { res ->
                            res.onSuccess {
                                toast("Đã cập nhật quyền thành $nextRole")
                                openUserManagerDialog()
                            }.onFailure { toast("Lỗi: ${it.message}") }
                        }
                    }
                    1 -> {
                        val nextLock = !user.isLocked
                        quizRepo.setUserLocked(user.uid, nextLock) { res ->
                            res.onSuccess {
                                toast(if (nextLock) "Đã khóa tài khoản" else "Đã mở khóa tài khoản")
                                openUserManagerDialog()
                            }.onFailure { toast("Lỗi: ${it.message}") }
                        }
                    }
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun openTopicStatsDialog() {
        val uid = auth.currentUser?.uid ?: return
        quizRepo.getTopicStatistics(uid) { res ->
            if (isFinishing || isDestroyed) return@getTopicStatistics
            res.onFailure { toast("Lỗi tải thống kê: ${it.message}") }
            res.onSuccess { stats ->
                val textBody = if (stats.isEmpty()) {
                    "Chưa có dữ liệu bộ đề để thống kê."
                } else {
                    stats.joinToString("\n\n") { s ->
                        String.format(
                            Locale.US,
                            "📌 Chủ đề: %s\n• Số bộ đề: %d  •  Tổng lượt thi: %d\n• Điểm TB: %.1f/10  •  Cao nhất: %.1f/10",
                            s.topicName, s.quizCount, s.attemptCount, s.avgScore, s.highestScore
                        )
                    }
                }
                val tv = TextView(this).apply {
                    text = textBody
                    textSize = 14f
                    setPadding(40, 24, 40, 16)
                }
                AlertDialog.Builder(this)
                    .setTitle("📊 Thống kê theo chủ đề")
                    .setView(ScrollView(this).apply { addView(tv) })
                    .setPositiveButton("Đóng", null)
                    .show()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        PresenceHelper.startTracking()
        firestore.collection("system_config").document("general").get()
            .addOnSuccessListener { cfg ->
                if (isFinishing || isDestroyed) return@addOnSuccessListener
                if (cfg.getBoolean("maintenanceMode") == true) {
                    val msg = cfg.getString("maintenanceMessage")
                        ?: "Hệ thống đang bảo trì nâng cấp. Vui lòng quay lại sau!"
                    Toast.makeText(this, "🛠️ $msg", Toast.LENGTH_LONG).show()
                    PresenceHelper.markOfflineNow(auth.currentUser?.uid) {
                        auth.signOut()
                        goToLogin()
                    }
                    return@addOnSuccessListener
                }
                load()
            }
            .addOnFailureListener { load() }
    }

    override fun onPause() {
        PresenceHelper.stopTracking()
        super.onPause()
    }

    private fun goToLogin() {
        startActivity(Intent(this, LoginActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        })
        finish()
    }

    private fun toast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun load() {
        val uid = auth.currentUser?.uid
        if (uid == null) {
            goToLogin()
            return
        }
        quizRepo.getQuizzesByOwner(uid) { result ->
            if (isFinishing || isDestroyed) return@getQuizzesByOwner
            result.onSuccess { quizzes ->
                allTeacherQuizzes = quizzes
                tvTotal.text = quizzes.size.toString()
                tvLive.text = quizzes.count { it.status == Quiz.LIVE }.toString()
                tvUpcoming.text = quizzes.count { it.status == Quiz.UPCOMING }.toString()
                tvCompleted.text = quizzes.count { it.status == Quiz.COMPLETED }.toString()
                applyFilterAndRender()
            }.onFailure {
                toast(
                    getString(
                        R.string.teacher_quizzes_load_failed,
                        it.message ?: getString(R.string.unknown_error)
                    )
                )
            }
        }
    }

    private fun applyFilterAndRender() {
        val query = currentSearchQuery.trim().lowercase(Locale.getDefault())
        val filtered = allTeacherQuizzes.filter { q ->
            val statusMatch = selectedStatusFilter == "ALL" ||
                    q.status.equals(selectedStatusFilter, ignoreCase = true)
            val queryMatch = query.isEmpty() ||
                    q.title.lowercase(Locale.getDefault()).contains(query) ||
                    q.topicName.lowercase(Locale.getDefault()).contains(query) ||
                    q.difficulty.lowercase(Locale.getDefault()).contains(query)
            statusMatch && queryMatch
        }

        if (filtered.isEmpty()) {
            tvEmpty.text = if (allTeacherQuizzes.isEmpty()) {
                defaultEmptyText
            } else {
                "Không tìm thấy đề thi nào phù hợp với từ khóa \"$currentSearchQuery\"."
            }
            tvEmpty.visibility = View.VISIBLE
            rvQuizzes.visibility = View.GONE
            return
        }

        tvEmpty.visibility = View.GONE
        rvQuizzes.visibility = View.VISIBLE
        rvQuizzes.adapter = TeacherQuizAdapter(
            quizzes = filtered,
            onManageQuestions = { q ->
                startActivity(
                    Intent(this, QuestionFormActivity::class.java)
                        .putExtra("QUIZ_ID", q.id)
                        .putExtra("QUIZ_TITLE", q.title)
                )
            },
            onViewResults = { q ->
                startActivity(
                    Intent(this, TeacherResultsActivity::class.java)
                        .putExtra("QUIZ_ID", q.id)
                        .putExtra("QUIZ_TITLE", q.title)
                )
            },
            onMoreOptions = { showActions(it) }
        )
    }

    private fun showActions(q: Quiz) {
        val actions = arrayOf(
            getString(R.string.teacher_action_edit),
            getString(R.string.teacher_action_questions),
            getString(R.string.teacher_action_results),
            "💬 Xem bình luận & đánh giá đề thi",
            getString(R.string.teacher_action_status),
            getString(R.string.teacher_action_delete)
        )
        AlertDialog.Builder(this)
            .setTitle(q.title)
            .setItems(actions) { _, which ->
                when (which) {
                    0 -> startActivity(Intent(this, QuizFormActivity::class.java).putExtra("QUIZ_ID", q.id))
                    1 -> startActivity(
                        Intent(this, QuestionFormActivity::class.java)
                            .putExtra("QUIZ_ID", q.id)
                            .putExtra("QUIZ_TITLE", q.title)
                    )
                    2 -> startActivity(
                        Intent(this, TeacherResultsActivity::class.java)
                            .putExtra("QUIZ_ID", q.id)
                            .putExtra("QUIZ_TITLE", q.title)
                    )
                    3 -> CommentAndNotificationHelper.showQuizCommentsDialog(this, q.id, q.title)
                    4 -> changeStatus(q)
                    5 -> confirmDelete(q)
                }
            }.show()
    }

    private fun changeStatus(q: Quiz) {
        AlertDialog.Builder(this)
            .setTitle(R.string.status_dialog_title)
            .setItems(Quiz.STATUSES.toTypedArray()) { _, index ->
                val status = Quiz.STATUSES[index]
                if (status == Quiz.LIVE && q.questionCount == 0) {
                    toast(getString(R.string.add_questions_before_live))
                } else {
                    quizRepo.setStatus(q.id, status) { result ->
                        if (isFinishing || isDestroyed) return@setStatus
                        result.onSuccess { load() }
                            .onFailure {
                                toast(
                                    getString(
                                        R.string.generic_error_toast,
                                        it.message ?: getString(R.string.unknown_error)
                                    )
                                )
                            }
                    }
                }
            }.show()
    }

    private fun confirmDelete(q: Quiz) {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.delete_quiz_title, q.title))
            .setMessage(R.string.delete_quiz_message)
            .setPositiveButton(getString(R.string.action_delete)) { _, _ ->
                quizRepo.deleteQuiz(q.id) { result ->
                    if (isFinishing || isDestroyed) return@deleteQuiz
                    result.onSuccess { load() }
                        .onFailure {
                            toast(
                                getString(
                                    R.string.generic_error_toast,
                                    it.message ?: getString(R.string.unknown_error)
                                )
                            )
                        }
                }
            }
            .setNegativeButton(getString(R.string.action_cancel), null)
            .show()
    }
}