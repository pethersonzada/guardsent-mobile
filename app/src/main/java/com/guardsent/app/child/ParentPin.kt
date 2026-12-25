package com.guardsent.app.child

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONObject
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

internal interface ParentPinStorage {
    fun read(): String?
    fun write(encoded: String): Boolean
}

internal class ParentPinPreferences(context: Context, name: String = "guardsent_parent_pin") : ParentPinStorage {
    private val prefs = context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)
    override fun read(): String? = prefs.getString("credential_v1", null)
    override fun write(encoded: String): Boolean = prefs.edit().putString("credential_v1", encoded).commit()
}

/** A non-exportable Android KeyStore HMAC key seals the slow PIN derivation. */
internal fun interface PinSealer {
    fun seal(derived: ByteArray, createKey: Boolean): ByteArray
}

internal class AndroidParentPinSealer(private val alias: String = "guardsent.parent.pin.v1") : PinSealer {
    override fun seal(derived: ByteArray, createKey: Boolean): ByteArray {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        var key = store.getKey(alias, null) as? SecretKey
        if (key == null) {
            check(createKey && !store.containsAlias(alias)) { "Parental credential key unavailable" }
            key = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore").run {
                init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY)
                    .setKeySize(256).setDigests(KeyProperties.DIGEST_SHA256).build())
                generateKey()
            }
        }
        val sealingKey = checkNotNull(key)
        return Mac.getInstance("HmacSHA256").run { init(sealingKey); doFinal(derived) }
    }
}

/** Expensive derivation and KeyStore work must be executed off the UI thread. */
internal class ParentPinCrypto(
    private val sealer: PinSealer,
    private val iterations: Int = 600_000,
    private val random: SecureRandom = SecureRandom()
) {
    init { require(iterations >= 1_000) }

    fun salt(): ByteArray = ByteArray(32).also(random::nextBytes)

    fun verifier(pin: CharArray, salt: ByteArray, createKey: Boolean): ByteArray {
        val spec = PBEKeySpec(pin, salt, iterations, 256)
        val derived = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally { spec.clearPassword() }
        return try { sealer.seal(derived, createKey) } finally { derived.fill(0) }
    }
}

internal data class PinAttemptState(
    val failures: Int = 0,
    val cooldownMillis: Long = 0L,
    val anchorElapsedMillis: Long = 0L,
    val bootCount: Int? = null
)

internal data class ParentPinRecord(val salt: ByteArray, val verifier: ByteArray, val attempt: PinAttemptState)

internal object ParentPinPolicy {
    const val MIN_DIGITS = 6
    const val MAX_DIGITS = 12
    const val FREE_ATTEMPTS = 4
    const val MAX_FAILURES = 30
    const val MAX_COOLDOWN = 15 * 60_000L

    fun valid(pin: CharArray): Boolean = pin.size in MIN_DIGITS..MAX_DIGITS && pin.all { it in '0'..'9' }

    fun reserveAttempt(previous: PinAttemptState, now: ChildClock): PinAttemptState {
        val failures = (previous.failures + 1).coerceAtMost(MAX_FAILURES)
        val cooldown = if (failures <= FREE_ATTEMPTS) 0L else
            (30_000L shl (failures - FREE_ATTEMPTS - 1).coerceIn(0, 10)).coerceAtMost(MAX_COOLDOWN)
        return PinAttemptState(failures, cooldown, now.elapsedMillis, now.bootCount)
    }

    /**
     * Never use wall time to shorten a credential cooldown. A reboot (or a
     * backward monotonic clock) restarts the outstanding cooldown.
     */
    fun remaining(state: PinAttemptState, now: ChildClock): Pair<PinAttemptState, Long> {
        if (state.cooldownMillis == 0L) return state to 0L
        val knownDifferentBoot = state.bootCount != now.bootCount
        if (knownDifferentBoot || now.elapsedMillis < state.anchorElapsedMillis) {
            val reanchored = state.copy(anchorElapsedMillis = now.elapsedMillis, bootCount = now.bootCount)
            return reanchored to reanchored.cooldownMillis
        }
        return state to (state.cooldownMillis - (now.elapsedMillis - state.anchorElapsedMillis)).coerceAtLeast(0L)
    }
}

private object ParentPinCodec {
    fun encode(record: ParentPinRecord): String = JSONObject()
        .put("version", 1)
        .put("salt", Base64.getEncoder().encodeToString(record.salt))
        .put("verifier", Base64.getEncoder().encodeToString(record.verifier))
        .put("failures", record.attempt.failures)
        .put("cooldown", record.attempt.cooldownMillis)
        .put("elapsed", record.attempt.anchorElapsedMillis)
        .put("boot", record.attempt.bootCount ?: JSONObject.NULL).toString()

    fun decode(encoded: String): ParentPinRecord {
        require(encoded.length <= 4096)
        val json = JSONObject(encoded)
        require(json.getInt("version") == 1)
        val salt = Base64.getDecoder().decode(json.getString("salt"))
        val verifier = Base64.getDecoder().decode(json.getString("verifier"))
        val failures = json.getInt("failures")
        val cooldown = json.getLong("cooldown")
        val elapsed = json.getLong("elapsed")
        val boot = if (json.isNull("boot")) null else json.getInt("boot")
        require(salt.size == 32 && verifier.size == 32)
        require(failures in 0..ParentPinPolicy.MAX_FAILURES && cooldown in 0L..ParentPinPolicy.MAX_COOLDOWN)
        require(elapsed >= 0L && (boot == null || boot >= 0))
        require(if (failures <= ParentPinPolicy.FREE_ATTEMPTS) cooldown == 0L else cooldown > 0L)
        return ParentPinRecord(salt, verifier, PinAttemptState(failures, cooldown, elapsed, boot))
    }
}

internal sealed interface ParentPinResult {
    data object Accepted : ParentPinResult
    data object NotConfigured : ParentPinResult
    data object AlreadyConfigured : ParentPinResult
    data object InvalidFormat : ParentPinResult
    data class Rejected(val remainingBeforeCooldown: Int, val retryAfterMillis: Long) : ParentPinResult
    data class Locked(val retryAfterMillis: Long) : ParentPinResult
    data object Unavailable : ParentPinResult
    data object PersistenceFailed : ParentPinResult
}

internal enum class ParentPinStatus { NONE, CONFIGURED, UNAVAILABLE }

/**
 * Local parental credential. There is no bypass/reset method. A future setup
 * controller must require device authentication before first enrollment. Callers
 * must use the result for exactly the requested action, not as a global unlock.
 *
 * Reserve and persist each valid-format attempt before doing crypto. Process
 * death between the reservation and verification cannot erase an attempt.
 * All public PIN inputs are consumed and cleared, even on error.
 */
internal class ParentPinRepository(
    private val storage: ParentPinStorage,
    private val crypto: ParentPinCrypto
) {
    private var writeFailed = false

    @Synchronized fun status(): ParentPinStatus {
        if (writeFailed) return ParentPinStatus.UNAVAILABLE
        return try {
            val value = storage.read() ?: return ParentPinStatus.NONE
            ParentPinCodec.decode(value)
            ParentPinStatus.CONFIGURED
        } catch (_: Exception) { ParentPinStatus.UNAVAILABLE }
    }

    @Synchronized fun configure(pin: CharArray): ParentPinResult {
        try {
            if (writeFailed) return ParentPinResult.PersistenceFailed
            when (status()) {
                ParentPinStatus.CONFIGURED -> return ParentPinResult.AlreadyConfigured
                ParentPinStatus.UNAVAILABLE -> return ParentPinResult.Unavailable
                ParentPinStatus.NONE -> Unit
            }
            if (!ParentPinPolicy.valid(pin)) return ParentPinResult.InvalidFormat
            return enroll(pin, createKey = true)
        } finally { pin.fill('\u0000') }
    }

    @Synchronized fun verify(pin: CharArray, now: ChildClock): ParentPinResult {
        try { return verifyInternal(pin, now) } finally { pin.fill('\u0000') }
    }

    @Synchronized fun change(oldPin: CharArray, newPin: CharArray, now: ChildClock): ParentPinResult {
        try {
            if (!ParentPinPolicy.valid(newPin)) return ParentPinResult.InvalidFormat
            val authentication = verifyInternal(oldPin, now)
            if (authentication != ParentPinResult.Accepted) return authentication
            return enroll(newPin, createKey = false)
        } finally {
            oldPin.fill('\u0000')
            newPin.fill('\u0000')
        }
    }

    private fun enroll(pin: CharArray, createKey: Boolean): ParentPinResult {
        return try {
            val salt = crypto.salt()
            val verifier = crypto.verifier(pin, salt, createKey)
            if (verifier.size != 32) return ParentPinResult.Unavailable
            val record = ParentPinRecord(salt, verifier, PinAttemptState())
            if (persist(record)) ParentPinResult.Accepted else ParentPinResult.PersistenceFailed
        } catch (_: Exception) { ParentPinResult.Unavailable }
    }

    private fun verifyInternal(pin: CharArray, now: ChildClock): ParentPinResult {
        if (writeFailed) return ParentPinResult.PersistenceFailed
        if (!ParentPinPolicy.valid(pin)) return ParentPinResult.InvalidFormat
        val record = try {
            val encoded = storage.read() ?: return ParentPinResult.NotConfigured
            ParentPinCodec.decode(encoded)
        } catch (_: Exception) { return ParentPinResult.Unavailable }
        val (current, remaining) = ParentPinPolicy.remaining(record.attempt, now)
        if (current != record.attempt && !persist(record.copy(attempt = current))) return ParentPinResult.PersistenceFailed
        if (remaining > 0L) return ParentPinResult.Locked(remaining)
        val reserved = ParentPinPolicy.reserveAttempt(current, now)
        if (!persist(record.copy(attempt = reserved))) return ParentPinResult.PersistenceFailed

        val candidate = try { crypto.verifier(pin, record.salt, createKey = false) }
            catch (_: Exception) { return ParentPinResult.Unavailable }
        val matches = try { MessageDigest.isEqual(candidate, record.verifier) } finally { candidate.fill(0) }
        if (!matches) return ParentPinResult.Rejected(
            (ParentPinPolicy.FREE_ATTEMPTS + 1 - reserved.failures).coerceAtLeast(0), reserved.cooldownMillis)
        // A successful comparison is not reported as authenticated until its
        // durable attempt state is committed.
        return if (persist(record.copy(attempt = PinAttemptState()))) ParentPinResult.Accepted else ParentPinResult.PersistenceFailed
    }

    private fun persist(record: ParentPinRecord): Boolean {
        val written = try { storage.write(ParentPinCodec.encode(record)) } catch (_: Exception) { false }
        if (!written) writeFailed = true
        return written
    }
}
