package com.example.english12quiz.ui.admin

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.graphics.toColorInt
import com.example.english12quiz.ui.auth.LoginActivity
import com.example.english12quiz.ui.profile.AvatarHelper
import com.example.english12quiz.ui.profile.InformationActivity
import com.example.english12quiz.utils.LanguageManager
import com.example.english12quiz.utils.PresenceHelper
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import java.util.Locale

class AdminDashboardActivity : AppCompatActivity() {

    companion object {
        private const val COLOR_MAROON_DARK = "#7F0909"
        private const val COLOR_MAROON_CARD = "#8B0D0D"
        private const val COLOR_MAROON_BANNER = "#9B1C1C"
        private const val COLOR_BG_PAGE = "#F3F4F6"
        private const val COLOR_TEXT_DARK = "#111827"
        private const val COLOR_TEXT_MUTED = "#6B7280"
    }

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    private var currentTab = 0
    private lateinit var headerDynamicBox: LinearLayout
    private lateinit var bodyContainer: LinearLayout

    private val navTabContainers = mutableListOf<LinearLayout>()
    private val navTabIcons = mutableListOf<TextView>()
    private val navTabLabels = mutableListOf<TextView>()

    private var cachedUsers: List<DocumentSnapshot> = emptyList()
    private var cachedQuizzes: List<DocumentSnapshot> = emptyList()
    private var cachedReports: List<DocumentSnapshot> = emptyList()
    private var maintenanceMode: Boolean = false
    private var maintenanceMessage: String = ""
    private var allowRegistration: Boolean = true
    private var systemNotice: String = ""
    private var currentAdminAvatarBase64: String? = null

    private var userSearchQuery = ""
    private var userRoleFilter = "ALL"
    private var requestTypeFilter = "ALL"

    private var usersListener: ListenerRegistration? = null
    private val uiRefreshHandler = Handler(Looper.getMainLooper())
    private val uiRefreshRunnable = object : Runnable {
        override fun run() {
            if (!isFinishing && !isDestroyed && currentTab == 1) {
                renderUsersTab()
            }
            uiRefreshHandler.postDelayed(this, 20_000L)
        }
    }

    private fun isEnglish(): Boolean {
        val appLocales = AppCompatDelegate.getApplicationLocales()
        if (!appLocales.isEmpty) {
            return appLocales.toLanguageTags().startsWith("en", ignoreCase = true)
        }
        val configLocale = resources.configuration.locales.get(0)
        return configLocale?.language.equals("en", ignoreCase = true)
    }

    private fun t(vi: String, en: String): String = if (isEnglish()) en else vi

    private val pickAdminAvatarLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) {
                val uid = auth.currentUser?.uid ?: return@registerForActivityResult
                val base64 = AvatarHelper.uriToBase64(this, uri)
                if (base64.isNullOrBlank()) {
                    Toast.makeText(this, t("Không đọc được ảnh đã chọn", "Unable to read selected image"), Toast.LENGTH_SHORT).show()
                    return@registerForActivityResult
                }
                AvatarHelper.saveAvatar(this, uid, base64) {
                    currentAdminAvatarBase64 = base64
                    if (currentTab == 3) renderSettingsTab()
                    Toast.makeText(this, t("Đã cập nhật ảnh đại diện Admin!", "Admin avatar updated!"), Toast.LENGTH_SHORT).show()
                }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (auth.currentUser == null) {
            goToLogin()
            return
        }

        maintenanceMessage = t(
            "Hệ thống đang bảo trì nâng cấp. Vui lòng quay lại sau!",
            "System is under maintenance. Please check back later!"
        )

        buildRootLayout()
        loadAdminAvatar()
        selectTab(0)
        startRealtimeUsersListener()
        refreshAllData()
    }

    override fun onResume() {
        super.onResume()
        if (auth.currentUser != null) {
            PresenceHelper.startTracking()
            uiRefreshHandler.removeCallbacks(uiRefreshRunnable)
            uiRefreshHandler.postDelayed(uiRefreshRunnable, 20_000L)
            refreshAllData()
        }
    }

    override fun onPause() {
        PresenceHelper.stopTracking()
        uiRefreshHandler.removeCallbacks(uiRefreshRunnable)
        super.onPause()
    }

    override fun onDestroy() {
        usersListener?.remove()
        uiRefreshHandler.removeCallbacks(uiRefreshRunnable)
        super.onDestroy()
    }

    private fun startRealtimeUsersListener() {
        usersListener?.remove()
        usersListener = db.collection("users").addSnapshotListener { snap, _ ->
            if (snap != null && !isFinishing && !isDestroyed) {
                cachedUsers = snap.documents
                renderHeaderAndTab()
            }
        }
    }

    private fun buildRootLayout() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COLOR_BG_PAGE.toColorInt())
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val headerWrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(22))
            background = GradientDrawable().apply {
                setColor(COLOR_MAROON_DARK.toColorInt())
                cornerRadii = floatArrayOf(
                    0f, 0f, 0f, 0f,
                    dp(24).toFloat(), dp(24).toFloat(),
                    dp(24).toFloat(), dp(24).toFloat()
                )
            }
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val tvBrand = TextView(this).apply {
            text = "ENGLISH 12"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        val btnTopLang = TextView(this).apply {
            text = if (isEnglish()) "🌐 EN" else "🌐 VI"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = GradientDrawable().apply {
                setColor("#33FFFFFF".toColorInt())
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(8) }
            setOnClickListener { showLanguageDialog() }
        }
        val btnTopLogout = TextView(this).apply {
            text = t("Đăng xuất", "Sign out")
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = GradientDrawable().apply {
                setColor("#33FFFFFF".toColorInt())
                cornerRadius = dp(10).toFloat()
            }
            setOnClickListener { confirmLogout() }
        }
        topBar.addView(tvBrand)
        topBar.addView(btnTopLang)
        topBar.addView(btnTopLogout)
        headerWrapper.addView(topBar)

        headerDynamicBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(12), 0, 0)
        }
        headerWrapper.addView(headerDynamicBox)
        root.addView(headerWrapper)

        bodyContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(24))
        }
        val scrollView = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            addView(bodyContainer)
        }
        root.addView(scrollView)

        val divider = View(this).apply {
            setBackgroundColor("#E5E7EB".toColorInt())
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1))
        }
        root.addView(divider)

        val bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.WHITE)
            elevation = dp(8).toFloat()
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(62)
            )
        }

        val tabs = listOf(
            "🏠" to t("Trang chủ", "Home"),
            "👥" to t("Người dùng", "Users"),
            "🔔" to t("Yêu cầu", "Requests"),
            "⚙️" to t("Cài đặt", "Settings")
        )
        navTabContainers.clear()
        navTabIcons.clear()
        navTabLabels.clear()

        tabs.forEachIndexed { index, (icon, label) ->
            val tabItem = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
                setOnClickListener { selectTab(index) }
            }
            val tvIcon = TextView(this).apply {
                text = icon
                textSize = 17f
                gravity = Gravity.CENTER
            }
            val tvLabel = TextView(this).apply {
                text = label
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
            }
            tabItem.addView(tvIcon)
            tabItem.addView(tvLabel)
            bottomBar.addView(tabItem)

            navTabContainers.add(tabItem)
            navTabIcons.add(tvIcon)
            navTabLabels.add(tvLabel)
        }
        root.addView(bottomBar)

        setContentView(root)
    }

    private fun showLanguageDialog() {
        val languages = arrayOf("Tiếng Việt", "English")
        val currentIdx = if (isEnglish()) 1 else 0
        AlertDialog.Builder(this)
            .setTitle(t("Chọn ngôn ngữ / Choose language", "Choose language / Chọn ngôn ngữ"))
            .setSingleChoiceItems(languages, currentIdx) { dialog, which ->
                val lang = if (which == 1) LanguageManager.ENGLISH else LanguageManager.VIETNAMESE
                LanguageManager.setLanguage(lang)
                dialog.dismiss()
                bodyContainer.post {
                    if (!isFinishing && !isDestroyed) {
                        recreate()
                    }
                }
            }
            .setNegativeButton(t("Hủy", "Cancel"), null)
            .show()
    }

    private fun loadAdminAvatar() {
        val uid = auth.currentUser?.uid ?: return
        AvatarHelper.loadAvatar(this, uid) { base64 ->
            currentAdminAvatarBase64 = base64
            if (currentTab == 3) renderSettingsTab()
        }
    }

    private fun refreshAllData() {
        db.collection("system_config").document("general").get()
            .addOnSuccessListener { doc ->
                maintenanceMode = doc.getBoolean("maintenanceMode") ?: false
                maintenanceMessage = doc.getString("maintenanceMessage")
                    ?.takeIf { it.isNotBlank() }
                    ?: t(
                        "Hệ thống đang bảo trì nâng cấp. Vui lòng quay lại sau!",
                        "System is under maintenance. Please check back later!"
                    )
                allowRegistration = doc.getBoolean("allowRegistration") ?: true
                systemNotice = doc.getString("systemNotice").orEmpty()
                if (currentTab == 0) renderHeaderAndTab()
            }

        db.collection("users").get().addOnSuccessListener { snap ->
            cachedUsers = snap.documents
            renderHeaderAndTab()
        }

        db.collection("quizzes").get().addOnSuccessListener { snap ->
            cachedQuizzes = snap.documents
            if (currentTab == 0) renderHeaderAndTab()
        }

        db.collection("quiz_reports").get().addOnSuccessListener { snap ->
            cachedReports = snap.documents.filter {
                (it.getString("status") ?: "PENDING").equals("PENDING", ignoreCase = true)
            }.sortedByDescending { it.getTimestamp("createdAt")?.seconds ?: 0L }
            renderHeaderAndTab()
        }
    }

    private fun selectTab(index: Int) {
        currentTab = index
        for (i in navTabContainers.indices) {
            val selected = i == index
            navTabContainers[i].setBackgroundColor(
                if (selected) COLOR_MAROON_DARK.toColorInt() else Color.WHITE
            )
            navTabIcons[i].setTextColor(if (selected) Color.WHITE else "#374151".toColorInt())
            navTabLabels[i].setTextColor(if (selected) Color.WHITE else "#374151".toColorInt())
        }
        renderHeaderAndTab()
    }

    private fun renderHeaderAndTab() {
        if (isFinishing || isDestroyed) return
        when (currentTab) {
            0 -> renderHomeTab()
            1 -> renderUsersTab()
            2 -> renderRequestsTab()
            3 -> renderSettingsTab()
        }
    }

    // =========================================================================
    // TAB 0: TRANG CHỦ ADMIN / HOME
    // =========================================================================
    private fun renderHomeTab() {
        headerDynamicBox.removeAllViews()
        val adminName = auth.currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Admin"
        headerDynamicBox.addView(TextView(this).apply {
            text = t("Xin chào, $adminName! 👋", "Welcome, $adminName! 👋")
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        headerDynamicBox.addView(TextView(this).apply {
            text = t(
                "Không gian quản trị và điều phối hệ thống",
                "System administration and coordination workspace"
            )
            textSize = 13f
            setTextColor("#FECACA".toColorInt())
            setPadding(0, dp(2), 0, dp(14))
        })

        val statusBanner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                setColor(if (maintenanceMode) "#B45309".toColorInt() else COLOR_MAROON_BANNER.toColorInt())
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), "#DC2626".toColorInt())
            }
        }
        statusBanner.addView(TextView(this).apply {
            text = if (maintenanceMode) {
                t("🛠️ HỆ THỐNG ĐANG BẢO TRÌ", "🛠️ SYSTEM UNDER MAINTENANCE")
            } else {
                t("📊 HỆ THỐNG ĐANG HOẠT ĐỘNG", "📊 SYSTEM OPERATIONAL")
            }
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        statusBanner.addView(TextView(this).apply {
            text = if (maintenanceMode) {
                maintenanceMessage
            } else {
                t(
                    "Giám sát tài nguyên và phê duyệt yêu cầu.",
                    "Monitor system resources and approve requests."
                )
            }
            textSize = 12f
            setTextColor("#FEE2E2".toColorInt())
            setPadding(0, dp(4), 0, 0)
        })
        headerDynamicBox.addView(statusBanner)

        bodyContainer.removeAllViews()

        val teacherCount = cachedUsers.count {
            it.getString("role")?.trim()?.lowercase(Locale.getDefault()) == "teacher"
        }
        val studentCount = cachedUsers.count {
            val r = it.getString("role")?.trim()?.lowercase(Locale.getDefault())
            r == "student" || r.isNullOrBlank()
        }
        val pendingTeacherDocs = cachedUsers.filter { isPendingTeacherRequest(it) }
        val totalRequestsCount = pendingTeacherDocs.size + cachedReports.size
        val quizCount = cachedQuizzes.size

        bodyContainer.addView(sectionTitle(t("Quản trị hệ thống", "System Overview")))

        val statRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        statRow1.addView(buildStatCard(teacherCount.toString(), t("Giáo viên", "Teachers"), true) {
            userRoleFilter = "TEACHER"
            selectTab(1)
        })
        statRow1.addView(buildStatCard(studentCount.toString(), t("Học sinh", "Students"), false) {
            userRoleFilter = "STUDENT"
            selectTab(1)
        })
        bodyContainer.addView(statRow1)

        val statRow2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, 0)
        }
        statRow2.addView(buildStatCard(totalRequestsCount.toString(), t("Yêu cầu duyệt", "Pending Requests"), true) {
            requestTypeFilter = "ALL"
            selectTab(2)
        })
        statRow2.addView(buildStatCard(quizCount.toString(), t("Đề thi", "Quizzes"), false) {
            openQuizManagementDialog()
        })
        bodyContainer.addView(statRow2)

        bodyContainer.addView(sectionTitle(t("Tác vụ quản trị", "Admin Actions"), topMarginDp = 18))

        val taskRow1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        taskRow1.addView(
            buildTaskCard(
                "👥",
                t("QUẢN LÝ TÀI KHOẢN", "MANAGE ACCOUNTS"),
                t("Quản lý GV, HS", "Manage teachers & students"),
                true
            ) {
                userRoleFilter = "ALL"
                selectTab(1)
            }
        )
        taskRow1.addView(
            buildTaskCard(
                "📝",
                t("DUYỆT ĐĂNG KÝ GV", "TEACHER APPROVALS"),
                t("Xét duyệt tài khoản giáo viên", "Review teacher role requests"),
                false
            ) {
                requestTypeFilter = "TEACHER_REQ"
                selectTab(2)
            }
        )
        bodyContainer.addView(taskRow1)

        val taskRow2 = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, 0)
        }
        taskRow2.addView(
            buildTaskCard(
                "📚",
                t("QUẢN LÝ ĐỀ THI", "MANAGE QUIZZES"),
                t("Duyệt, xóa, phân loại đề thi", "Approve, delete & categorize"),
                true
            ) {
                openQuizManagementDialog()
            }
        )
        taskRow2.addView(
            buildTaskCard(
                "⚙️",
                t("CÀI ĐẶT HỆ THỐNG", "SYSTEM SETTINGS"),
                t("Cấu hình chung, bảo trì", "General config & maintenance"),
                false
            ) {
                selectTab(3)
            }
        )
        bodyContainer.addView(taskRow2)

        bodyContainer.addView(sectionTitle(t("Yêu cầu chờ duyệt mới nhất", "Latest Pending Requests"), topMarginDp = 18))

        val latestTeacherReq = pendingTeacherDocs.firstOrNull()
        val latestReport = cachedReports.firstOrNull()

        if (latestTeacherReq != null) {
            val name = latestTeacherReq.getString("fullName")
                ?: latestTeacherReq.getString("name")
                ?: t("Người dùng", "User")
            val email = latestTeacherReq.getString("email").orEmpty()

            val card = whiteCard()
            card.addView(TextView(this).apply {
                text = t("Yêu cầu làm Giáo viên - $name", "Teacher Role Request - $name")
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                setTextColor(COLOR_TEXT_DARK.toColorInt())
            })
            card.addView(TextView(this).apply {
                text = "Email: $email"
                textSize = 13f
                setTextColor(COLOR_TEXT_MUTED.toColorInt())
                setPadding(0, dp(4), 0, dp(12))
            })

            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
            }
            btnRow.addView(pillActionButton(t("Duyệt", "Approve"), "#15803D") { btn ->
                approveTeacherRequest(latestTeacherReq, name, btn)
            })
            btnRow.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(8), 1) })
            btnRow.addView(pillActionButton(t("Từ chối", "Reject"), "#B91C1C") { btn ->
                rejectTeacherRequest(latestTeacherReq, name, btn)
            })
            card.addView(btnRow)
            bodyContainer.addView(card)
        } else if (latestReport != null) {
            val quizTitle = latestReport.getString("quizTitle") ?: t("Đề kiểm tra", "Quiz")
            val reason = latestReport.getString("reason") ?: t("Báo cáo nội dung", "Content report")
            val reporter = latestReport.getString("reporterName") ?: t("Học sinh", "Student")

            val card = whiteCard()
            card.addView(TextView(this).apply {
                text = t("Báo cáo đề thi - $quizTitle", "Quiz Report - $quizTitle")
                textSize = 15f
                setTypeface(null, Typeface.BOLD)
                setTextColor(COLOR_TEXT_DARK.toColorInt())
            })
            card.addView(TextView(this).apply {
                text = t("Lý do: $reason • Người báo cáo: $reporter", "Reason: $reason • Reported by: $reporter")
                textSize = 13f
                setTextColor(COLOR_TEXT_MUTED.toColorInt())
                setPadding(0, dp(4), 0, dp(10))
            })
            val btnRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
            }
            btnRow.addView(pillActionButton(t("Xem & Xử lý", "Review"), "#C2410C") {
                requestTypeFilter = "QUIZ_REPORT"
                selectTab(2)
            })
            card.addView(btnRow)
            bodyContainer.addView(card)
        } else {
            val emptyCard = whiteCard()
            emptyCard.addView(TextView(this).apply {
                text = t(
                    "✅ Hiện không có yêu cầu nâng cấp Giáo viên hay báo cáo đề thi nào đang chờ duyệt.",
                    "✅ No pending teacher upgrade requests or quiz reports at the moment."
                )
                textSize = 13f
                setTextColor(COLOR_TEXT_MUTED.toColorInt())
            })
            bodyContainer.addView(emptyCard)
        }
    }

    private fun buildStatCard(number: String, label: String, marginEnd: Boolean, onClick: () -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(18), dp(12), dp(18))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), "#E5E7EB".toColorInt())
            }
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (marginEnd) this.marginEnd = dp(10)
            }
            setOnClickListener { onClick() }

            addView(TextView(this@AdminDashboardActivity).apply {
                text = number
                textSize = 26f
                setTypeface(null, Typeface.BOLD)
                setTextColor(COLOR_MAROON_DARK.toColorInt())
                gravity = Gravity.CENTER
            })
            addView(TextView(this@AdminDashboardActivity).apply {
                text = label
                textSize = 13f
                setTextColor("#374151".toColorInt())
                gravity = Gravity.CENTER
                setPadding(0, dp(2), 0, 0)
            })
        }
    }

    private fun buildTaskCard(
        icon: String,
        title: String,
        subtitle: String,
        marginEnd: Boolean,
        onClick: () -> Unit
    ): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(14), dp(12), dp(14))
            background = GradientDrawable().apply {
                setColor(COLOR_MAROON_CARD.toColorInt())
                cornerRadius = dp(14).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, dp(72), 1f).apply {
                if (marginEnd) this.marginEnd = dp(10)
            }
            setOnClickListener { onClick() }

            addView(TextView(this@AdminDashboardActivity).apply {
                text = icon
                textSize = 20f
                setPadding(0, 0, dp(8), 0)
            })

            val textCol = LinearLayout(this@AdminDashboardActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }
            textCol.addView(TextView(this@AdminDashboardActivity).apply {
                text = title
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                setTextColor(Color.WHITE)
            })
            textCol.addView(TextView(this@AdminDashboardActivity).apply {
                text = subtitle
                textSize = 10f
                setTextColor("#FECACA".toColorInt())
                setPadding(0, dp(2), 0, 0)
            })
            addView(textCol)
        }
    }

    // =========================================================================
    // TAB 1: NGƯỜI DÙNG / USERS
    // =========================================================================
    private fun renderUsersTab() {
        headerDynamicBox.removeAllViews()
        val onlineTotal = cachedUsers.count { PresenceHelper.isUserOnline(it) }
        headerDynamicBox.addView(TextView(this).apply {
            text = t("Người dùng", "Users")
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        headerDynamicBox.addView(TextView(this).apply {
            text = t(
                "Quản lý tài khoản • Đang trực tuyến: $onlineTotal/${cachedUsers.size}",
                "Account management • Online now: $onlineTotal/${cachedUsers.size}"
            )
            textSize = 13f
            setTextColor("#FECACA".toColorInt())
        })

        bodyContainer.removeAllViews()

        val btnAddAccount = TextView(this).apply {
            text = t("➕ Thêm tài khoản mới", "➕ Add New Account")
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(13), dp(16), dp(13))
            background = GradientDrawable().apply {
                setColor("#15803D".toColorInt())
                cornerRadius = dp(14).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
            setOnClickListener { showCreateAccountDialog() }
        }
        bodyContainer.addView(btnAddAccount)

        val searchBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(4), dp(14), dp(4))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(14).toFloat()
                setStroke(dp(1), "#D1D5DB".toColorInt())
            }
        }
        searchBox.addView(TextView(this).apply {
            text = "🔍 "
            textSize = 15f
        })
        val edtSearch = EditText(this).apply {
            hint = t("Tìm kiếm tên, email hoặc vai trò...", "Search by name, email or role...")
            setText(userSearchQuery)
            setSelection(text.length)
            textSize = 14f
            background = null
            setSingleLine(true)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        searchBox.addView(edtSearch)
        bodyContainer.addView(searchBox)

        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(12), 0, dp(14))
        }
        val filters = listOf(
            "ALL" to t("Tất cả", "All"),
            "ONLINE" to "Online ($onlineTotal)",
            "TEACHER" to t("Giáo viên", "Teachers"),
            "STUDENT" to t("Học sinh", "Students")
        )
        filters.forEachIndexed { idx, (key, label) ->
            val selected = userRoleFilter == key
            val chip = TextView(this).apply {
                text = label
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(10), dp(8), dp(10))
                setTextColor(if (selected) Color.WHITE else COLOR_TEXT_DARK.toColorInt())
                background = GradientDrawable().apply {
                    setColor(if (selected) COLOR_MAROON_DARK.toColorInt() else Color.WHITE)
                    cornerRadius = dp(20).toFloat()
                    if (!selected) setStroke(dp(1), "#D1D5DB".toColorInt())
                }
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < filters.lastIndex) marginEnd = dp(6)
                }
                setOnClickListener {
                    userRoleFilter = key
                    renderUsersTab()
                }
            }
            filterRow.addView(chip)
        }
        bodyContainer.addView(filterRow)

        val listWrapper = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        bodyContainer.addView(listWrapper)

        fun populateUsersList() {
            listWrapper.removeAllViews()
            val q = userSearchQuery.trim().lowercase(Locale.getDefault())
            val filtered = cachedUsers.filter { doc ->
                val role = doc.getString("role")?.trim()?.lowercase(Locale.getDefault()) ?: "student"
                val name = (doc.getString("fullName") ?: doc.getString("name") ?: "").lowercase(Locale.getDefault())
                val email = (doc.getString("email") ?: "").lowercase(Locale.getDefault())
                val onlineNow = PresenceHelper.isUserOnline(doc)

                val roleOk = when (userRoleFilter) {
                    "ONLINE" -> onlineNow
                    "TEACHER" -> role == "teacher"
                    "STUDENT" -> role == "student" || role.isBlank()
                    else -> true
                }
                val queryOk = q.isEmpty() || name.contains(q) || email.contains(q) || role.contains(q)
                roleOk && queryOk
            }.sortedWith(
                compareByDescending<DocumentSnapshot> { PresenceHelper.isUserOnline(it) }
                    .thenBy { (it.getString("fullName") ?: it.getString("name") ?: "").lowercase(Locale.getDefault()) }
            )

            if (filtered.isEmpty()) {
                listWrapper.addView(TextView(this).apply {
                    text = t("Không tìm thấy người dùng nào phù hợp.", "No matching users found.")
                    textSize = 14f
                    setTextColor(COLOR_TEXT_MUTED.toColorInt())
                    setPadding(dp(8), dp(20), dp(8), dp(20))
                })
                return
            }

            filtered.forEach { doc ->
                val docId = doc.id
                val uid = doc.getString("uid").orEmpty().ifBlank { docId }
                val name = doc.getString("fullName") ?: doc.getString("name") ?: t("Người dùng", "User")
                val email = doc.getString("email").orEmpty()
                val role = doc.getString("role")?.trim()?.lowercase(Locale.getDefault()) ?: "student"
                val requestedTeacher = isPendingTeacherRequest(doc)
                val isLocked = isUserLocked(doc)
                val isOnline = PresenceHelper.isUserOnline(doc)
                val avatarBase64 = doc.getString("avatarBase64")

                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(14), dp(14), dp(14), dp(14))
                    background = GradientDrawable().apply {
                        setColor(Color.WHITE)
                        cornerRadius = dp(16).toFloat()
                        setStroke(dp(1), if (isOnline) "#86EFAC".toColorInt() else "#E5E7EB".toColorInt())
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(12) }
                }

                val tvAvatar = TextView(this).apply {
                    textSize = 16f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(dp(50), dp(50)).apply {
                        marginEnd = dp(12)
                    }
                }
                AvatarHelper.applyToTextAvatar(tvAvatar, initialsOf(name), avatarBase64)
                card.addView(tvAvatar)

                val infoCol = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                infoCol.addView(TextView(this).apply {
                    text = name
                    textSize = 15f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(COLOR_TEXT_DARK.toColorInt())
                })
                infoCol.addView(TextView(this).apply {
                    text = email
                    textSize = 12f
                    setTextColor("#374151".toColorInt())
                    setPadding(0, dp(2), 0, dp(6))
                })

                val (roleLabel, bgHex, txtHex) = when (role) {
                    "admin" -> Triple("ADMIN", "#FEE2E2", "#991B1B")
                    "teacher" -> Triple(t("GIÁO VIÊN", "TEACHER"), "#DCFCE7", "#15803D")
                    else -> Triple(t("HỌC SINH", "STUDENT"), "#DBEAFE", "#1D4ED8")
                }
                infoCol.addView(TextView(this).apply {
                    text = roleLabel
                    textSize = 11f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(txtHex.toColorInt())
                    setPadding(dp(10), dp(3), dp(10), dp(3))
                    background = GradientDrawable().apply {
                        setColor(bgHex.toColorInt())
                        cornerRadius = dp(8).toFloat()
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    )
                })
                card.addView(infoCol)

                val rightCol = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.END
                }
                val btnMore = TextView(this).apply {
                    text = "•••"
                    textSize = 13f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor("#1F2937".toColorInt())
                    gravity = Gravity.CENTER
                    setPadding(dp(12), dp(4), dp(12), dp(4))
                    background = GradientDrawable().apply {
                        setColor("#F3F4F6".toColorInt())
                        cornerRadius = dp(8).toFloat()
                        setStroke(dp(1), "#E5E7EB".toColorInt())
                    }
                    setOnClickListener {
                        showUserOptionsDialog(doc, docId, uid, name, email, role, requestedTeacher, isLocked)
                    }
                }
                rightCol.addView(btnMore)

                if (isLocked) {
                    rightCol.addView(TextView(this).apply {
                        text = t("Đã khóa", "Locked")
                        textSize = 11f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor("#B91C1C".toColorInt())
                        setPadding(dp(8), dp(3), dp(8), dp(3))
                        background = GradientDrawable().apply {
                            setColor("#FEE2E2".toColorInt())
                            cornerRadius = dp(8).toFloat()
                        }
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dp(8) }
                    })
                } else {
                    val presenceRow = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(8), dp(4), dp(8), dp(4))
                        background = GradientDrawable().apply {
                            setColor(if (isOnline) "#DCFCE7".toColorInt() else "#F3F4F6".toColorInt())
                            cornerRadius = dp(10).toFloat()
                        }
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dp(8) }
                    }
                    presenceRow.addView(View(this).apply {
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(if (isOnline) "#16A34A".toColorInt() else "#9CA3AF".toColorInt())
                        }
                        layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                            marginEnd = dp(5)
                        }
                    })
                    presenceRow.addView(TextView(this).apply {
                        text = PresenceHelper.formatStatusText(doc, isEnglish())
                        textSize = 11f
                        setTypeface(null, Typeface.BOLD)
                        setTextColor(if (isOnline) "#15803D".toColorInt() else "#6B7280".toColorInt())
                        maxLines = 1
                    })
                    rightCol.addView(presenceRow)
                }

                card.addView(rightCol)
                card.setOnClickListener {
                    showUserOptionsDialog(doc, docId, uid, name, email, role, requestedTeacher, isLocked)
                }
                listWrapper.addView(card)
            }
        }

        edtSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                userSearchQuery = s?.toString().orEmpty()
                populateUsersList()
            }
        })

        populateUsersList()
    }

    private fun showCreateAccountDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(8))
        }

        val edtName = EditText(this).apply {
            hint = t("Họ và tên (ví dụ: Nguyễn Văn A)", "Full name (e.g. John Doe)")
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PERSON_NAME
        }
        val edtEmail = EditText(this).apply {
            hint = t("Email đăng nhập (ví dụ: gv2@gmail.com)", "Login email (e.g. teacher2@gmail.com)")
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
        }
        val edtPassword = EditText(this).apply {
            hint = t("Mật khẩu (tối thiểu 6 ký tự)", "Password (minimum 6 characters)")
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val tvRoleLabel = TextView(this).apply {
            text = t("Chọn vai trò tài khoản:", "Select account role:")
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(COLOR_TEXT_DARK.toColorInt())
            setPadding(0, dp(10), 0, dp(4))
        }
        val spRole = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@AdminDashboardActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf(t("Học sinh (student)", "Student (student)"), t("Giáo viên (teacher)", "Teacher (teacher)"))
            )
        }

        box.addView(edtName)
        box.addView(edtEmail)
        box.addView(edtPassword)
        box.addView(tvRoleLabel)
        box.addView(spRole)

        AlertDialog.Builder(this)
            .setTitle(t("➕ Thêm tài khoản mới", "➕ Add New Account"))
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton(t("Tạo tài khoản", "Create")) { _, _ ->
                val fullName = edtName.text.toString().trim()
                val email = edtEmail.text.toString().trim()
                val password = edtPassword.text.toString()
                val role = if (spRole.selectedItemPosition == 1) "teacher" else "student"

                when {
                    fullName.length < 2 -> {
                        Toast.makeText(this, t("Vui lòng nhập họ tên hợp lệ!", "Please enter a valid full name!"), Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }
                    email.isBlank() || !email.contains("@") -> {
                        Toast.makeText(this, t("Email không hợp lệ!", "Invalid email address!"), Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }
                    password.length < 6 -> {
                        Toast.makeText(this, t("Mật khẩu phải từ 6 ký tự trở lên!", "Password must be at least 6 characters!"), Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }
                }

                createUserWithoutSigningOutAdmin(fullName, email, password, role)
            }
            .setNegativeButton(t("Hủy", "Cancel"), null)
            .show()
    }

    private fun createUserWithoutSigningOutAdmin(
        fullName: String,
        email: String,
        password: String,
        role: String
    ) {
        Toast.makeText(this, t("Đang tạo tài khoản $email...", "Creating account $email..."), Toast.LENGTH_SHORT).show()

        val secondaryAppName = "AdminSecondaryUserCreator"
        val secondaryApp = FirebaseApp.getApps(this).firstOrNull { it.name == secondaryAppName }
            ?: FirebaseApp.initializeApp(this, FirebaseApp.getInstance().options, secondaryAppName)

        val secondaryAuth = FirebaseAuth.getInstance(secondaryApp)
        secondaryAuth.createUserWithEmailAndPassword(email, password)
            .addOnSuccessListener { authResult ->
                val createdUser = authResult.user
                val newUid = createdUser?.uid.orEmpty()
                if (newUid.isBlank()) {
                    secondaryAuth.signOut()
                    Toast.makeText(this, t("Không lấy được UID tài khoản mới!", "Failed to retrieve new account UID!"), Toast.LENGTH_SHORT).show()
                    return@addOnSuccessListener
                }

                val profileReq = UserProfileChangeRequest.Builder()
                    .setDisplayName(fullName)
                    .build()
                createdUser?.updateProfile(profileReq)
                secondaryAuth.signOut()

                val userDocData = mapOf(
                    "uid" to newUid,
                    "fullName" to fullName,
                    "name" to fullName,
                    "email" to email,
                    "role" to role,
                    "isLocked" to false,
                    "locked" to false,
                    "status" to "ACTIVE",
                    "isOnline" to false,
                    "requestedTeacher" to false,
                    "createdAt" to Timestamp.now()
                )

                db.collection("users").document(newUid)
                    .set(userDocData, SetOptions.merge())
                    .addOnSuccessListener {
                        Toast.makeText(
                            this,
                            t("✅ Đã tạo tài khoản $fullName!", "✅ Account $fullName created!"),
                            Toast.LENGTH_LONG
                        ).show()
                        refreshAllData()
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(this, "Firestore error: ${e.message}", Toast.LENGTH_LONG).show()
                    }
            }
            .addOnFailureListener { e ->
                Toast.makeText(this, t("Không thể tạo tài khoản: ${e.message}", "Failed to create account: ${e.message}"), Toast.LENGTH_LONG).show()
            }
    }

    private fun showUserOptionsDialog(
        doc: DocumentSnapshot,
        docId: String,
        uid: String,
        name: String,
        email: String,
        role: String,
        requestedTeacher: Boolean,
        isLocked: Boolean
    ) {
        if (role == "admin" || email.equals(LoginActivity.ADMIN_EMAIL, ignoreCase = true)) {
            Toast.makeText(this, t("Đây là tài khoản Quản trị viên (ADMIN) được bảo vệ.", "This Administrator (ADMIN) account is protected."), Toast.LENGTH_SHORT).show()
            return
        }

        val statusDesc = PresenceHelper.formatStatusText(doc, isEnglish())
        val options = mutableListOf<String>()
        if (requestedTeacher) {
            options.add(t("✅ Duyệt yêu cầu làm Giáo viên", "✅ Approve Teacher Request"))
            options.add(t("❌ Từ chối yêu cầu Giáo viên", "❌ Reject Teacher Request"))
        }
        options.add(
            if (role == "teacher") t("🔄 Chuyển vai trò thành Học sinh", "🔄 Demote to Student")
            else t("🎓 Cấp quyền Giáo viên", "🎓 Promote to Teacher")
        )
        options.add(
            if (isLocked) t("🔓 Mở khóa tài khoản", "🔓 Unlock Account")
            else t("🔒 Khóa tài khoản người dùng", "🔒 Lock Account")
        )
        options.add(t("🗑️ Xóa tài khoản người dùng", "🗑️ Delete User Account"))

        AlertDialog.Builder(this)
            .setTitle("$name ($statusDesc)")
            .setItems(options.toTypedArray()) { _, idx ->
                val chosen = options[idx]
                when {
                    chosen.startsWith("✅") -> approveTeacherRequest(doc, name, null)
                    chosen.startsWith("❌") -> rejectTeacherRequest(doc, name, null)
                    chosen.startsWith("🔄") || chosen.startsWith("🎓") -> {
                        val nextRole = if (role == "teacher") "student" else "teacher"
                        updateUserAcrossMatchingDocs(
                            docId = docId,
                            uid = uid,
                            email = email,
                            payload = mapOf("role" to nextRole, "requestedTeacher" to false)
                        ) {
                            Toast.makeText(this, t("Đã chuyển vai trò thành $nextRole", "Role updated to $nextRole"), Toast.LENGTH_SHORT).show()
                            refreshAllData()
                        }
                    }
                    chosen.startsWith("🔒") || chosen.startsWith("🔓") -> {
                        val nextLock = !isLocked
                        AlertDialog.Builder(this)
                            .setTitle(if (nextLock) t("Khóa tài khoản", "Lock Account") else t("Mở khóa tài khoản", "Unlock Account"))
                            .setMessage(
                                if (nextLock) t("Bạn chắc chắn muốn khóa tài khoản \"$name\" ($email)?", "Are you sure you want to lock \"$name\" ($email)?")
                                else t("Mở khóa cho tài khoản \"$name\" ($email)?", "Unlock account \"$name\" ($email)?")
                            )
                            .setPositiveButton(t("Xác nhận", "Confirm")) { _, _ ->
                                val lockPayload = mapOf(
                                    "isLocked" to nextLock,
                                    "locked" to nextLock,
                                    "status" to if (nextLock) "LOCKED" else "ACTIVE"
                                )
                                updateUserAcrossMatchingDocs(
                                    docId = docId,
                                    uid = uid,
                                    email = email,
                                    payload = lockPayload
                                ) {
                                    Toast.makeText(
                                        this,
                                        if (nextLock) t("Đã khóa tài khoản $email", "Locked $email")
                                        else t("Đã mở khóa tài khoản $email", "Unlocked $email"),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    refreshAllData()
                                }
                            }
                            .setNegativeButton(t("Hủy", "Cancel"), null)
                            .show()
                    }
                    chosen.startsWith("🗑️") -> {
                        confirmDeleteUserAccount(docId, uid, name, email)
                    }
                }
            }
            .setNegativeButton(t("Đóng", "Close"), null)
            .show()
    }

    private fun confirmDeleteUserAccount(docId: String, uid: String, name: String, email: String) {
        val currentAdminUid = auth.currentUser?.uid.orEmpty()
        if ((currentAdminUid.isNotBlank() && (uid == currentAdminUid || docId == currentAdminUid)) ||
            email.equals(LoginActivity.ADMIN_EMAIL, ignoreCase = true)
        ) {
            Toast.makeText(
                this,
                t("Không thể xóa tài khoản Quản trị viên (ADMIN)!", "Cannot delete Administrator (ADMIN) account!"),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        AlertDialog.Builder(this)
            .setTitle(t("⚠️ Xóa tài khoản người dùng", "⚠️ Delete User Account"))
            .setMessage(
                t(
                    "Bạn chắc chắn muốn xóa vĩnh viễn tài khoản \"$name\" ($email)? Toàn bộ dữ liệu hồ sơ người dùng sẽ bị xóa khỏi hệ thống.",
                    "Are you sure you want to permanently delete account \"$name\" ($email)? All profile data will be removed from the system."
                )
            )
            .setPositiveButton(t("Xóa vĩnh viễn", "Delete Permanently")) { _, _ ->
                val matchingIds = linkedSetOf<String>()
                if (docId.isNotBlank()) matchingIds.add(docId)
                if (uid.isNotBlank()) matchingIds.add(uid)

                cachedUsers.forEach { d ->
                    val dUid = d.getString("uid").orEmpty()
                    val dEmail = d.getString("email").orEmpty()
                    if ((uid.isNotBlank() && (d.id == uid || dUid == uid)) ||
                        (email.isNotBlank() && dEmail.equals(email, ignoreCase = true))
                    ) {
                        matchingIds.add(d.id)
                    }
                }

                val batch = db.batch()
                matchingIds.forEach { id ->
                    batch.delete(db.collection("users").document(id))
                }

                batch.commit()
                    .addOnSuccessListener {
                        Toast.makeText(
                            this,
                            t("✅ Đã xóa tài khoản $name!", "✅ Deleted account $name!"),
                            Toast.LENGTH_SHORT
                        ).show()
                        refreshAllData()
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(
                            this,
                            t("Lỗi xóa tài khoản: ${e.message}", "Failed to delete account: ${e.message}"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
            .setNegativeButton(t("Hủy", "Cancel"), null)
            .show()
    }

    // =========================================================================
    // TAB 2: YÊU CẦU / REQUESTS
    // =========================================================================
    private fun renderRequestsTab() {
        headerDynamicBox.removeAllViews()
        headerDynamicBox.addView(TextView(this).apply {
            text = t("Yêu cầu", "Requests")
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        headerDynamicBox.addView(TextView(this).apply {
            text = t(
                "Phê duyệt đăng ký giáo viên và báo cáo nội dung.",
                "Approve teacher registrations and content reports."
            )
            textSize = 13f
            setTextColor("#FECACA".toColorInt())
        })

        bodyContainer.removeAllViews()

        val teacherReqs = cachedUsers.filter { isPendingTeacherRequest(it) }
        val reportReqs = cachedReports
        val totalCount = teacherReqs.size + reportReqs.size

        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(14))
        }
        val chips = listOf(
            "ALL" to t("Tất cả ($totalCount)", "All ($totalCount)"),
            "TEACHER_REQ" to t("Đăng ký GV (${teacherReqs.size})", "Teacher Req (${teacherReqs.size})"),
            "QUIZ_REPORT" to t("Báo cáo đề (${reportReqs.size})", "Reports (${reportReqs.size})")
        )
        chips.forEachIndexed { idx, (key, label) ->
            val selected = requestTypeFilter == key
            val chip = TextView(this).apply {
                text = label
                textSize = 12f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(10), dp(8), dp(10))
                setTextColor(if (selected) Color.WHITE else COLOR_TEXT_DARK.toColorInt())
                background = GradientDrawable().apply {
                    setColor(if (selected) COLOR_MAROON_DARK.toColorInt() else Color.WHITE)
                    cornerRadius = dp(20).toFloat()
                    if (!selected) setStroke(dp(1), "#D1D5DB".toColorInt())
                }
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < chips.lastIndex) marginEnd = dp(6)
                }
                setOnClickListener {
                    requestTypeFilter = key
                    renderRequestsTab()
                }
            }
            filterRow.addView(chip)
        }
        bodyContainer.addView(filterRow)

        var renderedItems = 0

        if (requestTypeFilter == "ALL" || requestTypeFilter == "TEACHER_REQ") {
            teacherReqs.forEach { doc ->
                renderedItems++
                val name = doc.getString("fullName") ?: doc.getString("name") ?: t("Người dùng", "User")
                val email = doc.getString("email").orEmpty()
                val timeAgo = formatRelativeTime(doc.getTimestamp("requestedTeacherAt"))

                val card = whiteCard()
                val topRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                topRow.addView(badgePill(t("ĐĂNG KÝ GIÁO VIÊN", "TEACHER REGISTRATION"), "#FEF3C7", "#B45309"))
                topRow.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
                topRow.addView(TextView(this).apply {
                    text = timeAgo
                    textSize = 11f
                    setTextColor(COLOR_TEXT_MUTED.toColorInt())
                })
                card.addView(topRow)

                val midRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(10), 0, dp(12))
                }
                val tvAvatar = TextView(this).apply {
                    textSize = 15f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(12) }
                }
                AvatarHelper.applyToTextAvatar(tvAvatar, initialsOf(name), doc.getString("avatarBase64"))
                midRow.addView(tvAvatar)

                val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                info.addView(TextView(this).apply {
                    text = name
                    textSize = 16f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(COLOR_TEXT_DARK.toColorInt())
                })
                info.addView(TextView(this).apply {
                    text = email
                    textSize = 13f
                    setTextColor("#374151".toColorInt())
                })
                midRow.addView(info)
                card.addView(midRow)

                val actions = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.END
                }
                actions.addView(pillActionButton(t("Duyệt", "Approve"), "#15803D") { btn ->
                    approveTeacherRequest(doc, name, btn)
                })
                actions.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(8), 1) })
                actions.addView(pillActionButton(t("Từ chối", "Reject"), "#B91C1C") { btn ->
                    rejectTeacherRequest(doc, name, btn)
                })
                card.addView(actions)

                bodyContainer.addView(card)
            }
        }

        if (requestTypeFilter == "ALL" || requestTypeFilter == "QUIZ_REPORT") {
            reportReqs.forEach { doc ->
                renderedItems++
                val reportId = doc.id
                val quizId = doc.getString("quizId").orEmpty()
                val quizTitle = doc.getString("quizTitle") ?: t("Đề kiểm tra", "Quiz")
                val reason = doc.getString("reason") ?: t("Sai đáp án / nội dung", "Wrong answer / content")
                val reporter = doc.getString("reporterName") ?: t("Học sinh", "Student")
                val timeAgo = formatRelativeTime(doc.getTimestamp("createdAt"))

                val card = whiteCard()
                val topRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                topRow.addView(badgePill(t("BÁO CÁO ĐỀ THI", "QUIZ REPORT"), "#FEE2E2", "#B91C1C"))
                topRow.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(0, 1, 1f) })
                topRow.addView(TextView(this).apply {
                    text = timeAgo
                    textSize = 11f
                    setTextColor(COLOR_TEXT_MUTED.toColorInt())
                })
                card.addView(topRow)

                val midRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(10), 0, dp(12))
                }
                val docIcon = TextView(this).apply {
                    text = "📄"
                    textSize = 20f
                    gravity = Gravity.CENTER
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor("#E5E7EB".toColorInt())
                    }
                    layoutParams = LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginEnd = dp(12) }
                }
                midRow.addView(docIcon)

                val info = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                }
                info.addView(TextView(this).apply {
                    text = quizTitle
                    textSize = 15f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(COLOR_TEXT_DARK.toColorInt())
                })
                info.addView(TextView(this).apply {
                    text = t("Lý do: $reason • Người báo cáo: $reporter", "Reason: $reason • Reporter: $reporter")
                    textSize = 12f
                    setTextColor("#374151".toColorInt())
                    setPadding(0, dp(3), 0, 0)
                })
                midRow.addView(info)
                card.addView(midRow)

                val actions = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.END
                }
                val btnViewQuiz = TextView(this).apply {
                    text = t("Xem đề", "View Quiz")
                    textSize = 12f
                    setTypeface(null, Typeface.BOLD)
                    setTextColor(COLOR_TEXT_DARK.toColorInt())
                    isClickable = true
                    isFocusable = true
                    setPadding(dp(14), dp(8), dp(14), dp(8))
                    background = GradientDrawable().apply {
                        setColor(Color.WHITE)
                        cornerRadius = dp(10).toFloat()
                        setStroke(dp(1), "#9CA3AF".toColorInt())
                    }
                    setOnClickListener { showQuizInspectDialog(quizId, quizTitle) }
                }
                actions.addView(btnViewQuiz)
                actions.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(8), 1) })
                actions.addView(pillActionButton(t("Xử lý", "Handle"), "#C2410C") {
                    showHandleReportDialog(reportId, quizId, quizTitle)
                })
                card.addView(actions)

                bodyContainer.addView(card)
            }
        }

        if (renderedItems == 0) {
            val emptyCard = whiteCard()
            emptyCard.addView(TextView(this).apply {
                text = t("Không có yêu cầu nào trong mục này.", "No requests in this category.")
                textSize = 14f
                setTextColor(COLOR_TEXT_MUTED.toColorInt())
                gravity = Gravity.CENTER
            })
            bodyContainer.addView(emptyCard)
        }
    }

    private fun approveTeacherRequest(doc: DocumentSnapshot, name: String, triggerBtn: TextView?) {
        val docId = doc.id
        val uid = doc.getString("uid").orEmpty().ifBlank { docId }
        val email = doc.getString("email").orEmpty()

        triggerBtn?.isEnabled = false
        triggerBtn?.text = t("Đang duyệt...", "Approving...")

        updateUserAcrossMatchingDocs(
            docId = docId,
            uid = uid,
            email = email,
            payload = mapOf(
                "role" to "teacher",
                "requestedTeacher" to false,
                "teacherRequestStatus" to "APPROVED"
            )
        ) {
            resolveAllUserIds(docId, uid, email).forEach { targetUid ->
                sendUserNotification(
                    recipientId = targetUid,
                    recipientEmail = email,
                    title = t("🎉 Yêu cầu làm Giáo viên đã được duyệt!", "🎉 Teacher role request approved!"),
                    message = t(
                        "Admin đã phê duyệt tài khoản Giáo viên cho $name. Hãy đăng nhập lại để vào không gian Giáo viên.",
                        "Admin approved Teacher role for $name. Please sign in again to access the Teacher workspace."
                    ),
                    type = "TEACHER_REQUEST_APPROVED"
                )
            }
            Toast.makeText(this, t("✅ Đã duyệt $name làm Giáo viên!", "✅ Approved $name as Teacher!"), Toast.LENGTH_SHORT).show()
            refreshAllData()
        }
    }

    private fun rejectTeacherRequest(doc: DocumentSnapshot, name: String, triggerBtn: TextView?) {
        val docId = doc.id
        val uid = doc.getString("uid").orEmpty().ifBlank { docId }
        val email = doc.getString("email").orEmpty()

        triggerBtn?.isEnabled = false
        triggerBtn?.text = t("Đang từ chối...", "Rejecting...")

        updateUserAcrossMatchingDocs(
            docId = docId,
            uid = uid,
            email = email,
            payload = mapOf(
                "requestedTeacher" to false,
                "teacherRequestStatus" to "REJECTED"
            )
        ) {
            resolveAllUserIds(docId, uid, email).forEach { targetUid ->
                sendUserNotification(
                    recipientId = targetUid,
                    recipientEmail = email,
                    title = t("❌ Yêu cầu nâng cấp Giáo viên bị từ chối", "❌ Teacher Role Request Rejected"),
                    message = t(
                        "Admin đã từ chối yêu cầu nâng cấp tài khoản Giáo viên của $name. Bạn vẫn tiếp tục sử dụng tài khoản Học sinh bình thường.",
                        "Admin rejected your Teacher role upgrade request for $name. You can continue using your Student account as usual."
                    ),
                    type = "TEACHER_REQUEST_REJECTED"
                )
            }
            Toast.makeText(this, t("Đã từ chối yêu cầu của $name & gửi thông báo cho học sinh", "Rejected request from $name & notified student"), Toast.LENGTH_SHORT).show()
            refreshAllData()
        }
    }

    private fun resolveAllUserIds(docId: String, uid: String, email: String): Set<String> {
        val ids = linkedSetOf<String>()
        if (uid.isNotBlank()) ids.add(uid)
        if (docId.isNotBlank()) ids.add(docId)
        cachedUsers.forEach { d ->
            val dUid = d.getString("uid").orEmpty()
            val dEmail = d.getString("email").orEmpty()
            if ((uid.isNotBlank() && (d.id == uid || dUid == uid)) ||
                (email.isNotBlank() && dEmail.equals(email, ignoreCase = true))
            ) {
                if (d.id.isNotBlank()) ids.add(d.id)
                if (dUid.isNotBlank()) ids.add(dUid)
            }
        }
        return ids
    }

    private fun updateUserAcrossMatchingDocs(
        docId: String,
        uid: String,
        email: String,
        payload: Map<String, Any>,
        onDone: () -> Unit
    ) {
        val matchingIds = linkedSetOf<String>()
        if (docId.isNotBlank()) matchingIds.add(docId)
        if (uid.isNotBlank()) matchingIds.add(uid)

        cachedUsers.forEach { d ->
            val dUid = d.getString("uid").orEmpty()
            val dEmail = d.getString("email").orEmpty()
            if ((uid.isNotBlank() && (d.id == uid || dUid == uid)) ||
                (email.isNotBlank() && dEmail.equals(email, ignoreCase = true))
            ) {
                matchingIds.add(d.id)
            }
        }

        val batch = db.batch()
        matchingIds.forEach { id ->
            batch.set(db.collection("users").document(id), payload, SetOptions.merge())
        }

        batch.commit()
            .addOnSuccessListener { onDone() }
            .addOnFailureListener { e ->
                Toast.makeText(this, "Firestore error: ${e.message}", Toast.LENGTH_LONG).show()
                renderHeaderAndTab()
            }
    }

    private fun isPendingTeacherRequest(doc: DocumentSnapshot): Boolean {
        val role = doc.getString("role")?.trim()?.lowercase(Locale.getDefault()) ?: "student"
        return doc.getBoolean("requestedTeacher") == true && role != "teacher" && role != "admin"
    }

    private fun isUserLocked(doc: DocumentSnapshot): Boolean {
        return doc.getBoolean("isLocked") == true ||
                doc.getBoolean("locked") == true ||
                doc.getString("status").equals("LOCKED", ignoreCase = true)
    }

    private fun showQuizInspectDialog(quizId: String, fallbackTitle: String) {
        if (quizId.isBlank()) {
            Toast.makeText(this, t("Không tìm thấy mã đề thi", "Quiz ID not found"), Toast.LENGTH_SHORT).show()
            return
        }
        db.collection("quizzes").document(quizId).get().addOnSuccessListener { doc ->
            if (!doc.exists()) {
                Toast.makeText(this, t("Đề thi này đã bị xóa khỏi hệ thống.", "This quiz has been deleted."), Toast.LENGTH_SHORT).show()
                return@addOnSuccessListener
            }
            val title = doc.getString("title") ?: fallbackTitle
            val topic = doc.getString("topicName") ?: t("Chưa phân loại", "Uncategorized")
            val status = doc.getString("status") ?: "LIVE"
            val qCount = doc.getLong("questionCount") ?: 0L

            AlertDialog.Builder(this)
                .setTitle(t("📘 Thông tin đề thi", "📘 Quiz Details"))
                .setMessage(
                    t(
                        "• Tên đề: $title\n• Chủ đề: $topic\n• Trạng thái: $status\n• Số câu hỏi: $qCount câu",
                        "• Title: $title\n• Topic: $topic\n• Status: $status\n• Questions: $qCount"
                    )
                )
                .setPositiveButton(t("Đóng", "Close"), null)
                .show()
        }
    }

    private fun showHandleReportDialog(reportId: String, quizId: String, quizTitle: String) {
        val actions = arrayOf(
            t("⏸️ Gỡ/Kết thúc đề thi (chuyển sang COMPLETED)", "⏸️ End/Unpublish quiz (COMPLETED)"),
            t("🗑️ Xóa vĩnh viễn đề thi vi phạm", "🗑️ Permanently delete offending quiz"),
            t("✅ Đánh dấu báo cáo đã xử lý (giữ nguyên đề)", "✅ Mark report resolved (keep quiz)")
        )
        AlertDialog.Builder(this)
            .setTitle(t("Xử lý báo cáo: $quizTitle", "Handle Report: $quizTitle"))
            .setItems(actions) { _, idx ->
                when (idx) {
                    0 -> {
                        if (quizId.isNotBlank()) {
                            db.collection("quizzes").document(quizId).set(mapOf("status" to "COMPLETED"), SetOptions.merge())
                        }
                        db.collection("quiz_reports").document(reportId).set(mapOf("status" to "RESOLVED"), SetOptions.merge())
                            .addOnSuccessListener {
                                Toast.makeText(this, t("Đã gỡ đề thi & đóng báo cáo", "Quiz ended & report closed"), Toast.LENGTH_SHORT).show()
                                refreshAllData()
                            }
                    }
                    1 -> {
                        if (quizId.isNotBlank()) {
                            db.collection("quizzes").document(quizId).delete()
                        }
                        db.collection("quiz_reports").document(reportId).set(mapOf("status" to "RESOLVED"), SetOptions.merge())
                            .addOnSuccessListener {
                                Toast.makeText(this, t("Đã xóa đề thi vi phạm", "Offending quiz deleted"), Toast.LENGTH_SHORT).show()
                                refreshAllData()
                            }
                    }
                    2 -> {
                        db.collection("quiz_reports").document(reportId).set(mapOf("status" to "RESOLVED"), SetOptions.merge())
                            .addOnSuccessListener {
                                Toast.makeText(this, t("Đã đánh dấu xử lý xong", "Marked as resolved"), Toast.LENGTH_SHORT).show()
                                refreshAllData()
                            }
                    }
                }
            }
            .setNegativeButton(t("Hủy", "Cancel"), null)
            .show()
    }

    // =========================================================================
    // TAB 3: CÀI ĐẶT / SETTINGS
    // =========================================================================
    private fun renderSettingsTab() {
        headerDynamicBox.removeAllViews()
        headerDynamicBox.addView(TextView(this).apply {
            text = t("Cài đặt", "Settings")
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
        })
        headerDynamicBox.addView(TextView(this).apply {
            text = t(
                "Quản lý hệ thống và cấu hình ứng dụng.",
                "Manage system and application configuration."
            )
            textSize = 13f
            setTextColor("#FECACA".toColorInt())
        })

        bodyContainer.removeAllViews()

        val user = auth.currentUser
        val adminName = user?.displayName?.takeIf { it.isNotBlank() } ?: "Admin"
        val adminEmail = user?.email ?: LoginActivity.ADMIN_EMAIL

        val profileCard = whiteCard()
        val topProfileRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val avatarCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(16) }
        }
        val tvAvatar = TextView(this).apply {
            textSize = 22f
            setTypeface(null, Typeface.BOLD)
            setTextColor(COLOR_MAROON_DARK.toColorInt())
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(68), dp(68))
            setOnClickListener { pickAdminAvatarLauncher.launch("image/*") }
        }
        AvatarHelper.applyToTextAvatar(tvAvatar, initialsOf(adminName), currentAdminAvatarBase64)
        avatarCol.addView(tvAvatar)

        avatarCol.addView(TextView(this).apply {
            text = t("📷 Đổi ảnh đại diện", "📷 Change Avatar")
            textSize = 11f
            setTextColor("#1D4ED8".toColorInt())
            setPadding(0, dp(6), 0, 0)
            setOnClickListener { pickAdminAvatarLauncher.launch("image/*") }
        })
        topProfileRow.addView(avatarCol)

        val infoCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }
        infoCol.addView(TextView(this).apply {
            text = adminName
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setTextColor(COLOR_TEXT_DARK.toColorInt())
        })
        infoCol.addView(TextView(this).apply {
            text = adminEmail
            textSize = 13f
            setTextColor("#374151".toColorInt())
            setPadding(0, dp(2), 0, dp(8))
        })
        infoCol.addView(TextView(this).apply {
            text = t("• QUẢN TRỊ VIÊN • ADMIN", "• ADMINISTRATOR • ADMIN")
            textSize = 11f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            setPadding(dp(12), dp(5), dp(12), dp(5))
            background = GradientDrawable().apply {
                setColor(COLOR_MAROON_DARK.toColorInt())
                cornerRadius = dp(16).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        })
        topProfileRow.addView(infoCol)
        profileCard.addView(topProfileRow)

        val btnEditName = TextView(this).apply {
            text = t("✏️ Chỉnh sửa tên hiển thị", "✏️ Edit Display Name")
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                setColor(COLOR_MAROON_DARK.toColorInt())
                cornerRadius = dp(10).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
            setOnClickListener { showEditAdminNameDialog(adminName) }
        }
        profileCard.addView(btnEditName)
        bodyContainer.addView(profileCard)

        bodyContainer.addView(sectionTitle(t("Quản trị hệ thống", "System Administration"), topMarginDp = 12))
        bodyContainer.addView(buildSettingsRow("⚙️", t("Cài đặt hệ thống", "System Settings")) {
            openSystemSettingsDialog()
        })
        bodyContainer.addView(buildSettingsRow("🛠️", t("Bảo trì & Cập nhật", "Maintenance & Updates")) {
            openMaintenanceDialog()
        })
        bodyContainer.addView(buildSettingsRow("🔔", t("Thông báo hệ thống", "System Broadcast")) {
            openBroadcastNotificationDialog()
        })

        bodyContainer.addView(sectionTitle(t("Quản lý & Bảo mật", "Account & Security"), topMarginDp = 14))
        bodyContainer.addView(buildSettingsRow("🔒", t("Bảo mật tài khoản", "Account Security")) {
            toggleAdminBiometric()
        })
        bodyContainer.addView(buildSettingsRow("🔑", t("Đổi mật khẩu", "Change Password")) {
            showChangePasswordDialog()
        })

        bodyContainer.addView(sectionTitle(t("Hỗ trợ & Thông tin", "Support & Information"), topMarginDp = 14))
        val currentLangLabel = if (isEnglish()) "English" else "Tiếng Việt"
        bodyContainer.addView(buildSettingsRow("🌐", t("Ngôn ngữ ($currentLangLabel)", "Language ($currentLangLabel)")) {
            showLanguageDialog()
        })
        bodyContainer.addView(buildSettingsRow("❓", t("Câu hỏi thường gặp", "FAQ")) {
            openInfoScreen(InformationActivity.TYPE_FAQ)
        })
        bodyContainer.addView(buildSettingsRow("📄", t("Điều khoản dịch vụ", "Terms of Service")) {
            openInfoScreen(InformationActivity.TYPE_TERMS)
        })
        bodyContainer.addView(buildSettingsRow("🛡️", t("Quyền riêng tư dữ liệu", "Data Privacy")) {
            openInfoScreen(InformationActivity.TYPE_PRIVACY)
        })

        val btnBottomLogout = TextView(this).apply {
            text = t("Đăng xuất", "Sign Out")
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor("#B91C1C".toColorInt())
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                setColor("#FEE2E2".toColorInt())
                cornerRadius = dp(12).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(16)
                bottomMargin = dp(12)
            }
            setOnClickListener { confirmLogout() }
        }
        bodyContainer.addView(btnBottomLogout)
    }

    private fun buildSettingsRow(icon: String, title: String, onClick: () -> Unit): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(12).toFloat()
                setStroke(dp(1), "#E5E7EB".toColorInt())
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
            setOnClickListener { onClick() }

            addView(TextView(this@AdminDashboardActivity).apply {
                text = icon
                textSize = 18f
                setPadding(0, 0, dp(12), 0)
            })
            addView(TextView(this@AdminDashboardActivity).apply {
                text = title
                textSize = 15f
                setTextColor(COLOR_TEXT_DARK.toColorInt())
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(this@AdminDashboardActivity).apply {
                text = "›"
                textSize = 20f
                setTextColor(COLOR_TEXT_MUTED.toColorInt())
            })
        }
    }

    // =========================================================================
    // DIALOGS
    // =========================================================================
    private fun openSystemSettingsDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(8))
        }
        val swMaintenance = Switch(this).apply {
            text = t("🛠️ Bật chế độ bảo trì hệ thống", "🛠️ Enable system maintenance mode")
            isChecked = maintenanceMode
            setPadding(0, dp(6), 0, dp(10))
        }
        val edtMaintenance = EditText(this).apply {
            hint = t("Thông báo bảo trì hiển thị cho người dùng...", "Maintenance notice displayed to users...")
            setText(maintenanceMessage)
            minLines = 2
        }
        val swRegister = Switch(this).apply {
            text = t("📝 Cho phép đăng ký tài khoản mới", "📝 Allow new user registrations")
            isChecked = allowRegistration
            setPadding(0, dp(12), 0, dp(10))
        }
        val edtNotice = EditText(this).apply {
            hint = t("Thông báo chung toàn hệ thống (tùy chọn)...", "Global system banner notice (optional)...")
            setText(systemNotice)
        }

        box.addView(swMaintenance)
        box.addView(edtMaintenance)
        box.addView(swRegister)
        box.addView(edtNotice)

        AlertDialog.Builder(this)
            .setTitle(t("⚙️ Cài đặt hệ thống", "⚙️ System Settings"))
            .setView(ScrollView(this).apply { addView(box) })
            .setPositiveButton(t("Lưu cài đặt", "Save Settings")) { _, _ ->
                val newMaint = swMaintenance.isChecked
                val newMaintMsg = edtMaintenance.text.toString().trim()
                    .ifBlank {
                        t(
                            "Hệ thống đang bảo trì nâng cấp. Vui lòng quay lại sau!",
                            "System is under maintenance. Please check back later!"
                        )
                    }
                val newAllowReg = swRegister.isChecked
                val newNotice = edtNotice.text.toString().trim()

                db.collection("system_config").document("general")
                    .set(
                        mapOf(
                            "maintenanceMode" to newMaint,
                            "maintenanceMessage" to newMaintMsg,
                            "allowRegistration" to newAllowReg,
                            "systemNotice" to newNotice,
                            "updatedAt" to Timestamp.now()
                        ),
                        SetOptions.merge()
                    )
                    .addOnSuccessListener {
                        maintenanceMode = newMaint
                        maintenanceMessage = newMaintMsg
                        allowRegistration = newAllowReg
                        systemNotice = newNotice
                        Toast.makeText(this, t("Đã lưu cài đặt hệ thống!", "System settings saved!"), Toast.LENGTH_SHORT).show()
                        renderHeaderAndTab()
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(this, "Error: ${e.message}", Toast.LENGTH_LONG).show()
                    }
            }
            .setNeutralButton(t("📚 Quản lý chủ đề", "📚 Manage Topics")) { _, _ ->
                openTopicAndSystemConfigDialog()
            }
            .setNegativeButton(t("Hủy", "Cancel"), null)
            .show()
    }

    private fun openQuizManagementDialog() {
        db.collection("quizzes").get().addOnSuccessListener { snap ->
            if (isFinishing || isDestroyed) return@addOnSuccessListener
            val docs = snap.documents
            if (docs.isEmpty()) {
                Toast.makeText(this, t("Hệ thống chưa có đề thi nào.", "No quizzes available in the system."), Toast.LENGTH_SHORT).show()
                return@addOnSuccessListener
            }

            val items = docs.map { d ->
                val title = d.getString("title") ?: t("Đề thi", "Quiz")
                val topic = d.getString("topicName") ?: t("Chưa phân loại", "Uncategorized")
                val status = d.getString("status") ?: "LIVE"
                "[$status] $title — $topic"
            }.toTypedArray()

            AlertDialog.Builder(this)
                .setTitle(t("📚 Quản lý đề thi (${docs.size})", "📚 Manage Quizzes (${docs.size})"))
                .setItems(items) { _, idx ->
                    val chosen = docs[idx]
                    val quizId = chosen.id
                    val title = chosen.getString("title") ?: t("Đề thi", "Quiz")
                    val actions = arrayOf(
                        t("✅ Duyệt mở đề (LIVE)", "✅ Set Live (LIVE)"),
                        t("⏳ Chuyển sang Sắp diễn ra (UPCOMING)", "⏳ Set Upcoming (UPCOMING)"),
                        t("⏸️ Kết thúc / Ẩn đề (COMPLETED)", "⏸️ End / Complete (COMPLETED)"),
                        t("🏷️ Phân loại chủ đề cho đề", "🏷️ Change Quiz Topic"),
                        t("🗑️ Xóa đề thi", "🗑️ Delete Quiz")
                    )
                    AlertDialog.Builder(this)
                        .setTitle(title)
                        .setItems(actions) { _, actIdx ->
                            when (actIdx) {
                                0 -> updateQuizField(quizId, "status", "LIVE")
                                1 -> updateQuizField(quizId, "status", "UPCOMING")
                                2 -> updateQuizField(quizId, "status", "COMPLETED")
                                3 -> {
                                    val edtTopic = EditText(this).apply {
                                        hint = t("Nhập tên chủ đề phân loại...", "Enter topic name...")
                                        setText(chosen.getString("topicName").orEmpty())
                                    }
                                    AlertDialog.Builder(this)
                                        .setTitle(t("Phân loại đề thi", "Categorize Quiz"))
                                        .setView(edtTopic)
                                        .setPositiveButton(t("Lưu", "Save")) { _, _ ->
                                            val newTopic = edtTopic.text.toString().trim()
                                            if (newTopic.isNotBlank()) {
                                                updateQuizField(quizId, "topicName", newTopic)
                                            }
                                        }
                                        .setNegativeButton(t("Hủy", "Cancel"), null)
                                        .show()
                                }
                                4 -> {
                                    db.collection("quizzes").document(quizId).delete()
                                        .addOnSuccessListener {
                                            Toast.makeText(this, t("Đã xóa đề thi", "Quiz deleted"), Toast.LENGTH_SHORT).show()
                                            refreshAllData()
                                        }
                                }
                            }
                        }
                        .setNegativeButton(t("Đóng", "Close"), null)
                        .show()
                }
                .setNegativeButton(t("Đóng", "Close"), null)
                .show()
        }
    }

    private fun updateQuizField(quizId: String, field: String, value: Any) {
        db.collection("quizzes").document(quizId).set(mapOf(field to value), SetOptions.merge())
            .addOnSuccessListener {
                Toast.makeText(this, t("Đã cập nhật đề thi!", "Quiz updated!"), Toast.LENGTH_SHORT).show()
                refreshAllData()
            }
    }

    private fun openTopicAndSystemConfigDialog() {
        db.collection("topics").get().addOnSuccessListener { snap ->
            val topics = snap.documents
            val names = topics.map { it.getString("name") ?: it.id }.toTypedArray()

            AlertDialog.Builder(this)
                .setTitle(t("⚙️ Danh mục chủ đề hệ thống (${topics.size})", "⚙️ System Topics (${topics.size})"))
                .setItems(names) { _, idx ->
                    val doc = topics[idx]
                    val edt = EditText(this).apply { setText(doc.getString("name").orEmpty()) }
                    AlertDialog.Builder(this)
                        .setTitle(t("Sửa hoặc Xóa chủ đề", "Edit or Delete Topic"))
                        .setView(edt)
                        .setPositiveButton(t("Lưu", "Save")) { _, _ ->
                            val newName = edt.text.toString().trim()
                            if (newName.isNotBlank()) {
                                db.collection("topics").document(doc.id).update("name", newName)
                                    .addOnSuccessListener { openTopicAndSystemConfigDialog() }
                            }
                        }
                        .setNeutralButton(t("Xóa", "Delete")) { _, _ ->
                            db.collection("topics").document(doc.id).delete()
                                .addOnSuccessListener { openTopicAndSystemConfigDialog() }
                        }
                        .setNegativeButton(t("Hủy", "Cancel"), null)
                        .show()
                }
                .setPositiveButton(t("+ Thêm chủ đề", "+ Add Topic")) { _, _ ->
                    val edt = EditText(this).apply { hint = t("Tên chủ đề mới...", "New topic name...") }
                    AlertDialog.Builder(this)
                        .setTitle(t("Thêm chủ đề", "Add Topic"))
                        .setView(edt)
                        .setPositiveButton(t("Thêm", "Add")) { _, _ ->
                            val name = edt.text.toString().trim()
                            if (name.isNotBlank()) {
                                val ref = db.collection("topics").document()
                                ref.set(mapOf("id" to ref.id, "name" to name))
                                    .addOnSuccessListener { openTopicAndSystemConfigDialog() }
                            }
                        }
                        .setNegativeButton(t("Hủy", "Cancel"), null)
                        .show()
                }
                .setNegativeButton(t("Đóng", "Close"), null)
                .show()
        }
    }

    private fun openMaintenanceDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(8))
        }
        val chkMaintenance = CheckBox(this).apply {
            text = t(
                "Bật chế độ bảo trì hệ thống (tạm chặn Học sinh & Giáo viên)",
                "Enable maintenance mode (temporarily block Students & Teachers)"
            )
            isChecked = maintenanceMode
        }
        val edtMsg = EditText(this).apply {
            hint = t("Thông báo hiển thị khi bảo trì...", "Message shown during maintenance...")
            setText(maintenanceMessage)
            minLines = 2
        }
        box.addView(chkMaintenance)
        box.addView(edtMsg)

        AlertDialog.Builder(this)
            .setTitle(t("🛠️ Bảo trì & Cập nhật", "🛠️ Maintenance & Updates"))
            .setView(box)
            .setPositiveButton(t("Lưu cấu hình", "Save")) { _, _ ->
                val enabled = chkMaintenance.isChecked
                val msg = edtMsg.text.toString().trim()
                    .ifBlank {
                        t(
                            "Hệ thống đang bảo trì nâng cấp. Vui lòng quay lại sau!",
                            "System is under maintenance. Please check back later!"
                        )
                    }
                db.collection("system_config").document("general")
                    .set(
                        mapOf(
                            "maintenanceMode" to enabled,
                            "maintenanceMessage" to msg,
                            "updatedAt" to Timestamp.now()
                        ),
                        SetOptions.merge()
                    )
                    .addOnSuccessListener {
                        maintenanceMode = enabled
                        maintenanceMessage = msg
                        Toast.makeText(
                            this,
                            if (enabled) t("Đã BẬT chế độ bảo trì!", "Maintenance mode ENABLED!")
                            else t("Đã TẮT chế độ bảo trì!", "Maintenance mode DISABLED!"),
                            Toast.LENGTH_SHORT
                        ).show()
                        renderHeaderAndTab()
                    }
            }
            .setNegativeButton(t("Hủy", "Cancel"), null)
            .show()
    }

    private fun openBroadcastNotificationDialog() {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(8))
        }
        val edtTitle = EditText(this).apply {
            hint = t("Tiêu đề thông báo toàn hệ thống...", "System-wide announcement title...")
        }
        val edtBody = EditText(this).apply {
            hint = t("Nội dung gửi đến tất cả Giáo viên & Học sinh...", "Message to all Teachers & Students...")
            minLines = 3
        }
        box.addView(edtTitle)
        box.addView(edtBody)

        AlertDialog.Builder(this)
            .setTitle(t("🔔 Gửi thông báo hệ thống", "🔔 System Broadcast"))
            .setView(box)
            .setPositiveButton(t("Phát thông báo", "Send Broadcast")) { _, _ ->
                val title = edtTitle.text.toString().trim()
                val body = edtBody.text.toString().trim()
                if (title.isBlank() || body.isBlank()) {
                    Toast.makeText(this, t("Vui lòng nhập đầy đủ tiêu đề và nội dung", "Please enter both title and message"), Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                db.collection("system_config").document("general")
                    .set(
                        mapOf(
                            "announcementTitle" to title,
                            "announcementMessage" to body,
                            "announcementAt" to Timestamp.now()
                        ),
                        SetOptions.merge()
                    )

                cachedUsers.forEach { u ->
                    val role = u.getString("role")?.trim()?.lowercase(Locale.getDefault())
                    if (role != "admin") {
                        val uUid = u.getString("uid").orEmpty().ifBlank { u.id }
                        val uEmail = u.getString("email").orEmpty()
                        sendUserNotification(uUid, uEmail, "📢 $title", body, "SYSTEM_ADMIN")
                    }
                }
                Toast.makeText(this, t("Đã gửi thông báo tới toàn bộ người dùng!", "Broadcast sent to all users!"), Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(t("Hủy", "Cancel"), null)
            .show()
    }

    private fun showEditAdminNameDialog(currentName: String) {
        val user = auth.currentUser ?: return
        val edt = EditText(this).apply {
            setText(currentName)
            setSelection(text.length)
        }
        AlertDialog.Builder(this)
            .setTitle(t("Chỉnh sửa tên hiển thị Admin", "Edit Admin Display Name"))
            .setView(edt)
            .setPositiveButton(t("Lưu", "Save")) { _, _ ->
                val newName = edt.text.toString().trim()
                if (newName.length < 2) return@setPositiveButton
                val updates = UserProfileChangeRequest.Builder().setDisplayName(newName).build()
                user.updateProfile(updates).addOnSuccessListener {
                    db.collection("users").document(user.uid)
                        .set(mapOf("fullName" to newName, "name" to newName), SetOptions.merge())
                    Toast.makeText(this, t("Đã cập nhật tên hiển thị!", "Display name updated!"), Toast.LENGTH_SHORT).show()
                    renderSettingsTab()
                }
            }
            .setNegativeButton(t("Hủy", "Cancel"), null)
            .show()
    }

    private fun toggleAdminBiometric() {
        val uid = auth.currentUser?.uid ?: return
        val prefs = getSharedPreferences("biometric_prefs", MODE_PRIVATE)
        val key = "biometric_enabled_$uid"
        val current = prefs.getBoolean(key, false)

        val bm = BiometricManager.from(this)
        val authTypes = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK
        if (bm.canAuthenticate(authTypes) != BiometricManager.BIOMETRIC_SUCCESS) {
            Toast.makeText(
                this,
                t("Thiết bị chưa hỗ trợ hoặc chưa cài đặt vân tay/khuôn mặt.", "Biometric authentication is not available or not enrolled."),
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val next = !current
                    prefs.edit { putBoolean(key, next) }
                    Toast.makeText(
                        this@AdminDashboardActivity,
                        if (next) t("Đã bật đăng nhập sinh trắc học cho Admin", "Biometric login enabled for Admin")
                        else t("Đã tắt đăng nhập sinh trắc học", "Biometric login disabled"),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(t("Xác thực bảo mật Admin", "Admin Security Verification"))
                .setSubtitle(t("Chạm cảm biến để bật/tắt bảo mật sinh trắc học", "Touch sensor to toggle biometric security"))
                .setNegativeButtonText(t("Hủy", "Cancel"))
                .build()
        )
    }

    private fun showChangePasswordDialog() {
        val user = auth.currentUser ?: return
        val email = user.email ?: return

        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(12), dp(20), dp(4))
        }
        val edtOld = EditText(this).apply {
            hint = t("Mật khẩu hiện tại", "Current password")
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val edtNew = EditText(this).apply {
            hint = t("Mật khẩu mới (tối thiểu 6 ký tự)", "New password (min 6 characters)")
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val edtConfirmNew = EditText(this).apply {
            hint = t("Nhập lại mật khẩu mới", "Confirm new password")
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        box.addView(edtOld)
        box.addView(edtNew)
        box.addView(edtConfirmNew)

        AlertDialog.Builder(this)
            .setTitle(t("🔑 Đổi mật khẩu Admin", "🔑 Change Admin Password"))
            .setView(box)
            .setPositiveButton(t("Cập nhật", "Update")) { _, _ ->
                val oldP = edtOld.text.toString()
                val newP = edtNew.text.toString()
                val confirmP = edtConfirmNew.text.toString()

                when {
                    oldP.isBlank() -> {
                        Toast.makeText(this, t("Vui lòng nhập mật khẩu hiện tại!", "Please enter current password!"), Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }
                    newP.length < 6 -> {
                        Toast.makeText(this, t("Mật khẩu mới phải có ít nhất 6 ký tự!", "New password must be at least 6 characters!"), Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }
                    newP == oldP -> {
                        Toast.makeText(this, t("Mật khẩu mới không được trùng mật khẩu cũ!", "New password must differ from current password!"), Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }
                    newP != confirmP -> {
                        Toast.makeText(this, t("Mật khẩu mới nhập lại không khớp!", "Passwords do not match!"), Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }
                }

                user.reauthenticate(EmailAuthProvider.getCredential(email, oldP))
                    .addOnSuccessListener {
                        user.updatePassword(newP).addOnSuccessListener {
                            Toast.makeText(this, t("✅ Đổi mật khẩu Admin thành công!", "✅ Admin password updated!"), Toast.LENGTH_SHORT).show()
                        }
                    }
                    .addOnFailureListener { e ->
                        val msg = if (e is FirebaseAuthRecentLoginRequiredException) {
                            t("Vui lòng đăng nhập lại để đổi mật khẩu", "Please sign in again to change password")
                        } else {
                            t("❌ Mật khẩu hiện tại không chính xác", "❌ Current password is incorrect")
                        }
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
                    }
            }
            .setNegativeButton(t("Hủy", "Cancel"), null)
            .show()
    }

    private fun openInfoScreen(type: String) {
        startActivity(
            Intent(this, InformationActivity::class.java).apply {
                putExtra(InformationActivity.EXTRA_TYPE, type)
            }
        )
    }

    private fun sendUserNotification(
        recipientId: String,
        recipientEmail: String,
        title: String,
        message: String,
        type: String = "SYSTEM_ADMIN"
    ) {
        if (recipientId.isBlank() && recipientEmail.isBlank()) return
        val ref = db.collection("notifications").document()
        ref.set(
            mapOf(
                "id" to ref.id,
                "recipientId" to recipientId,
                "recipientEmail" to recipientEmail,
                "senderName" to "Admin",
                "title" to title,
                "message" to message,
                "type" to type,
                "isRead" to false,
                "createdAt" to Timestamp.now()
            )
        )
    }

    // =========================================================================
    // HELPERS UI
    // =========================================================================
    private fun sectionTitle(text: String, topMarginDp: Int = 0): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(COLOR_TEXT_DARK.toColorInt())
            setPadding(0, dp(topMarginDp), 0, dp(10))
        }
    }

    private fun whiteCard(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                setColor(Color.WHITE)
                cornerRadius = dp(16).toFloat()
                setStroke(dp(1), "#E5E7EB".toColorInt())
            }
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
    }

    private fun badgePill(label: String, bgHex: String, textHex: String): TextView {
        return TextView(this).apply {
            text = label
            textSize = 10f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textHex.toColorInt())
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = GradientDrawable().apply {
                setColor(bgHex.toColorInt())
                cornerRadius = dp(8).toFloat()
            }
        }
    }

    private fun pillActionButton(label: String, bgHex: String, onClick: (TextView) -> Unit): TextView {
        return TextView(this).apply {
            text = label
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            isClickable = true
            isFocusable = true
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = GradientDrawable().apply {
                setColor(bgHex.toColorInt())
                cornerRadius = dp(10).toFloat()
            }
            setOnClickListener { onClick(this) }
        }
    }

    private fun initialsOf(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "AD"
            parts.size == 1 -> parts[0].take(2).uppercase(Locale.getDefault())
            else -> "${parts.first().first()}${parts.last().first()}".uppercase(Locale.getDefault())
        }
    }

    private fun formatRelativeTime(ts: Timestamp?): String {
        if (ts == null) return t("Vừa xong", "Just now")
        val diffSec = ((System.currentTimeMillis() - ts.toDate().time) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 60 -> t("Vừa xong", "Just now")
            diffSec < 3600 -> t("${diffSec / 60} phút trước", "${diffSec / 60}m ago")
            diffSec < 86400 -> t("${diffSec / 3600} giờ trước", "${diffSec / 3600}h ago")
            else -> t("${diffSec / 86400} ngày trước", "${diffSec / 86400}d ago")
        }
    }

    private fun confirmLogout() {
        AlertDialog.Builder(this)
            .setTitle(t("Đăng xuất", "Sign Out"))
            .setMessage(t("Bạn có chắc chắn muốn đăng xuất khỏi tài khoản Quản trị viên?", "Are you sure you want to sign out of the Admin account?"))
            .setPositiveButton(t("Đăng xuất", "Sign Out")) { _, _ ->
                PresenceHelper.markOfflineNow(auth.currentUser?.uid) {
                    auth.signOut()
                    goToLogin()
                }
            }
            .setNegativeButton(t("Hủy", "Cancel"), null)
            .show()
    }

    private fun goToLogin() {
        startActivity(Intent(this, LoginActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        })
        finish()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}