package com.guardsent.app

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

internal fun notificationVisibilityAvailable(
    appEnabled: Boolean,
    channelBlocked: Boolean,
    groupBlocked: Boolean
): Boolean = appEnabled && !channelBlocked && !groupBlocked

/** A missing channel has not been configured yet and is not itself blocked. */
internal fun monitoringNotificationsAvailable(context: Context): Boolean =
    notificationsAvailable(context, UsageGuardService.CHANNEL)

internal fun notificationsAvailable(context: Context, channelId: String): Boolean = try {
    val manager = context.getSystemService(NotificationManager::class.java)
    if (manager == null) false else {
        val channel = manager.getNotificationChannel(channelId)
        val groupBlocked = channel?.group?.let { manager.getNotificationChannelGroup(it)?.isBlocked } == true
        notificationVisibilityAvailable(
            NotificationManagerCompat.from(context).areNotificationsEnabled() &&
                (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED),
            channel?.importance == NotificationManager.IMPORTANCE_NONE,
            groupBlocked
        )
    }
} catch (_: SecurityException) { false } catch (_: IllegalStateException) { false }
