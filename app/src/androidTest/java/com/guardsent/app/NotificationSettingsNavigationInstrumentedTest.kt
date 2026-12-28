package com.guardsent.app

import android.content.Intent
import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationSettingsNavigationInstrumentedTest {
    @Test
    fun genericAppDetailsComesBeforeOemNotificationSettings() {
        val destinations = notificationSettingsDestinations("com.guardsent.app")
        assertEquals(2, destinations.size)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, destinations[0].action)
        assertEquals("package:com.guardsent.app", destinations[0].data.toString())
        assertNull(destinations[0].component)
        assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, destinations[1].action)
        assertEquals("com.guardsent.app", destinations[1].getStringExtra(Settings.EXTRA_APP_PACKAGE))
    }
}
