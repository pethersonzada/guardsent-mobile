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
        override fun read() = encoded
        override fun write(encoded: String): Boolean {
            if (writeFails) return false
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
}
