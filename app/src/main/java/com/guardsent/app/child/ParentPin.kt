package com.guardsent.app.child

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONObject
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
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

    /** Separate domain from the slow PIN verifier. The random code already has 128 bits of entropy. */
    fun recoveryVerifier(code: CharArray, salt: ByteArray): ByteArray {
        val bytes = ByteArray(code.size) { code[it].code.toByte() }
        val digest = MessageDigest.getInstance("SHA-256").run {
            update("guardsent.parent.recovery.v1".toByteArray(Charsets.US_ASCII))
            update(salt)
            digest(bytes)
        }
        bytes.fill(0)
        return try { sealer.seal(digest, createKey = false) } finally { digest.fill(0) }
    }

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

internal data class ParentRecoveryRecord(
    val salt: ByteArray,
    val verifier: ByteArray,
    val attempt: PinAttemptState = PinAttemptState()
)

internal data class ParentPinRecord(
    val salt: ByteArray,
    val verifier: ByteArray,
    val attempt: PinAttemptState,
    val recovery: ParentRecoveryRecord? = null,
    val biometricId: String? = null
)

/** 16 random bytes displayed as 4 groups of 8 hexadecimal characters. */
internal object ParentRecoveryCode {
    const val HEX_LENGTH = 32
    private const val HEX = "0123456789ABCDEF"

    fun generate(random: SecureRandom = SecureRandom()): CharArray {
        val entropy = ByteArray(16).also(random::nextBytes)
        return try {
            CharArray(HEX_LENGTH) { i ->
                val value = entropy[i / 2].toInt() and 0xff
                HEX[if (i % 2 == 0) value ushr 4 else value and 0xf]
            }
        } finally { entropy.fill(0) }
    }

    /** Accept the printed groups or ungrouped ASCII hex; reject confusables and overflow. */
    fun normalize(input: CharArray): CharArray? {
        if (input.size > 64) return null
        val code = CharArray(HEX_LENGTH)
        var offset = 0
        for (c in input) {
            if (c == '-' || c == ' ') continue
            val digit = when (c) {
                in '0'..'9', in 'A'..'F' -> c
                in 'a'..'f' -> c.uppercaseChar()
                else -> { code.fill('\u0000'); return null }
            }
            if (offset == code.size) { code.fill('\u0000'); return null }
            code[offset++] = digit
        }
        if (offset != code.size) { code.fill('\u0000'); return null }
        return code
    }
}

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
    private fun encodeAttempt(json: JSONObject, attempt: PinAttemptState): JSONObject = json
        .put("failures", attempt.failures)
        .put("cooldown", attempt.cooldownMillis)
        .put("elapsed", attempt.anchorElapsedMillis)
        .put("boot", attempt.bootCount ?: JSONObject.NULL)

    private fun encodeRecovery(record: ParentRecoveryRecord): JSONObject = encodeAttempt(
        JSONObject()
            .put("salt", Base64.getEncoder().encodeToString(record.salt))
            .put("verifier", Base64.getEncoder().encodeToString(record.verifier)),
        record.attempt
    )

    fun encode(record: ParentPinRecord): String = encodeAttempt(
        JSONObject()
            .put("version", 3)
            .put("salt", Base64.getEncoder().encodeToString(record.salt))
            .put("verifier", Base64.getEncoder().encodeToString(record.verifier))
            .put("recovery", record.recovery?.let(::encodeRecovery) ?: JSONObject.NULL)
            .put("biometric", record.biometricId ?: JSONObject.NULL),
        record.attempt
    ).toString()

    private fun decodeAttempt(json: JSONObject): PinAttemptState {
        val failures = json.getInt("failures")
        val cooldown = json.getLong("cooldown")
        val elapsed = json.getLong("elapsed")
        require(json.has("boot"))
        val boot = if (json.isNull("boot")) null else json.getInt("boot")
        require(failures in 0..ParentPinPolicy.MAX_FAILURES && cooldown in 0L..ParentPinPolicy.MAX_COOLDOWN)
        require(elapsed >= 0L && (boot == null || boot >= 0))
        require(if (failures <= ParentPinPolicy.FREE_ATTEMPTS) cooldown == 0L else cooldown > 0L)
        return PinAttemptState(failures, cooldown, elapsed, boot)
    }

    private fun decodeBytes(json: JSONObject, key: String): ByteArray =
        Base64.getDecoder().decode(json.getString(key)).also { require(it.size == 32) }

    fun decode(encoded: String): ParentPinRecord {
        require(encoded.length <= 4096)
        val json = JSONObject(encoded)
        val version = json.getInt("version")
        require(version in 1..3)
        // Upgrade the previous format only through a successful durable write.
        val recovery = if (version == 1) null else {
            require(json.has("recovery"))
            if (json.isNull("recovery")) null else json.getJSONObject("recovery").let {
                ParentRecoveryRecord(decodeBytes(it, "salt"), decodeBytes(it, "verifier"), decodeAttempt(it))
            }
        }
        val biometricId = if (version < 3) null else {
            require(json.has("biometric"))
            if (json.isNull("biometric")) null else json.getString("biometric").also {
                require(it.length == 32 && it.all { c -> c in '0'..'9' || c in 'a'..'f' })
            }
        }
        return ParentPinRecord(decodeBytes(json, "salt"), decodeBytes(json, "verifier"), decodeAttempt(json), recovery, biometricId)
    }
}

internal sealed interface ParentPinResult {
    data object Accepted : ParentPinResult
    data object NotConfigured : ParentPinResult
    data object RecoveryNotConfigured : ParentPinResult
    data object AlreadyConfigured : ParentPinResult
    data object InvalidFormat : ParentPinResult
    data class Rejected(val remainingBeforeCooldown: Int, val retryAfterMillis: Long) : ParentPinResult
    data class Locked(val retryAfterMillis: Long) : ParentPinResult
    data object Unavailable : ParentPinResult
    data object PersistenceFailed : ParentPinResult
}

internal enum class ParentPinStatus { NONE, CONFIGURED, UNAVAILABLE }

/**
 * Local parental credential. First enrollment requires native authentication.
 * A PIN-authenticated, one-time recovery code can replace the PIN, but is never
 * a session authorization. Callers must scope authentication to one action.
 *
 * Reserve and persist each valid-format attempt before doing crypto. Process
 * death between the reservation and verification cannot erase an attempt.
 * All public PIN inputs are consumed and cleared, even on error.
 */
internal class ParentPinRepository(
    private val storage: ParentPinStorage,
    private val crypto: ParentPinCrypto,
    private val biometricKeys: ParentBiometricKeys? = null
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

    @Synchronized fun biometricId(): String? {
        if (writeFailed) return null
        return try { storage.read()?.let(ParentPinCodec::decode)?.biometricId }
        catch (_: Exception) { null }
    }

    /**
     * PIN is always required to enroll, replace or disable biometric authorization.
     * A newly enrolled key is committed in the credential record; old keys cannot
     * authorize actions after that commit, even if platform deletion fails.
     */
    @Synchronized fun setBiometric(pin: CharArray, enabled: Boolean, now: ChildClock): ParentPinResult {
        try {
            val auth = verifyInternal(pin, now)
            if (auth != ParentPinResult.Accepted) return auth
            val keys = biometricKeys ?: return ParentPinResult.Unavailable
            val record = try { ParentPinCodec.decode(storage.read() ?: return ParentPinResult.Unavailable) }
                catch (_: Exception) { return ParentPinResult.Unavailable }
            val previous = record.biometricId
            if (!enabled) {
                if (!persist(record.copy(biometricId = null))) return ParentPinResult.PersistenceFailed
                previous?.let { runCatching { keys.delete(it) } }
                return ParentPinResult.Accepted
            }
            val id = UUID.randomUUID().toString().replace("-", "")
            if (!runCatching { keys.create(id) }.getOrDefault(false)) return ParentPinResult.Unavailable
            if (!persist(record.copy(biometricId = id))) {
                runCatching { keys.delete(id) }
                return ParentPinResult.PersistenceFailed
            }
            previous?.let(keys::delete)
            return ParentPinResult.Accepted
        } finally { pin.fill('\u0000') }
    }

    @Synchronized fun recoveryConfigured(): Boolean {
        if (writeFailed) return false
        return try { storage.read()?.let(ParentPinCodec::decode)?.recovery != null }
        catch (_: Exception) { false }
    }

    /**
     * The UI generates the random code and asks the parent to store it before activating it.
     * Replacing an existing code requires the PIN and succeeds only after a durable write.
     */
    @Synchronized fun setRecovery(pin: CharArray, code: CharArray, now: ChildClock): ParentPinResult {
        var canonical: CharArray? = null
        try {
            canonical = ParentRecoveryCode.normalize(code) ?: return ParentPinResult.InvalidFormat
            val auth = verifyInternal(pin, now)
            if (auth != ParentPinResult.Accepted) return auth
            return try {
                val record = ParentPinCodec.decode(storage.read() ?: return ParentPinResult.Unavailable)
                val salt = crypto.salt()
                val verifier = crypto.recoveryVerifier(canonical, salt)
                if (verifier.size != 32) return ParentPinResult.Unavailable
                if (persist(record.copy(recovery = ParentRecoveryRecord(salt, verifier))))
                    ParentPinResult.Accepted else ParentPinResult.PersistenceFailed
            } catch (_: Exception) { ParentPinResult.Unavailable }
        } finally { canonical?.fill('\u0000'); pin.fill('\u0000'); code.fill('\u0000') }
    }

    /** Revoke a code without issuing a replacement; only the current PIN authorizes it. */
    @Synchronized fun revokeRecovery(pin: CharArray, now: ChildClock): ParentPinResult {
        try {
            val auth = verifyInternal(pin, now)
            if (auth != ParentPinResult.Accepted) return auth
            return try {
                val record = ParentPinCodec.decode(storage.read() ?: return ParentPinResult.Unavailable)
                if (record.recovery == null || persist(record.copy(recovery = null)))
                    ParentPinResult.Accepted else ParentPinResult.PersistenceFailed
            } catch (_: Exception) { ParentPinResult.Unavailable }
        } finally { pin.fill('\u0000') }
    }

    /**
     * Recovery has its own durable attempt budget. A PIN cooldown must not prevent
     * the legitimate parent from using the pre-enrolled code. A successful recovery
     * atomically replaces the PIN and consumes the code; it never modifies a session.
     */
    @Synchronized fun recover(code: CharArray, newPin: CharArray, now: ChildClock): ParentPinResult {
        var canonical: CharArray? = null
        try {
            if (writeFailed) return ParentPinResult.PersistenceFailed
            if (!ParentPinPolicy.valid(newPin)) return ParentPinResult.InvalidFormat
            canonical = ParentRecoveryCode.normalize(code) ?: return ParentPinResult.InvalidFormat
            val record = try {
                val encoded = storage.read() ?: return ParentPinResult.RecoveryNotConfigured
                ParentPinCodec.decode(encoded)
            } catch (_: Exception) { return ParentPinResult.Unavailable }
            val recovery = record.recovery ?: return ParentPinResult.RecoveryNotConfigured
            val (current, remaining) = ParentPinPolicy.remaining(recovery.attempt, now)
            if (current != recovery.attempt &&
                !persist(record.copy(recovery = recovery.copy(attempt = current)))) return ParentPinResult.PersistenceFailed
            if (remaining > 0L) return ParentPinResult.Locked(remaining)
            val reserved = ParentPinPolicy.reserveAttempt(current, now)
            if (!persist(record.copy(recovery = recovery.copy(attempt = reserved)))) return ParentPinResult.PersistenceFailed
            val candidate = try { crypto.recoveryVerifier(canonical, recovery.salt) }
                catch (_: Exception) { return ParentPinResult.Unavailable }
            val matches = try { MessageDigest.isEqual(candidate, recovery.verifier) } finally { candidate.fill(0) }
            if (!matches) return ParentPinResult.Rejected(
                (ParentPinPolicy.FREE_ATTEMPTS + 1 - reserved.failures).coerceAtLeast(0), reserved.cooldownMillis)
            // enroll writes one record containing the replacement PIN, fresh attempt
            // state and no recovery code. No successful result precedes that write.
            return enroll(newPin, createKey = false)
        } finally { canonical?.fill('\u0000'); code.fill('\u0000'); newPin.fill('\u0000') }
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
            val previousBiometric = if (createKey) null else storage.read()?.let(ParentPinCodec::decode)?.biometricId
            val record = ParentPinRecord(salt, verifier, PinAttemptState())
            if (persist(record)) {
                previousBiometric?.let { runCatching { biometricKeys?.delete(it) } }
                ParentPinResult.Accepted
            } else ParentPinResult.PersistenceFailed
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
