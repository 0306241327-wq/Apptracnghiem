package com.example.english12quiz.ui.auth

import android.util.Patterns

object GmailValidator {
    private val GMAIL_REGEX = Regex("^[a-zA-Z0-9._%+-]+@gmail\\.com$", RegexOption.IGNORE_CASE)

    fun validate(rawEmail: String): String? {
        val email = rawEmail.trim()
        if (email.isEmpty()) {
            return "Vui lòng nhập địa chỉ Gmail."
        }
        if (email.contains(" ")) {
            return "Địa chỉ Gmail không được chứa khoảng trắng."
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches() || !GMAIL_REGEX.matches(email)) {
            return "Gmail không hợp lệ! Vui lòng nhập đúng định dạng tenban@gmail.com"
        }
        val localPart = email.substringBefore("@")
        if (localPart.startsWith(".") || localPart.endsWith(".") || localPart.contains("..")) {
            return "Tên tài khoản Gmail không hợp lệ (không được chứa dấu chấm liên tiếp hoặc ở đầu/cuối)."
        }
        return null
    }
}