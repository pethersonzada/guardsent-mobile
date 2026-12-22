package com.guardsent.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FoundationTest {
    @Test
    fun criticalCallingAndEmergencyAppsCannotBeSelected() {
        listOf(
            "com.android.phone",
            "com.android.server.telecom",
            "com.android.dialer",
            "com.google.android.dialer",
            "com.samsung.android.dialer",
            "com.samsung.android.incallui",
            "com.android.emergency",
            "com.google.android.emergency",
            "com.samsung.android.emergency",
            "com.vendor.emergencyassistant"
        ).forEach { assertFalse("Should not protect $it", GuardState.isSelectablePackage(it)) }
    }

    @Test
    fun ordinaryApplicationsRemainSelectable() {
        assertTrue(GuardState.isSelectablePackage("com.example.notes"))
    }

    @Test
    fun applicationPackageIsStable() {
        assertEquals("com.guardsent.app", BuildConfig.APPLICATION_ID)
    }
}
