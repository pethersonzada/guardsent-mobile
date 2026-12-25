package com.guardsent.app.child

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.security.KeyStore
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
}
