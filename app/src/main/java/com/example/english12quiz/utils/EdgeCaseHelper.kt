package com.example.english12quiz.utils

import android.content.Context
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.util.Patterns
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.graphics.toColorInt
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.google.firebase.auth.FirebaseAuth

object EdgeCaseHelper {

    /**
     * 1. Quên mật khẩu (Forgot Password) qua Firebase Auth
     * Gọi hàm này khi bấm nút "Quên mật khẩu?" ở LoginActivity
     */
    fun showForgotPasswordDialog(activity: AppCompatActivity) {
        val edtEmail = EditText(activity).apply {
            hint = "Nhập email tài khoản đã đăng ký..."
            setPadding(40, 32, 40, 32)
        }

        AlertDialog.Builder(activity)
            .setTitle("🔑 Khôi phục mật khẩu")
            .setMessage("Hệ thống sẽ gửi liên kết đặt lại mật khẩu vào hộp thư của bạn.")
            .setView(edtEmail)
            .setPositiveButton("Gửi email") { _, _ ->
                val email = edtEmail.text.toString().trim()
                if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                    Toast.makeText(activity, "Vui lòng nhập đúng định dạng email!", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                FirebaseAuth.getInstance().sendPasswordResetEmail(email)
                    .addOnSuccessListener {
                        Toast.makeText(
                            activity,
                            "Đã gửi email khôi phục tới $email. Vui lòng kiểm tra hộp thư (kể cả mục Spam)!",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    .addOnFailureListener { err ->
                        Toast.makeText(
                            activity,
                            "Không thể gửi email: ${err.localizedMessage}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    /**
     * 2. Thanh cảnh báo Mất kết nối mạng (Offline Banner) tự động bật/tắt theo thời gian thực
     * Gắn vào TakeExamActivity, StudentHomeActivity, TeacherDashboardActivity
     */
    fun attachOfflineBanner(
        activity: AppCompatActivity,
        customMessage: String = "⚠️ Mất kết nối mạng! Dữ liệu đang lưu tạm, vui lòng kiểm tra Wi-Fi/4G."
    ) {
        val decorView = activity.window.decorView as? FrameLayout ?: return
        val banner = TextView(activity).apply {
            text = customMessage
            textSize = 13f
            setTextColor(Color.WHITE)
            setBackgroundColor("#B42318".toColorInt())
            gravity = Gravity.CENTER
            setPadding(24, 18, 24, 18)
            visibility = if (isOnline(activity)) View.GONE else View.VISIBLE
            layoutParams = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP
            ).apply {
                topMargin = 72
            }
        }
        decorView.addView(banner)

        val cm = activity.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                activity.runOnUiThread { banner.visibility = View.GONE }
            }

            override fun onLost(network: Network) {
                activity.runOnUiThread { banner.visibility = View.VISIBLE }
            }
        }

        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        cm.registerNetworkCallback(request, callback)

        activity.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                runCatching { cm.unregisterNetworkCallback(callback) }
            }
        })
    }

    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * 3A. Chặn thoát ngang khi Học sinh đang làm bài thi (TakeExamActivity)
     */
    fun attachExamExitGuard(
        activity: AppCompatActivity,
        onConfirmedExit: () -> Unit
    ) {
        val showConfirm = {
            AlertDialog.Builder(activity)
                .setTitle("⚠️ Xác nhận thoát bài thi")
                .setMessage("Bạn đang trong thời gian làm bài! Nếu thoát giữa chừng, kết quả hiện tại sẽ không được lưu. Bạn chắc chắn muốn thoát?")
                .setPositiveButton("Thoát bài") { _, _ -> onConfirmedExit() }
                .setNegativeButton("Tiếp tục làm bài", null)
                .show()
        }

        activity.onBackPressedDispatcher.addCallback(activity, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                showConfirm()
            }
        })
    }

    /**
     * 3B. Hộp thoại xác nhận khi Giáo viên bấm "Xóa đề thi"
     */
    fun confirmDeleteQuiz(
        activity: AppCompatActivity,
        quizTitle: String,
        onConfirmedDelete: () -> Unit
    ) {
        AlertDialog.Builder(activity)
            .setTitle("🗑️ Xóa bộ đề thi")
            .setMessage("Bạn có chắc chắn muốn xóa đề \"$quizTitle\" cùng toàn bộ câu hỏi bên trong? Hành động này không thể hoàn tác.")
            .setPositiveButton("Xóa vĩnh viễn") { _, _ -> onConfirmedDelete() }
            .setNegativeButton("Hủy", null)
            .show()
    }
}