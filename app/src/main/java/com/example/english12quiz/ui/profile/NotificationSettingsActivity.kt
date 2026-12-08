package com.example.english12quiz.ui.profile

import android.os.Bundle
import android.graphics.Color
import android.graphics.Typeface
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import com.example.english12quiz.R
import com.google.firebase.messaging.FirebaseMessaging

class NotificationSettingsActivity : AppCompatActivity () {

    companion object {
        private const val PREFS_NAME = "notification_settings"

        private const val KEY_PUSH = "push"
        private const val KEY_LEARNING = "learning"
        private const val KEY_NEWS = "news"
        private const val KEY_PROMOTION = "promotion"

        private const val PRIMARY_BLUE = 0xFF2455E8.toInt ()
        private const val TEXT_DARK = 0xFF17233F.toInt ()
        private const val TEXT_GRAY = 0xFF718096.toInt ()
        private const val BACKGROUND = 0xFFF5F7FC.toInt ()
        private const val DIVIDER_COLOR = 0xFFEBEFF7.toInt ()
    }

    private val prefs by lazy {
        getSharedPreferences (PREFS_NAME, MODE_PRIVATE)
    }

    private data class NotificationOption (
        val titleRes: Int,
        val descriptionRes: Int,
        val key: String,
        val topic: String?
    )

    private val options = listOf (
        NotificationOption (
            R.string.notification_push_title,
            R.string.notification_push_description,
            KEY_PUSH,
            null
        ),
        NotificationOption (
            R.string.notification_learning_title,
            R.string.notification_learning_description,
            KEY_LEARNING,
            "learning"
        ),
        NotificationOption (
            R.string.notification_news_title,
            R.string.notification_news_description,
            KEY_NEWS,
            "news"
        ),
        NotificationOption (
            R.string.notification_promotion_title,
            R.string.notification_promotion_description,
            KEY_PROMOTION,
            "promotion"
        )
    )

    override fun onCreate (savedInstanceState: Bundle?) {
        super.onCreate (savedInstanceState)

        buildScreen ()
        syncNotificationTopics ()
    }

    private fun buildScreen () {
        val root = LinearLayout (this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding (dp (24), dp (24), dp (24), dp (24))
            setBackgroundColor (BACKGROUND)
        }

        // Tiêu đề
        root.addView (
            TextView (this).apply {
                text = getString (R.string.notification_settings_title)
                textSize = 25f
                setTextColor (TEXT_DARK)
                setTypeface (null, Typeface.BOLD)
            }
        )

        // Mô tả
        root.addView (
            TextView (this).apply {
                text = getString (R.string.notification_settings_description)
                textSize = 14f
                setTextColor (TEXT_GRAY)
                setPadding (0, dp (8), 0, dp (20))
            }
        )

        // Danh sách cài đặt
        options.forEach { option ->

            val row = LinearLayout (this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding (dp (14), dp (18), dp (14), dp (18))
                setBackgroundColor(Color.WHITE)
            }

            val icon = when (option.key) {
                KEY_PUSH -> "🔔"
                KEY_LEARNING -> "📚"
                KEY_NEWS -> "📰"
                else -> "🏷️"
            }

            val text = TextView (this).apply {
                this.text = "$icon  ${getString (option.titleRes)}\n" +
                        getString (option.descriptionRes)

                textSize = 15f
                setTextColor (TEXT_DARK)

                layoutParams = LinearLayout.LayoutParams (
                    0,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    1f
                )
            }

            val toggle = SwitchCompat (this).apply {
                isChecked = prefs.getBoolean (option.key, true)

                setOnCheckedChangeListener { _, checked ->

                    // Lưu trạng thái
                    prefs.edit ()
                        .putBoolean (option.key, checked)
                        .apply ()

                    if (option.key == KEY_PUSH) {

                        // Bật hoặc tắt toàn bộ thông báo
                        if (checked) {
                            syncNotificationTopics ()
                        } else {
                            unsubscribeAllTopics ()
                        }

                    } else {

                        // Bật hoặc tắt từng loại thông báo
                        val topic = option.topic

                        if (topic != null) {
                            if (
                                checked &&
                                prefs.getBoolean (KEY_PUSH, true)
                            ) {
                                subscribeTopic (topic)
                            } else {
                                unsubscribeTopic (topic)
                            }
                        }
                    }
                }
            }

            row.addView (text)
            row.addView (toggle)

            root.addView (row)

            // Đường phân cách
            root.addView (
                View (this).apply {
                    setBackgroundColor (DIVIDER_COLOR)

                    layoutParams = LinearLayout.LayoutParams (
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp (1)
                    )
                }
            )
        }

        // Nút quay lại
        root.addView (
            TextView (this).apply {
                text = getString (R.string.notification_back)
                textSize = 16f
                setTextColor (PRIMARY_BLUE)
                setTypeface (null, Typeface.BOLD)
                setPadding (0, dp (24), 0, dp (12))

                setOnClickListener {
                    finish ()
                }
            }
        )

        val scrollView = ScrollView(this).apply {
            this.isFillViewport = true
            this.addView (root)
        }

        setContentView (scrollView)
    }

    // Đồng bộ các topic theo cài đặt hiện tại
    private fun syncNotificationTopics () {

        val pushEnabled = prefs.getBoolean (KEY_PUSH, true)

        options.forEach { option ->

            val topic = option.topic ?: return@forEach

            val categoryEnabled = prefs.getBoolean (option.key, true)

            if (pushEnabled && categoryEnabled) {
                subscribeTopic (topic)
            } else {
                unsubscribeTopic (topic)
            }
        }
    }

    // Đăng ký một topic
    private fun subscribeTopic (topic: String) {
        FirebaseMessaging.getInstance ()
            .subscribeToTopic (topic)
    }

    // Hủy đăng ký một topic
    private fun unsubscribeTopic (topic: String) {
        FirebaseMessaging.getInstance ()
            .unsubscribeFromTopic (topic)
    }

    // Hủy đăng ký tất cả các topic
    private fun unsubscribeAllTopics () {
        options.forEach { option ->
            option.topic?.let { topic ->
                unsubscribeTopic (topic)
            }
        }
    }

    // Chuyển dp sang pixel
    private fun dp (value: Int): Int {
        return (value * resources.displayMetrics.density).toInt ()
    }
}
