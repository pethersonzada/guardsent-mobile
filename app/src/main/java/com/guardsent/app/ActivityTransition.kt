package com.guardsent.app

/**
 * Reconstructs the most recently resumed activity from an ordered usage-event window.
 * A matching pause/stop invalidates it, so a historical resume cannot be mistaken
 * for the activity currently visible after a long monitoring interruption.
 *
 * A null result means the window does not prove which app is foreground.
 */
internal data class ActivityTransition(
    val timestamp: Long,
    val packageName: String,
    val className: String,
    val resumed: Boolean
)

internal fun lastActiveActivity(transitions: List<ActivityTransition>): ActivityTransition? {
    var active: ActivityTransition? = null
    for (transition in transitions.sortedBy { it.timestamp }) {
        if (transition.resumed) {
            active = transition
        } else if (active?.packageName == transition.packageName &&
            active.className == transition.className
        ) {
            active = null
        }
    }
    return active
}

/** The private authentication task belongs to the pending target, not to the launcher.
 * Only a currently resumed authentication Activity can stand in for that target.
 * A gap still invalidates the old session before the caller reestablishes the lock.
 */
internal fun reconciledForegroundPackage(
    transitions: List<ActivityTransition>, ownPackage: String, unlockClass: String, pendingTarget: String?
): String? {
    val active = lastActiveActivity(transitions) ?: return null
    return if (active.packageName == ownPackage && active.className == unlockClass) pendingTarget
    else active.packageName
}
