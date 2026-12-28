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
}
