package com.example.english12quiz.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.ViewModelProvider
import com.example.english12quiz.R
import com.example.english12quiz.data.repository.FirebaseAuthRepository
import com.example.english12quiz.ui.student.StudentHomeActivity

class RegisterActivity : AppCompatActivity() {
    private lateinit var viewModel: AuthViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_register)

        viewModel = ViewModelProvider(
            this, AuthViewModelFactory(FirebaseAuthRepository())
        )[AuthViewModel::class.java]

        val name = findViewById<EditText>(R.id.etFullName)
        val email = findViewById<EditText>(R.id.etEmail)
        val password = findViewById<EditText>(R.id.etPassword)
        val confirm = findViewById<EditText>(R.id.etConfirmPassword)
        val registerButton = findViewById<Button>(R.id.btnRegister)
        val progress = findViewById<ProgressBar>(R.id.progressRegister)

        registerButton.setOnClickListener {
            val gmailError = AuthViewModel.validateGmail(email.text.toString())
            if (gmailError != null) {
                email.error = gmailError
                email.requestFocus()
                Toast.makeText(this, gmailError, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            viewModel.register(
                name.text.toString(),
                email.text.toString().trim(),
                password.text.toString(),
                confirm.text.toString()
            )
        }

        findViewById<TextView>(R.id.tvOpenLogin).setOnClickListener { finish() }

        viewModel.state.observe(this) { state ->
            progress.visibility = if (state.loading) View.VISIBLE else View.GONE
            registerButton.isEnabled = !state.loading
            state.error?.let { Toast.makeText(this, it, Toast.LENGTH_LONG).show() }
            if (state.success) {
                Toast.makeText(this, "Tạo tài khoản thành công", Toast.LENGTH_SHORT).show()
                startActivity(Intent(this, StudentHomeActivity::class.java))
                finishAffinity()
            }
        }
    }
}