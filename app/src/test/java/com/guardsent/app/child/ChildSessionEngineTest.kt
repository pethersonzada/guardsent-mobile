package com.guardsent.app.child

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChildSessionEngineTest {
    private val minute = ChildSessionEngine.MINUTE_MILLIS
    private val origin = ChildClock(100_000L, 1_000_000L, 5)
    private fun later(minutes: Long, boot: Int = 5) =
        ChildClock(origin.elapsedMillis + minutes * minute, origin.wallMillis + minutes * minute, boot)

    private fun start(mode: ChildTimeMode = ChildTimeMode.CONTINUOUS, minutes: Int = 120, interactive: Boolean = true) =
        ChildSessionEngine.start("session-1", mode, setOf("app.allowed"), minutes, origin, interactive)

    @Test fun continuousClockCountsWithScreenOff() {
        val result = ChildSessionEngine.tick(start(interactive = false), later(30), false)
        assertEquals(90 * minute, result.session.remainingMillis)
        assertTrue(result.session.counting)
    }

    @Test fun effectiveClockPausesAndResumesUsingPreviousObservation() {
        val session = start(ChildTimeMode.ACTIVE_USE)
        val screenOff = ChildSessionEngine.tick(session, later(10), false).session
        assertEquals(110 * minute, screenOff.remainingMillis)
        assertFalse(screenOff.counting)
        val screenOn = ChildSessionEngine.tick(screenOff, later(40), true).session
        assertEquals(110 * minute, screenOn.remainingMillis)
        assertEquals(100 * minute, ChildSessionEngine.tick(screenOn, later(50), true).session.remainingMillis)
    }

    @Test fun wallRollbackDuringSameBootCannotExtendTime() {
        val rolledBack = ChildClock(origin.elapsedMillis + 10 * minute, origin.wallMillis - 5 * minute, 5)
        val result = ChildSessionEngine.tick(start(), rolledBack, true)
        assertEquals(110 * minute, result.session.remainingMillis)
        assertEquals(origin.wallMillis + 10 * minute, result.session.wallFloorMillis)
    }

    @Test fun continuousClockSubtractsDowntimeAfterReboot() {
        val afterReboot = ChildClock(500L, origin.wallMillis + 70 * minute, 6)
        assertEquals(50 * minute, ChildSessionEngine.tick(start(), afterReboot, true).session.remainingMillis)
    }

    @Test fun backwardsWallClockAcrossBootExpiresRatherThanGrantsTime() {
        val afterReboot = ChildClock(500L, origin.wallMillis - 1L, 6)
        val result = ChildSessionEngine.tick(start(), afterReboot, true)
        assertTrue(result.session.expired)
        assertTrue(result.justExpired)
        assertNull(result.warningMinutes)
    }

    @Test fun backwardsMonotonicClockWithinSameBootExpires() {
        val invalid = ChildClock(1L, origin.wallMillis, 5)
        assertTrue(ChildSessionEngine.tick(start(), invalid, true).session.expired)
    }

    @Test fun unknownIntervalChargedConservativelyForEffectiveUse() {
        val paused = start(ChildTimeMode.ACTIVE_USE, interactive = false)
        assertEquals(100 * minute, ChildSessionEngine.tick(paused, later(20), true, uncertainInterval = true).session.remainingMillis)
    }

    @Test fun warningCrossedOnlyOnceAndOnlyClosestThresholdReported() {
        val initial = start(minutes = 20)
        val after = ChildSessionEngine.tick(initial, later(18), true)
        assertEquals(5, after.warningMinutes)
        assertEquals(setOf(15, 5), after.session.deliveredWarnings)
        val duplicate = ChildSessionEngine.tick(after.session, later(18), true)
        assertNull(duplicate.warningMinutes)
        assertEquals(1, ChildSessionEngine.tick(duplicate.session, later(19), true).warningMinutes)
    }

    @Test fun expiryIsPersistentAndExtensionResetsApplicableWarnings() {
        val before = ChildSessionEngine.tick(start(minutes = 20), later(19), true)
        assertEquals(1, before.warningMinutes)
        val expired = ChildSessionEngine.tick(before.session, later(20), true)
        assertTrue(expired.justExpired)
        assertTrue(expired.session.expired)
        assertNull(expired.warningMinutes)
        val stillExpired = ChildSessionEngine.tick(expired.session, later(30), true)
        assertFalse(stillExpired.justExpired)
        val extended = ChildSessionEngine.extend(stillExpired.session, 30, later(30), true)!!
        assertEquals(30 * minute, extended.remainingMillis)
        assertTrue(extended.deliveredWarnings.isEmpty())
        assertNotEquals(expired.session.ticket, extended.ticket)
    }

    @Test fun extensionsBoundedAndUnsupportedIntervalsRejected() {
        assertNull(ChildSessionEngine.extend(start(minutes = 1440), 5, origin, true))
        assertNull(ChildSessionEngine.extend(start(), 6, origin, true))
    }
}
