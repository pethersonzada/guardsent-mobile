package com.guardsent.app.child

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChildRestrictionPolicyTest {
    private val eligible = setOf("app.allowed", "app.other")
    private val clock = ChildClock(10L, 1000L, 1)
    private fun state(remaining: Long = 120_000L) = ChildSessionResult.Running(
        ChildSessionEngine.start("one", ChildTimeMode.CONTINUOUS, setOf("app.allowed"), 2, clock, true)
            .copy(remainingMillis = remaining, counting = remaining > 0L)
    )

    @Test fun idleNeverModifiesNormalAppList() {
        assertTrue(childRestrictedPackages(ChildSessionResult.Idle, eligible).isEmpty())
        assertFalse(childSessionNeedsManagement(ChildSessionResult.Idle))
    }

    @Test fun ongoingSessionOnlyRestrictsEligibleAppsOutsideAllowlist() {
        assertEquals(setOf("app.other"), childRestrictedPackages(state(), eligible))
        assertTrue(childSessionNeedsManagement(state()))
    }

    @Test fun unlimitedSessionStillEnforcesAllowedApps() {
        val unlimited = ChildSessionResult.Running(
            ChildSessionEngine.start("unlimited", ChildTimeMode.CONTINUOUS, setOf("app.allowed"), null, clock, true)
        )
        assertEquals(setOf("app.other"), childRestrictedPackages(unlimited, eligible))
        assertTrue(childSessionNeedsManagement(unlimited))
    }

    @Test fun expiryRestrictsPreviouslyAllowedAppsUntilAuthenticatedEnd() {
        assertEquals(eligible, childRestrictedPackages(state(0), eligible))
        assertTrue(childSessionNeedsManagement(state(0)))
    }

    @Test fun recoveryAppsOutsideEligibilityNeverBecomeRestricted() {
        val knownRecovery = "com.android.dialer"
        assertFalse(knownRecovery in childRestrictedPackages(state(0), eligible))
        assertFalse(knownRecovery in childRestrictedPackages(ChildSessionResult.Corrupt, eligible))
    }

    @Test fun unavailableSessionDoesNotSilentlyLiftRestrictions() {
        assertEquals(eligible, childRestrictedPackages(ChildSessionResult.Corrupt, eligible))
        assertEquals(eligible, childRestrictedPackages(ChildSessionResult.PersistenceFailed, eligible))
        assertTrue(childSessionNeedsManagement(ChildSessionResult.PersistenceFailed))
    }
}
