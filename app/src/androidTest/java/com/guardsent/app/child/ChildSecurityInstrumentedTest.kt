package com.guardsent.app.child

import androidx.biometric.BiometricManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.security.KeyStore
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChildSecurityInstrumentedTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun actualAndroidKeyStoreAndPreferencesSurviveRepositoryRecreation() {
        val suffix = UUID.randomUUID().toString()
        val alias = "guardsent.test.parent.$suffix"
        val name = "guardsent_test_pin_$suffix"
        val clock = readChildClock(context)
        try {
            val first = ParentPinRepository(ParentPinPreferences(context, name), ParentPinCrypto(AndroidParentPinSealer(alias)))
            assertEquals(ParentPinResult.Accepted, first.configure("123456".toCharArray()))
            val recreated = ParentPinRepository(ParentPinPreferences(context, name), ParentPinCrypto(AndroidParentPinSealer(alias)))
            assertEquals(ParentPinStatus.CONFIGURED, recreated.status())
            assertTrue(recreated.verify("654321".toCharArray(), clock) is ParentPinResult.Rejected)
            assertEquals(ParentPinResult.Accepted, recreated.verify("123456".toCharArray(), clock))
        } finally {
            context.deleteSharedPreferences(name)
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
        }
    }

    @Test fun sessionRecordRemainsExpiredAfterRepositoryRecreation() {
        val name = "guardsent_test_session_${UUID.randomUUID()}"
        val clock = readChildClock(context)
        try {
            val first = ChildSessionRepository(ChildSessionPreferences(context, name))
            val started = first.start(ChildTimeMode.CONTINUOUS, setOf("example.app"), 1, clock, true)
            assertTrue(started is ChildSessionResult.Running)
            val second = ChildSessionRepository(ChildSessionPreferences(context, name))
            val later = clock.copy(elapsedMillis = clock.elapsedMillis + 60_000L, wallMillis = clock.wallMillis + 60_000L)
            val expired = second.checkpoint(later, true) as ChildSessionResult.Running
            assertTrue(expired.session.expired)
            val third = ChildSessionRepository(ChildSessionPreferences(context, name))
            assertTrue((third.read() as ChildSessionResult.Running).session.expired)
            assertEquals(setOf("example.app"), (third.read() as ChildSessionResult.Running).session.allowedPackages)
        } finally {
            context.deleteSharedPreferences(name)
        }
    }

    @Test fun recoveryCodeWorksAfterRecreationAndIsConsumedInRealKeyStore() {
        val suffix = UUID.randomUUID().toString()
        val alias = "guardsent.test.recovery.$suffix"
        val name = "guardsent_test_recovery_$suffix"
        val clock = readChildClock(context)
        val code = ParentRecoveryCode.generate()
        try {
            val first = ParentPinRepository(ParentPinPreferences(context, name), ParentPinCrypto(AndroidParentPinSealer(alias)))
            assertEquals(ParentPinResult.Accepted, first.configure("123456".toCharArray()))
            assertEquals(ParentPinResult.Accepted, first.setRecovery("123456".toCharArray(), code.copyOf(), clock))
            val recreated = ParentPinRepository(ParentPinPreferences(context, name), ParentPinCrypto(AndroidParentPinSealer(alias)))
            assertTrue(recreated.recoveryConfigured())
            assertEquals(ParentPinResult.Accepted, recreated.recover(code.copyOf(), "654321".toCharArray(), clock))
            val after = ParentPinRepository(ParentPinPreferences(context, name), ParentPinCrypto(AndroidParentPinSealer(alias)))
            assertEquals(false, after.recoveryConfigured())
            assertEquals(ParentPinResult.RecoveryNotConfigured, after.recover(code.copyOf(), "111111".toCharArray(), clock))
            assertEquals(ParentPinResult.Accepted, after.verify("654321".toCharArray(), clock))
        } finally {
            code.fill('\u0000')
            context.deleteSharedPreferences(name)
            KeyStore.getInstance("AndroidKeyStore").apply { load(null); deleteEntry(alias) }
        }
    }


    @Test fun missingBiometricKeyIsNotRecreatedByPreparingAction() {
        val id = UUID.randomUUID().toString().replace("-", "")
        val keys = AndroidParentBiometricKeys()
        try {
            assertNull(keys.prepare(id))
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            assertTrue(!store.containsAlias("guardsent.parent.biometric.$id"))
        } finally { keys.delete(id) }
    }

    @Test fun authenticationBoundKeyCannotEncryptWithoutBiometricPromptWhenEnrolled() {
        assumeTrue(BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
            BiometricManager.BIOMETRIC_SUCCESS)
        val id = UUID.randomUUID().toString().replace("-", "")
        val keys = AndroidParentBiometricKeys()
        try {
            assertTrue(keys.create(id))
            val cipher = keys.prepare(id)
            if (cipher != null) assertTrue(runCatching { cipher.doFinal(ByteArray(32)) }.isFailure)
        } finally { keys.delete(id) }
    }

}
