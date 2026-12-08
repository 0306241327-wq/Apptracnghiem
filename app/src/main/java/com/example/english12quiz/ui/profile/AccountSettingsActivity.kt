package com.example.english12quiz.ui.profile

import android.os.Bundle
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore

class AccountSettingsActivity : AppCompatActivity () {

    private val auth by lazy { FirebaseAuth.getInstance () }
    private val db by lazy { FirebaseFirestore.getInstance () }

    private val prefs by lazy {
        getSharedPreferences ("app_settings", Context.MODE_PRIVATE)
    }

    private val blue = Color.rgb(36, 85, 232)

    override fun onCreate (savedInstanceState: Bundle?) {
        super.onCreate (savedInstanceState)
        buildScreen ()
    }

    private fun buildScreen () {
        val root = LinearLayout (this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding (24, 24, 24, 24)
            setBackgroundColor(Color.rgb (245, 247, 252))
        }

        root.addView (TextView (this).apply {
            text = "Account Settings"
            textSize = 25f
            setTextColor (Color.rgb (23, 35, 63))
            setTypeface (null, android.graphics.Typeface.BOLD)
        })

        root.addView (TextView (this).apply {
            text = "Manage your account and security"
            textSize = 14f
            setTextColor (Color.GRAY)
        })

        addSwitch (root, "🔐", "Biometric Login",
            "Use fingerprint or face recognition",
            "biometric_enabled")

        addItem (root, "🔑", "Change Password") {
            showChangePassword ()
        }

        addItem (root, "🗑️", "Delete Account") {
            confirmDelete ()
        }

        addItem (root, "🚪", "Sign Out") {
            confirmSignOut ()
        }

        root.addView (TextView (this).apply {
            text = "← Back"
            textSize = 16f
            setTextColor (blue)
            setPadding (0, 24, 0, 12)
            setOnClickListener { finish () }
        })

        setContentView (ScrollView (this).apply {
            addView (root)
        })
    }

    private fun addSwitch (
        root: LinearLayout,
        icon: String,
        title: String,
        subtitle: String,
        key: String
    ) {
        val row = LinearLayout (this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding (12, 18, 12, 18)
            setBackgroundColor (Color.WHITE)
        }

        val text = TextView (this).apply {
            this.text = "$icon  $title\n$subtitle"
            textSize = 15f
            setTextColor (Color.rgb (23, 35, 63))
            layoutParams = LinearLayout.LayoutParams (0, -2, 1f)
        }

        val toggle = Switch (this).apply {
            isChecked = prefs.getBoolean (key, false)
            setOnCheckedChangeListener { _, checked ->
                if (checked && key == "biometric_enabled") {
                    if (!isBiometricAvailable ()) {
                        isChecked = false
                        Toast.makeText (
                            this@AccountSettingsActivity,
                            "Biometric authentication is unavailable",
                            Toast.LENGTH_LONG
                        ).show ()
                        return@setOnCheckedChangeListener
                    }
                    authenticateBiometric {
                        prefs.edit ().putBoolean (key, true).apply ()
                    }
                    // Chỉ bật sau khi xác thực thành công.
                    prefs.edit ().putBoolean (key, false).apply ()
                } else {
                    prefs.edit ().putBoolean (key, checked).apply ()
                }
            }
        }

        row.addView (text)
        row.addView (toggle)

        root.addView (row)
        addDivider (root)
    }

    private fun isBiometricAvailable (): Boolean {
        val manager = BiometricManager.from (this)
        return manager.canAuthenticate (
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
        ) == BiometricManager.BIOMETRIC_SUCCESS
    }

    private fun authenticateBiometric (onSuccess: () -> Unit) {
        val executor = ContextCompat.getMainExecutor (this)

        val prompt = BiometricPrompt (
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback () {
                override fun onAuthenticationSucceeded (
                    result: BiometricPrompt.AuthenticationResult
                ) {
                    onSuccess ()
                    Toast.makeText (
                        this@AccountSettingsActivity,
                        "Biometric login enabled",
                        Toast.LENGTH_SHORT
                    ).show ()
                }

                override fun onAuthenticationError (
                    errorCode: Int,
                    errString: CharSequence
                ) {
                    Toast.makeText (
                        this@AccountSettingsActivity,
                        errString,
                        Toast.LENGTH_SHORT
                    ).show ()
                }
            }
        )

        val info = BiometricPrompt.PromptInfo.Builder ()
            .setTitle ("Enable Biometric Login")
            .setSubtitle ("Verify your identity")
            .setNegativeButtonText ("Cancel")
            .setAllowedAuthenticators (
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                        BiometricManager.Authenticators.BIOMETRIC_WEAK
            )
            .build ()

        prompt.authenticate(info)
    }

    private fun showChangePassword () {
        val user = auth.currentUser ?: return

        val password = EditText (this).apply {
            hint = "New password"
            inputType = 129
        }

        AlertDialog.Builder (this)
            .setTitle ("Change Password")
            .setView (password)
            .setNegativeButton ("Cancel", null)
            .setPositiveButton ("Continue") { _, _ ->
                val newPassword = password.text.toString ()

                if (newPassword.length < 6) {
                    Toast.makeText (
                        this,
                        "Password must contain at least 6 characters",
                        Toast.LENGTH_LONG
                    ).show ()
                    return@setPositiveButton
                }

                val email = user.email

                if (email == null) {
                    Toast.makeText (
                        this,
                        "Email account not found",
                        Toast.LENGTH_SHORT
                    ).show ()
                    return@setPositiveButton
                }

                val currentPassword = EditText (this).apply {
                    hint = "Current password"
                    inputType = 129
                }

                AlertDialog.Builder (this)
                    .setTitle ("Verify your identity")
                    .setView (currentPassword)
                    .setNegativeButton ("Cancel", null)
                    .setPositiveButton ("Verify") { _, _ ->
                        val credential = EmailAuthProvider.getCredential(
                            email,
                            currentPassword.text.toString ()
                        )

                        user.reauthenticate (credential)
                            .addOnSuccessListener {
                                user.updatePassword(newPassword)
                                    .addOnSuccessListener {
                                        Toast.makeText (
                                            this,
                                            "Password changed successfully",
                                            Toast.LENGTH_LONG
                                        ).show ()
                                    }
                                    .addOnFailureListener {
                                        showError (it.message)
                                    }
                            }
                            .addOnFailureListener {
                                showError ("Authentication failed: ${it.message}")
                            }
                    }
                    .show ()
            }
            .show ()
    }

    private fun confirmDelete () {
        val password = EditText (this).apply {
            hint = "Enter your current password"
            inputType = 129
        }

        AlertDialog.Builder (this)
            .setTitle ("Delete Account")
            .setMessage (
                "This action is permanent. Your account will be deleted."
            )
            .setView (password)
            .setNegativeButton ("Cancel", null)
            .setPositiveButton ("Delete") { _, _ ->

                val user = auth.currentUser ?: return@setPositiveButton
                val email = user.email ?: return@setPositiveButton

                val credential = EmailAuthProvider.getCredential (
                    email,
                    password.text.toString ()
                )

                user.reauthenticate (credential)
                    .addOnSuccessListener {
                        val uid = user.uid

                        // Delete only this user's profile document.
                        db.collection ("users")
                            .document (uid)
                            .delete ()
                            .addOnSuccessListener {
                                user.delete ()
                                    .addOnSuccessListener {
                                        prefs.edit ().clear ().apply ()
                                        auth.signOut ()
                                        finishAffinity ()
                                    }
                                    .addOnFailureListener {
                                        showError (it.message)
                                    }
                            }
                            .addOnFailureListener {
                                showError (it.message)
                            }
                    }
                    .addOnFailureListener {
                        showError ("Verification failed: ${it.message}")
                    }
            }
            .show ()
    }

    private fun confirmSignOut () {
        AlertDialog.Builder (this)
            .setTitle ("Sign Out")
            .setMessage ("Are you sure you want to sign out?")
            .setNegativeButton ("Cancel", null)
            .setPositiveButton ("Sign Out") { _, _ ->
                auth.signOut ()
                finishAffinity ()
            }
            .show ()
    }

    private fun addItem (
        root: LinearLayout,
        icon: String,
        title: String,
        action: () -> Unit
    ) {
        val item = TextView (this).apply {
            text = "$icon    $title      ›"
            textSize = 16f
            setTextColor (Color.rgb (23, 35, 63))
            setPadding (14, 20, 14, 20)
            setBackgroundColor (Color.WHITE)
            setOnClickListener { action() }
        }

        root.addView (item)
        addDivider (root)
    }

    private fun addDivider (root: LinearLayout) {
        root.addView (android.view.View (this).apply {
            setBackgroundColor (Color.rgb (235, 239, 247))
            layoutParams = LinearLayout.LayoutParams (-1, 1)
        })
    }

    private fun showError (message: String?) {
        Toast.makeText (
            this,
            message ?: "An error occurred",
            Toast.LENGTH_LONG
        ).show ()
    }
}
