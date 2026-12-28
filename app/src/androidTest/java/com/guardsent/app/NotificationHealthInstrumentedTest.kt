package com.guardsent.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class NotificationHealthInstrumentedTest {
    @Test
    fun blockedChannelIsUnavailableEvenWhenItExists() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(NotificationManager::class.java)
        val channelId = "test_blocked_notification_health"
        try {
            manager.deleteNotificationChannel(channelId)
            manager.createNotificationChannel(NotificationChannel(channelId, "Teste", NotificationManager.IMPORTANCE_NONE))
            assertFalse(notificationsAvailable(context, channelId))
        } finally {
            manager.deleteNotificationChannel(channelId)
        }
    }
}
