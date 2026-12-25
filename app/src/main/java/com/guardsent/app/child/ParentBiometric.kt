package com.guardsent.app.child

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/** The only platform operation that can authorize a biometric parental action. */
internal interface ParentBiometricKeys {
    fun create(id: String): Boolean
    fun prepare(id: String): Cipher?
    fun delete(id: String)
}

/**
 * Auth-per-use Android KeyStore key. Only Class 3 biometrics can authorize an
 * operation; the device PIN/pattern/password are deliberately excluded.
 * A new enrollment invalidates the key. Missing keys are never recreated on use.
 */
internal class AndroidParentBiometricKeys : ParentBiometricKeys {
    private fun alias(id: String): String = "guardsent.parent.biometric.$id"
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    override fun create(id: String): Boolean = try {
        val name = alias(id)
        if (store().containsAlias(name)) false else {
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
                init(KeyGenParameterSpec.Builder(name, KeyProperties.PURPOSE_ENCRYPT)
                    .setKeySize(256)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setUserAuthenticationRequired(true)
                    .setUserAuthenticationParameters(0, KeyProperties.AUTH_BIOMETRIC_STRONG)
                    .setInvalidatedByBiometricEnrollment(true)
                    .build())
                generateKey()
            }
            true
        }
    } catch (_: Exception) { false }

    override fun prepare(id: String): Cipher? = try {
        val key = store().getKey(alias(id), null) as? SecretKey
        if (key == null) null else Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.ENCRYPT_MODE, key)
        }
    } catch (_: Exception) { null }

    override fun delete(id: String) {
        try { store().deleteEntry(alias(id)) } catch (_: Exception) { /* Durable policy remains authoritative. */ }
    }
}

internal sealed interface ParentBiometricAction {
    val ticket: ChildSessionTicket
    data class End(override val ticket: ChildSessionTicket) : ParentBiometricAction
    data class Extend(override val ticket: ChildSessionTicket, val minutes: Int) : ParentBiometricAction
}

internal class ParentBiometricRequest internal constructor(
    val action: ParentBiometricAction,
    val cipher: Cipher,
    internal val keyId: String,
    internal val issuedElapsed: Long,
    internal val challenge: ByteArray
)

/**
 * A request is bound to one exact action, session ticket, policy key, cipher
 * instance and monotonic deadline. A terminal result consumes it, not a global
 * "authenticated" bit. The actual KeyStore operation must succeed.
 */
internal class ParentBiometricGate(
    private val keys: ParentBiometricKeys,
    private val random: SecureRandom = SecureRandom()
) {
    companion object { const val REQUEST_TTL_MILLIS = 60_000L }
    private var pending: ParentBiometricRequest? = null

    @Synchronized fun prepare(action: ParentBiometricAction, keyId: String, now: Long): ParentBiometricRequest? {
        clearPending()
        if (action is ParentBiometricAction.Extend && action.minutes !in ChildSessionEngine.extensionMinutes) return null
        val cipher = keys.prepare(keyId) ?: return null
        return ParentBiometricRequest(action, cipher, keyId, now, ByteArray(32).also(random::nextBytes))
            .also { pending = it }
    }

    @Synchronized fun cancel(request: ParentBiometricRequest) {
        if (pending === request) clearPending()
    }

    @Synchronized fun consume(
        request: ParentBiometricRequest, returnedCipher: Cipher?, currentKeyId: String?, now: Long
    ): Boolean {
        if (pending !== request) return false
        pending = null
        try {
            if (currentKeyId != request.keyId || returnedCipher !== request.cipher ||
                now < request.issuedElapsed || now - request.issuedElapsed >= REQUEST_TTL_MILLIS) return false
            // A successful callback alone is insufficient. The auth-per-use key
            // must actually complete its cryptographic operation for this request.
            val output = request.cipher.doFinal(request.challenge)
            try { return output.isNotEmpty() } finally { output.fill(0) }
        } catch (_: Exception) { return false }
        finally { request.challenge.fill(0) }
    }

    private fun clearPending() {
        pending?.challenge?.fill(0)
        pending = null
    }
}
