package com.guardsent.app

import android.content.Intent
import android.os.Bundle
import android.graphics.Color
import android.widget.TextView
import android.view.Gravity
import android.view.WindowManager
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** Authentication is delegated to Android. No PIN or biometric data is stored. */
class UnlockActivity : FragmentActivity() {
    private var completed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        window.setBackgroundDrawableResource(android.R.color.black)
        setContentView(TextView(this).apply {
            text = "Autenticação Guardsent"
            textSize = 22f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
        })
        GuardState.initialize(this)
        val target = intent.getStringExtra(EXTRA_PACKAGE)
        if (target.isNullOrBlank() || GuardState.machine.blockedPackage() != target) {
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
        try {
            prompt.authenticate(
                BiometricPrompt.PromptInfo.Builder()
                    .setTitle("Desbloquear aplicativo")
                    .setSubtitle("Confirme sua identidade para continuar")
                    .setAllowedAuthenticators(allowed)
                    .build()
            )
        } catch (_: IllegalArgumentException) {
            finish()
        } catch (_: IllegalStateException) {
            finish()
        }
    }

    override fun onDestroy() {
        if (!completed && !isChangingConfigurations) {
            startService(Intent(this, UsageGuardService::class.java).apply {
                action = UsageGuardService.ACTION_AUTH_CANCELLED
            })
        }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_PACKAGE = "com.guardsent.app.EXTRA_PACKAGE"
    }
}
