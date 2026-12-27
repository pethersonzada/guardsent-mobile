package com.guardsent.app

/**
 * Pure reconciliation of the last observed Android administrator state.
 * Android remains the source of truth; stored flags are only diagnostic history.
 */
internal data class AdminProtectionHistory(
    val previouslyEnabled: Boolean,
    val disabledSinceActivation: Boolean
) {
    fun reconcile(isActive: Boolean): AdminProtectionHistory = when {
        isActive -> copy(previouslyEnabled = true, disabledSinceActivation = false)
        previouslyEnabled -> copy(disabledSinceActivation = true)
        else -> this
    }
}
