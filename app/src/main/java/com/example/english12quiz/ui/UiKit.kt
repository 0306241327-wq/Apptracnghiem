package com.example.english12quiz.ui

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

object UiKit {
    private fun dp (context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt ()

    fun toast (context: Context, message: String) {
        Toast.makeText (context, message, Toast.LENGTH_SHORT).show ()
    }

    fun text (context: Context, value: String, size: Float = 16f, bold: Boolean = false): TextView =
        TextView (context).apply {
            text = value
            textSize = size
            setTextColor (Color.rgb (31, 45, 65))
            if (bold) setTypeface (null, Typeface.BOLD)
            setPadding (0, dp(context, 6), 0, dp(context, 6))
        }

    fun card (context: Context): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding (dp (context, 16), dp(context, 12), dp (context, 16), dp(context, 12))
        background = GradientDrawable ().apply {
            setColor (Color.WHITE)
            cornerRadius = dp(context, 12).toFloat ()
            setStroke (dp(context, 1), Color.rgb (225, 230, 239))
        }
        layoutParams = LinearLayout.LayoutParams (
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { setMargins (0, dp (context, 8), 0, dp (context, 8)) }
    }

    fun screen (activity: Activity, title: String): LinearLayout {
        val content = LinearLayout (activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding (dp (activity, 16), dp (activity, 24), dp(activity, 16), dp(activity, 24))
            setBackgroundColor(Color.rgb (245, 247, 252))
        }
        content.addView (text(activity, title, 22f, bold = true))
        val scroll = ScrollView (activity).apply { addView(content) }
        activity.setContentView (scroll)
        return content
    }

    fun formatScore (score: Double): String = String.format (Locale.US, "%.2f", score)

    fun formatDate (timestamp: Timestamp?): String = timestamp?.let {
        SimpleDateFormat("dd/MM/yyyy HH:mm", Locale ("vi", "VN")).format (it.toDate())
    } ?: "Chưa có thời gian"
}
