package com.guardsent.app

/** A permission whose state cannot be read is treated as unavailable. */
internal inline fun permissionGranted(check: () -> Boolean): Boolean = try {
    check()
} catch (_: SecurityException) {
    false
} catch (_: IllegalStateException) {
    false
}
