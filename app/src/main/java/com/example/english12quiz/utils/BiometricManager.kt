package com.example.english12quiz.utils

import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager as AndroidBiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat

object BiometricManager {

    fun canAuthenticate (activity: AppCompatActivity): Boolean {
        val manager = AndroidBiometricManager.from (activity)

        val result = manager.canAuthenticate (
            AndroidBiometricManager.Authenticators.BIOMETRIC_STRONG or
                    AndroidBiometricManager.Authenticators.DEVICE_CREDENTIAL
        )

        return result == AndroidBiometricManager.BIOMETRIC_SUCCESS
    }

    fun authenticate (
        activity: AppCompatActivity,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (!canAuthenticate (activity)) {
            onError ("Biometric authentication is not available.")
            return
        }

        val executor = ContextCompat.getMainExecutor (activity)

        val prompt = BiometricPrompt (
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback () {

                override fun onAuthenticationSucceeded (
                    result: BiometricPrompt.AuthenticationResult
                ) {
                    super.onAuthenticationSucceeded (result)
                    onSuccess ()
                }

                override fun onAuthenticationError (
                    errorCode: Int,
                    errString: CharSequence
                ) {
                    super.onAuthenticationError (errorCode, errString)
                    onError(errString.toString ())
                }

                override fun onAuthenticationFailed () {
                    super.onAuthenticationFailed ()
                    onError ("Authentication failed. Please try again.")
                }
            }
        )

        val promptInfo = BiometricPrompt.PromptInfo.Builder ()
            .setTitle ("Biometric Authentication")
            .setSubtitle ("Verify your identity to continue")
            .setAllowedAuthenticators (
                AndroidBiometricManager.Authenticators.BIOMETRIC_STRONG or
                        AndroidBiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build ()

        prompt.authenticate (promptInfo)
    }
}