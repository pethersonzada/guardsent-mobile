package com.guardsent.app

import android.content.Intent
import android.os.Bundle
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** Authentication is delegated to Android. No PIN or biometric data is stored. */
class UnlockActivity : FragmentActivity() {
    private var completed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val target = intent.getStringExtra(EXTRA_PACKAGE)
        if (target.isNullOrBlank()) {
            finish()
            return
        }
        val allowed = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val manager = BiometricManager.from(this)
        if (manager.canAuthenticate(allowed) != BiometricManager.BIOMETRIC_SUCCESS) {
            finish()
            return
        }
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    if (completed) return
                    completed = true
                    if (GuardState.machine.releaseAfterAuthentication(target)) {
                        startService(Intent(this@UnlockActivity, UsageGuardService::class.java).apply {
                            action = UsageGuardService.ACTION_AUTHENTICATED
                        })
                    }
                    finish()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    finish()
                }
            }
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle("Desbloquear aplicativo")
                .setSubtitle("Confirme sua identidade para continuar")
                .setAllowedAuthenticators(allowed)
                .build()
        )
    }

    companion object {
        const val EXTRA_PACKAGE = "com.guardsent.app.EXTRA_PACKAGE"
    }
}
