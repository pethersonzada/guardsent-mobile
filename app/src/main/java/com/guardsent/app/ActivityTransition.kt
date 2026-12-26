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
