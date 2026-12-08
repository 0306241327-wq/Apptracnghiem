package com.example.english12quiz.ui.auth

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.toColorInt
import androidx.lifecycle.ViewModelProvider
import com.example.english12quiz.R
import com.example.english12quiz.data.repository.FirebaseAuthRepository
import com.example.english12quiz.ui.RoleRouterActivity
import com.example.english12quiz.ui.admin.AdminDashboardActivity
import com.example.english12quiz.utils.EdgeCaseHelper
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.util.Locale

class LoginActivity : AppCompatActivity() {

    companion object {
        const val ADMIN_EMAIL = "admin.english12@gmail.com"
    }

    private lateinit var viewModel: AuthViewModel
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_login)

        EdgeCaseHelper.attachOfflineBanner(this)

        viewModel = ViewModelProvider(
            this,
            AuthViewModelFactory(FirebaseAuthRepository())
        )[AuthViewModel::class.java]

        val email = findViewById<EditText>(R.id.etEmail)
        val password = findViewById<EditText>(R.id.etPassword)
        val loginButton = findViewById<Button>(R.id.btnLogin)
        val progress = findViewById<ProgressBar>(R.id.progressLogin)
        val tvOpenRegister = findViewById<TextView>(R.id.tvOpenRegister)

        loginButton.setOnClickListener {
            val emailText = email.text.toString().trim()
            val passwordText = password.text.toString()

            if (emailText.isEmpty()) {
                email.error = "Vui lòng nhập email"
                email.requestFocus()
                return@setOnClickListener
            }

            if (passwordText.isEmpty()) {
                password.error = "Vui lòng nhập mật khẩu"
                password.requestFocus()
                return@setOnClickListener
            }

            viewModel.login(emailText, passwordText)
        }

        tvOpenRegister.setOnClickListener {
            startActivity(Intent(this, RegisterActivity::class.java))
        }

        setupForgotPasswordAction(tvOpenRegister)

        viewModel.state.observe(this) { state ->
            progress.visibility = if (state.loading) View.VISIBLE else View.GONE
            loginButton.isEnabled = !state.loading

            state.error?.let { error ->
                Toast.makeText(this, error, Toast.LENGTH_LONG).show()
            }

            if (state.success) {
                verifyAccountAndRoute(progress, loginButton)
            }
        }
    }

    private fun setupForgotPasswordAction(tvOpenRegister: TextView) {
        val existingId = resources.getIdentifier("tvForgotPassword", "id", packageName)
        if (existingId != 0) {
            findViewById<View>(existingId)?.setOnClickListener {
                EdgeCaseHelper.showForgotPasswordDialog(this)
            }
            return
        }

        val parent = tvOpenRegister.parent as? LinearLayout ?: return
        val forgotTag = "dynamic_forgot_password_btn"
        if (parent.findViewWithTag<View>(forgotTag) != null) return

        val tvForgot = TextView(this).apply {
            tag = forgotTag
            text = "🔑 Quên mật khẩu?"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor("#2455E8".toColorInt())
            setPadding(16, 20, 16, 8)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener {
                EdgeCaseHelper.showForgotPasswordDialog(this@LoginActivity)
            }
        }
        parent.addView(tvForgot)
    }

    private fun verifyAccountAndRoute(progress: ProgressBar, loginButton: Button) {
        val user = auth.currentUser ?: return
        progress.visibility = View.VISIBLE
        loginButton.isEnabled = false

        val isDefaultAdmin = user.email.equals(ADMIN_EMAIL, ignoreCase = true)

        db.collection("users").document(user.uid).get()
            .addOnSuccessListener { doc ->
                val role = doc.getString("role")
                    ?.trim()
                    ?.lowercase(Locale.getDefault())
                    .orEmpty()

                if (role == "admin" || isDefaultAdmin) {
                    db.collection("users").document(user.uid).set(
                        mapOf(
                            "uid" to user.uid,
                            "email" to user.email.orEmpty(),
                            "fullName" to (doc.getString("fullName") ?: "Admin"),
                            "role" to "admin",
                            "isLocked" to false
                        ),
                        SetOptions.merge()
                    ).addOnCompleteListener {
                        openAdminDashboard()
                    }
                    return@addOnSuccessListener
                }

                if (doc.getBoolean("isLocked") == true) {
                    auth.signOut()
                    progress.visibility = View.GONE
                    loginButton.isEnabled = true
                    Toast.makeText(
                        this,
                        "Tài khoản của bạn đã bị Admin khóa! Vui lòng liên hệ Quản trị viên.",
                        Toast.LENGTH_LONG
                    ).show()
                    return@addOnSuccessListener
                }

                db.collection("system_config").document("general").get()
                    .addOnSuccessListener { cfg ->
                        if (cfg.getBoolean("maintenanceMode") == true) {
                            val msg = cfg.getString("maintenanceMessage")
                                ?: "Hệ thống đang bảo trì nâng cấp. Vui lòng quay lại sau!"
                            auth.signOut()
                            progress.visibility = View.GONE
                            loginButton.isEnabled = true
                            Toast.makeText(this, "🛠️ $msg", Toast.LENGTH_LONG).show()
                        } else {
                            openRoleRouter()
                        }
                    }
                    .addOnFailureListener { openRoleRouter() }
            }
            .addOnFailureListener {
                if (isDefaultAdmin) openAdminDashboard() else openRoleRouter()
            }
    }

    private fun openAdminDashboard() {
        val intent = Intent(this, AdminDashboardActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }

    private fun openRoleRouter() {
        val intent = Intent(this, RoleRouterActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }
}