package com.example.english12quiz.ui.auth

import android.util.Patterns
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.ViewModel
import com.example.english12quiz.data.repository.AuthRepository

data class AuthUiState(
    val loading: Boolean = false,
    val success: Boolean = false,
    val error: String? = null
)

class AuthViewModel(private val repository: AuthRepository) : ViewModel() {

    companion object {
        private val GMAIL_REGEX = Regex("^[a-zA-Z0-9._%+-]+@gmail\\.com$", RegexOption.IGNORE_CASE)

        fun validateGmail(rawEmail: String): String? {
            val email = rawEmail.trim()
            if (email.isEmpty()) {
                return "Vui lòng nhập địa chỉ Gmail"
            }
            if (email.contains(" ")) {
                return "Gmail không được chứa khoảng trắng"
            }
            if (!Patterns.EMAIL_ADDRESS.matcher(email).matches() || !GMAIL_REGEX.matches(email)) {
                return "Gmail không hợp lệ (phải có dạng tenban@gmail.com)"
            }
            val localPart = email.substringBefore("@")
            if (localPart.startsWith(".") || localPart.endsWith(".") || localPart.contains("..")) {
                return "Tên Gmail không hợp lệ (không được đặt dấu chấm ở đầu, cuối hoặc liền nhau)"
            }
            return null
        }
    }

    private val _state = MutableLiveData(AuthUiState())
    val state: LiveData<AuthUiState> = _state

    fun login(email: String, password: String) {
        if (_state.value?.loading == true) return
        val cleanEmail = email.trim()
        if (!isEmailValid(cleanEmail)) {
            _state.value = AuthUiState(error = "Email không hợp lệ")
            return
        }
        if (password.isBlank()) {
            _state.value = AuthUiState(error = "Vui lòng nhập mật khẩu")
            return
        }
        _state.value = AuthUiState(loading = true)
        repository.login(cleanEmail, password) { result ->
            _state.value = result.fold(
                onSuccess = { AuthUiState(success = true) },
                onFailure = { AuthUiState(error = it.localizedMessage ?: "Đăng nhập thất bại") }
            )
        }
    }

    fun register(name: String, email: String, password: String, confirm: String) {
        if (_state.value?.loading == true) return
        val cleanName = name.trim()
        val cleanEmail = email.trim()
        val gmailError = validateGmail(cleanEmail)

        when {
            cleanName.isBlank() -> _state.value = AuthUiState(error = "Vui lòng nhập họ tên")
            gmailError != null -> _state.value = AuthUiState(error = gmailError)
            password.length < 6 -> _state.value = AuthUiState(error = "Mật khẩu cần ít nhất 6 ký tự")
            password != confirm -> _state.value = AuthUiState(error = "Hai mật khẩu không khớp")
            else -> {
                _state.value = AuthUiState(loading = true)
                repository.register(cleanName, cleanEmail, password) { result ->
                    _state.value = result.fold(
                        onSuccess = { AuthUiState(success = true) },
                        onFailure = { AuthUiState(error = it.localizedMessage ?: "Đăng ký thất bại") }
                    )
                }
            }
        }
    }

    private fun isEmailValid(email: String): Boolean =
        email.isNotBlank() && Patterns.EMAIL_ADDRESS.matcher(email).matches()
}