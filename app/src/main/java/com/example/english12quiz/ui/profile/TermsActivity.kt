package com.example.english12quiz.ui.profile

import android.os.Bundle
import android.graphics.Color
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class TermsActivity : AppCompatActivity () {

    override fun onCreate (savedInstanceState: Bundle?) {
        super.onCreate (savedInstanceState)

        val root = LinearLayout (this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding (24, 24, 24, 24)
            setBackgroundColor(Color.rgb (245, 247, 252))
        }

        root.addView (TextView (this).apply {
            text = "Terms of Use"
            textSize = 25f
            setTextColor (Color.rgb (23, 35, 63))
            setTypeface (null, android.graphics.Typeface.BOLD)
        })

        val content = """
Welcome to English Learning & Quiz.

1. Acceptance of Terms

By accessing and using this application, you agree to comply with these Terms of Use.

2. Account Responsibilities

Users are responsible for maintaining the confidentiality of their login credentials.

3. Educational Purpose

This application provides English learning materials, quizzes and educational assessment tools.

4. User Conduct

Users must not misuse the application, attempt unauthorized access or interfere with its services.

5. Quiz Rules

Users should complete quizzes honestly and follow the instructions provided by teachers.

6. Account Termination

Users may request account deletion through Account Settings.

7. Changes to These Terms

The application administrator may update these terms when necessary.

8. Contact

For questions regarding these terms, contact the application administrator.

Last updated: November 2026.
        """.trimIndent ()

        root.addView (TextView (this).apply {
            text = content
            textSize = 15f
            setTextColor (Color.rgb (23, 35, 63))
            setLineSpacing (8f, 1f)
            setPadding (0, 20, 0, 20)
        })

        root.addView (TextView (this).apply {
            text = "← Back"
            textSize = 16f
            setTextColor (Color.rgb (36, 85, 232))
            setOnClickListener { finish () }
        })

        setContentView(ScrollView (this).apply {
            addView (root)
        })
    }
}
