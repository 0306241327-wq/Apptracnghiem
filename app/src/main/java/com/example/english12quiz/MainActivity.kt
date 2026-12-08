package com.example.english12quiz

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.example.english12quiz.ui.auth.LoginActivity

class MainActivity : Activity () {

    override fun onCreate (savedInstanceState: Bundle?) {
        super.onCreate (savedInstanceState)

        // Mở màn hình đăng nhập
        val intent = Intent (this, LoginActivity::class.java)
        startActivity (intent)

        finish ()
    }
}
