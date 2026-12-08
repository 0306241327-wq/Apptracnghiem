package com.example.english12quiz.utils

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

object LanguageManager {

    const val ENGLISH = "en"
    const val VIETNAMESE = "vi"

    /**
     * Chuyển đổi ngôn ngữ ứng dụng.
     */
    fun setLanguage (languageCode: String) {
        val supportedLanguage = when (languageCode) {
            ENGLISH -> ENGLISH
            VIETNAMESE -> VIETNAMESE
            else -> ENGLISH
        }

        AppCompatDelegate.setApplicationLocales (
            LocaleListCompat.forLanguageTags (supportedLanguage)
        )
    }

    /**
     * Lấy ngôn ngữ hiện tại của ứng dụng.
     */
    fun getCurrentLanguage (): String {
        val locales = AppCompatDelegate.getApplicationLocales()

        return if (locales.isEmpty) {
            Locale.getDefault ().language
        } else {
            locales[0]?.language ?: ENGLISH
        }
    }

    /**
     * Kiểm tra ứng dụng có đang sử dụng tiếng Việt không.
     */
    fun isVietnamese (): Boolean {
        return getCurrentLanguage () == VIETNAMESE
    }

    /**
     * Kiểm tra ứng dụng có đang sử dụng tiếng Anh không.
     */
    fun isEnglish (): Boolean {
        return getCurrentLanguage () == ENGLISH
    }
}