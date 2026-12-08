package com.example.english12quiz.ui

import android.content.Intent
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.example.english12quiz.R
import com.example.english12quiz.ui.auth.LoginActivity
import com.google.firebase.auth.FirebaseAuth

class LoadingActivity : AppCompatActivity () {

    private val auth by lazy { FirebaseAuth.getInstance () }
    private var hasNavigated = false

    private val authListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        if (hasNavigated || isFinishing || isDestroyed) return@AuthStateListener
        hasNavigated = true

        val destination = if (firebaseAuth.currentUser == null) {
            LoginActivity::class.java
        } else {
            RoleRouterActivity::class.java
        }

        val next = Intent (this, destination).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity (next)
        finish ()
    }

    override fun onCreate (savedInstanceState: Bundle?) {
        super.onCreate (savedInstanceState)
        setContentView (R.layout.activity_loading)
    }

    override fun onStart () {
        super.onStart ()
        if (!hasNavigated) auth.addAuthStateListener (authListener)
    }

    override fun onStop () {
        auth.removeAuthStateListener (authListener)
        super.onStop ()
    }
}
