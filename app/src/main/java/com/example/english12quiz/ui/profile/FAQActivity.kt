package com.example.english12quiz.ui.profile

import android.os.Bundle
import android.graphics.Color
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class FAQActivity : AppCompatActivity () {

    private val questions = listOf (
        "How do I create an account?" to
                "Open the registration screen, enter your name, email and password, then submit the form.",

        "How do I take a quiz?" to
                "Go to the Quizzes section, select an available quiz and press Start.",

        "Where can I see my results?" to
                "Open the Results section to review your scores and previous attempts.",

        "Can I change my profile information?" to
                "Yes. Open your Profile and select the edit option.",

        "How do I reset my password?" to
                "Open Account Settings and select Change Password. You may need to verify your identity.",

        "How do I contact support?" to
                "Contact the application administrator for technical support."
    )

    override fun onCreate (savedInstanceState: Bundle?) {
        super.onCreate (savedInstanceState)

        val root = LinearLayout (this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding (24, 24, 24, 24)
            setBackgroundColor(Color.rgb (245, 247, 252))
        }

        root.addView (TextView (this).apply {
            text = "Frequently Asked Questions"
            textSize = 24f
            setTextColor (Color.rgb (23, 35, 63))
            setTypeface (null, android.graphics.Typeface.BOLD)
        })

        root.addView (TextView (this).apply {
            text = "Find answers to common questions."
            textSize = 14f
            setTextColor (Color.GRAY)
            setPadding (0, 8, 0, 20)
        })

        questions.forEachIndexed { index, pair ->

            val button = Button (this).apply {
                text = "❔  ${pair.first}"
                textSize = 14f
                setTextColor (Color.rgb (23, 35, 63))
                setBackgroundColor (Color.WHITE)
                gravity = android.view.Gravity.CENTER_VERTICAL
            }

            button.setOnClickListener {
                android.app.AlertDialog.Builder (this)
                    .setTitle (pair.first)
                    .setMessage (pair.second)
                    .setPositiveButton ("Got it", null)
                    .show ()
            }

            root.addView (button)

            root.addView (TextView (this).apply {
                text = ""
                height = 8
            })
        }

        root.addView (TextView (this).apply {
            text = "← Back"
            textSize = 16f
            setTextColor (Color.rgb (36, 85, 232))
            setPadding (0, 20, 0, 12)
            setOnClickListener { finish () }
        })

        setContentView (ScrollView (this).apply {
            addView (root)
        })
    }
}
