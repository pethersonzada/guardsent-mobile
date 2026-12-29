package com.guardsent.app

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

internal enum class NotificationHealth {
    AVAILABLE, APP_BLOCKED, CHANNEL_BLOCKED, GROUP_BLOCKED, UNAVAILABLE;

    val available: Boolean get() = this == AVAILABLE
    val childWarning: String get() = when (this) {
        AVAILABLE -> ""
        APP_BLOCKED -> "Os avisos do modo criança estão desativados nas notificações do aplicativo."
        CHANNEL_BLOCKED -> "O canal Tempo do modo criança está desativado. Os lembretes de tempo não serão exibidos."
        GROUP_BLOCKED -> "O grupo de notificações do modo criança está desativado. Os lembretes não serão exibidos."
        UNAVAILABLE -> "Não foi possível verificar as notificações do modo criança."
    }
}

internal fun notificationHealth(appEnabled: Boolean, channelBlocked: Boolean, groupBlocked: Boolean): NotificationHealth = when {
    !appEnabled -> NotificationHealth.APP_BLOCKED
    groupBlocked -> NotificationHealth.GROUP_BLOCKED
    channelBlocked -> NotificationHealth.CHANNEL_BLOCKED
    else -> NotificationHealth.AVAILABLE
}

internal fun notificationVisibilityAvailable(
    appEnabled: Boolean,
    channelBlocked: Boolean,
    groupBlocked: Boolean
): Boolean = notificationHealth(appEnabled, channelBlocked, groupBlocked).available

/** A missing channel has not been configured yet and is not itself blocked. */
internal fun monitoringNotificationsAvailable(context: Context): Boolean =
    notificationsAvailable(context, UsageGuardService.CHANNEL)

internal fun notificationsAvailable(context: Context, channelId: String): Boolean =
    readNotificationHealth(context, channelId).available

internal fun readNotificationHealth(context: Context, channelId: String): NotificationHealth = try {
    val manager = context.getSystemService(NotificationManager::class.java)
    if (manager == null) NotificationHealth.UNAVAILABLE else {
        val channel = manager.getNotificationChannel(channelId)
        val groupBlocked = channel?.group?.let { manager.getNotificationChannelGroup(it)?.isBlocked } == true
        notificationHealth(
            NotificationManagerCompat.from(context).areNotificationsEnabled() &&
                (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED),
            channel?.importance == NotificationManager.IMPORTANCE_NONE,
            groupBlocked
        )
    }
} catch (_: SecurityException) { NotificationHealth.UNAVAILABLE } catch (_: IllegalStateException) { NotificationHealth.UNAVAILABLE }

internal fun openChildNotificationSettings(context: Context, health: NotificationHealth): Boolean {
    val app = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    val channel = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .putExtra(Settings.EXTRA_CHANNEL_ID, com.guardsent.app.child.ChildRuntime.CHANNEL)
    val destinations = if (health == NotificationHealth.CHANNEL_BLOCKED) listOf(channel, app) else listOf(app)
    return destinations.any { intent ->
        try { context.startActivity(intent); true }
        catch (_: android.content.ActivityNotFoundException) { false }
        catch (_: SecurityException) { false }
        catch (_: IllegalStateException) { false }
    }
}
