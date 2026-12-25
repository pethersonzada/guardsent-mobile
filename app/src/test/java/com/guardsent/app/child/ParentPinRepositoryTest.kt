package com.guardsent.app.child

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentPinRepositoryTest {
    private class MemoryStore : ParentPinStorage {
        var encoded: String? = null
        var writeFails = false
        var writesUntilFailure: Int? = null
        override fun read() = encoded
        override fun write(encoded: String): Boolean {
            if (writeFails || writesUntilFailure == 0) return false
            writesUntilFailure = writesUntilFailure?.minus(1)
            this.encoded = encoded
            return true
        }
    }

    private class TestSealer : PinSealer {
        var keyExists = false
        override fun seal(derived: ByteArray, createKey: Boolean): ByteArray {
            if (createKey) keyExists = true
            check(keyExists)
            return Mac.getInstance("HmacSHA256").run {
                init(SecretKeySpec(ByteArray(32) { 7 }, "HmacSHA256"))
                doFinal(derived)
            }
        }
    }

    private val now = ChildClock(100L, 1_000_000L, 1)
    private fun at(delta: Long, boot: Int = 1, wall: Long = now.wallMillis + delta) =
        ChildClock(now.elapsedMillis + delta, wall, boot)

    private fun repo(store: MemoryStore, sealer: TestSealer): ParentPinRepository =
        ParentPinRepository(store, ParentPinCrypto(sealer, iterations = 1_000))

    @Test fun setupStoresVerifierNotPinAndWipesInputs() {
        val storage = MemoryStore()
        val repository = repo(storage, TestSealer())
        val pin = "123456".toCharArray()
        assertEquals(ParentPinStatus.NONE, repository.status())
        assertEquals(ParentPinResult.Accepted, repository.configure(pin))
        assertTrue(pin.all { it == '\u0000' })
        assertFalse(storage.encoded!!.contains("123456"))
        assertEquals(ParentPinStatus.CONFIGURED, repository.status())
        assertEquals(ParentPinResult.AlreadyConfigured, repository.configure("654321".toCharArray()))
        assertEquals(ParentPinResult.Accepted, repository.verify("123456".toCharArray(), now))
    }

    @Test fun wrongPinTriggersPersistedCooldownAndCorrectPinCannotBypassIt() {
        val storage = MemoryStore()
        val sealer = TestSealer()
        val repository = repo(storage, sealer)
        repository.configure("123456".toCharArray())
        repeat(4) {
            val result = repository.verify("999999".toCharArray(), now) as ParentPinResult.Rejected
            assertEquals(0L, result.retryAfterMillis)
        }
        val fifth = repository.verify("999999".toCharArray(), now) as ParentPinResult.Rejected
        assertEquals(30_000L, fifth.retryAfterMillis)
        val restored = repo(storage, sealer)
        assertEquals(ParentPinResult.Locked(30_000L), restored.verify("123456".toCharArray(), now))
        assertEquals(ParentPinResult.Locked(1L), restored.verify("123456".toCharArray(), at(29_999L)))
        assertEquals(ParentPinResult.Accepted, restored.verify("123456".toCharArray(), at(30_000L)))
        assertEquals(0L, (restored.verify("999999".toCharArray(), at(30_001L)) as ParentPinResult.Rejected).retryAfterMillis)
    }

    @Test fun wallClockAdvanceDoesNotShortenCooldownAndRebootRestartsIt() {
        val storage = MemoryStore()
        val sealer = TestSealer()
        val repository = repo(storage, sealer)
        repository.configure("123456".toCharArray())
        repeat(5) { repository.verify("999999".toCharArray(), now) }
        assertEquals(ParentPinResult.Locked(29_999L), repository.verify("123456".toCharArray(), at(1L, wall = now.wallMillis + 100_000_000L)))
        val afterReboot = repo(storage, sealer)
        val rebootClock = ChildClock(20L, now.wallMillis + 100_000_000L, 2)
        assertEquals(ParentPinResult.Locked(30_000L), afterReboot.verify("123456".toCharArray(), rebootClock))
        val elapsedClock = rebootClock.copy(elapsedMillis = 30_020L)
        assertEquals(ParentPinResult.Accepted, afterReboot.verify("123456".toCharArray(), elapsedClock))
    }

    @Test fun failedPersistenceNeverReportsAuthenticated() {
        val storage = MemoryStore()
        val repository = repo(storage, TestSealer())
        repository.configure("123456".toCharArray())
        val original = storage.encoded
        storage.writeFails = true
        assertEquals(ParentPinResult.PersistenceFailed, repository.verify("123456".toCharArray(), now))
        assertEquals(original, storage.encoded)
        storage.writeFails = false
        assertEquals(ParentPinResult.PersistenceFailed, repository.verify("123456".toCharArray(), now))
    }

    @Test fun absentKeyOrCorruptRecordDoesNotAllowNewEnrollment() {
        val storage = MemoryStore()
        val sealer = TestSealer()
        val repository = repo(storage, sealer)
        repository.configure("123456".toCharArray())
        sealer.keyExists = false
        assertEquals(ParentPinResult.Unavailable, repository.verify("123456".toCharArray(), now))
        assertEquals(ParentPinResult.AlreadyConfigured, repository.configure("654321".toCharArray()))
        storage.encoded = "{bad"
        assertEquals(ParentPinResult.Unavailable, repository.verify("123456".toCharArray(), now))
        assertEquals(ParentPinResult.Unavailable, repository.configure("654321".toCharArray()))
    }

    @Test fun onlyValidExistingPinCanChangeCredential() {
        val repository = repo(MemoryStore(), TestSealer())
        repository.configure("123456".toCharArray())
        assertTrue(repository.change("111111".toCharArray(), "654321".toCharArray(), now) is ParentPinResult.Rejected)
        assertEquals(ParentPinResult.Accepted, repository.change("123456".toCharArray(), "654321".toCharArray(), now))
        assertTrue(repository.verify("123456".toCharArray(), now) is ParentPinResult.Rejected)
        assertEquals(ParentPinResult.Accepted, repository.verify("654321".toCharArray(), now))
    }

    @Test fun pinLengthAndAsciiDigitsValidated() {
        val repository = repo(MemoryStore(), TestSealer())
        assertEquals(ParentPinResult.InvalidFormat, repository.configure("12345".toCharArray()))
        assertEquals(ParentPinResult.InvalidFormat, repository.configure("12345x".toCharArray()))
        assertEquals(ParentPinResult.InvalidFormat, repository.configure("1234567890123".toCharArray()))
        assertEquals(ParentPinResult.Accepted, repository.configure("012345".toCharArray()))
    }

    private val code = "12345678-90ABCDEF-FEDCBA09-87654321"

    @Test fun generatedRecoveryCodesHaveExpectedFormatAndNormalizePrintedGroups() {
        val a = ParentRecoveryCode.generate()
        val b = ParentRecoveryCode.generate()
        assertEquals(32, a.size)
        assertTrue(a.all { it in '0'..'9' || it in 'A'..'F' })
        assertFalse(a.contentEquals(b))
        val canonical = ParentRecoveryCode.normalize(code.lowercase().toCharArray())
        assertEquals(code.replace("-", ""), canonical!!.concatToString())
        assertEquals(null, ParentRecoveryCode.normalize(("X" + code).toCharArray()))
        assertEquals(null, ParentRecoveryCode.normalize("12345".toCharArray()))
        a.fill('\u0000'); b.fill('\u0000'); canonical.fill('\u0000')
    }

    @Test fun recoveryUpgradePreservesLegacyPinAndNeverStoresPlainCode() {
        val storage = MemoryStore()
        val sealer = TestSealer()
        val repository = repo(storage, sealer)
        repository.configure("123456".toCharArray())
        // Simulate the preceding release's version-1 record exactly.
        storage.encoded = org.json.JSONObject(storage.encoded!!).apply {
            put("version", 1)
            remove("recovery")
            remove("biometric")
        }.toString()
        val restored = repo(storage, sealer)
        assertEquals(ParentPinStatus.CONFIGURED, restored.status())
        assertFalse(restored.recoveryConfigured())
        val pin = "123456".toCharArray()
        val input = code.toCharArray()
        assertEquals(ParentPinResult.Accepted, restored.setRecovery(pin, input, now))
        assertTrue(pin.all { it == '\u0000' } && input.all { it == '\u0000' })
        assertFalse(storage.encoded!!.contains(code))
        assertFalse(storage.encoded!!.contains(code.replace("-", "")))
        assertEquals(3, org.json.JSONObject(storage.encoded!!).getInt("version"))
        assertTrue(repo(storage, sealer).recoveryConfigured())
    }

    @Test fun recoveryNeedsExistingPinAndIsConsumedWithReplacement() {
        val storage = MemoryStore()
        val sealer = TestSealer()
        val repository = repo(storage, sealer)
        repository.configure("123456".toCharArray())
        assertTrue(repository.setRecovery("111111".toCharArray(), code.toCharArray(), now) is ParentPinResult.Rejected)
        assertFalse(repository.recoveryConfigured())
        assertEquals(ParentPinResult.Accepted, repository.setRecovery("123456".toCharArray(), code.toCharArray(), now))
        val restored = repo(storage, sealer)
        val entered = code.lowercase().toCharArray()
        val newPin = "654321".toCharArray()
        assertEquals(ParentPinResult.Accepted, restored.recover(entered, newPin, now))
        assertTrue(entered.all { it == '\u0000' } && newPin.all { it == '\u0000' })
        assertFalse(repo(storage, sealer).recoveryConfigured())
        assertEquals(ParentPinResult.RecoveryNotConfigured, restored.recover(code.toCharArray(), "111111".toCharArray(), now))
        assertTrue(restored.verify("123456".toCharArray(), now) is ParentPinResult.Rejected)
        assertEquals(ParentPinResult.Accepted, restored.verify("654321".toCharArray(), now))
    }

    @Test fun recoveryAttemptRateLimitIsIndependentAndPersistsAcrossReboot() {
        val storage = MemoryStore()
        val sealer = TestSealer()
        val repository = repo(storage, sealer)
        repository.configure("123456".toCharArray())
        repository.setRecovery("123456".toCharArray(), code.toCharArray(), now)
        val incorrect = "0".repeat(32)
        repeat(5) { repository.recover(incorrect.toCharArray(), "654321".toCharArray(), now) }
        // A code cooldown does not prevent an ordinary correct PIN.
        assertEquals(ParentPinResult.Accepted, repository.verify("123456".toCharArray(), now))
        val restored = repo(storage, sealer)
        assertEquals(ParentPinResult.Locked(30_000L), restored.recover(code.toCharArray(), "654321".toCharArray(), now))
        val reboot = ChildClock(10L, now.wallMillis + 1_000_000L, 2)
        assertEquals(ParentPinResult.Locked(30_000L), restored.recover(code.toCharArray(), "654321".toCharArray(), reboot))
        assertEquals(ParentPinResult.Accepted, restored.recover(code.toCharArray(), "654321".toCharArray(), reboot.copy(elapsedMillis = 30_010L)))
    }

    @Test fun recoveryRemainsAvailableAfterPinCooldownAndChangeRevokesOldCode() {
        val storage = MemoryStore()
        val sealer = TestSealer()
        val repository = repo(storage, sealer)
        repository.configure("123456".toCharArray())
        repository.setRecovery("123456".toCharArray(), code.toCharArray(), now)
        repeat(5) { repository.verify("999999".toCharArray(), now) }
        assertEquals(ParentPinResult.Locked(30_000L), repository.verify("123456".toCharArray(), now))
        assertEquals(ParentPinResult.Accepted, repository.recover(code.toCharArray(), "654321".toCharArray(), now))
        assertEquals(ParentPinResult.Accepted, repository.setRecovery("654321".toCharArray(), code.toCharArray(), now))
        assertEquals(ParentPinResult.Accepted, repository.change("654321".toCharArray(), "987654".toCharArray(), now))
        assertFalse(repository.recoveryConfigured())
        assertEquals(ParentPinResult.RecoveryNotConfigured, repository.recover(code.toCharArray(), "111111".toCharArray(), now))
    }

    @Test fun replacingCodeInvalidatesPreviousOneAndWrongPinDoesNotReplace() {
        val repository = repo(MemoryStore(), TestSealer())
        repository.configure("123456".toCharArray())
        repository.setRecovery("123456".toCharArray(), code.toCharArray(), now)
        val otherCode = "A".repeat(32)
        assertTrue(repository.setRecovery("111111".toCharArray(), otherCode.toCharArray(), now) is ParentPinResult.Rejected)
        assertEquals(ParentPinResult.Accepted, repository.setRecovery("123456".toCharArray(), otherCode.toCharArray(), now))
        assertTrue(repository.recover(code.toCharArray(), "654321".toCharArray(), now) is ParentPinResult.Rejected)
        assertEquals(ParentPinResult.Accepted, repository.recover(otherCode.toCharArray(), "654321".toCharArray(), now))
    }

    @Test fun recoveryStorageFailureCannotReplacePinOrLoseTheCode() {
        val storage = MemoryStore()
        val sealer = TestSealer()
        val repository = repo(storage, sealer)
        repository.configure("123456".toCharArray())
        repository.setRecovery("123456".toCharArray(), code.toCharArray(), now)
        val original = storage.encoded
        storage.writeFails = true
        assertEquals(ParentPinResult.PersistenceFailed, repository.recover(code.toCharArray(), "654321".toCharArray(), now))
        assertEquals(original, storage.encoded)
        storage.writeFails = false
        val restored = repo(storage, sealer)
        assertTrue(restored.recoveryConfigured())
        assertEquals(ParentPinResult.Accepted, restored.verify("123456".toCharArray(), now))
        assertEquals(ParentPinResult.Accepted, restored.recover(code.toCharArray(), "654321".toCharArray(), now))
    }

    @Test fun recoveryCannotBypassMissingKeystoreKeyOrCorruptRecord() {
        val storage = MemoryStore()
        val sealer = TestSealer()
        val repository = repo(storage, sealer)
        repository.configure("123456".toCharArray())
        repository.setRecovery("123456".toCharArray(), code.toCharArray(), now)
        sealer.keyExists = false
        assertEquals(ParentPinResult.Unavailable, repository.recover(code.toCharArray(), "654321".toCharArray(), now))
        assertEquals(ParentPinResult.AlreadyConfigured, repository.configure("654321".toCharArray()))
        storage.encoded = org.json.JSONObject(storage.encoded!!).apply { remove("recovery") }.toString()
        assertEquals(ParentPinStatus.UNAVAILABLE, repository.status())
        assertEquals(ParentPinResult.Unavailable, repository.recover(code.toCharArray(), "654321".toCharArray(), now))
    }


    @Test fun failureAfterCorrectRecoveryComparisonDoesNotConsumeCodeOrReplacePin() {
        val storage = MemoryStore()
        val sealer = TestSealer()
        val repository = repo(storage, sealer)
        repository.configure("123456".toCharArray())
        repository.setRecovery("123456".toCharArray(), code.toCharArray(), now)
        // Reserve the recovery attempt successfully, then fail the final enrollment write.
        storage.writesUntilFailure = 1
        assertEquals(ParentPinResult.PersistenceFailed, repository.recover(code.toCharArray(), "654321".toCharArray(), now))
        storage.writesUntilFailure = null
        val restored = repo(storage, sealer)
        assertTrue(restored.recoveryConfigured())
        assertEquals(ParentPinResult.Accepted, restored.verify("123456".toCharArray(), now))
        assertEquals(ParentPinResult.Accepted, restored.recover(code.toCharArray(), "654321".toCharArray(), now))
    }


    @Test fun revocationRequiresCurrentPinAndInvalidatesCode() {
        val repository = repo(MemoryStore(), TestSealer())
        repository.configure("123456".toCharArray())
        repository.setRecovery("123456".toCharArray(), code.toCharArray(), now)
        assertTrue(repository.revokeRecovery("111111".toCharArray(), now) is ParentPinResult.Rejected)
        assertTrue(repository.recoveryConfigured())
        assertEquals(ParentPinResult.Accepted, repository.revokeRecovery("123456".toCharArray(), now))
        assertFalse(repository.recoveryConfigured())
        assertEquals(ParentPinResult.RecoveryNotConfigured, repository.recover(code.toCharArray(), "654321".toCharArray(), now))
    }


    @Test fun versionTwoRecoveryMigratesWithoutEnablingBiometrics() {
        val storage = MemoryStore()
        val sealer = TestSealer()
        val repository = repo(storage, sealer)
        repository.configure("123456".toCharArray())
        repository.setRecovery("123456".toCharArray(), code.toCharArray(), now)
        storage.encoded = org.json.JSONObject(storage.encoded!!).apply {
            put("version", 2)
            remove("biometric")
        }.toString()
        val restored = repo(storage, sealer)
        assertEquals(null, restored.biometricId())
        assertTrue(restored.recoveryConfigured())
        assertEquals(ParentPinResult.Accepted, restored.verify("123456".toCharArray(), now))
        assertEquals(3, org.json.JSONObject(storage.encoded!!).getInt("version"))
        assertEquals(ParentPinResult.Accepted, restored.recover(code.toCharArray(), "654321".toCharArray(), now))
    }

}
