package com.guardsent.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GuardMachineTest {
    @Test fun perAppTimerRelocksOnlyAfterConfiguredDuration() {
        var now = 1_000L
        val m = GuardMachine("com.guardsent.app") { now }
        val pkg = "com.test.protected"
        m.updateProtected(setOf(pkg))
        m.updateRelockMinutes(mapOf(pkg to 1))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground(pkg))
        val ticket = m.blockedSession()
        assertTrue(m.releaseAfterAuthentication(pkg, ticket))
        now += 59_999L
        assertEquals(GuardMachine.Decision.IGNORE, m.relockIfDue())
        now++
        assertEquals(GuardMachine.Decision.SHOW, m.relockIfDue())
        assertFalse(m.releaseAfterAuthentication(pkg, ticket))
        assertEquals(pkg, m.blockedPackage())
    }

    @Test fun appTimerDoesNotExtendReleaseAcrossAppChangesOrClockRollback() {
        var now = 50_000L
        val m = GuardMachine("com.guardsent.app") { now }
        val pkg = "com.test.protected"
        m.updateProtected(setOf(pkg))
        m.updateRelockMinutes(mapOf(pkg to 5))
        m.onForeground(pkg)
        assertTrue(m.releaseAfterAuthentication(pkg, m.blockedSession()))
        now--
        assertEquals(GuardMachine.Decision.SHOW, m.relockIfDue())
        assertTrue(m.releaseAfterAuthentication(pkg, m.blockedSession()))
        assertEquals(GuardMachine.Decision.HIDE, m.onForeground("com.test.other"))
        now += 10 * 60_000L
        assertEquals(GuardMachine.Decision.IGNORE, m.relockIfDue())
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground(pkg))
    }

    @Test fun defaultAndInvalidTimersNeverWeakenExistingProtection() {
        var now = 0L
        val m = GuardMachine("com.guardsent.app") { now }
        val pkg = "com.test.protected"
        m.updateProtected(setOf(pkg))
        m.updateRelockMinutes(mapOf(pkg to -1))
        m.onForeground(pkg)
        assertTrue(m.releaseAfterAuthentication(pkg, m.blockedSession()))
        now += 24 * 60 * 60_000L
        assertEquals(GuardMachine.Decision.IGNORE, m.relockIfDue())
        m.updateParentalRestricted(setOf(pkg))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground(pkg))
        assertFalse(m.releaseAfterAuthentication(pkg, m.blockedSession()))
    }

    @Test fun appTimersAreIndependentAndSurviveMachineReset() {
        var now = 0L
        val m = GuardMachine("com.guardsent.app") { now }
        val first = "com.test.first"
        val second = "com.test.second"
        m.updateProtected(setOf(first, second))
        m.updateRelockMinutes(mapOf(first to 1, second to 5))
        m.reset()
        m.onForeground(second)
        assertTrue(m.releaseAfterAuthentication(second, m.blockedSession()))
        now = 60_000L
        assertEquals(GuardMachine.Decision.IGNORE, m.relockIfDue())
        now = 300_000L
        assertEquals(GuardMachine.Decision.SHOW, m.relockIfDue())
        m.onForeground(first)
        assertTrue(m.releaseAfterAuthentication(first, m.blockedSession()))
        now += 60_000L
        assertEquals(GuardMachine.Decision.SHOW, m.relockIfDue())
    }
    @Test fun reducingTimerUsesOriginalAuthenticationAndNewTicketAfterRelock() {
        var now = 1_000L
        val m = GuardMachine("com.guardsent.app") { now }
        val pkg = "com.test.protected"
        m.updateProtected(setOf(pkg))
        m.updateRelockMinutes(mapOf(pkg to 15))
        m.onForeground(pkg)
        val previousTicket = m.blockedSession()
        assertTrue(m.releaseAfterAuthentication(pkg, previousTicket))
        now += 5 * 60_000L
        m.updateRelockMinutes(mapOf(pkg to 5))
        assertEquals(GuardMachine.Decision.SHOW, m.relockIfDue())
        assertFalse(m.releaseAfterAuthentication(pkg, previousTicket))
        assertTrue(m.releaseAfterAuthentication(pkg, m.blockedSession()))
    }

    @Test fun relockLabelDescribesTimerAsAdditionalLimit() {
        assertEquals("Ao sair do aplicativo", relockRuleLabel(0))
        assertEquals("Após 1 minuto ou ao sair", relockRuleLabel(1))
        assertEquals("Após 5 minutos ou ao sair", relockRuleLabel(5))
        assertEquals("Após 15 minutos ou ao sair", relockRuleLabel(15))
    }

    private fun machine() = GuardMachine("com.guardsent.app").apply {
        updateProtected(setOf("com.test.protected", "com.guardsent.app"))
    }

    @Test fun switchingBetweenProtectedAppsRequiresBlockForEach() {
        val m = GuardMachine("com.guardsent.app")
        m.updateProtected(setOf("com.test.first", "com.test.second"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.first"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.second"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.first"))
    }

    @Test fun temporaryReleaseExpiresAfterVisitingAnotherProtectedApp() {
        val m = GuardMachine("com.guardsent.app")
        m.updateProtected(setOf("com.test.first", "com.test.second"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.first"))
        assertTrue(m.releaseAfterAuthentication("com.test.first"))
        assertEquals(GuardMachine.Decision.IGNORE, m.onForeground("com.test.first"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.second"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.first"))
    }

    @Test fun returnHomeClearsTemporaryRelease() {
        val m = machine()
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
        m.releaseAfterAuthentication("com.test.protected")
        m.returnHome()
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun criticalPackagesAreRejectedEvenWhenPassedDirectlyToMachine() {
        val m = GuardMachine("com.guardsent.app")
        m.updateProtected(setOf(
            "com.android.phone",
            "com.samsung.android.dialer",
            "com.android.settings",
            "com.vendor.emergencyassistant",
            "com.guardsent.app",
            "com.test.protected"
        ))
        listOf(
            "com.android.phone",
            "com.samsung.android.dialer",
            "com.android.settings",
            "com.vendor.emergencyassistant",
            "com.guardsent.app"
        ).forEach { pkg ->
            assertEquals(GuardMachine.Decision.HIDE, m.onForeground(pkg))
        }
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun reconnectAfterInterruptedSessionRequiresFreshBlock() {
        val m = machine()
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
        m.reset()
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun restoredSelectionDoesNotRestoreTemporaryRelease() {
        val m = machine()
        m.onForeground("com.test.protected")
        m.releaseAfterAuthentication("com.test.protected")
        m.reset()
        m.updateProtected(setOf("com.test.protected"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun selectionChangeClearsTemporaryReleaseForRemovedApp() {
        val m = machine()
        m.onForeground("com.test.protected")
        m.releaseAfterAuthentication("com.test.protected")
        m.updateProtected(emptySet())
        m.updateProtected(setOf("com.test.protected"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun changingSelectionRetriesOverlayForAlreadyBlockedPackage() {
        val m = machine()
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
        m.updateProtected(setOf("com.test.protected", "com.test.other"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun wrongPackageCannotUnlock() {
        val m = machine()
        m.onForeground("com.test.protected")
        assertFalse(m.releaseAfterAuthentication("com.test.other"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun deprecatedTestUnlockAlwaysFails() {
        val m = machine()
        m.onForeground("com.test.protected")
        assertEquals(null, m.releaseForTesting())
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun protectedPackageTriggersOverlay() {
        assertEquals(GuardMachine.Decision.SHOW, machine().onForeground("com.test.protected"))
    }

    @Test fun duplicateProtectedEventsRetryOverlayWithoutChangingSession() {
        val m = machine()
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun repeatedEventsAfterTemporaryReleaseDoNotRelock() {
        val m = machine()
        m.onForeground("com.test.protected")
        m.releaseAfterAuthentication("com.test.protected")
        assertEquals(GuardMachine.Decision.IGNORE, m.onForeground("com.test.protected"))
    }

    @Test fun repeatedUnprotectedEventsRemainIgnored() {
        val m = machine()
        assertEquals(GuardMachine.Decision.HIDE, m.onForeground("com.test.other"))
        assertEquals(GuardMachine.Decision.IGNORE, m.onForeground("com.test.other"))
    }

    @Test fun transitionToOtherPackageHidesOverlay() {
        val m = machine()
        m.onForeground("com.test.protected")
        assertEquals(GuardMachine.Decision.HIDE, m.onForeground("com.test.other"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun ownPackageIsIgnored() {
        val m = machine()
        assertEquals(GuardMachine.Decision.HIDE, m.onForeground("com.guardsent.app"))
    }

    @Test fun openingGuardsentDismissesProtectedOverlay() {
        val m = machine()
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
        assertEquals(GuardMachine.Decision.HIDE, m.onForeground("com.guardsent.app"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun openingGuardsentExpiresTemporaryRelease() {
        val m = machine()
        m.onForeground("com.test.protected")
        m.releaseAfterAuthentication("com.test.protected")
        assertEquals(GuardMachine.Decision.HIDE, m.onForeground("com.guardsent.app"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun releaseOnlyForCurrentProtectedPackage() {
        val m = machine()
        assertFalse(m.releaseAfterAuthentication("com.test.protected"))
        m.onForeground("com.test.protected")
        assertTrue(m.releaseAfterAuthentication("com.test.protected"))
        assertEquals(GuardMachine.Decision.IGNORE, m.onForeground("com.test.protected"))
    }

    @Test fun releaseExpiresWhenSwitchingAway() {
        val m = machine()
        m.onForeground("com.test.protected")
        m.releaseAfterAuthentication("com.test.protected")
        m.onForeground("com.test.other")
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun resetDisablesCurrentSession() {
        val m = machine()
        m.onForeground("com.test.protected")
        m.reset()
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun unprotectedPackageIsIgnoredForLocking() {
        assertEquals(GuardMachine.Decision.HIDE, machine().onForeground("com.test.other"))
    }

    @Test fun selectingForegroundAppReevaluatesOnNextEvent() {
        val m = GuardMachine("com.guardsent.app")
        assertEquals(GuardMachine.Decision.HIDE, m.onForeground("com.test.protected"))
        m.updateProtected(setOf("com.test.protected"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun removingProtectionReevaluatesOnNextEvent() {
        val m = machine()
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
        m.updateProtected(emptySet())
        assertEquals(GuardMachine.Decision.HIDE, m.onForeground("com.test.protected"))
    }

    @Test fun protectedSelectionRemovalStopsLocking() {
        val m = machine()
        m.updateProtected(emptySet())
        assertEquals(GuardMachine.Decision.HIDE, m.onForeground("com.test.protected"))
    }
    @Test fun staleAuthenticationCannotUnlockAfterForegroundSwitch() {
        val m = GuardMachine("com.guardsent.app")
        m.updateProtected(setOf("com.test.first", "com.test.second"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.first"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.second"))
        assertFalse(m.releaseAfterAuthentication("com.test.first"))
        assertEquals("com.test.second", m.blockedPackage())
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.second"))
    }

    @Test fun authenticationCannotReleaseAfterServiceReset() {
        val m = machine()
        m.onForeground("com.test.protected")
        m.reset()
        assertFalse(m.releaseAfterAuthentication("com.test.protected"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun authenticationCannotReleaseAfterProtectionRemoved() {
        val m = machine()
        m.onForeground("com.test.protected")
        m.updateProtected(emptySet())
        assertFalse(m.releaseAfterAuthentication("com.test.protected"))
        assertEquals(GuardMachine.Decision.HIDE, m.onForeground("com.test.protected"))
    }

    @Test fun blankForegroundEventCannotReleaseOrDismissCurrentBlock() {
        val m = machine()
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
        assertEquals(GuardMachine.Decision.IGNORE, m.onForeground(null))
        assertEquals(GuardMachine.Decision.IGNORE, m.onForeground(""))
        assertEquals("com.test.protected", m.blockedPackage())
        assertFalse(m.releaseAfterAuthentication("com.test.other"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun authenticationForPreviousAppFailsAfterSwitchToUnprotectedApp() {
        val m = machine()
        m.onForeground("com.test.protected")
        assertEquals(GuardMachine.Decision.HIDE, m.onForeground("com.test.other"))
        assertFalse(m.releaseAfterAuthentication("com.test.protected"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun cancelledAuthenticationDoesNotChangeBlockedState() {
        val m = machine()
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
        // A cancelled Android prompt never calls releaseAfterAuthentication.
        assertEquals("com.test.protected", m.blockedPackage())
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun switchingProtectionWhileBlockedInvalidatesOldAuthentication() {
        val m = GuardMachine("com.guardsent.app")
        m.updateProtected(setOf("com.test.first", "com.test.second"))
        m.onForeground("com.test.first")
        m.updateProtected(setOf("com.test.second"))
        assertFalse(m.releaseAfterAuthentication("com.test.first"))
        assertEquals(GuardMachine.Decision.HIDE, m.onForeground("com.test.first"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.second"))
    }

    @Test fun oldBiometricCallbackCannotUnlockNewSessionForSameApp() {
        val m = machine()
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
        val oldSession = m.blockedSession()
        assertEquals(GuardMachine.Decision.HIDE, m.onForeground("com.test.other"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
        assertFalse(m.releaseAfterAuthentication("com.test.protected", oldSession))
        assertEquals("com.test.protected", m.blockedPackage())
        assertTrue(m.releaseAfterAuthentication("com.test.protected", m.blockedSession()))
    }

    @Test fun serviceResetInvalidatesBiometricCallbackEvenForSameApp() {
        val m = machine()
        m.onForeground("com.test.protected")
        val oldSession = m.blockedSession()
        m.reset()
        m.onForeground("com.test.protected")
        assertFalse(m.releaseAfterAuthentication("com.test.protected", oldSession))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun returnHomeInvalidatesPendingAuthenticationSession() {
        val m = machine()
        m.onForeground("com.test.protected")
        val oldSession = m.blockedSession()
        m.returnHome()
        m.onForeground("com.test.protected")
        assertFalse(m.releaseAfterAuthentication("com.test.protected", oldSession))
    }

    @Test fun updatingProtectionInvalidatesPendingBiometricPromptForSameApp() {
        val m = machine()
        m.onForeground("com.test.protected")
        val oldSession = m.blockedSession()
        m.updateProtected(setOf("com.test.protected", "com.test.other"))
        assertFalse(m.releaseAfterAuthentication("com.test.protected", oldSession))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
        assertTrue(m.releaseAfterAuthentication("com.test.protected", m.blockedSession()))
    }

    @Test fun reapplyingSameProtectionAlsoInvalidatesPendingPrompt() {
        val m = machine()
        m.onForeground("com.test.protected")
        val oldSession = m.blockedSession()
        m.updateProtected(setOf("com.test.protected"))
        assertFalse(m.releaseAfterAuthentication("com.test.protected", oldSession))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun duplicateEventsKeepSameSessionForAutomaticAuthentication() {
        val m = machine()
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
        val session = m.blockedSession()
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
        assertEquals(session, m.blockedSession())
        assertTrue(m.releaseAfterAuthentication("com.test.protected", session))
    }

    @Test fun oldSessionCannotUnlockAfterReturningToSameApp() {
        val m = machine()
        m.onForeground("com.test.protected")
        val firstSession = m.blockedSession()
        m.onForeground("com.test.other")
        m.onForeground("com.test.protected")
        assertFalse(m.releaseAfterAuthentication("com.test.protected", firstSession))
        assertEquals("com.test.protected", m.blockedPackage())
    }

    @Test fun cancelledPromptCannotAccidentallyReleaseBlockedApp() {
        val m = machine()
        m.onForeground("com.test.protected")
        val session = m.blockedSession()
        // Dismissing the Android prompt does not call releaseAfterAuthentication.
        assertEquals("com.test.protected", m.blockedPackage())
        assertEquals(session, m.blockedSession())
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun openingMainScreenInvalidatesPendingAuthentication() {
        val m = machine()
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
        val session = m.blockedSession()
        assertEquals(GuardMachine.Decision.HIDE, m.onForeground("com.guardsent.app"))
        assertFalse(m.releaseAfterAuthentication("com.test.protected", session))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun releasedAppDoesNotReopenOverlayUntilUserLeaves() {
        val m = machine()
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
        val session = m.blockedSession()
        assertTrue(m.releaseAfterAuthentication("com.test.protected", session))
        assertEquals(GuardMachine.Decision.IGNORE, m.onForeground("com.test.protected"))
        assertEquals(GuardMachine.Decision.IGNORE, m.onForeground("com.test.protected"))
        assertEquals(GuardMachine.Decision.HIDE, m.onForeground("com.test.other"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun rapidSwitchAwayAndBackRequiresNewAuthentication() {
        val m = machine()
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
        val firstSession = m.blockedSession()
        assertTrue(m.releaseAfterAuthentication("com.test.protected", firstSession))
        // Both events can arrive in one UsageStats polling batch.
        assertEquals(GuardMachine.Decision.HIDE, m.onForeground("com.test.other"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
        assertFalse(m.releaseAfterAuthentication("com.test.protected", firstSession))
        assertEquals("com.test.protected", m.blockedPackage())
    }

    @Test fun delayedHomeActionCannotDismissNewerBlockForDifferentApp() {
        val m = GuardMachine("com.guardsent.app")
        m.updateProtected(setOf("com.test.first", "com.test.second"))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.first"))
        val oldSession = m.blockedSession()
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.second"))
        assertFalse(m.returnHomeIfBlocked("com.test.first", oldSession))
        assertEquals("com.test.second", m.blockedPackage())
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.second"))
    }

    @Test fun delayedHomeActionCannotDismissNewerBlockForSameApp() {
        val m = machine()
        m.onForeground("com.test.protected")
        val oldSession = m.blockedSession()
        m.onForeground("com.test.other")
        m.onForeground("com.test.protected")
        assertFalse(m.returnHomeIfBlocked("com.test.protected", oldSession))
        assertEquals("com.test.protected", m.blockedPackage())
    }

    @Test fun currentHomeActionClearsOnlyMatchingSession() {
        val m = machine()
        m.onForeground("com.test.protected")
        val session = m.blockedSession()
        assertTrue(m.returnHomeIfBlocked("com.test.protected", session))
        assertEquals(null, m.blockedPackage())
        assertFalse(m.returnHomeIfBlocked("com.test.protected", session))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
    }

    @Test fun recoveryReplayBlocksAppStillForegroundAfterPermissionGap() {
        val m = machine()
        m.onForeground("com.test.protected")
        val oldSession = m.blockedSession()
        m.reset()
        val cursor = ForegroundEventCursor()
        val events = cursor.consume(listOf(
            ForegroundEvent(100L, "com.test.other", "Main"),
            ForegroundEvent(200L, "com.test.protected", "Main")
        ))
        events.forEach { m.onForeground(it.packageName) }
        assertEquals("com.test.protected", m.blockedPackage())
        assertFalse(m.releaseAfterAuthentication("com.test.protected", oldSession))
    }

    @Test fun recoveryReplayDoesNotBlockAppLeftDuringPermissionGap() {
        val m = machine()
        m.reset()
        val cursor = ForegroundEventCursor()
        val events = cursor.consume(listOf(
            ForegroundEvent(100L, "com.test.protected", "Main"),
            ForegroundEvent(200L, "com.test.other", "Main")
        ))
        events.forEach { m.onForeground(it.packageName) }
        assertEquals(null, m.blockedPackage())
    }

    @Test fun homeRequestKeepsLockUntilAnotherForegroundIsObserved() {
        val m = machine()
        m.onForeground("com.test.protected")
        val session = m.blockedSession()
        assertTrue(m.isBlockedSession("com.test.protected", session))
        // A rejected or ignored Android launch does not change the machine.
        assertEquals("com.test.protected", m.blockedPackage())
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground("com.test.protected"))
        assertEquals(GuardMachine.Decision.HIDE, m.onForeground("com.test.home"))
        assertFalse(m.isBlockedSession("com.test.protected", session))
        assertFalse(m.releaseAfterAuthentication("com.test.protected", session))
    }

    @Test fun staleHomeRequestCannotValidateNewBlockedSession() {
        val m = machine()
        m.onForeground("com.test.protected")
        val oldSession = m.blockedSession()
        m.onForeground("com.test.other")
        m.onForeground("com.test.protected")
        assertFalse(m.isBlockedSession("com.test.protected", oldSession))
        assertEquals("com.test.protected", m.blockedPackage())
    }

    @Test fun permissionRevocationInvalidatesPreviouslyAuthenticatedRelease() {
        val m = machine()
        val pkg = "com.test.protected"
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground(pkg))
        val previousSession = m.blockedSession()
        assertTrue(m.releaseAfterAuthentication(pkg, previousSession))
        assertEquals(GuardMachine.Decision.IGNORE, m.onForeground(pkg))

        // The service resets its machine as soon as usage/overlay access is lost.
        m.reset()
        assertFalse(m.releaseAfterAuthentication(pkg, previousSession))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground(pkg))
        assertFalse(m.releaseAfterAuthentication(pkg, previousSession))
        assertEquals(pkg, m.blockedPackage())
    }

    @Test fun permissionRecoveryRequiresNewSessionEvenWhenSameAppStayedOpen() {
        val m = machine()
        val pkg = "com.test.protected"
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground(pkg))
        val staleSession = m.blockedSession()

        m.reset()
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground(pkg))
        val recoveredSession = m.blockedSession()
        assertFalse(m.releaseAfterAuthentication(pkg, staleSession))
        assertTrue(m.releaseAfterAuthentication(pkg, recoveredSession))
    }

    @Test fun staleCancelOrHomeActionCannotInvalidateRecoveredSession() {
        val m = machine()
        val pkg = "com.test.protected"
        m.onForeground(pkg)
        val previousSession = m.blockedSession()
        m.reset()
        m.onForeground(pkg)
        val recoveredSession = m.blockedSession()
        assertFalse(m.returnHomeIfBlocked(pkg, previousSession))
        assertTrue(m.isBlockedSession(pkg, recoveredSession))
        assertFalse(m.releaseAfterAuthentication(pkg, previousSession))
        assertEquals(pkg, m.blockedPackage())
    }

    @Test fun cancelledPromptKeepsSameBlockedSessionUntilNewForeground() {
        val m = machine()
        val pkg = "com.test.protected"
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground(pkg))
        val session = m.blockedSession()
        assertTrue(m.isBlockedSession(pkg, session))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground(pkg))
        assertEquals(session, m.blockedSession())
    }
    @Test fun obsoleteHomeRequestCannotDismissNewBlockForSamePackage() {
        val m = machine()
        val pkg = "com.test.protected"
        m.onForeground(pkg)
        val previous = m.blockedSession()
        m.onForeground("com.test.other")
        m.onForeground(pkg)
        val current = m.blockedSession()
        assertFalse(m.returnHomeIfBlocked(pkg, previous))
        assertTrue(m.isBlockedSession(pkg, current))
    }
    @Test fun biometricSuccessForOtherProtectedAppNeverReleasesCurrentBlock() {
        val m = GuardMachine("com.guardsent.app")
        m.updateProtected(setOf("com.test.first", "com.test.second"))
        m.onForeground("com.test.first")
        val firstSession = m.blockedSession()
        m.onForeground("com.test.second")
        assertFalse(m.releaseAfterAuthentication("com.test.first", firstSession))
        assertEquals("com.test.second", m.blockedPackage())
        assertTrue(m.isBlockedSession("com.test.second", m.blockedSession()))
    }
    @Test fun monitorRestartDoesNotRestorePreviousTemporaryUnlock() {
        val m = machine()
        val pkg = "com.test.protected"
        m.onForeground(pkg)
        assertTrue(m.releaseAfterAuthentication(pkg, m.blockedSession()))
        m.reset()
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground(pkg))
        assertEquals(pkg, m.blockedPackage())
    }
    @Test fun changingProtectedSelectionRejectsPendingAuthentication() {
        val m = machine()
        val pkg = "com.test.protected"
        m.onForeground(pkg)
        val oldSession = m.blockedSession()
        m.updateProtected(setOf(pkg, "com.test.other"))
        assertFalse(m.releaseAfterAuthentication(pkg, oldSession))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground(pkg))
        assertTrue(m.blockedSession() != oldSession)
    }
    @Test fun consecutiveMonitorRestartsRejectEveryOldAuthenticationSession() {
        val m = machine()
        val pkg = "com.test.protected"
        m.onForeground(pkg)
        val first = m.blockedSession()
        m.reset()
        m.onForeground(pkg)
        val second = m.blockedSession()
        m.reset()
        m.onForeground(pkg)
        assertFalse(m.releaseAfterAuthentication(pkg, first))
        assertFalse(m.releaseAfterAuthentication(pkg, second))
        assertTrue(m.isBlockedSession(pkg, m.blockedSession()))
    }
    @Test fun obsoleteHomeRequestAfterMonitorRestartDoesNotDismissAnotherProtectedApp() {
        val m = GuardMachine("com.guardsent.app")
        m.updateProtected(setOf("com.test.first", "com.test.second"))
        m.onForeground("com.test.first")
        val oldSession = m.blockedSession()
        m.reset()
        m.onForeground("com.test.second")
        assertFalse(m.returnHomeIfBlocked("com.test.first", oldSession))
        assertEquals("com.test.second", m.blockedPackage())
    }
    @Test fun parentalRestrictionChangeInvalidatesPendingAuthentication() {
        val m = machine()
        val pkg = "com.test.protected"
        m.onForeground(pkg)
        val oldSession = m.blockedSession()
        assertTrue(m.updateParentalRestricted(setOf(pkg)))
        assertFalse(m.releaseAfterAuthentication(pkg, oldSession))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground(pkg))
        assertFalse(m.releaseAfterAuthentication(pkg, m.blockedSession()))
    }
    @Test fun recoveryClearsTimedReleaseEvenBeforeItsExpiration() {
        var now = 1_000L
        val m = GuardMachine("com.guardsent.app") { now }
        val pkg = "com.test.protected"
        m.updateProtected(setOf(pkg))
        m.updateRelockMinutes(mapOf(pkg to 5))
        m.onForeground(pkg)
        assertTrue(m.releaseAfterAuthentication(pkg, m.blockedSession()))
        now += 1_000L
        assertEquals(GuardMachine.Decision.IGNORE, m.onForeground(pkg))
        m.reset()
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground(pkg))
    }
    @Test fun authenticationFromBeforeAppSwitchAndRestartCannotReleaseCurrentBlock() {
        val m = GuardMachine("com.guardsent.app")
        m.updateProtected(setOf("com.test.first", "com.test.second"))
        m.onForeground("com.test.first")
        val oldSession = m.blockedSession()
        m.onForeground("com.test.second")
        m.reset()
        m.onForeground("com.test.first")
        assertFalse(m.releaseAfterAuthentication("com.test.first", oldSession))
        assertEquals("com.test.first", m.blockedPackage())
    }
    @Test fun newlyProtectedForegroundDoesNotRequireAnotherAndroidResumeEvent() {
        val m = GuardMachine("com.guardsent.app")
        val target = "com.test.protected"
        m.onForeground(target)
        assertFalse(m.needsForegroundReevaluation(target))
        m.updateProtected(setOf(target))
        assertTrue(m.needsForegroundReevaluation(target))
        assertEquals(GuardMachine.Decision.SHOW, m.onForeground(target))
        assertFalse(m.needsForegroundReevaluation(target))
    }
}
