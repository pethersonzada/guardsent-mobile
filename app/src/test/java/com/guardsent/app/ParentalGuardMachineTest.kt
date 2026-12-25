package com.guardsent.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentalGuardMachineTest {
    private fun machine() = GuardMachine("com.guardsent.app")

    @Test fun parentalBlockCannotBeReleasedByNormalBiometricCallback() {
        val guard = machine()
        guard.updateParentalRestricted(setOf("app.child.denied"))
        assertEquals(GuardMachine.Decision.SHOW, guard.onForeground("app.child.denied"))
        val session = guard.blockedSession()
        assertFalse(guard.releaseAfterAuthentication("app.child.denied", session))
        assertFalse(guard.releaseAfterAuthentication("app.child.denied"))
        assertEquals("app.child.denied", guard.blockedPackage())
    }

    @Test fun expiryInvalidatesAlreadyReleasedOrdinaryApp() {
        val guard = machine()
        guard.updateProtected(setOf("app.allowed"))
        assertEquals(GuardMachine.Decision.SHOW, guard.onForeground("app.allowed"))
        val old = guard.blockedSession()
        assertTrue(guard.releaseAfterAuthentication("app.allowed", old))
        assertTrue(guard.updateParentalRestricted(setOf("app.allowed")))
        assertEquals(GuardMachine.Decision.SHOW, guard.onForeground("app.allowed"))
        assertFalse(guard.releaseAfterAuthentication("app.allowed", old))
        assertFalse(guard.releaseAfterAuthentication("app.allowed", guard.blockedSession()))
    }

    @Test fun endingParentSessionRestoresOrdinaryProtectionNotAnUnlock() {
        val guard = machine()
        guard.updateProtected(setOf("app.protected"))
        guard.updateParentalRestricted(setOf("app.protected", "app.other"))
        guard.onForeground("app.protected")
        val old = guard.blockedSession()
        guard.updateParentalRestricted(emptySet())
        assertEquals(GuardMachine.Decision.SHOW, guard.onForeground("app.protected"))
        assertFalse(guard.releaseAfterAuthentication("app.protected", old))
        assertTrue(guard.releaseAfterAuthentication("app.protected", guard.blockedSession()))
        assertEquals(GuardMachine.Decision.HIDE, guard.onForeground("app.other"))
    }

    @Test fun parentPolicyAndSavedApplicationSelectionRemainIndependent() {
        val guard = machine()
        guard.updateProtected(setOf("app.normal"))
        guard.updateParentalRestricted(setOf("app.denied"))
        guard.updateProtected(emptySet())
        assertEquals(GuardMachine.Decision.SHOW, guard.onForeground("app.denied"))
        assertTrue(guard.isParentalRestricted("app.denied"))
        assertEquals(GuardMachine.Decision.HIDE, guard.onForeground("app.normal"))
    }

    @Test fun unchangedPolicyDoesNotInvalidateInFlightOrdinaryPrompt() {
        val guard = machine()
        guard.updateProtected(setOf("app.normal"))
        guard.updateParentalRestricted(setOf("app.denied"))
        guard.onForeground("app.normal")
        val token = guard.blockedSession()
        assertFalse(guard.updateParentalRestricted(setOf("app.denied")))
        assertEquals(token, guard.blockedSession())
        assertTrue(guard.releaseAfterAuthentication("app.normal", token))
    }

    @Test fun systemRecoveryPackagesAreExcludedEvenIfProvidedAsRestrictions() {
        val guard = machine()
        guard.updateParentalRestricted(setOf("android", "com.android.settings", "com.android.dialer", "com.guardsent.app", "app.denied"))
        assertFalse(guard.isParentalRestricted("com.android.settings"))
        assertFalse(guard.isParentalRestricted("com.android.dialer"))
        assertFalse(guard.isParentalRestricted("com.guardsent.app"))
        assertTrue(guard.isParentalRestricted("app.denied"))
    }
}
