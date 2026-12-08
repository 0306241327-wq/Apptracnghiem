package com.example.english12quiz.ui.teacher

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import com.example.english12quiz.R
import com.example.english12quiz.ui.auth.LoginActivity
import com.example.english12quiz.ui.profile.AvatarHelper
import com.example.english12quiz.ui.profile.InformationActivity
import com.example.english12quiz.ui.profile.NotificationSettingsActivity
import com.example.english12quiz.utils.LanguageManager
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import java.util.Locale

class TeacherProfileActivity : AppCompatActivity() {

    companion object {
        private const val PRIMARY_BLUE = "#2455E8"
        private const val TEXT_DARK = "#17233F"
        private const val TEXT_GRAY = "#718096"
        private const val LIGHT_BLUE = "#EAF0FF"

        private const val USERS_COLLECTION = "users"
        private const val ROLE_TEACHER = "teacher"
        private const val BIOMETRIC_PREFS = "biometric_prefs"
    }

    private val auth: FirebaseAuth by lazy {
        FirebaseAuth.getInstance()
    }

    private val db: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance()
    }

    private lateinit var tvAvatar: TextView
    private lateinit var tvName: TextView
    private lateinit var tvEmail: TextView
    private lateinit var tvRole: TextView

    private lateinit var btnEditName: Button
    private lateinit var btnLogout: Button

    private var currentName = "Teacher"
    private var currentAvatarBase64: String? = null
    private var isTeacher = false
    private var isSaving = false
    private var isDeleting = false

    private val pickAvatarLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri != null) {
                handleSelectedAvatar(uri)
            }
        }

    // ACTIVITY
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_teacher_profile)

        initializeViews()
        applyTheme()
        initializeActions()
        loadProfile()
    }

    override fun onResume() {
        super.onResume()

        if (::tvName.isInitialized) {
            loadProfile()
        }
    }

    // INITIALIZE VIEWS
    private fun initializeViews() {
        tvAvatar = findViewById(R.id.tvTeacherAvatar)
        tvName = findViewById(R.id.tvTeacherName)
        tvEmail = findViewById(R.id.tvTeacherEmail)
        tvRole = findViewById(R.id.tvTeacherRole)

        btnEditName = findViewById(R.id.btnEditTeacherName)
        btnLogout = findViewById(R.id.btnTeacherProfileLogout)
    }

    // CLICK ACTIONS
    private fun initializeActions() {

        // Đổi ảnh đại diện
        tvAvatar.setOnClickListener { showAvatarOptionsDialog() }
        (tvAvatar.parent as? LinearLayout)?.let { avatarCard ->
            val tvChangePhoto = TextView(this).apply {
                text = "📷 Đổi ảnh đại diện"
                textSize = 13f
                setTextColor(Color.parseColor(PRIMARY_BLUE))
                gravity = Gravity.CENTER
                setPadding(16, 10, 16, 4)
                setOnClickListener { showAvatarOptionsDialog() }
            }
            avatarCard.addView(tvChangePhoto, avatarCard.indexOfChild(tvAvatar) + 1)
        }

        // Back
        findViewById<TextView>(R.id.btnTeacherProfileBack)
            .setOnClickListener {
                finish()
            }

        // Edit display name
        btnEditName.setOnClickListener {
            if (isTeacher) {
                showEditNameDialog()
            }
        }

        // Logout
        btnLogout.setOnClickListener {
            confirmLogout()
        }

        // Biometric login
        findViewById<View>(R.id.btnTeacherBiometric)
            .setOnClickListener {
                toggleBiometricLogin()
            }

        // Change password
        findViewById<View>(R.id.btnTeacherChangePassword)
            .setOnClickListener {
                showChangePasswordDialog()
            }

        // Delete account
        findViewById<View>(R.id.btnTeacherDeleteAccount)
            .setOnClickListener {
                confirmDeleteAccount()
            }

        // Notification settings
        findViewById<View>(R.id.btnTeacherNotificationSettings)
            .setOnClickListener {
                startActivity(
                    Intent(
                        this,
                        NotificationSettingsActivity::class.java
                    )
                )
            }

        // FAQ
        findViewById<View>(R.id.btnTeacherFaq)
            .setOnClickListener {
                openInformation(InformationActivity.TYPE_FAQ)
            }

        // Terms
        findViewById<View>(R.id.btnTeacherTerms)
            .setOnClickListener {
                openInformation(InformationActivity.TYPE_TERMS)
            }

        // Privacy
        findViewById<View>(R.id.btnTeacherPrivacy)
            .setOnClickListener {
                openInformation(InformationActivity.TYPE_PRIVACY)
            }

        // Rate app
        findViewById<View>(R.id.btnTeacherRateApp)
            .setOnClickListener {
                openPlayStore()
            }

        // Language
        findViewById<View>(R.id.btnTeacherLanguage)
            .setOnClickListener {
                showLanguageDialog()
            }
    }

    // AVATAR PICKER & OPTIONS
    private fun showAvatarOptionsDialog() {
        val options = if (!currentAvatarBase64.isNullOrBlank()) {
            arrayOf("Chọn ảnh từ thư viện", "Xóa ảnh đại diện (dùng chữ cái)")
        } else {
            arrayOf("Chọn ảnh từ thư viện")
        }

        AlertDialog.Builder(this)
            .setTitle("Ảnh đại diện")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> pickAvatarLauncher.launch("image/*")
                    1 -> {
                        val uid = auth.currentUser?.uid ?: return@setItems
                        AvatarHelper.clearAvatar(this, uid) {
                            currentAvatarBase64 = null
                            updateAvatar(currentName)
                            showToast("Đã xóa ảnh đại diện.")
                        }
                    }
                }
            }
            .setNegativeButton(R.string.button_cancel, null)
            .show()
    }

    private fun handleSelectedAvatar(uri: Uri) {
        val uid = auth.currentUser?.uid ?: return
        val base64 = AvatarHelper.uriToBase64(this, uri)
        if (base64.isNullOrBlank()) {
            showToast("Không đọc được ảnh đã chọn.")
            return
        }

        AvatarHelper.saveAvatar(this, uid, base64) {
            if (isFinishing || isDestroyed) return@saveAvatar
            currentAvatarBase64 = base64
            updateAvatar(currentName)
            showToast("Đã cập nhật ảnh đại diện!")
        }
    }

    // BIOMETRIC LOGIN
    private fun toggleBiometricLogin() {
        val uid = auth.currentUser?.uid ?: return
        val prefs = getSharedPreferences(BIOMETRIC_PREFS, MODE_PRIVATE)
        val key = "biometric_enabled_$uid"
        val currentlyEnabled = prefs.getBoolean(key, false)

        val biometricManager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK

        when (biometricManager.canAuthenticate(authenticators)) {
            BiometricManager.BIOMETRIC_SUCCESS -> Unit
            BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE,
            BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> {
                showToast(getString(R.string.biometric_not_available))
                return
            }
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> {
                showToast(getString(R.string.biometric_not_enrolled))
                return
            }
            else -> {
                showToast(getString(R.string.biometric_not_available))
                return
            }
        }

        val executor = ContextCompat.getMainExecutor(this)
        val biometricPrompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    val newState = !currentlyEnabled
                    prefs.edit().putBoolean(key, newState).apply()
                    val msg = if (newState) {
                        getString(R.string.biometric_enabled_toast)
                    } else {
                        getString(R.string.biometric_disabled_toast)
                    }
                    showToast(msg)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                    ) {
                        showToast(getString(R.string.biometric_auth_failed_toast, errString.toString()))
                    }
                }

                override fun onAuthenticationFailed() {
                    super.onAuthenticationFailed()
                    showToast(getString(R.string.biometric_auth_failed_toast, getString(R.string.unknown_error)))
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.biometric_prompt_title))
            .setSubtitle(getString(R.string.biometric_prompt_subtitle))
            .setNegativeButtonText(getString(R.string.biometric_prompt_negative))
            .build()

        biometricPrompt.authenticate(promptInfo)
    }

    // DELETE ACCOUNT
    private fun confirmDeleteAccount() {
        if (isDeleting) return

        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.delete_account_confirm_title)
            .setMessage(R.string.delete_account_confirm_message)
            .setNegativeButton(R.string.button_cancel, null)
            .setPositiveButton(R.string.action_delete) { _, _ ->
                deleteTeacherAccount()
            }
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                ?.setTextColor(Color.parseColor("#B42318"))
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
                ?.setTextColor(Color.parseColor(TEXT_GRAY))
        }

        dialog.show()
    }

    private fun deleteTeacherAccount() {
        val user = auth.currentUser
        if (user == null) {
            goToLogin()
            return
        }
        if (isDeleting) return

        isDeleting = true
        val uid = user.uid

        user.delete()
            .addOnSuccessListener {
                db.collection(USERS_COLLECTION)
                    .document(uid)
                    .delete()
                    .addOnCompleteListener {
                        isDeleting = false
                        if (isFinishing || isDestroyed) return@addOnCompleteListener
                        showToast(getString(R.string.account_deleted_toast))
                        goToLogin()
                    }
            }
            .addOnFailureListener { error ->
                isDeleting = false
                if (isFinishing || isDestroyed) return@addOnFailureListener

                if (error is FirebaseAuthRecentLoginRequiredException) {
                    promptReauthenticateAndDelete(user.email)
                } else {
                    showToast(
                        getString(
                            R.string.delete_account_error,
                            error.localizedMessage ?: getString(R.string.unknown_error)
                        )
                    )
                }
            }
    }

    private fun promptReauthenticateAndDelete(email: String?) {
        val user = auth.currentUser ?: return
        val currentEmail = email ?: user.email
        if (currentEmail.isNullOrBlank()) {
            showToast(getString(R.string.account_email_not_found))
            return
        }

        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            hint = getString(R.string.password_hint)
            setPadding(40, 24, 40, 24)
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.reauth_required_title)
            .setMessage(R.string.reauth_required_message)
            .setView(input)
            .setNegativeButton(R.string.button_cancel, null)
            .setPositiveButton(R.string.button_ok, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                ?.setTextColor(Color.parseColor(PRIMARY_BLUE))
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
                ?.setTextColor(Color.parseColor(TEXT_GRAY))

            dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.setOnClickListener {
                val password = input.text.toString()
                if (password.isBlank()) {
                    input.error = getString(R.string.error_enter_password)
                    return@setOnClickListener
                }
                dialog.dismiss()
                val credential = EmailAuthProvider.getCredential(currentEmail, password)
                isDeleting = true
                user.reauthenticate(credential)
                    .addOnSuccessListener {
                        isDeleting = false
                        deleteTeacherAccount()
                    }
                    .addOnFailureListener { reauthError ->
                        isDeleting = false
                        if (isFinishing || isDestroyed) return@addOnFailureListener
                        showToast(
                            getString(
                                R.string.delete_account_error,
                                reauthError.localizedMessage ?: getString(R.string.unknown_error)
                            )
                        )
                    }
            }
        }

        dialog.show()
    }

    // LANGUAGE
    private fun showLanguageDialog() {
        val languages = arrayOf(
            getString(R.string.vietnamese),
            getString(R.string.english)
        )

        AlertDialog.Builder(this)
            .setTitle(R.string.choose_language)
            .setItems(languages) { _, position ->
                when (position) {
                    0 -> LanguageManager.setLanguage(LanguageManager.VIETNAMESE)
                    1 -> LanguageManager.setLanguage(LanguageManager.ENGLISH)
                }
            }
            .setNegativeButton(R.string.button_cancel, null)
            .show()
    }

    // THEME
    private fun applyTheme() {

        btnEditName.backgroundTintList =
            ColorStateList.valueOf(
                Color.parseColor(PRIMARY_BLUE)
            )

        btnEditName.setTextColor(Color.WHITE)

        btnLogout.backgroundTintList =
            ColorStateList.valueOf(
                Color.parseColor(LIGHT_BLUE)
            )

        btnLogout.setTextColor(
            Color.parseColor(PRIMARY_BLUE)
        )

        tvName.setTextColor(
            Color.parseColor(TEXT_DARK)
        )

        tvEmail.setTextColor(
            Color.parseColor(TEXT_GRAY)
        )

        tvAvatar.setTextColor(
            Color.parseColor(PRIMARY_BLUE)
        )

        tvRole.setTextColor(
            Color.parseColor(PRIMARY_BLUE)
        )
    }

    // LOAD PROFILE
    private fun loadProfile() {

        val user = auth.currentUser

        if (user == null) {
            goToLogin()
            return
        }

        tvEmail.text = user.email ?: getString(R.string.no_email)

        currentName = user.displayName
            ?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore("@")
                    ?: getString(R.string.teacher_name_fallback)

        tvName.text = currentName
        updateAvatar(currentName)

        AvatarHelper.loadAvatar(this, user.uid) { base64 ->
            if (isFinishing || isDestroyed) return@loadAvatar
            currentAvatarBase64 = base64
            updateAvatar(currentName)
        }

        tvRole.text = getString(R.string.role_checking)
        btnEditName.isEnabled = false
        btnEditName.alpha = 0.5f

        db.collection(USERS_COLLECTION)
            .document(user.uid)
            .get()
            .addOnSuccessListener { document ->

                if (isFinishing || isDestroyed) {
                    return@addOnSuccessListener
                }

                val role = document.getString("role")
                    ?.trim()
                    ?.lowercase(Locale.ROOT)

                isTeacher = role == ROLE_TEACHER

                if (isTeacher) {

                    currentName =
                        document.getString("displayName")
                            ?.takeIf { it.isNotBlank() }
                            ?: user.displayName
                                ?.takeIf { it.isNotBlank() }
                                    ?: user.email?.substringBefore("@")
                                    ?: getString(R.string.teacher_name_fallback)

                    tvName.text = currentName
                    updateAvatar(currentName)

                    tvRole.text = getString(R.string.teacher_role)

                    btnEditName.isEnabled = true
                    btnEditName.alpha = 1f

                } else {

                    tvRole.text = getString(R.string.teacher_permission_missing)

                    btnEditName.isEnabled = false
                    btnEditName.alpha = 0.5f

                    showToast(
                        getString(R.string.teacher_account_required)
                    )
                }
            }
            .addOnFailureListener { error ->

                if (isFinishing || isDestroyed) {
                    return@addOnFailureListener
                }

                isTeacher = false

                tvRole.text = getString(R.string.role_load_failed)

                btnEditName.isEnabled = false
                btnEditName.alpha = 0.5f

                showToast(
                    getString(
                        R.string.profile_load_error,
                        error.localizedMessage ?: getString(R.string.unknown_error)
                    )
                )
            }
    }

    // AVATAR INITIALS OR IMAGE
    private fun updateAvatar(name: String) {

        val words = name.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        val initials = when {
            words.size >= 2 ->
                "${words.first().first()}${words.last().first()}"

            words.size == 1 ->
                words.first().take(2)

            else -> getString(R.string.teacher_avatar_fallback)
        }.uppercase(Locale.getDefault())

        AvatarHelper.applyToTextAvatar(tvAvatar, initials, currentAvatarBase64)
    }

    // EDIT DISPLAY NAME
    private fun showEditNameDialog() {

        if (!isTeacher || isSaving) return

        val input = EditText(this).apply {
            setSingleLine(true)
            setText(currentName)
            selectAll()

            hint = getString(R.string.display_name_hint)

            setPadding(
                40,
                24,
                40,
                24
            )
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.edit_display_name_title)
            .setView(input)
            .setNegativeButton(R.string.button_cancel, null)
            .setPositiveButton(R.string.button_save, null)
            .create()

        dialog.setOnShowListener {

            dialog.getButton(
                AlertDialog.BUTTON_POSITIVE
            ).setTextColor(
                Color.parseColor(PRIMARY_BLUE)
            )

            dialog.getButton(
                AlertDialog.BUTTON_NEGATIVE
            ).setTextColor(
                Color.parseColor(TEXT_GRAY)
            )

            dialog.getButton(
                AlertDialog.BUTTON_POSITIVE
            ).setOnClickListener {

                val newName = input.text
                    .toString()
                    .trim()

                if (newName.length !in 2..40) {
                    input.error = getString(R.string.display_name_invalid)
                } else {
                    saveDisplayName(newName)
                    dialog.dismiss()
                }
            }
        }

        dialog.show()
    }

    private fun saveDisplayName(newName: String) {

        val user = auth.currentUser ?: return

        if (!isTeacher || isSaving) return

        isSaving = true

        btnEditName.isEnabled = false

        val request = UserProfileChangeRequest.Builder()
            .setDisplayName(newName)
            .build()

        // Update Firebase Authentication
        user.updateProfile(request)
            .addOnSuccessListener {

                if (isFinishing || isDestroyed) {
                    return@addOnSuccessListener
                }

                // Update Firestore
                db.collection(USERS_COLLECTION)
                    .document(user.uid)
                    .update(
                        mapOf(
                            "displayName" to newName,
                            "fullName" to newName
                        )
                    )
                    .addOnSuccessListener {

                        if (isFinishing || isDestroyed) {
                            return@addOnSuccessListener
                        }

                        currentName = newName

                        tvName.text = newName
                        updateAvatar(newName)

                        finishSaving()

                        showToast(
                            getString(R.string.display_name_updated)
                        )
                    }
                    .addOnFailureListener { error ->

                        if (isFinishing || isDestroyed) {
                            return@addOnFailureListener
                        }

                        finishSaving()

                        showToast(
                            getString(
                                R.string.firestore_name_update_failed,
                                error.localizedMessage ?: getString(R.string.unknown_error)
                            )
                        )

                        loadProfile()
                    }
            }
            .addOnFailureListener { error ->

                if (isFinishing || isDestroyed) {
                    return@addOnFailureListener
                }

                finishSaving()

                showToast(
                    getString(
                        R.string.name_update_failed,
                        error.localizedMessage ?: getString(R.string.unknown_error)
                    )
                )
            }
    }

    private fun finishSaving() {

        isSaving = false

        btnEditName.isEnabled = isTeacher

        btnEditName.alpha =
            if (isTeacher) 1f else 0.5f
    }

    // CHANGE PASSWORD
    private fun showChangePasswordDialog() {
        val user = auth.currentUser ?: return
        val email = user.email
        if (email.isNullOrBlank()) {
            showToast(getString(R.string.account_email_not_found))
            return
        }

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }
        val edtOldPass = EditText(this).apply {
            hint = "Mật khẩu cũ"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val edtNewPass = EditText(this).apply {
            hint = "Mật khẩu mới (ít nhất 6 ký tự)"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val edtConfirmPass = EditText(this).apply {
            hint = "Xác nhận lại mật khẩu mới"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        layout.addView(edtOldPass)
        layout.addView(edtNewPass)
        layout.addView(edtConfirmPass)

        AlertDialog.Builder(this)
            .setTitle("Đổi mật khẩu")
            .setView(layout)
            .setNegativeButton(R.string.button_cancel, null)
            .setPositiveButton("Cập nhật") { _, _ ->
                val oldPass = edtOldPass.text.toString()
                val newPass = edtNewPass.text.toString()
                val confirmPass = edtConfirmPass.text.toString()

                when {
                    oldPass.isBlank() -> {
                        showToast("Vui lòng nhập mật khẩu cũ.")
                        return@setPositiveButton
                    }
                    newPass.length < 6 -> {
                        showToast("Mật khẩu mới phải có ít nhất 6 ký tự.")
                        return@setPositiveButton
                    }
                    newPass == oldPass -> {
                        showToast("Mật khẩu mới không được trùng mật khẩu cũ.")
                        return@setPositiveButton
                    }
                    newPass != confirmPass -> {
                        showToast("Xác nhận mật khẩu mới không khớp!")
                        return@setPositiveButton
                    }
                }

                val credential = EmailAuthProvider.getCredential(email, oldPass)
                user.reauthenticate(credential)
                    .addOnSuccessListener {
                        user.updatePassword(newPass)
                            .addOnSuccessListener {
                                if (!isFinishing && !isDestroyed) {
                                    showToast("Đổi mật khẩu thành công!")
                                }
                            }
                            .addOnFailureListener { err ->
                                if (!isFinishing && !isDestroyed) {
                                    showToast("Lỗi cập nhật: ${err.localizedMessage}")
                                }
                            }
                    }
                    .addOnFailureListener {
                        if (!isFinishing && !isDestroyed) {
                            showToast("Mật khẩu cũ không chính xác.")
                        }
                    }
            }
            .show()
    }

    // INFORMATION SCREEN
    private fun openInformation(type: String) {

        startActivity(
            Intent(
                this,
                InformationActivity::class.java
            ).apply {
                putExtra(
                    InformationActivity.EXTRA_TYPE,
                    type
                )
            }
        )
    }

    // INFORMATION DIALOG
    private fun showInfoDialog(
        title: String,
        message: String
    ) {

        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(getString(R.string.button_ok), null)
            .show()
    }

    // FEATURE NOT READY
    private fun showFeatureNotReady(
        title: String,
        message: String
    ) {
        showInfoDialog(title, message)
    }

    // RATE APP
    private fun openPlayStore() {

        val marketIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=$packageName")
        )

        try {
            startActivity(marketIntent)

        } catch (error: Exception) {

            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse(
                    "https://play.google.com/store/apps/details?id=$packageName"
                )
            )

            try {
                startActivity(webIntent)

            } catch (e: Exception) {
                showToast(getString(R.string.play_store_unavailable))
            }
        }
    }

    // LOGOUT
    private fun confirmLogout() {

        AlertDialog.Builder(this)
            .setTitle(R.string.logout_confirm_title)
            .setMessage(R.string.logout_confirm_message)
            .setNegativeButton(R.string.button_cancel, null)
            .setPositiveButton(R.string.logout_confirm_button) { _, _ ->

                auth.signOut()
                goToLogin()
            }
            .show()
    }

    private fun goToLogin() {

        val intent = Intent(
            this,
            LoginActivity::class.java
        ).apply {

            flags =
                Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_CLEAR_TASK
        }

        startActivity(intent)
        finish()
    }

    // TOAST
    private fun showToast(message: String) {

        Toast.makeText(
            this,
            message,
            Toast.LENGTH_SHORT
        ).show()
    }
}