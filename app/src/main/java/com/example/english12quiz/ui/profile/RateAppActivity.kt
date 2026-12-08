package com.example.english12quiz.ui.profile

import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class RateAppActivity : AppCompatActivity() {

    private var selectedRating = 0

    private val blue = Color.rgb(36, 85, 232)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
    }

    private fun buildScreen() {

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 40, 24, 24)
            setBackgroundColor(Color.rgb(245, 247, 252))
        }

        root.addView(TextView(this).apply {
            text = "⭐"
            textSize = 55f
        })

        root.addView(TextView(this).apply {
            text = "Enjoying our app?"
            textSize = 25f
            setTextColor(Color.rgb(23, 35, 63))
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
        })

        root.addView(TextView(this).apply {
            text = "Your feedback helps us improve your learning experience."
            textSize = 15f
            setTextColor(Color.GRAY)
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 24)
        })

        val stars = TextView(this).apply {
            textSize = 36f
            gravity = Gravity.CENTER
            text = "☆ ☆ ☆ ☆ ☆"
        }

        root.addView(stars)

        fun updateStars() {
            stars.text = (1..5).joinToString(" ") {
                if (it <= selectedRating) "★" else "☆"
            }
            stars.setTextColor(Color.rgb(255, 175, 40))
        }

        stars.setOnClickListener {
            selectedRating =
                if (selectedRating >= 5) 1 else selectedRating + 1
            updateStars()
        }

        root.addView(TextView(this).apply {
            text = "Tap to select your rating"
            textSize = 13f
            setTextColor(Color.GRAY)
            setPadding(0, 8, 0, 20)
        })

        val feedback = EditText(this).apply {
            hint = "Write your feedback (optional)"
            minLines = 4
            gravity = Gravity.TOP
            setPadding(14, 14, 14, 14)
            setBackgroundColor(Color.WHITE)
        }

        root.addView(
            feedback,
            LinearLayout.LayoutParams(-1, -2)
        )

        val submit = Button(this).apply {
            text = "Submit Review"
            setTextColor(Color.WHITE)
            setBackgroundTintList(
                android.content.res.ColorStateList.valueOf(blue)
            )
        }

        root.addView(submit)

        submit.setOnClickListener {

            if (selectedRating == 0) {
                Toast.makeText(
                    this,
                    "Please select a star rating",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            // The review is collected locally for now.
            Toast.makeText(
                this,
                "Thank you for your $selectedRating-star rating!",
                Toast.LENGTH_LONG
            ).show()

            finish()
        }

        root.addView(TextView(this).apply {
            text = "← Back"
            textSize = 16f
            setTextColor(blue)
            setPadding(0, 24, 0, 12)
            setOnClickListener { finish() }
        })

        setContentView(ScrollView(this).apply {
            addView(root)
        })
    }
}
