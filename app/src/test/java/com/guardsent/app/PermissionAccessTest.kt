package com.guardsent.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PermissionAccessTest {
    @Test fun grantedAndDeniedStatesArePreserved() {
        assertTrue(permissionGranted { true })
        assertFalse(permissionGranted { false })
    }

    @Test fun unreadableStateDoesNotReportProtectionAvailable() {
        assertFalse(permissionGranted { throw SecurityException() })
        assertFalse(permissionGranted { throw IllegalStateException() })
    }
}
