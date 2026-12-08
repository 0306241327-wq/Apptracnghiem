package com.example.english12quiz.ui

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.example.english12quiz.ui.admin.AdminDashboardActivity
import com.example.english12quiz.ui.auth.LoginActivity
import com.example.english12quiz.ui.student.StudentHomeActivity
import com.example.english12quiz.ui.teacher.TeacherDashboardActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import java.util.Locale

class RoleRouterActivity : AppCompatActivity() {

    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = FrameLayout(this)
        val progress = ProgressBar(this)

        root.addView(
            progress,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )

        setContentView(root)
        checkRole()
    }

    private fun checkRole() {
        val user = auth.currentUser
        if (user == null) {
            openScreen(LoginActivity::class.java)
            return
        }

        val isDefaultAdmin = user.email.equals(LoginActivity.ADMIN_EMAIL, ignoreCase = true)

        db.collection("users").document(user.uid).get()
            .addOnSuccessListener { document ->
                if (isFinishing || isDestroyed) return@addOnSuccessListener

                val role = document.getString("role")
                    ?.trim()
                    ?.lowercase(Locale.getDefault())
                    .orEmpty()

                if (role == "admin" || isDefaultAdmin) {
                    db.collection("users").document(user.uid).set(
                        mapOf(
                            "uid" to user.uid,
                            "email" to user.email.orEmpty(),
                            "fullName" to (document.getString("fullName") ?: "Admin"),
                            "role" to "admin",
                            "isLocked" to false
                        ),
                        SetOptions.merge()
                    ).addOnCompleteListener {
                        openScreen(AdminDashboardActivity::class.java)
                    }
                    return@addOnSuccessListener
                }

                if (!document.exists() || document.getBoolean("isDeleted") == true) {
                    auth.signOut()
                    Toast.makeText(
                        this,
                        "Tài khoản của bạn đã bị Quản trị viên xóa khỏi hệ thống!",
                        Toast.LENGTH_LONG
                    ).show()
                    openScreen(LoginActivity::class.java)
                    return@addOnSuccessListener
                }

                if (document.getBoolean("isLocked") == true) {
                    auth.signOut()
                    Toast.makeText(this, "Tài khoản của bạn đã bị Admin khóa!", Toast.LENGTH_LONG).show()
                    openScreen(LoginActivity::class.java)
                    return@addOnSuccessListener
                }

                db.collection("system_config").document("general").get()
                    .addOnSuccessListener { cfg ->
                        if (cfg.getBoolean("maintenanceMode") == true) {
                            val msg = cfg.getString("maintenanceMessage")
                                ?: "Hệ thống đang bảo trì nâng cấp. Vui lòng quay lại sau!"
                            auth.signOut()
                            Toast.makeText(this, "🛠️ $msg", Toast.LENGTH_LONG).show()
                            openScreen(LoginActivity::class.java)
                            return@addOnSuccessListener
                        }
                        routeNormalRole(role, user.uid)
                    }
                    .addOnFailureListener { routeNormalRole(role, user.uid) }
            }
            .addOnFailureListener { error ->
                if (!isFinishing && !isDestroyed) {
                    showRoleError("Không đọc được quyền tài khoản: ${error.message}")
                }
            }
    }

    private fun routeNormalRole(role: String, uid: String) {
        when (role) {
            "teacher" -> openScreen(TeacherDashboardActivity::class.java)
            "student" -> openScreen(StudentHomeActivity::class.java)
            else -> {
                showRoleError(
                    "Tài khoản chưa có quyền admin, teacher hoặc student trong Firestore. Hãy kiểm tra users/$uid"
                )
            }
        }
    }

    private fun showRoleError(message: String) {
        AlertDialog.Builder(this)
            .setTitle("Không xác định được vai trò")
            .setMessage(message)
            .setPositiveButton("Thử lại") { _, _ -> checkRole() }
            .setNegativeButton("Đăng xuất") { _, _ ->
                auth.signOut()
                openScreen(LoginActivity::class.java)
            }
            .setCancelable(false)
            .show()
    }

    private fun openScreen(target: Class<*>) {
        val intent = Intent(this, target).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
        finish()
    }
}