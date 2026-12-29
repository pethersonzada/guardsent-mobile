package com.guardsent.app

import org.junit.Assert.assertEquals
import org.junit.Test

class PermissionGuideTest {
    @Test fun stepsFollowMissingPermissionsAndAllowExistingGrants() {
        assertEquals(PermissionGuideStep.USAGE, nextPermissionGuideStep(false, false, false))
        assertEquals(PermissionGuideStep.OVERLAY, nextPermissionGuideStep(true, false, true))
        assertEquals(PermissionGuideStep.NOTIFICATIONS, nextPermissionGuideStep(true, true, false))
        assertEquals(PermissionGuideStep.COMPLETE, nextPermissionGuideStep(true, true, true))
    }
    @org.junit.Test fun guideOnlyContinuesAfterActualProgress() {
        org.junit.Assert.assertFalse(permissionGuideAdvanced(PermissionGuideStep.USAGE, PermissionGuideStep.USAGE))
        org.junit.Assert.assertFalse(permissionGuideAdvanced(PermissionGuideStep.OVERLAY, PermissionGuideStep.USAGE))
        org.junit.Assert.assertTrue(permissionGuideAdvanced(PermissionGuideStep.USAGE, PermissionGuideStep.OVERLAY))
        org.junit.Assert.assertTrue(permissionGuideAdvanced(PermissionGuideStep.NOTIFICATIONS, PermissionGuideStep.COMPLETE))
    }
}
