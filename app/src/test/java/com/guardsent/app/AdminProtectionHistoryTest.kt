package com.guardsent.app

import org.junit.Assert.assertEquals
import org.junit.Test

class AdminProtectionHistoryTest {
    @Test fun freshInstallWithoutAdminHasNoAlert() {
        assertEquals(AdminProtectionHistory(false, false), AdminProtectionHistory(false, false).reconcile(false))
    }

    @Test fun activatedAdminClearsPreviousWarning() {
        assertEquals(AdminProtectionHistory(true, false), AdminProtectionHistory(true, true).reconcile(true))
    }

    @Test fun previouslyActiveAdminRemovedRaisesWarning() {
        assertEquals(AdminProtectionHistory(true, true), AdminProtectionHistory(true, false).reconcile(false))
    }

    @Test fun warningPersistsWhileAdminRemainsDisabled() {
        assertEquals(AdminProtectionHistory(true, true), AdminProtectionHistory(true, true).reconcile(false))
    }

    @Test fun freshAdminActivationRecordsPriorActivation() {
        assertEquals(AdminProtectionHistory(true, false), AdminProtectionHistory(false, false).reconcile(true))
    }
}
