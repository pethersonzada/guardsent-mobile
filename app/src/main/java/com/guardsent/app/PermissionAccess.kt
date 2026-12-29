package com.guardsent.app

/** A permission whose state cannot be read is treated as unavailable. */
internal inline fun permissionGranted(check: () -> Boolean): Boolean = try {
    check()
} catch (_: SecurityException) {
    false
} catch (_: IllegalStateException) {
    false
}

/** Conditions required to display a lock over another application. */
internal fun monitoringPermissionsAvailable(context: android.content.Context): Boolean =
    permissionGranted { UsageGuardService.hasUsageAccess(context) } &&
        permissionGranted { android.provider.Settings.canDrawOverlays(context) }
