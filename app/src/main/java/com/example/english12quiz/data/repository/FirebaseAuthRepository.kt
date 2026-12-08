package com.example.english12quiz.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

class FirebaseAuthRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) : AuthRepository {

    override fun login(email: String, password: String, callback: (Result<Unit>) -> Unit) {
        val cleanEmail = email.trim()
        auth.signInWithEmailAndPassword(cleanEmail, password)
            .addOnSuccessListener { authResult ->
                val user = authResult.user
                if (user == null) {
                    callback(Result.success(Unit))
                    return@addOnSuccessListener
                }
                ensureUserDocumentExists(user) {
                    callback(Result.success(Unit))
                }
            }
            .addOnFailureListener { e ->
                callback(Result.failure(Exception(mapAuthError(e))))
            }
    }

    override fun register(
        fullName: String,
        email: String,
        password: String,
        callback: (Result<Unit>) -> Unit
    ) {
        val cleanName = fullName.trim()
        val cleanEmail = email.trim()
        auth.createUserWithEmailAndPassword(cleanEmail, password)
            .addOnSuccessListener { authResult ->
                val user = authResult.user
                if (user == null) {
                    callback(Result.failure(IllegalStateException("Không tạo được người dùng")))
                    return@addOnSuccessListener
                }
                val profile = UserProfileChangeRequest.Builder()
                    .setDisplayName(cleanName)
                    .build()

                user.updateProfile(profile).addOnCompleteListener {
                    val userData = mapOf(
                        "uid" to user.uid,
                        "email" to cleanEmail,
                        "fullName" to cleanName.ifBlank { cleanEmail.substringBefore("@") },
                        "role" to "student",
                        "isLocked" to false
                    )
                    db.collection("users")
                        .document(user.uid)
                        .set(userData, SetOptions.merge())
                        .addOnCompleteListener {
                            callback(Result.success(Unit))
                        }
                }
            }
            .addOnFailureListener { e ->
                callback(Result.failure(Exception(mapAuthError(e))))
            }
    }

    /** Tự động tạo hồ sơ role = "student" trên Firestore nếu tài khoản chưa có. */
    private fun ensureUserDocumentExists(user: FirebaseUser, onDone: () -> Unit) {
        val userRef = db.collection("users").document(user.uid)
        userRef.get()
            .addOnSuccessListener { doc ->
                val existingRole = doc.getString("role").orEmpty()
                if (doc.exists() && existingRole.isNotBlank()) {
                    onDone()
                } else {
                    val email = user.email.orEmpty()
                    val name = user.displayName?.takeIf { it.isNotBlank() }
                        ?: email.substringBefore("@").ifBlank { "Học sinh" }
                    val defaultData = mapOf(
                        "uid" to user.uid,
                        "email" to email,
                        "fullName" to name,
                        "role" to "student",
                        "isLocked" to false
                    )
                    userRef.set(defaultData, SetOptions.merge())
                        .addOnCompleteListener { onDone() }
                }
            }
            .addOnFailureListener {
                onDone()
            }
    }

    private fun mapAuthError(e: Exception): String {
        val msg = e.message.orEmpty()
        return when {
            msg.contains("credential is incorrect", ignoreCase = true) ||
                    msg.contains("INVALID_LOGIN_CREDENTIALS", ignoreCase = true) ||
                    msg.contains("wrong-password", ignoreCase = true) ||
                    msg.contains("user-not-found", ignoreCase = true) ->
                "Email hoặc mật khẩu không chính xác."
            msg.contains("blocked all requests", ignoreCase = true) ->
                "Thiết bị tạm thời bị chặn do nhập sai nhiều lần. Vui lòng thử lại sau ít phút."
            msg.contains("already in use", ignoreCase = true) ->
                "Email này đã được đăng ký tài khoản."
            msg.contains("badly formatted", ignoreCase = true) ->
                "Định dạng email không hợp lệ."
            msg.contains("at least 6 characters", ignoreCase = true) ->
                "Mật khẩu phải có ít nhất 6 ký tự."
            else -> e.localizedMessage ?: "Xác thực thất bại, vui lòng thử lại."
        }
    }

    override fun currentDisplayName(): String? =
        auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
            ?: auth.currentUser?.email

    override fun signOut() {
        auth.signOut()
    }
}