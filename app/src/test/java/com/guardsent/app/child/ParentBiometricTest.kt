package com.guardsent.app.child

import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentBiometricTest {
    /** JVM double for policy and one-shot request logic, never used in production. */
    private class Keys : ParentBiometricKeys {
        val ids = mutableSetOf<String>()
        var available = true
        override fun create(id: String): Boolean = available && ids.add(id)
        override fun prepare(id: String): Cipher? =
            if (available && id in ids) Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.ENCRYPT_MODE, SecretKeySpec(ByteArray(32) { 7 }, "AES"))
            } else null
        override fun delete(id: String) { ids.remove(id) }
    }
    private class PinStore : ParentPinStorage {
        var value: String? = null
        var writesUntilFailure: Int? = null
        override fun read() = value
        override fun write(encoded: String): Boolean {
            if (writesUntilFailure == 0) return false
            writesUntilFailure = writesUntilFailure?.minus(1)
            value = encoded
            return true
        }
    }
    private class Sessions : ChildSessionStorage {
        var value: String? = null
        override fun read() = value
        override fun write(encoded: String?): Boolean { value = encoded; return true }
    }
    private var now = ChildClock(100L, 100_000L, 1)
    private fun pins(keys: Keys, storage: PinStore = PinStore()) = ParentPinRepository(storage,
        ParentPinCrypto(PinSealer { bytes, _ -> MessageDigest.getInstance("SHA-256").digest(bytes) }, iterations = 1_000),
        keys)
    private fun setup(keys: Keys): ParentPinRepository = pins(keys).also {
        assertEquals(ParentPinResult.Accepted, it.configure("123456".toCharArray()))
        assertEquals(ParentPinResult.Accepted, it.setBiometric("123456".toCharArray(), true, now))
    }
    private fun controller(pins: ParentPinRepository) =
        ParentSessionController(ChildSessionRepository(Sessions()), pins, { now }, { true })
    private fun ParentSessionController.start(): ChildSession {
        val result = start("123456".toCharArray(), ChildTimeMode.CONTINUOUS, setOf("app.a"), 2)
        return ((result as ParentSessionActionResult.Session).result as ChildSessionResult.Running).session
    }

    @Test fun enrollmentDefaultsToPinOnlyAndRequiresCorrectPin() {
        val keys = Keys()
        val pins = pins(keys)
        pins.configure("123456".toCharArray())
        assertNull(pins.biometricId())
        assertTrue(pins.setBiometric("999999".toCharArray(), true, now) is ParentPinResult.Rejected)
        assertTrue(keys.ids.isEmpty())
        assertEquals(ParentPinResult.Accepted, pins.setBiometric("123456".toCharArray(), true, now))
        val first = checkNotNull(pins.biometricId())
        assertTrue(first in keys.ids)
        keys.available = false
        assertEquals(ParentPinResult.Unavailable, pins.setBiometric("123456".toCharArray(), true, now))
        assertEquals(first, pins.biometricId())
        keys.available = true
        assertEquals(ParentPinResult.Accepted, pins.setBiometric("123456".toCharArray(), true, now))
        val second = checkNotNull(pins.biometricId())
        assertTrue(second != first && second in keys.ids)
        assertFalse(first in keys.ids)
        assertTrue(pins.setBiometric("999999".toCharArray(), false, now) is ParentPinResult.Rejected)
        assertEquals(second, pins.biometricId())
        assertEquals(ParentPinResult.Accepted, pins.setBiometric("123456".toCharArray(), false, now))
        assertNull(pins.biometricId())
        assertTrue(keys.ids.isEmpty())
    }

    @Test fun failedEnrollmentWriteRemovesNewKeyAndDoesNotChangePolicy() {
        val keys = Keys()
        val storage = PinStore()
        val pins = pins(keys, storage)
        pins.configure("123456".toCharArray())
        pins.setBiometric("123456".toCharArray(), true, now)
        val first = pins.biometricId()!!
        // PIN authentication reserves and then resets the attempt; fail the policy write.
        storage.writesUntilFailure = 2
        assertEquals(ParentPinResult.PersistenceFailed, pins.setBiometric("123456".toCharArray(), true, now))
        assertEquals(setOf(first), keys.ids)
        storage.writesUntilFailure = null
        assertEquals(first, pins(keys, storage).biometricId())
    }

    @Test fun pinChangeAndRecoveryRevokeBiometricKey() {
        val keys = Keys()
        val pins = setup(keys)
        assertEquals(ParentPinResult.Accepted, pins.change("123456".toCharArray(), "654321".toCharArray(), now))
        assertNull(pins.biometricId())
        assertTrue(keys.ids.isEmpty())
        pins.setBiometric("654321".toCharArray(), true, now)
        val code = "0123456789ABCDEFFEDCBA9876543210"
        pins.setRecovery("654321".toCharArray(), code.toCharArray(), now)
        assertEquals(ParentPinResult.Accepted, pins.recover(code.toCharArray(), "111111".toCharArray(), now))
        assertNull(pins.biometricId())
        assertTrue(keys.ids.isEmpty())
    }

    @Test fun missingKeyNeverCreatesReplacementAndPinStillWorks() {
        val keys = Keys()
        val pins = setup(keys)
        val id = pins.biometricId()!!
        keys.delete(id)
        val controller = controller(pins)
        val session = controller.start()
        val gate = ParentBiometricGate(keys)
        assertNull(gate.prepare(ParentBiometricAction.End(session.ticket), id, now.elapsedMillis))
        assertTrue(keys.ids.isEmpty())
        assertEquals(ParentSessionActionResult.Session(ChildSessionResult.Idle),
            controller.end(session.ticket, "123456".toCharArray()))
    }

    @Test fun validBiometricProofExtendsExactlyOnceAndBindsAction() {
        val keys = Keys()
        val pins = setup(keys)
        val controller = controller(pins)
        val session = controller.start()
        val gate = ParentBiometricGate(keys)
        val request = gate.prepare(ParentBiometricAction.Extend(session.ticket, 15), pins.biometricId()!!, now.elapsedMillis)!!
        val result = controller.completeBiometric(gate, request, request.cipher)
        val extended = ((result as ParentSessionActionResult.Session).result as ChildSessionResult.Running).session
        assertEquals(17 * ChildSessionEngine.MINUTE_MILLIS, extended.remainingMillis)
        assertEquals(ParentSessionActionResult.Session(ChildSessionResult.Conflict), controller.completeBiometric(gate, request, request.cipher))
        assertTrue(request.challenge.all { it == 0.toByte() })
        assertEquals(extended, (controller.read() as ChildSessionResult.Running).session)
    }

    @Test fun staleTicketCancelsCredentialAndLeavesNewSessionRevisionIntact() {
        val keys = Keys()
        val pins = setup(keys)
        val controller = controller(pins)
        val initial = controller.start()
        val gate = ParentBiometricGate(keys)
        val request = gate.prepare(ParentBiometricAction.End(initial.ticket), pins.biometricId()!!, now.elapsedMillis)!!
        controller.extend(initial.ticket, 5, "123456".toCharArray())
        val updated = controller.read()
        assertEquals(ParentSessionActionResult.Session(ChildSessionResult.Conflict), controller.completeBiometric(gate, request, request.cipher))
        assertEquals(updated, controller.read())
        assertTrue(request.challenge.all { it == 0.toByte() })
    }

    @Test fun cancellationReplacementWrongCipherAndTimeoutNeverAuthorize() {
        val keys = Keys()
        val pins = setup(keys)
        val id = pins.biometricId()!!
        val controller = controller(pins)
        val session = controller.start()
        val action = ParentBiometricAction.End(session.ticket)
        val gate = ParentBiometricGate(keys)
        val cancelled = gate.prepare(action, id, now.elapsedMillis)!!
        gate.cancel(cancelled)
        assertFalse(gate.consume(cancelled, cancelled.cipher, id, now.elapsedMillis))
        val replaced = gate.prepare(action, id, now.elapsedMillis)!!
        val current = gate.prepare(action, id, now.elapsedMillis)!!
        assertFalse(gate.consume(replaced, replaced.cipher, id, now.elapsedMillis))
        assertFalse(gate.consume(current, keys.prepare(id), id, now.elapsedMillis))
        assertFalse(gate.consume(current, current.cipher, id, now.elapsedMillis))
        val expired = gate.prepare(action, id, now.elapsedMillis)!!
        assertFalse(gate.consume(expired, expired.cipher, id, now.elapsedMillis + ParentBiometricGate.REQUEST_TTL_MILLIS))
        val reversed = gate.prepare(action, id, now.elapsedMillis)!!
        assertFalse(gate.consume(reversed, reversed.cipher, id, now.elapsedMillis - 1))
        val noCrypto = gate.prepare(action, id, now.elapsedMillis)!!
        assertFalse(gate.consume(noCrypto, null, id, now.elapsedMillis))
        val valid = gate.prepare(action, id, now.elapsedMillis)!!
        assertEquals(ParentSessionActionResult.Session(ChildSessionResult.Idle), controller.completeBiometric(gate, valid, valid.cipher))
    }

    @Test fun policyRevocationAndInvalidExtensionCannotAuthorize() {
        val keys = Keys()
        val pins = setup(keys)
        val controller = controller(pins)
        val session = controller.start()
        val gate = ParentBiometricGate(keys)
        val id = pins.biometricId()!!
        assertNull(gate.prepare(ParentBiometricAction.Extend(session.ticket, 2), id, now.elapsedMillis))
        val request = gate.prepare(ParentBiometricAction.End(session.ticket), id, now.elapsedMillis)!!
        pins.setBiometric("123456".toCharArray(), false, now)
        assertTrue(controller.completeBiometric(gate, request, request.cipher) is ParentSessionActionResult.Authentication)
        assertTrue(controller.read() is ChildSessionResult.Running)
    }

    @Test fun matchingCipherCallbackAloneDoesNotAuthorizeWhenOperationFails() {
        val keys = Keys()
        val pins = setup(keys)
        val controller = controller(pins)
        val session = controller.start()
        val gate = ParentBiometricGate(keys)
        val request = gate.prepare(ParentBiometricAction.End(session.ticket), pins.biometricId()!!, now.elapsedMillis)!!
        // GCM cannot reuse this initialized encryption operation after finalization.
        // The fake callback still supplies the same instance; there must be no authorization.
        request.cipher.doFinal(ByteArray(32))
        assertTrue(controller.completeBiometric(gate, request, request.cipher) is ParentSessionActionResult.Authentication)
        assertTrue(controller.read() is ChildSessionResult.Running)
    }

}
