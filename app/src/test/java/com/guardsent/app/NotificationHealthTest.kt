package com.guardsent.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationHealthTest {
    @Test fun distinguishesDisabledAppChannelAndGroup() {
        assertEquals(NotificationHealth.APP_BLOCKED, notificationHealth(false, true, true))
        assertEquals(NotificationHealth.CHANNEL_BLOCKED, notificationHealth(true, true, false))
        assertEquals(NotificationHealth.GROUP_BLOCKED, notificationHealth(true, false, true))
        assertEquals(NotificationHealth.AVAILABLE, notificationHealth(true, false, false))
    }

    @Test fun requiresAppChannelAndGroupToAllowNotifications() {
        assertTrue(notificationVisibilityAvailable(true, false, false))
        assertFalse(notificationVisibilityAvailable(false, false, false))
        assertFalse(notificationVisibilityAvailable(true, true, false))
        assertFalse(notificationVisibilityAvailable(true, false, true))
    }
}
