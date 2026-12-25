package com.guardsent.app

import android.content.Intent
import android.os.Bundle
import android.graphics.Color
import android.widget.TextView
import android.widget.ImageView
import android.widget.LinearLayout
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.view.WindowManager
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.guardsent.app.child.ChildRuntime

/** Authentication is delegated to Android. No PIN or biometric data is stored. */
class UnlockActivity : FragmentActivity() {
    private lateinit var promptStatus: TextView
    private var completed = false
    private var promptActive = false
    private var autoPromptAttempted = false
    private var authenticationAvailable = false
    private var screenReadyNotified = false
    private var expectedBlockSession = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Avoid a second visible transition between the blocking overlay and authentication.
        window.attributes = window.attributes.apply { windowAnimations = 0 }
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        window.setBackgroundDrawableResource(android.R.color.black)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        // Keep system-bar icons legible on the dark authentication screen.
        // Android 10+ may otherwise apply a light contrast scrim over the bars.
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        // Hide system bars on the actual authentication Activity. Overlay windows
        // cannot change the protected app's status/navigation bar colors.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        val density = resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density + 0.5f).toInt()
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
            setBackgroundColor(Color.BLACK)
        }
        fun action(label: String, primary: Boolean, click: () -> Unit): TextView =
            TextView(this).apply {
                text = label
                textSize = 16f
                gravity = Gravity.CENTER
                setTextColor(if (primary) Color.BLACK else Color.WHITE)
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                minHeight = dp(54)
                isClickable = true
                isFocusable = true
                background = GradientDrawable().apply {
                    cornerRadius = dp(18).toFloat()
                    setColor(if (primary) Color.WHITE else Color.rgb(28, 28, 30))
                    if (!primary) setStroke(dp(1), Color.rgb(75, 75, 79))
                }
                setOnClickListener { click() }
            }
        fun addAction(view: TextView) {
            content.addView(view, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(54)
            ).apply { topMargin = dp(12) })
        }
        setContentView(content)
        GuardState.initialize(this)
        val target = intent.getStringExtra(EXTRA_PACKAGE)
        if (target.isNullOrBlank() || GuardState.machine.blockedPackage() != target || GuardState.machine.isParentalRestricted(target)) {
            finish()
            return
        }
        // Bind this Activity to the session that requested it. A delayed launch
        // must never authenticate a newer lock session of the same package.
        expectedBlockSession = intent.getLongExtra(EXTRA_BLOCK_SESSION, -1L)
        if (expectedBlockSession < 0 ||
            GuardState.machine.blockedSession() != expectedBlockSession
        ) {
            finish()
            return
        }
        try {
            content.addView(ImageView(this).apply {
                setImageDrawable(packageManager.getApplicationIcon(target))
                val appName = try {
                    packageManager.getApplicationLabel(
                        packageManager.getApplicationInfo(target, 0)
                    ).toString()
                } catch (_: Exception) {
                    target
                }
                contentDescription = "Ícone do aplicativo bloqueado: $appName"
            }, LinearLayout.LayoutParams(dp(88), dp(88)).apply { bottomMargin = dp(20) })
        } catch (_: Exception) { }
        val appLabel = try {
            packageManager.getApplicationLabel(
                packageManager.getApplicationInfo(target, 0)
            ).toString()
        } catch (_: Exception) { "Aplicativo protegido" }
        content.addView(TextView(this).apply {
            text = appLabel
            textSize = 26f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            isAccessibilityHeading = true
        })
        content.addView(TextView(this).apply {
            text = "Protegido pela Guardsent"
            textSize = 14f
            setTextColor(Color.rgb(170, 170, 176))
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(16))
        })
        val allowed = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val manager = BiometricManager.from(this)
        authenticationAvailable = manager.canAuthenticate(allowed) == BiometricManager.BIOMETRIC_SUCCESS
        if (!authenticationAvailable) {
            content.addView(TextView(this).apply {
                text = "Configure uma senha, PIN ou biometria nas configurações do celular para desbloquear este aplicativo."
                textSize = 16f
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
            })
            addAction(action("Voltar ao início", false) {
                    GuardState.machine.returnHome()
                    startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
                    finish()
                })
            return
        }
        promptStatus = TextView(this).apply {
            text = "Confirme sua identidade para continuar."
            textSize = 16f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(0, dp(16), 0, dp(8))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        content.addView(promptStatus)
        addAction(action("Desbloquear com biometria", true) { showPrompt() })
        addAction(action("Usar PIN do celular", false) { showPrompt(BiometricManager.Authenticators.DEVICE_CREDENTIAL) })
        addAction(action("Voltar ao início", false) {
                // Explicitly invalidate the current lock session before navigating home.
                // onDestroy's cancellation event must not resurrect this overlay.
                if (GuardState.machine.blockedPackage() == target &&
                    GuardState.machine.blockedSession() == expectedBlockSession
                ) {
                    GuardState.machine.returnHome()
                }
                startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
                finish()
            })
        // Wait until this Activity owns the screen before presenting Android biometrics.
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || screenReadyNotified || completed || isFinishing) return
        val target = intent.getStringExtra(EXTRA_PACKAGE) ?: return
        if (GuardState.machine.blockedPackage() != target ||
            GuardState.machine.blockedSession() != expectedBlockSession
        ) {
            finish()
            return
        }
        screenReadyNotified = true
        // Keep the overlay until the authentication window has actually gained focus.
        startService(Intent(this, UsageGuardService::class.java).apply {
            action = UsageGuardService.ACTION_AUTH_SCREEN_VISIBLE
            putExtra(EXTRA_PACKAGE, target)
            putExtra(EXTRA_BLOCK_SESSION, expectedBlockSession)
        })
        if (authenticationAvailable && !autoPromptAttempted) {
            autoPromptAttempted = true
            window.decorView.post { showPrompt() }
        }
    }

    private fun showPrompt(
        allowed: Int = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
    ) {
        if (!authenticationAvailable || promptActive || completed || isFinishing || isDestroyed) return
        val target = intent.getStringExtra(EXTRA_PACKAGE) ?: return
        // Do not show or retry a prompt belonging to an invalidated lock session.
        if (expectedBlockSession < 0 ||
            GuardState.machine.blockedPackage() != target ||
            GuardState.machine.blockedSession() != expectedBlockSession
        ) {
            finish()
            return
        }
        promptActive = true
        val prompt = BiometricPrompt(
            this,
            ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    promptActive = false
                    if (completed) return
                    // The countdown may expire between a service poll and this callback.
                    val parentalRestricted = GuardState.machine.isParentalRestricted(target) ||
                        (target !in recoveryPackages(this@UnlockActivity) &&
                            target in ChildRuntime.get(this@UnlockActivity).restrictions(setOf(target)))
                    if (parentalRestricted) {
                        finish()
                        return
                    }
                    if (GuardState.machine.releaseAfterAuthentication(target, expectedBlockSession)) {
                        completed = true
                        startService(Intent(this@UnlockActivity, UsageGuardService::class.java).apply {
                            action = UsageGuardService.ACTION_AUTHENTICATED
                            putExtra(EXTRA_PACKAGE, target)
                            putExtra(EXTRA_BLOCK_SESSION, expectedBlockSession)
                        })
                        // UnlockActivity belongs to Guardsent's task. Merely finishing it
                        // can reveal MainActivity instead of the protected application.
                        // Bring the authenticated app back to the foreground explicitly.
                        val resumeTarget = packageManager.getLaunchIntentForPackage(target)
                        if (resumeTarget != null) {
                            try {
                                resumeTarget.addFlags(
                                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                                )
                                startActivity(resumeTarget)
                                @Suppress("DEPRECATION")
                                overridePendingTransition(0, 0)
                            } catch (_: android.content.ActivityNotFoundException) {
                                // Authentication remains valid; the user can reopen the app.
                            } catch (_: SecurityException) {
                                // Do not navigate to a different application on failure.
                            }
                        }
                    }
                    finish()
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    promptActive = false
                    // The app stays blocked. Explain how to retry after cancellation or failure.
                    promptStatus.text = "Autenticação não concluída. Tente novamente ou use o PIN do celular."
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
            promptActive = false
            promptStatus.text = "Não foi possível iniciar a autenticação. Tente usar o PIN do celular."
        } catch (_: IllegalStateException) {
            promptActive = false
            promptStatus.text = "Autenticação indisponível no momento. Tente novamente."
        }
    }

    override fun onDestroy() {
        if (!completed && !isChangingConfigurations) {
            startService(Intent(this, UsageGuardService::class.java).apply {
                action = UsageGuardService.ACTION_AUTH_CANCELLED
                putExtra(EXTRA_PACKAGE, intent.getStringExtra(EXTRA_PACKAGE))
                putExtra(EXTRA_BLOCK_SESSION, expectedBlockSession)
            })
        }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_PACKAGE = "com.guardsent.app.EXTRA_PACKAGE"
        const val EXTRA_BLOCK_SESSION = "com.guardsent.app.EXTRA_BLOCK_SESSION"
    }
}
