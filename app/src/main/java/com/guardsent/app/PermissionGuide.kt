package com.guardsent.app

/** The first incomplete step; notifications are helpful but not required for blocking. */
internal enum class PermissionGuideStep { USAGE, OVERLAY, NOTIFICATIONS, COMPLETE }

internal fun nextPermissionGuideStep(usage: Boolean, overlay: Boolean, notifications: Boolean): PermissionGuideStep = when {
    !usage -> PermissionGuideStep.USAGE
    !overlay -> PermissionGuideStep.OVERLAY
    !notifications -> PermissionGuideStep.NOTIFICATIONS
    else -> PermissionGuideStep.COMPLETE
}

/** Returning without granting the requested step defers the guide until manually resumed. */
internal fun permissionGuideAdvanced(requested: PermissionGuideStep, current: PermissionGuideStep): Boolean =
    current.ordinal > requested.ordinal
