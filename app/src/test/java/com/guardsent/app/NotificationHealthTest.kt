package com.guardsent.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationHealthTest {
    @Test fun requiresAppChannelAndGroupToAllowNotifications() {
        assertTrue(notificationVisibilityAvailable(true, false, false))
        assertFalse(notificationVisibilityAvailable(false, false, false))
        assertFalse(notificationVisibilityAvailable(true, true, false))
        assertFalse(notificationVisibilityAvailable(true, false, true))
    }
}
