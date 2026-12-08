package com.example.english12quiz.ui.student

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RatingBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.PagerSnapHelper
import androidx.recyclerview.widget.RecyclerView
import com.example.english12quiz.R
import com.example.english12quiz.data.model.ExamOption
import com.example.english12quiz.data.model.ExamQuestion
import com.example.english12quiz.data.model.Question
import com.example.english12quiz.data.model.Quiz
import com.example.english12quiz.data.repository.ChallengeRepository
import com.example.english12quiz.data.repository.QuizChallenge
import com.example.english12quiz.data.repository.ResultRepository
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import java.util.Locale

class LiveChallengeActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_CHALLENGE_ID = "extra_challenge_id"
    }

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val challengeRepo = ChallengeRepository()

    private var challengeId: String = ""
    private var roomListener: ListenerRegistration? = null
    private var currentRoom: QuizChallenge? = null
    private var loadedQuiz: Quiz? = null
    private var examQuestions: List<ExamQuestion> = emptyList()

    private val selectedAnswers = mutableMapOf<String, String>()
    private var currentQuestionIndex = 0
    private var hasStartedCountdown = false
    private var pendingStartAfterLoad = false
    private var isMatchPlaying = false
    private var hasSubmitted = false
    private var matchStartElapsedMs = 0L

    private var startCountdownTimer: CountDownTimer? = null
    private var examTimer: CountDownTimer? = null

    // Bộ đếm thời gian tìm đối thủ ngẫu nhiên
    private val searchHandler = Handler(Looper.getMainLooper())
    private var searchStartElapsedMs = 0L
    private var isSearchingRandom = false
    private val searchTicker = object : Runnable {
        override fun run() {
            if (!isSearchingRandom || hasStartedCountdown || isMatchPlaying) return
            val elapsedSec = ((SystemClock.elapsedRealtime() - searchStartElapsedMs) / 1000L).coerceAtLeast(0L)
            val m = elapsedSec / 60
            val s = elapsedSec % 60
            tvLobbyStatus.text = String.format(
                Locale.US,
                "🔍 Đang tìm đối thủ ngẫu nhiên... (%02d:%02d)",
                m, s
            )
            searchHandler.postDelayed(this, 1000L)
        }
    }

    // 3 lớp giao diện đồng bộ
    private lateinit var lobbyView: LinearLayout
    private lateinit var examView: View
    private lateinit var resultView: View

    // Views phòng chờ / tìm trận
    private lateinit var tvLobbyBadge: TextView
    private lateinit var tvLobbyRoomCode: TextView
    private lateinit var tvLobbyQuizInfo: TextView
    private lateinit var tvLobbyPlayers: TextView
    private lateinit var tvLobbyStatus: TextView
    private lateinit var progressLobby: ProgressBar
    private lateinit var btnCancelRoom: Button

    // Views làm bài
    private lateinit var adapter: ExamQuestionAdapter
    private lateinit var layoutManager: LinearLayoutManager
    private lateinit var recyclerView: RecyclerView
    private lateinit var tvExamTitle: TextView
    private lateinit var tvExamProgress: TextView
    private lateinit var tvExamTimer: TextView
    private lateinit var progressExam: ProgressBar
    private lateinit var btnSubmitExam: Button
    private lateinit var tvLiveMyScore: TextView
    private lateinit var tvLiveOppScore: TextView
    private var btnPrev: Button? = null
    private var btnNext: Button? = null
    private var btnOverview: Button? = null

    // Views kết quả
    private lateinit var tvPvpVerdictBanner: TextView
    private lateinit var tvPvpComparisonDetail: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        challengeId = intent.getStringExtra(EXTRA_CHALLENGE_ID).orEmpty()
        if (challengeId.isBlank() || auth.currentUser == null) {
            finish()
            return
        }

        val rootFrame = FrameLayout(this).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        lobbyView = buildLobbyView()
        examView = buildSynchronizedExamView()
        resultView = LayoutInflater.from(this).inflate(R.layout.activity_exam_result, rootFrame, false).apply {
            visibility = View.GONE
        }
        injectPvpResultCard(resultView)

        rootFrame.addView(examView)
        rootFrame.addView(resultView)
        rootFrame.addView(lobbyView)
        setContentView(rootFrame)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleExitAttempt()
            }
        })

        startObservingRoom()
    }

    // 1. GIAO DIỆN PHÒNG CHỜ / TÌM ĐỐI THỦ NGẪU NHIÊN
    private fun buildLobbyView(): LinearLayout {
        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#F5F7FC"))
            setPadding(36, 48, 36, 48)
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val cardBg = GradientDrawable().apply {
            setColor(Color.WHITE)
            cornerRadius = 32f
            setStroke(2, Color.parseColor("#DCE6FF"))
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = cardBg
            setPadding(36, 40, 36, 40)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        tvLobbyBadge = TextView(this).apply {
            text = "⚔️ PHÒNG CHỜ THÁCH ĐẤU ONLINE"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#2455E8"))
            gravity = Gravity.CENTER
        }
        card.addView(tvLobbyBadge)

        tvLobbyRoomCode = TextView(this).apply {
            text = "Đang kết nối..."
            textSize = 24f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E3558"))
            gravity = Gravity.CENTER
            setPadding(0, 14, 0, 8)
        }
        card.addView(tvLobbyRoomCode)

        tvLobbyQuizInfo = TextView(this).apply {
            text = "Đang tải thông tin đề thi..."
            textSize = 14f
            setTextColor(Color.parseColor("#66758A"))
            gravity = Gravity.CENTER
        }
        card.addView(tvLobbyQuizInfo)

        tvLobbyPlayers = TextView(this).apply {
            text = ""
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#1E3558"))
            gravity = Gravity.CENTER
            setPadding(0, 26, 0, 20)
        }
        card.addView(tvLobbyPlayers)

        progressLobby = ProgressBar(this)
        card.addView(progressLobby)

        tvLobbyStatus = TextView(this).apply {
            text = "Đang chờ đối thủ vào phòng..."
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#0C796F"))
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 26)
        }
        card.addView(tvLobbyStatus)

        btnCancelRoom = Button(this).apply {
            text = "Rời phòng / Hủy"
            isAllCaps = false
            setOnClickListener { handleExitAttempt() }
        }
        card.addView(btnCancelRoom)
        wrapper.addView(card)
        return wrapper
    }

    private fun buildSynchronizedExamView(): View {
        val view = LayoutInflater.from(this).inflate(R.layout.activity_do_exam, null, false).apply {
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        tvExamTitle = view.findViewById(R.id.tvExamTitle)
        tvExamProgress = view.findViewById(R.id.tvExamProgress)
        tvExamTimer = view.findViewById(R.id.tvExamTimer)
        progressExam = view.findViewById(R.id.progressExam)
        btnSubmitExam = view.findViewById(R.id.btnSubmitExam)
        btnSubmitExam.visibility = View.GONE

        val rootLinear = view as LinearLayout
        val pvpHudBg = GradientDrawable().apply {
            setColor(Color.parseColor("#1E3558"))
            cornerRadius = 20f
        }
        val pvpHudBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = pvpHudBg
            setPadding(24, 14, 24, 14)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 10, 0, 0) }
        }

        tvLiveMyScore = TextView(this).apply {
            text = "👤 Bạn: 0/0 (0.0đ)"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        tvLiveOppScore = TextView(this).apply {
            text = "⚔️ Đối thủ: 0/0 (0.0đ)"
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#93C5FD"))
            gravity = Gravity.END
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        }

        pvpHudBar.addView(tvLiveMyScore)
        pvpHudBar.addView(tvLiveOppScore)
        rootLinear.addView(pvpHudBar, 1)

        adapter = ExamQuestionAdapter { questionId, optionKey ->
            if (!isMatchPlaying) return@ExamQuestionAdapter
            if (selectedAnswers[questionId] != optionKey) {
                selectedAnswers[questionId] = optionKey
                adapter.updateAnswers(selectedAnswers)
                tvExamProgress.text = "Đã chọn: ${selectedAnswers.size}/${examQuestions.size} câu"
                syncMyProgressToRoom()
            }
        }

        layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        val snapHelper = PagerSnapHelper()

        recyclerView = view.findViewById<RecyclerView>(R.id.rvExamQuestions).apply {
            layoutManager = this@LiveChallengeActivity.layoutManager
            adapter = this@LiveChallengeActivity.adapter
            snapHelper.attachToRecyclerView(this)

            addOnChildAttachStateChangeListener(object : RecyclerView.OnChildAttachStateChangeListener {
                override fun onChildViewAttachedToWindow(child: View) {
                    if (child.layoutParams.width != ViewGroup.LayoutParams.MATCH_PARENT) {
                        child.layoutParams = child.layoutParams.apply {
                            width = ViewGroup.LayoutParams.MATCH_PARENT
                        }
                    }
                }

                override fun onChildViewDetachedFromWindow(child: View) = Unit
            })

            addOnScrollListener(object : RecyclerView.OnScrollListener() {
                override fun onScrollStateChanged(rv: RecyclerView, newState: Int) {
                    if (newState == RecyclerView.SCROLL_STATE_IDLE) {
                        val snapped = snapHelper.findSnapView(this@LiveChallengeActivity.layoutManager) ?: return
                        val pos = this@LiveChallengeActivity.layoutManager.getPosition(snapped)
                        if (pos != RecyclerView.NO_POSITION && pos != currentQuestionIndex) {
                            currentQuestionIndex = pos
                            updateNavigatorUi()
                        }
                    }
                }
            })
        }

        val rvIndex = rootLinear.indexOfChild(recyclerView)
        val navBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(16, 8, 16, 8)
            setBackgroundColor(Color.parseColor("#EEF3FF"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 10, 0, 0) }
        }

        val prevButton = Button(this).apply {
            text = "◀ Trước"
            textSize = 13f
            isAllCaps = false
            setOnClickListener {
                if (examQuestions.isEmpty() || currentQuestionIndex <= 0) return@setOnClickListener
                currentQuestionIndex -= 1
                recyclerView.smoothScrollToPosition(currentQuestionIndex)
                updateNavigatorUi()
            }
        }
        btnPrev = prevButton

        val overviewBtn = Button(this).apply {
            text = "Tổng quan"
            textSize = 13f
            isAllCaps = false
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                setMargins(8, 0, 8, 0)
            }
            setOnClickListener { showQuestionOverviewDialog() }
        }
        btnOverview = overviewBtn

        val nextButton = Button(this).apply {
            text = "Sau ▶"
            textSize = 13f
            isAllCaps = false
            setOnClickListener {
                if (examQuestions.isEmpty() || currentQuestionIndex >= examQuestions.size - 1) return@setOnClickListener
                currentQuestionIndex += 1
                recyclerView.smoothScrollToPosition(currentQuestionIndex)
                updateNavigatorUi()
            }
        }
        btnNext = nextButton

        navBar.addView(prevButton)
        navBar.addView(overviewBtn)
        navBar.addView(nextButton)
        rootLinear.addView(navBar, rvIndex)

        btnSubmitExam.setOnClickListener { confirmSubmitMatch() }
        return view
    }

    private fun updateNavigatorUi() {
        val total = examQuestions.size
        if (total == 0) {
            btnOverview?.text = "Tổng quan"
            btnPrev?.isEnabled = false
            btnNext?.isEnabled = false
            btnSubmitExam.visibility = View.GONE
            return
        }
        val safeIdx = currentQuestionIndex.coerceIn(0, total - 1)
        currentQuestionIndex = safeIdx
        btnOverview?.text = "Câu ${safeIdx + 1}/$total • Tổng quan"
        btnPrev?.isEnabled = safeIdx > 0
        btnNext?.isEnabled = safeIdx < total - 1
        btnSubmitExam.visibility = if (safeIdx == total - 1) View.VISIBLE else View.GONE
    }

    private fun showQuestionOverviewDialog() {
        if (examQuestions.isEmpty()) return

        val answeredCount = selectedAnswers.size
        val unansweredCount = examQuestions.size - answeredCount

        val wrapper = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 20, 32, 16)
        }
        val legend = TextView(this).apply {
            text = "Đã trả lời: $answeredCount (Xanh)  •  Chưa trả lời: $unansweredCount (Xám)\nBấm vào số câu để chuyển nhanh:"
            textSize = 14f
            setPadding(0, 0, 0, 16)
        }
        wrapper.addView(legend)

        val grid = GridLayout(this).apply {
            columnCount = 5
        }
        var dialogRef: AlertDialog? = null

        examQuestions.forEachIndexed { idx, q ->
            val isAnswered = selectedAnswers.containsKey(q.id)
            val cell = Button(this).apply {
                text = "${idx + 1}"
                textSize = 13f
                setTextColor(if (isAnswered) Color.WHITE else Color.parseColor("#1E3558"))
                setBackgroundColor(
                    if (isAnswered) Color.parseColor("#2455E8") else Color.parseColor("#E2E8F0")
                )
                layoutParams = GridLayout.LayoutParams().apply {
                    width = 0
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(6, 6, 6, 6)
                }
                setOnClickListener {
                    currentQuestionIndex = idx
                    recyclerView.scrollToPosition(idx)
                    updateNavigatorUi()
                    dialogRef?.dismiss()
                }
            }
            grid.addView(cell)
        }

        wrapper.addView(ScrollView(this).apply { addView(grid) })

        dialogRef = AlertDialog.Builder(this)
            .setTitle("Tổng quan bài làm")
            .setView(wrapper)
            .setNegativeButton("Đóng", null)
            .show()
    }

    // 3. THẺ KẾT QUẢ THÁCH ĐẤU TRỰC TIẾP TRÊN MÀN HÌNH KẾT QUẢ
    private fun injectPvpResultCard(rootResult: View) {
        val summaryView = rootResult.findViewById<TextView>(R.id.tvResultSummary)
        val container = summaryView.parent as? LinearLayout ?: return
        val insertIdx = container.indexOfChild(summaryView) + 1

        val cardBg = GradientDrawable().apply {
            setColor(Color.parseColor("#F0F5FF"))
            cornerRadius = 24f
            setStroke(2, Color.parseColor("#BFDBFE"))
        }

        val pvpCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = cardBg
            setPadding(28, 22, 28, 22)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 16, 0, 16) }
        }

        tvPvpVerdictBanner = TextView(this).apply {
            text = "⏳ Đang chờ đối thủ hoàn thành..."
            textSize = 17f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#2455E8"))
            gravity = Gravity.CENTER
        }

        tvPvpComparisonDetail = TextView(this).apply {
            text = ""
            textSize = 14f
            setTextColor(Color.parseColor("#1E3558"))
            gravity = Gravity.CENTER
            setPadding(0, 10, 0, 0)
        }

        pvpCard.addView(tvPvpVerdictBanner)
        pvpCard.addView(tvPvpComparisonDetail)
        container.addView(pvpCard, insertIdx)
    }

    private fun startObservingRoom() {
        roomListener = challengeRepo.observeRoom(challengeId) { room ->
            if (isFinishing || isDestroyed) return@observeRoom
            if (room == null) {
                Toast.makeText(this, "Phòng thách đấu đã đóng.", Toast.LENGTH_SHORT).show()
                finish()
                return@observeRoom
            }

            currentRoom = room
            val myUid = auth.currentUser?.uid.orEmpty()
            val isChallenger = room.challengerId == myUid

            if (room.status == "CANCELLED") {
                stopSearchTicker()
                Toast.makeText(this, "Phòng thách đấu đã hủy.", Toast.LENGTH_SHORT).show()
                finish()
                return@observeRoom
            }

            tvLobbyQuizInfo.text = "${room.quizTitle} • ${room.totalQuestions} câu • ${room.durationMinutes} phút"

            if (room.isRandomMatch) {
                tvLobbyBadge.text = "⚡ GHÉP ĐỐI THỦ NGẪU NHIÊN (1vs1)"
                tvLobbyRoomCode.text = if (room.opponentId.isBlank()) "Đang quét người chơi..." else "Đã tìm thấy đối thủ!"
                val oppNameDisplay = room.opponentName.ifBlank { "🔍 Đang tìm..." }
                tvLobbyPlayers.text = "${room.challengerName}   ⚔️   $oppNameDisplay"
                btnCancelRoom.text = "Hủy tìm trận"

                if (room.status == "WAITING" && room.opponentId.isBlank() && !isSearchingRandom) {
                    isSearchingRandom = true
                    searchStartElapsedMs = SystemClock.elapsedRealtime()
                    searchHandler.post(searchTicker)
                }
            } else {
                tvLobbyBadge.text = "⚔️ PHÒNG CHỜ THÁCH ĐẤU ONLINE"
                tvLobbyRoomCode.text = "MÃ PHÒNG: #${room.roomCode}"
                val oppNameDisplay = room.opponentName.ifBlank { "⏳ Đang chờ đối thủ..." }
                tvLobbyPlayers.text = "${room.challengerName}   ⚔️   $oppNameDisplay"
                tvLobbyStatus.text = "Gửi mã #${room.roomCode} cho bạn bè để vào thi cùng lúc..."
                btnCancelRoom.text = "Rời phòng / Hủy"
            }

            if (examQuestions.isEmpty()) {
                loadQuestionsForRoom(room)
            }

            if ((room.status == "STARTING" || room.status == "PLAYING") &&
                room.opponentId.isNotBlank() &&
                !hasStartedCountdown &&
                !isMatchPlaying &&
                !hasSubmitted
            ) {
                stopSearchTicker()
                hasStartedCountdown = true
                beginSynchronizedCountdown(room, isChallenger)
            }

            if (isMatchPlaying || hasSubmitted) {
                val myScore = if (isChallenger) room.challengerScore else room.opponentScore
                val myAns = if (isChallenger) room.challengerAnswered else room.opponentAnswered
                val oppScore = if (isChallenger) room.opponentScore else room.challengerScore
                val oppAns = if (isChallenger) room.opponentAnswered else room.challengerAnswered
                val oppName = if (isChallenger) room.opponentName.ifBlank { "Đối thủ" } else room.challengerName

                tvLiveMyScore.text = String.format(
                    Locale.US,
                    "👤 Bạn: %d/%d (%.1fđ)",
                    myAns, room.totalQuestions, myScore
                )
                tvLiveOppScore.text = String.format(
                    Locale.US,
                    "⚔️ %s: %d/%d (%.1fđ)",
                    oppName, oppAns, room.totalQuestions, oppScore
                )
            }

            if (hasSubmitted) {
                renderRealTimeResultScreen(room, isChallenger)
            }
        }
    }

    private fun stopSearchTicker() {
        isSearchingRandom = false
        searchHandler.removeCallbacks(searchTicker)
    }

    private fun loadQuestionsForRoom(room: QuizChallenge) {
        val quizRef = db.collection("quizzes").document(room.quizId)
        quizRef.get().addOnSuccessListener { qDoc ->
            val parsedQuiz = qDoc.toObject(Quiz::class.java)?.copy(id = qDoc.id)
            loadedQuiz = parsedQuiz
            quizRef.collection("questions").get().addOnSuccessListener { snap ->
                val rawMap = snap.documents.associate { doc ->
                    doc.id to (doc.toObject(Question::class.java) ?: Question())
                }
                val order = room.questionOrder.ifEmpty { rawMap.keys.sorted() }
                val shuffleAns = parsedQuiz?.shuffleAnswers ?: false

                examQuestions = order.mapNotNull { qId ->
                    val q = rawMap[qId] ?: return@mapNotNull null
                    var opts = listOf(
                        ExamOption("A", q.optionA),
                        ExamOption("B", q.optionB),
                        ExamOption("C", q.optionC),
                        ExamOption("D", q.optionD)
                    )
                    if (shuffleAns) opts = opts.shuffled()
                    ExamQuestion(qId, q.text, opts, q.correctAnswer)
                }

                if (pendingStartAfterLoad && examQuestions.isNotEmpty() && !isMatchPlaying) {
                    pendingStartAfterLoad = false
                    enterLiveMatch(room)
                }
            }
        }
    }

    private fun beginSynchronizedCountdown(room: QuizChallenge, isChallenger: Boolean) {
        progressLobby.visibility = View.GONE
        btnCancelRoom.visibility = View.GONE

        val oppLabel = if (isChallenger) room.opponentName else room.challengerName
        startCountdownTimer = object : CountDownTimer(3200L, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                val sec = (millisUntilFinished / 1000L) + 1
                tvLobbyStatus.text = "Đã ghép cặp với $oppLabel! Bắt đầu sau ${sec}s..."
            }

            override fun onFinish() {
                if (isChallenger && room.status == "STARTING") {
                    challengeRepo.markPlaying(room.id)
                }
                if (examQuestions.isEmpty()) {
                    pendingStartAfterLoad = true
                    tvLobbyStatus.text = "Đang đồng bộ câu hỏi..."
                } else {
                    enterLiveMatch(room)
                }
            }
        }.start()
    }

    private fun enterLiveMatch(room: QuizChallenge) {
        isMatchPlaying = true
        matchStartElapsedMs = SystemClock.elapsedRealtime()

        lobbyView.visibility = View.GONE
        examView.visibility = View.VISIBLE

        tvExamTitle.text = room.quizTitle
        tvExamProgress.text = "Đã chọn: 0/${examQuestions.size} câu"
        btnSubmitExam.isEnabled = examQuestions.isNotEmpty()

        currentQuestionIndex = 0
        adapter.showQuestions(examQuestions, selectedAnswers)
        updateNavigatorUi()

        val totalMs = room.durationMinutes.coerceAtLeast(1) * 60_000L
        examTimer = object : CountDownTimer(totalMs, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                tvExamTimer.text = formatTime(millisUntilFinished)
            }

            override fun onFinish() {
                if (!hasSubmitted) {
                    Toast.makeText(this@LiveChallengeActivity, "Hết giờ làm bài!", Toast.LENGTH_SHORT).show()
                    finishAndSubmitMatch(timeUp = true)
                }
            }
        }.start()
    }

    private fun calculateCurrentScore(): Pair<Int, Double> {
        val total = examQuestions.size.coerceAtLeast(1)
        val answered = examQuestions.count { !selectedAnswers[it.id].isNullOrBlank() }
        val correct = examQuestions.count { q ->
            selectedAnswers[q.id] == q.correctAnswer
        }
        val score = kotlin.math.round(correct * 1000.0 / total) / 100.0
        return answered to score
    }

    private fun syncMyProgressToRoom() {
        val room = currentRoom ?: return
        val myUid = auth.currentUser?.uid ?: return
        val isChallenger = room.challengerId == myUid
        val (answered, score) = calculateCurrentScore()
        challengeRepo.updateLiveProgress(room.id, isChallenger, answered, score)
    }

    private fun confirmSubmitMatch() {
        if (hasSubmitted || examQuestions.isEmpty()) return
        val unanswered = (examQuestions.size - selectedAnswers.size).coerceAtLeast(0)
        val message = if (unanswered > 0) {
            "⚠️ Cảnh báo: Bạn còn $unanswered/${examQuestions.size} câu chưa trả lời!\n\nBạn có chắc chắn muốn nộp bài ngay?"
        } else {
            "Bạn đã trả lời đầy đủ ${selectedAnswers.size}/${examQuestions.size} câu. Bạn muốn nộp bài ngay?"
        }

        AlertDialog.Builder(this)
            .setTitle("Xác nhận nộp bài")
            .setMessage(message)
            .setNegativeButton("Làm tiếp", null)
            .setPositiveButton("Nộp bài") { _, _ -> finishAndSubmitMatch(timeUp = false) }
            .show()
    }

    private fun finishAndSubmitMatch(timeUp: Boolean) {
        if (hasSubmitted) return
        hasSubmitted = true
        isMatchPlaying = false
        examTimer?.cancel()

        val room = currentRoom ?: return
        val user = auth.currentUser ?: return
        val isChallenger = room.challengerId == user.uid

        val total = examQuestions.size.coerceAtLeast(1)
        val answered = examQuestions.count { !selectedAnswers[it.id].isNullOrBlank() }
        val correct = examQuestions.count { q -> selectedAnswers[q.id] == q.correctAnswer }
        val unanswered = (total - answered).coerceAtLeast(0)
        val wrong = (answered - correct).coerceAtLeast(0)
        val score = kotlin.math.round(correct * 1000.0 / total) / 100.0
        val durationSec = ((SystemClock.elapsedRealtime() - matchStartElapsedMs) / 1000L).coerceAtLeast(1L)

        examView.visibility = View.GONE
        resultView.visibility = View.VISIBLE

        val resultDoc = db.collection("results").document()
        val resultId = resultDoc.id
        val displayName = user.displayName?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore("@")
            ?: "Học sinh"

        resultDoc.set(
            mapOf(
                "id" to resultId,
                "quizId" to room.quizId,
                "quizTitle" to room.quizTitle,
                "topicName" to room.topicName,
                "rankingEnabled" to (loadedQuiz?.rankingEnabled ?: true),
                "teacherUid" to (loadedQuiz?.ownerId.orEmpty()),
                "userId" to user.uid,
                "userName" to displayName,
                "score" to score,
                "correctCount" to correct,
                "wrongCount" to wrong,
                "unansweredCount" to unanswered,
                "totalQuestions" to total,
                "answeredCount" to answered,
                "durationSeconds" to durationSec,
                "timeUp" to timeUp,
                "submittedAt" to FieldValue.serverTimestamp()
            )
        )

        runCatching {
            ExamReviewStore.save(
                context = this,
                resultId = resultId,
                title = room.quizTitle,
                questions = examQuestions,
                answers = selectedAnswers,
                timeUp = timeUp,
                quizId = room.quizId
            )
        }

        val mins = durationSec / 60
        val secs = durationSec % 60
        val timeText = String.format(Locale.US, "%02d:%02d", mins, secs)

        resultView.findViewById<TextView>(R.id.tvResultTitle).text = room.quizTitle
        resultView.findViewById<TextView>(R.id.tvResultHeading).text =
            if (timeUp) getString(R.string.exam_result_time_up)
            else getString(R.string.exam_result_success)
        resultView.findViewById<TextView>(R.id.tvResultScore).text =
            getString(R.string.exam_result_score_format, score)
        resultView.findViewById<TextView>(R.id.tvResultSummary).text =
            "Đúng: $correct/$total  •  Sai: $wrong  •  Chưa làm: $unanswered\nThời gian làm bài: $timeText"

        val btnBackHome = resultView.findViewById<Button>(R.id.btnBackHome)
        (btnBackHome.parent as? LinearLayout)?.let { container ->
            val btnReview = Button(this).apply {
                text = "Xem chi tiết bài làm"
                setOnClickListener {
                    startActivity(
                        Intent(this@LiveChallengeActivity, ExamReviewActivity::class.java)
                            .putExtra(ExamReviewActivity.EXTRA_RESULT_ID, resultId)
                    )
                }
            }
            container.addView(btnReview, container.indexOfChild(btnBackHome))

            if (room.quizId.isNotBlank()) {
                val btnRate = Button(this).apply {
                    text = "★ Đánh giá & Bình luận bộ đề"
                    setOnClickListener { showRatingDialog(room.quizId, room.topicName) }
                }
                container.addView(btnRate, container.indexOfChild(btnBackHome))
            }
        }
        btnBackHome.setOnClickListener { finish() }

        challengeRepo.submitPlayerResult(
            challengeId = room.id,
            isChallenger = isChallenger,
            answeredCount = answered,
            finalScore = score,
            durationSeconds = durationSec
        ) {
            currentRoom?.let { renderRealTimeResultScreen(it, isChallenger) }
        }
    }

    private fun renderRealTimeResultScreen(room: QuizChallenge, isChallenger: Boolean) {
        val myName = if (isChallenger) room.challengerName else room.opponentName
        val myScore = if (isChallenger) room.challengerScore else room.opponentScore
        val myDur = if (isChallenger) room.challengerDuration else room.opponentDuration

        val oppName = if (isChallenger) room.opponentName.ifBlank { "Đối thủ" } else room.challengerName
        val oppScore = if (isChallenger) room.opponentScore else room.challengerScore
        val oppDur = if (isChallenger) room.opponentDuration else room.challengerDuration
        val oppDone = if (isChallenger) room.opponentDone else room.challengerDone
        val oppAns = if (isChallenger) room.opponentAnswered else room.challengerAnswered

        if (!oppDone) {
            tvPvpVerdictBanner.text = "⏳ Bạn đã nộp bài! Đang chờ $oppName..."
            tvPvpVerdictBanner.setTextColor(Color.parseColor("#2455E8"))
            tvPvpComparisonDetail.text = String.format(
                Locale.US,
                "%s (Bạn): %.1f điểm (%ds)\n%s đang thi trực tiếp: %d/%d câu (%.1f điểm)...",
                myName, myScore, myDur,
                oppName, oppAns, room.totalQuestions, oppScore
            )
            return
        }

        val verdict = when {
            myScore > oppScore -> "🏆 BẠN ĐÃ CHIẾN THẮNG!"
            oppScore > myScore -> "😢 BẠN ĐÃ THUA!"
            myDur < oppDur -> "🏆 BẠN THẮNG (NHANH HƠN)!"
            oppDur < myDur -> "😢 BẠN THUA (ĐỐI THỦ NHANH HƠN)!"
            else -> "🤝 HAI BẠN HÒA NHAU!"
        }
        tvPvpVerdictBanner.text = verdict
        tvPvpVerdictBanner.setTextColor(
            when {
                verdict.startsWith("🏆") -> Color.parseColor("#15803D")
                verdict.startsWith("🤝") -> Color.parseColor("#2455E8")
                else -> Color.parseColor("#B42318")
            }
        )

        tvPvpComparisonDetail.text = String.format(
            Locale.US,
            "👤 %s (Bạn): %.1f điểm • %d giây\n👤 %s (Đối thủ): %.1f điểm • %d giây",
            myName, myScore, myDur,
            oppName, oppScore, oppDur
        )
    }

    private fun showRatingDialog(quizId: String, topicName: String) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(48, 28, 48, 12)
        }

        val tvStarLabel = TextView(this).apply {
            text = "5/5 sao — Xuất sắc, rất bổ ích!"
            textSize = 14f
            setTypeface(null, Typeface.BOLD)
            setTextColor(Color.parseColor("#D97706"))
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 20)
        }

        val ratingBar = RatingBar(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            numStars = 5
            stepSize = 1f
            rating = 5f
            progressTintList = ColorStateList.valueOf(Color.parseColor("#F59E0B"))
            secondaryProgressTintList = ColorStateList.valueOf(Color.parseColor("#FDE68A"))
            setOnRatingBarChangeListener { _, value, _ ->
                tvStarLabel.text = when (value.toInt()) {
                    5 -> "5/5 sao — Xuất sắc, rất bổ ích!"
                    4 -> "4/5 sao — Đề hay, sát kiến thức"
                    3 -> "3/5 sao — Bình thường, tạm ổn"
                    2 -> "2/5 sao — Cần cải thiện thêm"
                    else -> "1/5 sao — Chưa đạt kỳ vọng"
                }
            }
        }

        val edtComment = EditText(this).apply {
            hint = "Chia sẻ cảm nhận hoặc góp ý của bạn về bộ đề..."
            textSize = 14f
            minLines = 3
            gravity = Gravity.TOP or Gravity.START
            setPadding(24, 20, 24, 20)
        }

        layout.addView(ratingBar)
        layout.addView(tvStarLabel)
        layout.addView(edtComment)

        AlertDialog.Builder(this)
            .setTitle("★ Đánh giá bộ đề")
            .setView(layout)
            .setPositiveButton("Gửi đánh giá") { _, _ ->
                val content = edtComment.text.toString().ifBlank { "Đề hay và sát kiến thức!" }
                ResultRepository().addComment(
                    quizId = quizId,
                    topicName = topicName,
                    rating = ratingBar.rating.toInt(),
                    content = content
                ) { res ->
                    res.onSuccess {
                        Toast.makeText(this, "Đã gửi đánh giá bộ đề!", Toast.LENGTH_SHORT).show()
                    }.onFailure {
                        Toast.makeText(this, "Lỗi gửi đánh giá: ${it.message}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            .setNegativeButton("Đóng", null)
            .show()
    }

    private fun handleExitAttempt() {
        val room = currentRoom
        if (hasSubmitted || room == null) {
            finish()
            return
        }

        val myUid = auth.currentUser?.uid.orEmpty()
        val isChallenger = room.challengerId == myUid

        if (!isMatchPlaying) {
            stopSearchTicker()
            if (isChallenger && room.status == "WAITING") {
                challengeRepo.cancelRoom(room.id)
            }
            finish()
            return
        }

        AlertDialog.Builder(this)
            .setTitle("Rời phòng thi?")
            .setMessage("Nếu rời màn hình, hệ thống sẽ chốt điểm hiện tại của bạn.")
            .setNegativeButton("Ở lại", null)
            .setPositiveButton("Nộp & Rời đi") { _, _ -> finishAndSubmitMatch(timeUp = false) }
            .show()
    }

    private fun formatTime(millis: Long): String {
        val seconds = (millis + 999L) / 1_000L
        val hours = seconds / 3_600L
        val minutes = (seconds % 3_600L) / 60L
        val secondPart = seconds % 60L
        return if (hours > 0) {
            String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, secondPart)
        } else {
            String.format(Locale.getDefault(), "%02d:%02d", minutes, secondPart)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        stopSearchTicker()
        roomListener?.remove()
        startCountdownTimer?.cancel()
        examTimer?.cancel()
        val room = currentRoom
        if (room != null && !isMatchPlaying && !hasSubmitted &&
            room.status == "WAITING" && room.challengerId == auth.currentUser?.uid
        ) {
            challengeRepo.cancelRoom(room.id)
        }
    }
}