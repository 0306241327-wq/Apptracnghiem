package com.example.english12quiz.ui.profile

import android.os.Bundle
import android.graphics.Color
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class PrivacyActivity : AppCompatActivity () {

    override fun onCreate (savedInstanceState: Bundle?) {
        super.onCreate (savedInstanceState)

        val root = LinearLayout (this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding (24, 24, 24, 24)
            setBackgroundColor(Color.rgb (245, 247, 252))
        }

        root.addView (TextView (this).apply {
            text = "Data Privacy"
            textSize = 25f
            setTextColor (Color.rgb (23, 35, 63))
            setTypeface (null, android.graphics.Typeface.BOLD)
        })

        val content = """
Privacy Policy

1. Information We Collect

The application may collect:
• Name and email address.
• Account authentication information.
• Quiz attempts and learning results.
• Application preferences.

2. How We Use Information

Information is used to:
• Manage user accounts.
• Provide quizzes and learning services.
• Store learning progress.
• Improve application functionality.

3. Data Storage

Account and learning information may be stored using Firebase services.

4. Data Security

We use available security measures to protect account information. No online service can guarantee absolute security.

5. Data Sharing

Personal information should not be shared with unauthorized parties. Data processing is subject to the configuration of the application and its service providers.

6. Account Deletion

Users can request account deletion through Account Settings. Some records may require separate deletion according to applicable retention requirements.

7. Contact

For privacy questions, contact the application administrator.

Last updated: November 2026.
        """.trimIndent ()

        root.addView (TextView (this).apply {
            text = content
            textSize = 15f
            setTextColor(Color.rgb (23, 35, 63))
            setLineSpacing (8f, 1f)
            setPadding (0, 20, 0, 20)
        })

        root.addView (TextView (this).apply {
            text = "← Back"
            textSize = 16f
            setTextColor (Color.rgb (36, 85, 232))
            setOnClickListener { finish () }
        })

        setContentView (ScrollView (this).apply {
            addView (root)
        })
    }
}
