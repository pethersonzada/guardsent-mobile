package com.guardsent.app.child

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import java.util.concurrent.atomic.AtomicBoolean
import javax.crypto.Cipher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Only the explicitly requested operation is sent to the Android prompt.
 * A cancelled, stopped, recreated or failed UI never reports authentication.
 * The runtime still requires the returned auth-per-use cipher to complete.
 */
internal suspend fun authenticateParentBiometric(
    activity: FragmentActivity,
    request: ParentBiometricRequest
): Cipher? = suspendCancellableCoroutine { continuation ->
    if (!activity.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
        continuation.resume(null)
        return@suspendCancellableCoroutine
    }
    val finished = AtomicBoolean(false)
    var observer: LifecycleEventObserver? = null
    fun finish(cipher: Cipher?) {
        if (!finished.compareAndSet(false, true)) return
        observer?.let(activity.lifecycle::removeObserver)
        if (continuation.isActive) continuation.resume(cipher)
    }
    val prompt = BiometricPrompt(activity, ContextCompat.getMainExecutor(activity),
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                finish(if (result.authenticationType == BiometricPrompt.AUTHENTICATION_RESULT_TYPE_BIOMETRIC)
                    result.cryptoObject?.cipher else null)
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { finish(null) }
        })
    observer = LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_DESTROY) {
            finish(null)
            runCatching { prompt.cancelAuthentication() }
        }
    }
    activity.lifecycle.addObserver(checkNotNull(observer))
    continuation.invokeOnCancellation {
        activity.runOnUiThread {
            if (finished.compareAndSet(false, true)) {
                observer?.let(activity.lifecycle::removeObserver)
                runCatching { prompt.cancelAuthentication() }
            }
        }
    }
    val subtitle = when (val action = request.action) {
        is ParentBiometricAction.End -> "Encerrar sessão"
        is ParentBiometricAction.Extend -> "Adicionar ${action.minutes} minutos"
    }
    try {
        if (!continuation.isActive) {
            finish(null)
            return@suspendCancellableCoroutine
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Confirmar ação parental")
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setNegativeButtonText("Usar PIN")
            .setConfirmationRequired(true)
            .build()
        prompt.authenticate(info, BiometricPrompt.CryptoObject(request.cipher))
    } catch (_: Exception) { finish(null) }
}
