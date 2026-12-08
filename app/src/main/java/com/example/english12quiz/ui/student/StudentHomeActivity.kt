package com.example.english12quiz.ui.student

import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.graphics.toColorInt
import androidx.core.net.toUri
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.english12quiz.R
import com.example.english12quiz.data.model.Quiz
import com.example.english12quiz.data.repository.ApiQuizRepository
import com.example.english12quiz.data.repository.AuthRepository
import com.example.english12quiz.data.repository.ChallengeRepository
import com.example.english12quiz.data.repository.QuizResult
import com.example.english12quiz.data.repository.ResultRepository
import com.example.english12quiz.ui.auth.LoginActivity
import com.example.english12quiz.ui.profile.AvatarHelper
import com.example.english12quiz.ui.profile.InformationActivity
import com.example.english12quiz.utils.CommentAndNotificationHelper
import com.example.english12quiz.utils.LanguageManager
import com.example.english12quiz.utils.PresenceHelper
import com.google.firebase.Timestamp
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import java.text.SimpleDateFormat
import java.util.Locale

class StudentHomeActivity : AppCompatActivity() {

    companion object {
        private const val TOPIC_ALL_KEY = "__ALL__"
    }

    private val auth = FirebaseAuth.getInstance()
    private val firestore = FirebaseFirestore.getInstance()
    private val resultRepository = ResultRepository()
    private val challengeRepository = ChallengeRepository()

    private lateinit var viewModel: StudentHomeViewModel
    private lateinit var homeQuizAdapter: QuizAdapter
    private lateinit var tabQuizAdapter: QuizAdapter

    private lateinit var sectionHome: View
    private lateinit var sectionQuizzes: View
    private lateinit var sectionResults: View
    private lateinit var sectionProfile: View

    private lateinit var navHome: TextView
    private lateinit var navQuizzes: TextView
    private lateinit var navResults: TextView
    private lateinit var navProfile: TextView

    private val studentTabContainers = mutableListOf<LinearLayout>()
    private val studentTabTopBars = mutableListOf<View>()
    private val studentTabIcons = mutableListOf<TextView>()
    private val studentTabLabels = mutableListOf<TextView>()

    private lateinit var tvResultsSummary: TextView
    private lateinit var tvResultsEmpty: TextView
    private lateinit var progressResults: ProgressBar
    private lateinit var containerResultsList: LinearLayout

    private lateinit var btnFilterAll: TextView
    private lateinit var btnFilterPassed: TextView
    private lateinit var btnFilterFailed: TextView

    private lateinit var tvProfileName: TextView
    private lateinit var tvProfileEmail: TextView
    private lateinit var tvProfileAvatar: TextView
    private lateinit var tvStatAvg: TextView
    private lateinit var tvStatAttempts: TextView
    private lateinit var tvStatPassed: TextView

    private var topicSpinner: Spinner? = null
    private var loadedTopics: List<String> = emptyList()
    private var cachedHistory: List<QuizResult> = emptyList()
    private var selectedHistoryTopic: String = TOPIC_ALL_KEY
    private var selectedHistoryStatus: String = "ALL"
    private var currentAvatarBase64: String? = null
    private var notifListener: ListenerRegistration? = null

    private val pickAvatarLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) {
                handleSelectedAvatar(uri)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_student_home)

        if (auth.currentUser == null) {
            goToLogin()
            return
        }

        bindViews()
        setupHeaderAndLogout()
        setupRecyclerViews()
        setupHistoryFilterButtons()
        setupSearchFilterAndLeaderboardUi()
        setupProfileActions()
        setupBottomNav()
        observeQuizzes()

        selectTab(0)
        loadStudentIdentity()
        loadStudentHistory()
    }

    override fun onDestroy() {
        notifListener?.remove()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (auth.currentUser != null && ::viewModel.isInitialized) {
            viewModel.loadQuizzes()
            loadStudentHistory()
        }
    }

    override fun onResume() {
        super.onResume()
        if (auth.currentUser == null) return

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
                if (::viewModel.isInitialized) {
                    viewModel.setFavoriteIds(getFavoriteQuizIds())
                    viewModel.loadQuizzes()
                    loadStudentHistory()
                }
            }
            .addOnFailureListener {
                if (::viewModel.isInitialized) {
                    viewModel.setFavoriteIds(getFavoriteQuizIds())
                    viewModel.loadQuizzes()
                    loadStudentHistory()
                }
            }
    }

    override fun onPause() {
        PresenceHelper.stopTracking()
        super.onPause()
    }

    private fun bindViews() {
        sectionHome = findViewById(R.id.sectionHome)
        sectionQuizzes = findViewById(R.id.sectionQuizzes)
        sectionResults = findViewById(R.id.sectionResults)
        sectionProfile = findViewById(R.id.sectionProfile)

        navHome = findViewById(R.id.navHome)
        navQuizzes = findViewById(R.id.navQuizzes)
        navResults = findViewById(R.id.navResults)
        navProfile = findViewById(R.id.navProfile)

        tvResultsSummary = findViewById(R.id.tvResultsSummary)
        tvResultsEmpty = findViewById(R.id.tvResultsEmpty)
        progressResults = findViewById(R.id.progressResults)
        containerResultsList = findViewById(R.id.containerResultsList)

        btnFilterAll = findViewById(R.id.btnFilterAll)
        btnFilterPassed = findViewById(R.id.btnFilterPassed)
        btnFilterFailed = findViewById(R.id.btnFilterFailed)

        tvProfileName = findViewById(R.id.tvProfileName)
        tvProfileEmail = findViewById(R.id.tvProfileEmail)
        tvProfileAvatar = findViewById(R.id.tvProfileAvatar)
        tvStatAvg = findViewById(R.id.tvStatAvg)
        tvStatAttempts = findViewById(R.id.tvStatAttempts)
        tvStatPassed = findViewById(R.id.tvStatPassed)
    }

    private fun handleSelectedAvatar(uri: Uri) {
        val uid = auth.currentUser?.uid ?: return
        val base64 = AvatarHelper.uriToBase64(this, uri)
        if (base64.isNullOrBlank()) {
            Toast.makeText(this, getString(R.string.sh_avatar_read_error), Toast.LENGTH_SHORT).show()
            return
        }
        AvatarHelper.saveAvatar(this, uid, base64) {
            currentAvatarBase64 = base64
            AvatarHelper.applyToTextAvatar(
                tvProfileAvatar,
                initialsOf(tvProfileName.text.toString()),
                currentAvatarBase64
            )
            Toast.makeText(this, getString(R.string.sh_avatar_updated), Toast.LENGTH_SHORT).show()
        }
    }

    private fun showAvatarOptionsDialog() {
        val options = if (!currentAvatarBase64.isNullOrBlank()) {
            arrayOf(
                getString(R.string.sh_avatar_pick_gallery),
                getString(R.string.sh_avatar_remove)
            )
        } else {
            arrayOf(getString(R.string.sh_avatar_pick_gallery))
        }
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.sh_avatar_dialog_title))
            .setItems(options) { _, which ->
                when (which) {
                    0 -> pickAvatarLauncher.launch("image/*")
                    1 -> {
                        val uid = auth.currentUser?.uid ?: return@setItems
                        AvatarHelper.clearAvatar(this, uid) {
                            currentAvatarBase64 = null
                            AvatarHelper.applyToTextAvatar(
                                tvProfileAvatar,
                                initialsOf(tvProfileName.text.toString()),
                                null
                            )
                            Toast.makeText(this, getString(R.string.sh_avatar_removed), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            .setNegativeButton(getString(R.string.action_cancel), null)
            .show()
    }

    private fun setupHistoryFilterButtons() {
        btnFilterAll.setOnClickListener { selectHistoryStatus("ALL") }
        btnFilterPassed.setOnClickListener { selectHistoryStatus("PASSED") }
        btnFilterFailed.setOnClickListener { selectHistoryStatus("FAILED") }
        updateHistoryStatusChips()
    }

    private fun selectHistoryStatus(status: String) {
        selectedHistoryStatus = status
        updateHistoryStatusChips()
        renderHistoryList(cachedHistory)
    }

    private fun updateHistoryStatusChips() {
        val pairs = listOf(
            btnFilterAll to (selectedHistoryStatus == "ALL"),
            btnFilterPassed to (selectedHistoryStatus == "PASSED"),
            btnFilterFailed to (selectedHistoryStatus == "FAILED")
        )
        pairs.forEach { (chip, selected) ->
            if (selected) {
                chip.setBackgroundResource(R.drawable.bg_chip_selected)
                chip.setTextColor(Color.WHITE)
            } else {
                chip.setBackgroundResource(R.drawable.bg_chip_unselected)
                chip.setTextColor("#1E3558".toColorInt())
            }
        }
    }

    private fun setupHeaderAndLogout() {
        val user = auth.currentUser
        val fallbackName = user?.displayName
            ?: user?.email?.substringBefore("@")
            ?: getString(R.string.student_default_name)

        findViewById<TextView>(R.id.tvStudentGreeting).text =
            getString(R.string.student_home_greeting, fallbackName)
        val btnLogout = findViewById<Button>(R.id.btnStudentLogout)
        btnLogout.setOnClickListener {
            confirmLogout()
        }
        notifListener?.remove()
        notifListener = CommentAndNotificationHelper.attachBellNextToLogout(this, btnLogout)
    }

    private fun setupRecyclerViews() {
        val favorites = getFavoriteQuizIds()
        homeQuizAdapter = QuizAdapter(
            favoriteIds = favorites,
            onToggleFavorite = { toggleFavoriteQuiz(it) },
            onClick = { quiz -> openPreExam(quiz.id) }
        )
        tabQuizAdapter = QuizAdapter(
            favoriteIds = favorites,
            onToggleFavorite = { toggleFavoriteQuiz(it) },
            onClick = { quiz -> openPreExam(quiz.id) }
        )

        findViewById<RecyclerView>(R.id.rvStudentQuizzes).apply {
            layoutManager = LinearLayoutManager(this@StudentHomeActivity)
            adapter = homeQuizAdapter
            isNestedScrollingEnabled = false
        }

        findViewById<RecyclerView>(R.id.rvAllQuizzesTab).apply {
            layoutManager = LinearLayoutManager(this@StudentHomeActivity)
            adapter = tabQuizAdapter
            isNestedScrollingEnabled = false
        }
    }

    private fun setupSearchFilterAndLeaderboardUi() {
        val rvAll = findViewById<RecyclerView>(R.id.rvAllQuizzesTab)
        val container = rvAll.parent as? LinearLayout ?: return
        val insertIndex = container.indexOfChild(rvAll)

        val filterBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 8, 0, 16)
        }

        val edtSearch = EditText(this).apply {
            hint = getString(R.string.sh_search_quizzes_hint)
            textSize = 14f
            setSingleLine(true)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    viewModel.updateFilters(query = s?.toString().orEmpty())
                }
            })
        }
        filterBox.addView(edtSearch)

        val rowSpinners = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }

        val spTopic = Spinner(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    val topic = if (pos == 0) "Tất cả" else loadedTopics.getOrElse(pos) { "Tất cả" }
                    viewModel.updateFilters(topic = topic)
                }
                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
        }
        topicSpinner = spTopic

        val rawDifficulties = listOf("Tất cả", Quiz.DIFFICULTY_EASY, Quiz.DIFFICULTY_MEDIUM, Quiz.DIFFICULTY_HARD)
        val displayDifficulties = listOf(
            getString(R.string.sh_all_topics),
            Quiz.DIFFICULTY_EASY,
            Quiz.DIFFICULTY_MEDIUM,
            Quiz.DIFFICULTY_HARD
        )
        val spDiff = Spinner(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            adapter = ArrayAdapter(this@StudentHomeActivity, android.R.layout.simple_spinner_dropdown_item, displayDifficulties)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    viewModel.updateFilters(difficulty = rawDifficulties[pos])
                }
                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
        }
        rowSpinners.addView(spTopic)
        rowSpinners.addView(spDiff)
        filterBox.addView(rowSpinners)

        val rowButtons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 8, 0, 0)
        }

        var favOnly = false
        val btnFavFilter = Button(this).apply {
            text = getString(R.string.sh_fav_filter)
            textSize = 12f
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, 8, 0)
            }
            setOnClickListener {
                favOnly = !favOnly
                text = if (favOnly) getString(R.string.sh_fav_filtering) else getString(R.string.sh_fav_filter)
                viewModel.updateFilters(onlyFavorites = favOnly)
            }
        }

        val btnLeaderboard = Button(this).apply {
            text = getString(R.string.sh_leaderboard_btn)
            textSize = 12f
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { showLeaderboardDialog() }
        }

        rowButtons.addView(btnFavFilter)
        rowButtons.addView(btnLeaderboard)
        filterBox.addView(rowButtons)

        container.addView(filterBox, insertIndex)

        val rvHome = findViewById<RecyclerView>(R.id.rvStudentQuizzes)
        (rvHome.parent as? LinearLayout)?.let { homeContainer ->
            val homeIdx = homeContainer.indexOfChild(rvHome)
            val quickBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 0, 0, 12)
            }
            val quickRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            val btnHomeRank = Button(this).apply {
                text = getString(R.string.sh_leaderboard_btn)
                textSize = 12f
                isAllCaps = false
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(0, 0, 8, 0)
                }
                setOnClickListener { showLeaderboardDialog() }
            }
            val btnHomeHistory = Button(this).apply {
                text = getString(R.string.sh_history_btn)
                textSize = 12f
                isAllCaps = false
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { selectTab(2) }
            }
            quickRow.addView(btnHomeRank)
            quickRow.addView(btnHomeHistory)

            val btnChallengeArena = Button(this).apply {
                text = getString(R.string.sh_pvp_btn)
                textSize = 13f
                isAllCaps = false
                setTextColor(Color.WHITE)
                setBackgroundColor("#2455E8".toColorInt())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 8, 0, 0) }
                setOnClickListener { showChallengeArenaDialog() }
            }

            quickBox.addView(quickRow)
            quickBox.addView(btnChallengeArena)
            homeContainer.addView(quickBox, homeIdx)
        }
    }

    private fun showChallengeArenaDialog() {
        val liveQuizzes = viewModel.state.value?.allQuizzes.orEmpty()
        val myUid = auth.currentUser?.uid.orEmpty()
        var arenaDialog: AlertDialog? = null

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 20, 32, 16)
        }

        val btnRandomMatch = Button(this).apply {
            text = getString(R.string.sh_pvp_random_btn)
            textSize = 14f
            setTextColor(Color.WHITE)
            setBackgroundColor("#2455E8".toColorInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 0, 0, 12) }
            setOnClickListener {
                if (liveQuizzes.isEmpty()) {
                    Toast.makeText(this@StudentHomeActivity, getString(R.string.sh_pvp_no_live_quiz), Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                showRandomMatchOptionsDialog(liveQuizzes) {
                    arenaDialog?.dismiss()
                }
            }
        }
        root.addView(btnRandomMatch)

        val joinRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 4, 0, 10)
        }
        val edtCode = EditText(this).apply {
            hint = getString(R.string.sh_pvp_code_hint)
            inputType = InputType.TYPE_CLASS_NUMBER
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(0, 0, 8, 0)
            }
        }
        val btnJoinCode = Button(this).apply {
            text = getString(R.string.sh_pvp_join_btn)
            textSize = 12f
            isAllCaps = false
            setOnClickListener {
                val code = edtCode.text.toString().trim()
                challengeRepository.joinRoomByCode(code) { res ->
                    res.onSuccess { room ->
                        arenaDialog?.dismiss()
                        startActivity(
                            Intent(this@StudentHomeActivity, LiveChallengeActivity::class.java)
                                .putExtra(LiveChallengeActivity.EXTRA_CHALLENGE_ID, room.id)
                        )
                    }.onFailure { err ->
                        Toast.makeText(this@StudentHomeActivity, err.message, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
        joinRow.addView(edtCode)
        joinRow.addView(btnJoinCode)
        root.addView(joinRow)

        val btnCreateChallenge = Button(this).apply {
            text = getString(R.string.sh_pvp_create_private_btn)
            textSize = 13f
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundColor("#0C796F".toColorInt())
            setOnClickListener {
                if (liveQuizzes.isEmpty()) {
                    Toast.makeText(this@StudentHomeActivity, getString(R.string.sh_pvp_no_live_quiz), Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                showCreateChallengeDialog(liveQuizzes) {
                    arenaDialog?.dismiss()
                }
            }
        }
        root.addView(btnCreateChallenge)

        val listContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 16, 0, 8)
        }
        listContainer.addView(TextView(this).apply {
            text = getString(R.string.sh_pvp_loading_rooms)
            textSize = 13f
        })

        fun reloadArena() {
            challengeRepository.loadOnlineRooms { res ->
                if (isFinishing || isDestroyed) return@loadOnlineRooms
                listContainer.removeAllViews()
                res.onSuccess { list ->
                    if (list.isEmpty()) {
                        listContainer.addView(TextView(this).apply {
                            text = getString(R.string.sh_pvp_empty_rooms)
                            textSize = 13f
                            setTextColor("#66758A".toColorInt())
                        })
                        return@onSuccess
                    }

                    list.take(12).forEach { room ->
                        val card = LinearLayout(this).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(20, 16, 20, 16)
                            setBackgroundColor("#F4F7FF".toColorInt())
                            layoutParams = LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ).apply { setMargins(0, 0, 0, 12) }
                        }

                        val modeTag = if (room.isRandomMatch) {
                            getString(R.string.sh_pvp_random_tag)
                        } else {
                            getString(R.string.sh_pvp_room_tag, room.roomCode)
                        }
                        val headerText = "$modeTag • ${room.quizTitle}"
                        card.addView(TextView(this).apply {
                            text = headerText
                            textSize = 14f
                            setTextColor("#1E3558".toColorInt())
                        })

                        if (room.status == "WAITING" && room.opponentId.isBlank()) {
                            card.addView(TextView(this).apply {
                                text = getString(R.string.sh_pvp_waiting_player, room.challengerName)
                                textSize = 12f
                                setTextColor("#0C796F".toColorInt())
                                setPadding(0, 6, 0, 8)
                            })

                            val btnEnterRoom = Button(this).apply {
                                text = if (room.challengerId == myUid) {
                                    getString(R.string.sh_pvp_back_queue)
                                } else {
                                    getString(R.string.sh_pvp_match_now)
                                }
                                textSize = 12f
                                isAllCaps = false
                                setOnClickListener {
                                    challengeRepository.joinRoomById(room.id) { joinRes ->
                                        joinRes.onSuccess { joined ->
                                            arenaDialog?.dismiss()
                                            startActivity(
                                                Intent(this@StudentHomeActivity, LiveChallengeActivity::class.java)
                                                    .putExtra(LiveChallengeActivity.EXTRA_CHALLENGE_ID, joined.id)
                                            )
                                        }.onFailure { err ->
                                            Toast.makeText(this@StudentHomeActivity, err.message, Toast.LENGTH_SHORT).show()
                                            reloadArena()
                                        }
                                    }
                                }
                            }
                            card.addView(btnEnterRoom)
                        } else {
                            val oppName = room.opponentName.ifBlank { getString(R.string.sh_pvp_opponent_fallback) }
                            val statusText = if (room.status == "FINISHED") {
                                val winner = when {
                                    room.challengerScore > room.opponentScore -> getString(R.string.sh_pvp_winner, room.challengerName)
                                    room.opponentScore > room.challengerScore -> getString(R.string.sh_pvp_winner, oppName)
                                    room.challengerDuration < room.opponentDuration -> getString(R.string.sh_pvp_winner, room.challengerName)
                                    room.opponentDuration < room.challengerDuration -> getString(R.string.sh_pvp_winner, oppName)
                                    else -> getString(R.string.sh_pvp_draw)
                                }
                                val scoreLine = "${room.challengerName}: ${room.challengerScore} (${room.challengerDuration}s) vs " +
                                        "$oppName: ${room.opponentScore} (${room.opponentDuration}s)"
                                "$scoreLine\n${getString(R.string.sh_pvp_result_label, winner)}"
                            } else {
                                "${room.challengerName} vs $oppName • ${getString(R.string.sh_pvp_playing_label)}"
                            }
                            card.addView(TextView(this).apply {
                                text = statusText
                                textSize = 12f
                                setPadding(0, 6, 0, 4)
                            })
                        }
                        listContainer.addView(card)
                    }
                }.onFailure { err ->
                    listContainer.addView(TextView(this).apply {
                        text = getString(R.string.sh_pvp_load_error, err.message ?: "")
                    })
                }
            }
        }

        root.addView(ScrollView(this).apply { addView(listContainer) })
        reloadArena()

        arenaDialog = AlertDialog.Builder(this)
            .setTitle(getString(R.string.sh_pvp_dialog_title))
            .setView(root)
            .setNeutralButton(getString(R.string.sh_btn_refresh), null)
            .setNegativeButton(getString(R.string.sh_btn_close), null)
            .create()
            .apply {
                setOnShowListener {
                    getButton(AlertDialog.BUTTON_NEUTRAL)?.setOnClickListener { reloadArena() }
                }
                show()
            }
    }

    private fun showRandomMatchOptionsDialog(liveQuizzes: List<Quiz>, onMatchedOrQueued: () -> Unit) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 20, 36, 12)
        }

        val minLabel = getString(R.string.sh_minutes_short)
        val options = listOf(getString(R.string.sh_random_opt_any)) +
                liveQuizzes.map { "📘 ${it.title} (${it.durationMinutes ?: 15} $minLabel)" }

        val spChoice = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@StudentHomeActivity,
                android.R.layout.simple_spinner_dropdown_item,
                options
            )
        }

        box.addView(TextView(this).apply {
            text = getString(R.string.sh_random_choose_label)
            textSize = 13f
        })
        box.addView(spChoice)

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.sh_random_dialog_title))
            .setView(box)
            .setPositiveButton(getString(R.string.sh_random_find_now)) { _, _ ->
                val idx = spChoice.selectedItemPosition
                val preferredQuiz = if (idx > 0) liveQuizzes.getOrNull(idx - 1) else null

                Toast.makeText(this, getString(R.string.sh_random_searching), Toast.LENGTH_SHORT).show()
                challengeRepository.findOrCreateRandomMatch(liveQuizzes, preferredQuiz) { res ->
                    res.onSuccess { room ->
                        onMatchedOrQueued()
                        startActivity(
                            Intent(this, LiveChallengeActivity::class.java)
                                .putExtra(LiveChallengeActivity.EXTRA_CHALLENGE_ID, room.id)
                        )
                    }.onFailure { err ->
                        Toast.makeText(this, getString(R.string.sh_random_error, err.message ?: ""), Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton(getString(R.string.action_cancel), null)
            .show()
    }

    private fun showCreateChallengeDialog(liveQuizzes: List<Quiz>, onRoomEntered: () -> Unit) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 20, 36, 12)
        }

        val minLabel = getString(R.string.sh_minutes_short)
        val spQuiz = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@StudentHomeActivity,
                android.R.layout.simple_spinner_dropdown_item,
                liveQuizzes.map { "${it.title} (${it.durationMinutes ?: 15} $minLabel)" }
            )
        }

        box.addView(TextView(this).apply {
            text = getString(R.string.sh_create_room_label)
            textSize = 13f
        })
        box.addView(spQuiz)

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.sh_create_room_title))
            .setView(box)
            .setPositiveButton(getString(R.string.sh_create_room_submit)) { _, _ ->
                val chosenQuiz = liveQuizzes[spQuiz.selectedItemPosition]
                challengeRepository.createOnlineRoom(
                    quizId = chosenQuiz.id,
                    quizTitle = chosenQuiz.title,
                    topicName = chosenQuiz.topicName,
                    durationMinutes = chosenQuiz.durationMinutes ?: 15,
                    shuffleQuestions = chosenQuiz.shuffleQuestions,
                    isRandomMatch = false
                ) { res ->
                    res.onSuccess { room ->
                        onRoomEntered()
                        startActivity(
                            Intent(this, LiveChallengeActivity::class.java)
                                .putExtra(LiveChallengeActivity.EXTRA_CHALLENGE_ID, room.id)
                        )
                    }.onFailure { err ->
                        Toast.makeText(this, getString(R.string.sh_create_room_error, err.message ?: ""), Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton(getString(R.string.action_cancel), null)
            .show()
    }

    private fun getFavoriteQuizIds(): Set<String> {
        val uid = auth.currentUser?.uid ?: "guest"
        val prefs = getSharedPreferences("favorite_quizzes_prefs", MODE_PRIVATE)
        return prefs.getStringSet("fav_ids_$uid", emptySet())?.toSet() ?: emptySet()
    }

    private fun toggleFavoriteQuiz(quiz: Quiz) {
        val uid = auth.currentUser?.uid ?: "guest"
        val prefs = getSharedPreferences("favorite_quizzes_prefs", MODE_PRIVATE)
        val current = getFavoriteQuizIds().toMutableSet()
        val added = if (current.contains(quiz.id)) {
            current.remove(quiz.id)
            false
        } else {
            current.add(quiz.id)
            true
        }
        prefs.edit { putStringSet("fav_ids_$uid", current) }
        viewModel.setFavoriteIds(current)
        val msg = if (added) getString(R.string.sh_fav_added, quiz.title) else getString(R.string.sh_fav_removed)
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    private fun showLeaderboardDialog() {
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 20, 36, 16)
        }

        val periods = listOf(
            getString(R.string.sh_lb_this_week) to "WEEK",
            getString(R.string.sh_lb_this_month) to "MONTH",
            getString(R.string.sh_all_topics) to "ALL"
        )
        val rawTopics = loadedTopics.ifEmpty { listOf("Tất cả") }
        val displayTopics = rawTopics.mapIndexed { idx, t ->
            if (idx == 0) getString(R.string.sh_all_topics) else t
        }

        var selectedPeriod = "WEEK"
        var selectedTopic = "Tất cả"

        val spPeriod = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@StudentHomeActivity,
                android.R.layout.simple_spinner_dropdown_item,
                periods.map { it.first }
            )
        }
        val spTopic = Spinner(this).apply {
            adapter = ArrayAdapter(
                this@StudentHomeActivity,
                android.R.layout.simple_spinner_dropdown_item,
                displayTopics
            )
        }

        val tvBoard = TextView(this).apply {
            text = getString(R.string.sh_lb_loading)
            textSize = 14f
            setPadding(0, 16, 0, 8)
        }

        fun reloadBoard() {
            tvBoard.text = getString(R.string.sh_lb_loading)
            val ptsUnit = getString(R.string.sh_lb_pts_unit)
            resultRepository.getLeaderboard(selectedTopic, selectedPeriod) { res ->
                res.onSuccess { list ->
                    if (list.isEmpty()) {
                        tvBoard.text = getString(R.string.sh_lb_empty)
                    } else {
                        tvBoard.text = list.take(15).mapIndexed { idx, r ->
                            val medal = when (idx) {
                                0 -> "🥇"
                                1 -> "🥈"
                                2 -> "🥉"
                                else -> "#${idx + 1}"
                            }
                            val name = r.userName.ifBlank { getString(R.string.student_default_name) }
                            val scoreFmt = String.format(Locale.US, "%.1f", r.score)
                            "$medal  $name — $scoreFmt $ptsUnit"
                        }.joinToString("\n\n")
                    }
                }.onFailure {
                    tvBoard.text = getString(R.string.sh_lb_error, it.message ?: "")
                }
            }
        }

        spPeriod.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                selectedPeriod = periods[pos].second
                reloadBoard()
            }
            override fun onNothingSelected(p: AdapterView<*>?) = Unit
        }
        spTopic.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                selectedTopic = if (pos == 0) "Tất cả" else rawTopics.getOrElse(pos) { "Tất cả" }
                reloadBoard()
            }
            override fun onNothingSelected(p: AdapterView<*>?) = Unit
        }

        wrapper.addView(spPeriod)
        wrapper.addView(spTopic)
        wrapper.addView(ScrollView(this).apply { addView(tvBoard) })

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.sh_lb_dialog_title))
            .setView(wrapper)
            .setNegativeButton(getString(R.string.sh_btn_close), null)
            .show()
    }

    private fun loadStudentHistory() {
        progressResults.visibility = View.VISIBLE
        resultRepository.getByCurrentUser { result ->
            if (isFinishing || isDestroyed) return@getByCurrentUser
            progressResults.visibility = View.GONE
            result.onSuccess { list ->
                cachedHistory = list
                updateQuizCardsStats(list)
                updateProfileStats(list)
                renderHistoryList(list)
            }.onFailure { err ->
                tvResultsEmpty.text = getString(R.string.sh_history_load_error, err.localizedMessage ?: "")
                tvResultsEmpty.visibility = View.VISIBLE
            }
        }
    }

    private fun updateQuizCardsStats(list: List<QuizResult>) {
        val statsByQuiz = list
            .filter { it.quizId.isNotBlank() }
            .groupBy { it.quizId }
            .mapValues { (_, results) ->
                results.size to results.map { it.score }.average()
            }
        homeQuizAdapter.updateStats(statsByQuiz)
        tabQuizAdapter.updateStats(statsByQuiz)
    }

    private fun updateProfileStats(list: List<QuizResult>) {
        tvStatAttempts.text = list.size.toString()
        if (list.isEmpty()) {
            tvStatAvg.text = getString(R.string.default_score_zero)
            tvStatPassed.text = getString(R.string.default_count_zero)
        } else {
            val avg = list.map { it.score }.average()
            val passed = list.count { it.score >= 5.0 }
            tvStatAvg.text = String.format(Locale.US, "%.1f", avg)
            tvStatPassed.text = passed.toString()
        }
    }

    private fun renderHistoryList(fullList: List<QuizResult>) {
        containerResultsList.removeAllViews()

        if (fullList.isEmpty()) {
            tvResultsSummary.text = getString(R.string.sh_history_empty_all)
            tvResultsEmpty.text = getString(R.string.no_attempts_yet)
            tvResultsEmpty.visibility = View.VISIBLE
            return
        }

        val rawTopics = fullList
            .map { it.topicName.ifBlank { getString(R.string.brand_english12) } }
            .distinct()
        val topicKeys = listOf(TOPIC_ALL_KEY) + rawTopics
        val topicLabels = listOf(getString(R.string.sh_all_topics)) + rawTopics

        val filterRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, 12)
        }
        val lbl = TextView(this).apply {
            text = getString(R.string.sh_history_topic_label)
            textSize = 14f
        }
        val spFilter = Spinner(this).apply {
            adapter = ArrayAdapter(this@StudentHomeActivity, android.R.layout.simple_spinner_dropdown_item, topicLabels)
            val currentIdx = topicKeys.indexOf(selectedHistoryTopic).coerceAtLeast(0)
            setSelection(currentIdx, false)
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    val chosenKey = topicKeys[pos]
                    if (chosenKey != selectedHistoryTopic) {
                        selectedHistoryTopic = chosenKey
                        renderHistoryList(cachedHistory)
                    }
                }
                override fun onNothingSelected(p: AdapterView<*>?) = Unit
            }
        }
        filterRow.addView(lbl)
        filterRow.addView(spFilter)
        containerResultsList.addView(filterRow)

        val filtered = fullList.filter { item ->
            val topicMatch = selectedHistoryTopic == TOPIC_ALL_KEY ||
                    item.topicName.ifBlank { getString(R.string.brand_english12) } == selectedHistoryTopic
            val statusMatch = when (selectedHistoryStatus) {
                "PASSED" -> item.score >= 5.0
                "FAILED" -> item.score < 5.0
                else -> true
            }
            topicMatch && statusMatch
        }

        if (filtered.isEmpty()) {
            tvResultsSummary.text = getString(R.string.sh_history_empty_filtered_summary)
            tvResultsEmpty.text = getString(R.string.sh_history_empty_filtered)
            tvResultsEmpty.visibility = View.VISIBLE
            return
        }
        tvResultsEmpty.visibility = View.GONE

        val avg = filtered.map { it.score }.average()
        val avgFmt = String.format(Locale.US, "%.1f", avg)
        val summaryLine = "${getString(R.string.sh_history_completed_lbl)} ${filtered.size} " +
                "${getString(R.string.sh_history_attempts_lbl)} • " +
                "${getString(R.string.sh_history_avg_lbl)}: $avgFmt/10"
        tvResultsSummary.text = summaryLine

        val dateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())

        filtered.forEach { item ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(28, 24, 28, 24)
                setBackgroundColor("#F4F7FF".toColorInt())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 0, 20) }
            }

            val title = item.quizTitle.ifBlank { getString(R.string.brand_english12) }
            val topic = item.topicName.ifBlank { getString(R.string.brand_english12) }
            val statusLabel = if (item.score >= 5.0) {
                getString(R.string.sh_status_passed)
            } else {
                getString(R.string.sh_status_failed)
            }
            val timeDone = item.submittedAt?.toDate()?.let { dateFormat.format(it) }
                ?: getString(R.string.sh_just_now)
            val mins = item.durationSeconds / 60
            val secs = item.durationSeconds % 60
            val durationStr = String.format(Locale.US, "%02d:%02d", mins, secs)

            val unanswered = if (item.unansweredCount > 0) {
                item.unansweredCount
            } else {
                (item.totalQuestions - item.answeredCount).coerceAtLeast(0)
            }
            val wrong = if (item.wrongCount > 0) {
                item.wrongCount
            } else {
                (item.totalQuestions - item.correctCount - unanswered).coerceAtLeast(0)
            }

            val cardTitle = "[$topic] $title • ($statusLabel)"
            card.addView(TextView(this).apply {
                text = cardTitle
                textSize = 16f
                setTextColor("#1E3558".toColorInt())
            })

            val scoreFmt = String.format(Locale.US, "%.1f", item.score)
            val cardDetail = "${getString(R.string.sh_lbl_score)}: $scoreFmt/10 (" +
                    "${getString(R.string.sh_lbl_correct)} ${item.correctCount} • " +
                    "${getString(R.string.sh_lbl_wrong)} $wrong • " +
                    "${getString(R.string.sh_lbl_unanswered)} $unanswered)\n" +
                    "${getString(R.string.sh_lbl_total_time)}: $durationStr • " +
                    "${getString(R.string.sh_lbl_at_time)}: $timeDone"
            card.addView(TextView(this).apply {
                text = cardDetail
                textSize = 13f
                setPadding(0, 8, 0, 12)
            })

            val actionRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
            }

            val btnDetail = Button(this).apply {
                text = getString(R.string.sh_btn_view_detail)
                textSize = 12f
                isAllCaps = false
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(0, 0, 8, 0)
                }
                setOnClickListener {
                    val hasLocal = runCatching {
                        ExamReviewStore.load(this@StudentHomeActivity, item.id)
                    }.isSuccess
                    if (hasLocal) {
                        startActivity(
                            Intent(this@StudentHomeActivity, ExamReviewActivity::class.java)
                                .putExtra(ExamReviewActivity.EXTRA_RESULT_ID, item.id)
                        )
                    } else {
                        Toast.makeText(
                            this@StudentHomeActivity,
                            getString(R.string.sh_review_local_only),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }

            val btnRedo = Button(this).apply {
                text = getString(R.string.sh_btn_redo)
                textSize = 12f
                isAllCaps = false
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    if (item.quizId.isNotBlank()) {
                        openPreExam(item.quizId)
                    }
                }
            }

            actionRow.addView(btnDetail)
            actionRow.addView(btnRedo)
            card.addView(actionRow)
            containerResultsList.addView(card)
        }
    }

    private fun createAuthRepository(): AuthRepository {
        return object : AuthRepository {
            override fun currentDisplayName(): String? = auth.currentUser?.displayName

            override fun login(email: String, password: String, callback: (Result<Unit>) -> Unit) {
                auth.signInWithEmailAndPassword(email, password)
                    .addOnSuccessListener { callback(Result.success(Unit)) }
                    .addOnFailureListener { callback(Result.failure(it)) }
            }

            override fun register(
                fullName: String,
                email: String,
                password: String,
                callback: (Result<Unit>) -> Unit
            ) {
                auth.createUserWithEmailAndPassword(email, password)
                    .addOnSuccessListener {
                        val updates = UserProfileChangeRequest.Builder()
                            .setDisplayName(fullName)
                            .build()
                        auth.currentUser?.updateProfile(updates)
                            ?.addOnCompleteListener { callback(Result.success(Unit)) }
                            ?: callback(Result.success(Unit))
                    }
                    .addOnFailureListener { callback(Result.failure(it)) }
            }

            override fun signOut() {
                auth.signOut()
            }
        }
    }

    private fun observeQuizzes() {
        val factory = StudentHomeViewModelFactory(
            quizRepository = ApiQuizRepository(),
            authRepository = createAuthRepository()
        )
        viewModel = ViewModelProvider(this, factory)[StudentHomeViewModel::class.java]
        viewModel.setFavoriteIds(getFavoriteQuizIds())

        viewModel.state.observe(this) { state ->
            findViewById<ProgressBar>(R.id.progressStudentHome).visibility =
                if (state.loading) View.VISIBLE else View.GONE

            val errorView = findViewById<TextView>(R.id.tvStudentHomeError)
            errorView.text = state.error.orEmpty()
            errorView.visibility = if (state.error != null) View.VISIBLE else View.GONE

            findViewById<TextView>(R.id.tvStudentEmptyQuizzes).visibility =
                if (!state.loading && state.error == null && state.allQuizzes.isEmpty()) View.VISIBLE
                else View.GONE

            homeQuizAdapter.submitData(state.allQuizzes, state.favoriteIds)

            findViewById<ProgressBar>(R.id.progressQuizzesTab).visibility =
                if (state.loading) View.VISIBLE else View.GONE

            val tabError = findViewById<TextView>(R.id.tvQuizzesTabError)
            tabError.text = state.error.orEmpty()
            tabError.visibility = if (state.error != null) View.VISIBLE else View.GONE

            findViewById<TextView>(R.id.tvQuizzesTabEmpty).visibility =
                if (!state.loading && state.error == null && state.quizzes.isEmpty()) View.VISIBLE
                else View.GONE

            findViewById<TextView>(R.id.tvQuizzesTabSummary).text =
                getString(R.string.live_quizzes_count, state.quizzes.size)
            tabQuizAdapter.submitData(state.quizzes, state.favoriteIds)

            if (state.topics != loadedTopics) {
                loadedTopics = state.topics
                val displayTopics = state.topics.mapIndexed { idx, topic ->
                    if (idx == 0) getString(R.string.sh_all_topics) else topic
                }
                topicSpinner?.adapter = ArrayAdapter(
                    this,
                    android.R.layout.simple_spinner_dropdown_item,
                    displayTopics
                )
            }
        }

        viewModel.loadQuizzes()
    }

    private fun loadStudentIdentity() {
        val user = auth.currentUser ?: return
        val email = user.email.orEmpty().ifBlank { getString(R.string.no_email_vn) }
        val authName = user.displayName?.trim().orEmpty()
            .ifBlank { email.substringBefore("@").ifBlank { getString(R.string.student_default_name) } }

        applyStudentName(authName, email)

        AvatarHelper.loadAvatar(this, user.uid) { base64 ->
            currentAvatarBase64 = base64
            AvatarHelper.applyToTextAvatar(
                tvProfileAvatar,
                initialsOf(tvProfileName.text.toString()),
                currentAvatarBase64
            )
        }

        firestore.collection("users").document(user.uid).get()
            .addOnSuccessListener { doc ->
                val firestoreName = doc.getString("fullName")?.trim().orEmpty()
                    .ifBlank { doc.getString("name")?.trim().orEmpty() }
                if (firestoreName.isNotBlank()) {
                    applyStudentName(firestoreName, email)
                }
            }
    }

    private fun applyStudentName(name: String, email: String) {
        findViewById<TextView>(R.id.tvStudentGreeting).text =
            getString(R.string.student_home_greeting, name)
        tvProfileName.text = name
        tvProfileEmail.text = email
        AvatarHelper.applyToTextAvatar(tvProfileAvatar, initialsOf(name), currentAvatarBase64)
    }

    private fun initialsOf(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> getString(R.string.student_avatar_fallback)
            parts.size == 1 -> parts[0].take(2).uppercase(Locale.getDefault())
            else -> "${parts.first().first()}${parts.last().first()}".uppercase(Locale.getDefault())
        }
    }

    private fun setupProfileActions() {
        tvProfileAvatar.setOnClickListener { showAvatarOptionsDialog() }
        (tvProfileAvatar.parent as? LinearLayout)?.let { avatarCard ->
            val tvChangePhoto = TextView(this).apply {
                text = getString(R.string.sh_change_photo)
                textSize = 12f
                setTextColor("#2455E8".toColorInt())
                gravity = Gravity.CENTER
                setPadding(16, 8, 16, 4)
                setOnClickListener { showAvatarOptionsDialog() }
            }
            avatarCard.addView(tvChangePhoto, avatarCard.indexOfChild(tvProfileAvatar) + 1)
        }

        findViewById<Button>(R.id.btnProfileEditName)?.setOnClickListener {
            showEditNameDialog()
        }
        findViewById<TextView>(R.id.btnProfileToResults)?.setOnClickListener { selectTab(2) }
        findViewById<TextView>(R.id.btnProfileToQuizzes)?.setOnClickListener { selectTab(1) }

        findViewById<View>(R.id.btnProfileBiometric)?.setOnClickListener { toggleBiometricLogin() }
        findViewById<View>(R.id.btnProfileChangePassword)?.setOnClickListener { showChangePasswordDialog() }
        findViewById<View>(R.id.btnProfileDeleteAccount)?.setOnClickListener { confirmDeleteAccount() }

        findViewById<View>(R.id.btnProfileNotifications)?.setOnClickListener {
            openNotificationSettings()
        }

        findViewById<View>(R.id.btnProfileFaq)?.setOnClickListener {
            openInformation(InformationActivity.TYPE_FAQ)
        }
        findViewById<View>(R.id.btnProfileTerms)?.setOnClickListener {
            openInformation(InformationActivity.TYPE_TERMS)
        }
        findViewById<View>(R.id.btnProfilePrivacy)?.setOnClickListener {
            openInformation(InformationActivity.TYPE_PRIVACY)
        }
        findViewById<View>(R.id.btnProfileRateApp)?.setOnClickListener {
            openPlayStore()
        }
        findViewById<View>(R.id.btnProfileLanguage)?.setOnClickListener {
            showLanguageDialog()
        }

        val btnLogoutProfile = findViewById<TextView>(R.id.btnProfileLogout)
        (btnLogoutProfile?.parent as? LinearLayout)?.let { profileListContainer ->
            val reqTag = "btn_request_teacher_role"
            if (profileListContainer.findViewWithTag<View>(reqTag) == null) {
                val btnRequestTeacher = Button(this).apply {
                    tag = reqTag
                    text = "🎓 Đăng ký nâng cấp tài khoản Giáo viên"
                    textSize = 13f
                    isAllCaps = false
                    setTextColor(Color.WHITE)
                    setBackgroundColor("#0C796F".toColorInt())
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { setMargins(0, 12, 0, 12) }
                    setOnClickListener { requestUpgradeToTeacher() }
                }
                profileListContainer.addView(btnRequestTeacher, profileListContainer.indexOfChild(btnLogoutProfile))
            }
        }

        btnLogoutProfile?.setOnClickListener {
            confirmLogout()
        }
    }

    private fun requestUpgradeToTeacher() {
        val user = auth.currentUser ?: return
        val fullName = tvProfileName.text.toString().ifBlank {
            user.displayName ?: user.email?.substringBefore("@") ?: "Học sinh"
        }
        AlertDialog.Builder(this)
            .setTitle("🎓 Đăng ký làm Giáo viên")
            .setMessage("Gửi yêu cầu nâng cấp tài khoản \"$fullName\" (${user.email}) lên quyền Giáo viên để Admin xét duyệt?")
            .setPositiveButton("Gửi yêu cầu") { _, _ ->
                firestore.collection("users").document(user.uid)
                    .set(
                        mapOf(
                            "uid" to user.uid,
                            "fullName" to fullName,
                            "email" to user.email.orEmpty(),
                            "requestedTeacher" to true,
                            "requestedTeacherAt" to Timestamp.now()
                        ),
                        SetOptions.merge()
                    )
                    .addOnSuccessListener {
                        Toast.makeText(
                            this,
                            "Đã gửi yêu cầu làm Giáo viên! Vui lòng chờ Admin phê duyệt.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun openPlayStore() {
        val marketIntent = Intent(
            Intent.ACTION_VIEW,
            "market://details?id=$packageName".toUri()
        )
        try {
            startActivity(marketIntent)
        } catch (_: Exception) {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                "https://play.google.com/store/apps/details?id=$packageName".toUri()
            )
            try {
                startActivity(webIntent)
            } catch (_: Exception) {
                Toast.makeText(this, getString(R.string.play_store_unavailable), Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun toggleBiometricLogin() {
        val uid = auth.currentUser?.uid ?: return
        val prefs = getSharedPreferences("biometric_prefs", MODE_PRIVATE)
        val key = "biometric_enabled_$uid"
        val currentlyEnabled = prefs.getBoolean(key, false)

        val biometricManager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK

        when (biometricManager.canAuthenticate(authenticators)) {
            BiometricManager.BIOMETRIC_SUCCESS -> Unit
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> {
                Toast.makeText(this, getString(R.string.biometric_not_available), Toast.LENGTH_SHORT).show()
                return
            }
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> {
                Toast.makeText(this, getString(R.string.biometric_not_enrolled), Toast.LENGTH_SHORT).show()
                return
            }
            else -> {
                Toast.makeText(this, getString(R.string.biometric_not_available), Toast.LENGTH_SHORT).show()
                return
            }
        }

        val executor = ContextCompat.getMainExecutor(this)
        val biometricPrompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    val newState = !currentlyEnabled
                    prefs.edit { putBoolean(key, newState) }
                    val msg = if (newState) {
                        getString(R.string.biometric_enabled_toast)
                    } else {
                        getString(R.string.biometric_disabled_toast)
                    }
                    Toast.makeText(this@StudentHomeActivity, msg, Toast.LENGTH_SHORT).show()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                    ) {
                        Toast.makeText(
                            this@StudentHomeActivity,
                            getString(R.string.biometric_auth_failed_toast, errString.toString()),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    Toast.makeText(
                        this@StudentHomeActivity,
                        getString(R.string.biometric_auth_failed_toast, getString(R.string.unknown_error)),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.biometric_prompt_title))
            .setSubtitle(getString(R.string.biometric_prompt_subtitle))
            .setNegativeButtonText(getString(R.string.biometric_prompt_negative))
            .build()

        biometricPrompt.authenticate(promptInfo)
    }

    private fun openInformation(type: String) {
        startActivity(
            Intent(this, InformationActivity::class.java).apply {
                putExtra(InformationActivity.EXTRA_TYPE, type)
            }
        )
    }

    private fun openNotificationSettings() {
        val candidates = listOf(
            "com.example.english12quiz.ui.profile.NotificationSettingsActivity",
            "com.example.english12quiz.ui.student.NotificationSettingsActivity"
        )
        for (name in candidates) {
            try {
                val clazz = Class.forName(name)
                startActivity(Intent(this, clazz))
                return
            } catch (_: ClassNotFoundException) {
            }
        }
        Toast.makeText(this, getString(R.string.unknown_error), Toast.LENGTH_SHORT).show()
    }

    private fun confirmDeleteAccount() {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_account_confirm_title)
            .setMessage(R.string.delete_account_confirm_message)
            .setPositiveButton(getString(R.string.action_delete)) { _, _ -> performDeleteAccount() }
            .setNegativeButton(getString(R.string.action_cancel), null)
            .show()
    }

    private fun performDeleteAccount() {
        val user = auth.currentUser ?: return
        val uid = user.uid

        user.delete()
            .addOnSuccessListener {
                firestore.collection("users").document(uid).delete()
                Toast.makeText(this, getString(R.string.account_deleted_toast), Toast.LENGTH_SHORT).show()
                goToLogin()
            }
            .addOnFailureListener { e ->
                if (e is FirebaseAuthRecentLoginRequiredException) {
                    promptReauthenticateAndDelete(user.email)
                } else {
                    Toast.makeText(
                        this,
                        getString(R.string.delete_account_error, e.message ?: getString(R.string.unknown_error)),
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
    }

    private fun promptReauthenticateAndDelete(email: String?) {
        val user = auth.currentUser ?: return
        val currentEmail = email ?: user.email
        if (currentEmail.isNullOrBlank()) {
            Toast.makeText(this, getString(R.string.account_email_not_found), Toast.LENGTH_SHORT).show()
            return
        }

        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = getString(R.string.password_hint)
        }

        AlertDialog.Builder(this)
            .setTitle(R.string.reauth_required_title)
            .setMessage(R.string.reauth_required_message)
            .setView(input)
            .setPositiveButton(getString(R.string.button_ok)) { _, _ ->
                val password = input.text.toString()
                if (password.isBlank()) {
                    Toast.makeText(this, getString(R.string.error_enter_password), Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                val credential = EmailAuthProvider.getCredential(currentEmail, password)
                user.reauthenticate(credential)
                    .addOnSuccessListener { performDeleteAccount() }
                    .addOnFailureListener { err ->
                        Toast.makeText(
                            this,
                            getString(R.string.delete_account_error, err.message ?: getString(R.string.unknown_error)),
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
            .setNegativeButton(getString(R.string.action_cancel), null)
            .show()
    }

    private fun showLanguageDialog() {
        val languages = arrayOf(getString(R.string.vietnamese), getString(R.string.english))
        AlertDialog.Builder(this)
            .setTitle(R.string.choose_language)
            .setItems(languages) { _, which ->
                when (which) {
                    0 -> LanguageManager.setLanguage(LanguageManager.VIETNAMESE)
                    1 -> LanguageManager.setLanguage(LanguageManager.ENGLISH)
                }
            }
            .setNegativeButton(getString(R.string.action_cancel), null)
            .show()
    }

    private fun showEditNameDialog() {
        val user = auth.currentUser ?: return
        val input = EditText(this).apply {
            setText(tvProfileName.text.toString())
            setSelection(text.length)
        }

        AlertDialog.Builder(this)
            .setTitle(R.string.edit_name_dialog_title)
            .setView(input)
            .setPositiveButton(getString(R.string.action_save)) { _, _ ->
                val newName = input.text.toString().trim()
                if (newName.length !in 2..40) {
                    Toast.makeText(this, getString(R.string.name_length_error), Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }

                val profileUpdates = UserProfileChangeRequest.Builder()
                    .setDisplayName(newName)
                    .build()

                user.updateProfile(profileUpdates)
                    .addOnSuccessListener {
                        firestore.collection("users").document(user.uid)
                            .set(
                                mapOf(
                                    "fullName" to newName,
                                    "name" to newName,
                                    "email" to user.email.orEmpty()
                                ),
                                SetOptions.merge()
                            )

                        firestore.collection("results")
                            .whereEqualTo("userId", user.uid)
                            .get()
                            .addOnSuccessListener { snap ->
                                snap.documents.forEach { doc ->
                                    doc.reference.update("userName", newName)
                                }
                            }

                        applyStudentName(newName, tvProfileEmail.text.toString())
                        Toast.makeText(this, getString(R.string.name_updated_toast), Toast.LENGTH_SHORT).show()
                    }
                    .addOnFailureListener { e ->
                        Toast.makeText(
                            this,
                            getString(R.string.name_save_failed_toast, e.message ?: getString(R.string.unknown_error)),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
            }
            .setNegativeButton(getString(R.string.action_cancel), null)
            .show()
    }

    private fun showChangePasswordDialog() {
        val user = auth.currentUser ?: return
        val email = user.email
        if (email.isNullOrBlank()) {
            Toast.makeText(this, getString(R.string.sh_change_pass_unsupported), Toast.LENGTH_SHORT).show()
            return
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }
        val edtCurrentPass = EditText(this).apply {
            hint = getString(R.string.sh_old_password_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val edtNewPass = EditText(this).apply {
            hint = getString(R.string.sh_new_password_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val edtConfirmNewPass = EditText(this).apply {
            hint = getString(R.string.sh_confirm_password_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        layout.addView(edtCurrentPass)
        layout.addView(edtNewPass)
        layout.addView(edtConfirmNewPass)

        AlertDialog.Builder(this)
            .setTitle(getString(R.string.change_password))
            .setView(layout)
            .setPositiveButton(getString(R.string.sh_btn_update)) { _, _ ->
                val oldPass = edtCurrentPass.text.toString()
                val newPass = edtNewPass.text.toString()
                val confirmPass = edtConfirmNewPass.text.toString()

                when {
                    oldPass.isBlank() -> {
                        Toast.makeText(this, getString(R.string.sh_err_enter_old_pass), Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }
                    newPass.length < 6 -> {
                        Toast.makeText(this, getString(R.string.sh_err_new_pass_length), Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }
                    newPass == oldPass -> {
                        Toast.makeText(this, getString(R.string.sh_err_same_pass), Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }
                    newPass != confirmPass -> {
                        Toast.makeText(this, getString(R.string.sh_err_confirm_pass), Toast.LENGTH_SHORT).show()
                        return@setPositiveButton
                    }
                }

                val credential = EmailAuthProvider.getCredential(email, oldPass)
                user.reauthenticate(credential)
                    .addOnSuccessListener {
                        user.updatePassword(newPass)
                            .addOnSuccessListener {
                                Toast.makeText(this, getString(R.string.sh_pass_updated), Toast.LENGTH_SHORT).show()
                            }
                            .addOnFailureListener { err ->
                                Toast.makeText(
                                    this,
                                    getString(R.string.sh_pass_update_error, err.localizedMessage ?: ""),
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                    }
                    .addOnFailureListener {
                        Toast.makeText(this, getString(R.string.sh_old_pass_wrong), Toast.LENGTH_SHORT).show()
                    }
            }
            .setNegativeButton(getString(R.string.action_cancel), null)
            .show()
    }

    private fun setupBottomNav() {
        val bottomBar = navHome.parent as? LinearLayout
        if (bottomBar == null) {
            navHome.setOnClickListener { selectTab(0) }
            navQuizzes.setOnClickListener { selectTab(1) }
            navResults.setOnClickListener { selectTab(2) }
            navProfile.setOnClickListener { selectTab(3) }
            return
        }

        val density = resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val labels = listOf(
            navHome.text.toString().ifBlank { "Home" },
            navQuizzes.text.toString().ifBlank { "Quizzes" },
            navResults.text.toString().ifBlank { "Results" },
            navProfile.text.toString().ifBlank { "Profile" }
        )
        val icons = listOf("🏠", "📝", "📊", "🎓")

        bottomBar.removeAllViews()
        bottomBar.orientation = LinearLayout.HORIZONTAL
        bottomBar.setBackgroundColor(Color.WHITE)
        bottomBar.elevation = dp(10).toFloat()
        bottomBar.setPadding(dp(6), dp(4), dp(6), dp(4))
        bottomBar.layoutParams = bottomBar.layoutParams?.apply {
            height = dp(66)
        } ?: LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(66))

        studentTabContainers.clear()
        studentTabTopBars.clear()
        studentTabIcons.clear()
        studentTabLabels.clear()

        icons.forEachIndexed { index, icon ->
            val tabItem = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(4), dp(2), dp(4), dp(4))
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                    marginStart = dp(3)
                    marginEnd = dp(3)
                }
                setOnClickListener { selectTab(index) }
            }

            val topIndicator = View(this).apply {
                background = GradientDrawable().apply {
                    setColor("#1D4ED8".toColorInt())
                    cornerRadius = dp(4).toFloat()
                }
                layoutParams = LinearLayout.LayoutParams(dp(24), dp(3)).apply {
                    bottomMargin = dp(3)
                }
            }

            val tvIcon = TextView(this).apply {
                text = icon
                textSize = 17f
                gravity = Gravity.CENTER
            }

            val tvLabel = TextView(this).apply {
                text = labels[index]
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                maxLines = 1
            }

            tabItem.addView(topIndicator)
            tabItem.addView(tvIcon)
            tabItem.addView(tvLabel)
            bottomBar.addView(tabItem)

            studentTabContainers.add(tabItem)
            studentTabTopBars.add(topIndicator)
            studentTabIcons.add(tvIcon)
            studentTabLabels.add(tvLabel)
        }
    }

    private fun selectTab(index: Int) {
        sectionHome.visibility = if (index == 0) View.VISIBLE else View.GONE
        sectionQuizzes.visibility = if (index == 1) View.VISIBLE else View.GONE
        sectionResults.visibility = if (index == 2) View.VISIBLE else View.GONE
        sectionProfile.visibility = if (index == 3) View.VISIBLE else View.GONE

        if (studentTabContainers.size == 4) {
            val pillRadius = 14f * resources.displayMetrics.density
            for (i in 0 until 4) {
                val active = i == index
                studentTabTopBars[i].visibility = if (active) View.VISIBLE else View.INVISIBLE
                studentTabContainers[i].background = if (active) {
                    GradientDrawable().apply {
                        setColor("#DBEAFE".toColorInt())
                        cornerRadius = pillRadius
                    }
                } else {
                    null
                }
                studentTabIcons[i].textSize = if (active) 18f else 16f
                studentTabLabels[i].setTextColor(
                    if (active) "#1D4ED8".toColorInt() else "#64748B".toColorInt()
                )
            }
        } else {
            updateNavItem(navHome, index == 0)
            updateNavItem(navQuizzes, index == 1)
            updateNavItem(navResults, index == 2)
            updateNavItem(navProfile, index == 3)
        }

        if (index == 2) {
            loadStudentHistory()
        }
    }

    private fun updateNavItem(tab: TextView, selected: Boolean) {
        tab.visibility = View.VISIBLE
        tab.alpha = 1f
        if (selected) {
            tab.setBackgroundColor("#2455E8".toColorInt())
            tab.setTextColor(Color.WHITE)
        } else {
            tab.setBackgroundColor(Color.TRANSPARENT)
            tab.setTextColor("#1E3558".toColorInt())
        }
    }

    private fun openPreExam(quizId: String) {
        startActivity(
            Intent(this, PreExamActivity::class.java)
                .putExtra(PreExamActivity.EXTRA_QUIZ_ID, quizId)
        )
    }

    private fun confirmLogout() {
        AlertDialog.Builder(this)
            .setTitle(R.string.logout_dialog_title)
            .setMessage(R.string.logout_dialog_message)
            .setPositiveButton(getString(R.string.action_sign_out)) { _, _ ->
                PresenceHelper.markOfflineNow(auth.currentUser?.uid) {
                    viewModel.logout()
                    goToLogin()
                }
            }
            .setNegativeButton(getString(R.string.action_cancel), null)
            .show()
    }

    private fun goToLogin() {
        startActivity(Intent(this, LoginActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        })
        finish()
    }
}