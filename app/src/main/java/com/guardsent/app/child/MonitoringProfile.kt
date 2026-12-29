package com.guardsent.app.child

import java.util.UUID

/** Caller serializes access to the session, credentials and profile store. */
internal fun mutateProfileWhenAuthorized(
    session: ChildSessionResult,
    authenticate: () -> ParentPinResult,
    mutate: () -> Boolean
): ParentPinResult {
    if (session != ChildSessionResult.Idle) return ParentPinResult.Unavailable
    val result = authenticate()
    if (result != ParentPinResult.Accepted) return result
    return if (mutate()) ParentPinResult.Accepted else ParentPinResult.PersistenceFailed
}

/**
 * Saved policy template, independent of the currently running child session.
 * Credentials are never stored in profiles. A parent must authenticate before
 * activating, changing or deleting a profile.
 */
internal data class MonitoringProfile(
    val id: String,
    val name: String,
    val minimumAge: Int,
    val maximumAge: Int,
    val allowedPackages: Set<String>,
    val durationMinutes: Int?,
    val timeMode: ChildTimeMode
)

internal object MonitoringProfilePolicy {
    const val MAX_PROFILES = 30
    const val MAX_NAME_LENGTH = 48

    fun valid(profile: MonitoringProfile): Boolean =
        profile.id.isNotBlank() && profile.id.length <= 64 &&
            profile.name.isNotBlank() && profile.name == profile.name.trim() &&
            profile.name.length <= MAX_NAME_LENGTH &&
            profile.minimumAge in 0..17 &&
            profile.maximumAge in profile.minimumAge..17 &&
            (profile.durationMinutes == null ||
                profile.durationMinutes in 1..ChildSessionEngine.MAX_DURATION_MINUTES) &&
            ChildSessionEngine.validPackages(profile.allowedPackages)

    fun canSave(existing: List<MonitoringProfile>, profile: MonitoringProfile): Boolean =
        valid(profile) && existing.size <= MAX_PROFILES &&
            (existing.any { it.id == profile.id } || existing.size < MAX_PROFILES) &&
            existing.none { it.id != profile.id && it.name.equals(profile.name, ignoreCase = true) }

    fun newProfile(
        name: String,
        minimumAge: Int,
        maximumAge: Int,
        allowedPackages: Set<String>,
        durationMinutes: Int?,
        timeMode: ChildTimeMode = ChildTimeMode.CONTINUOUS
    ): MonitoringProfile = MonitoringProfile(
        UUID.randomUUID().toString(), name.trim(), minimumAge, maximumAge,
        allowedPackages.toSet(), durationMinutes, timeMode
    )

    fun canStart(profile: MonitoringProfile, stored: List<MonitoringProfile>, available: Set<String>): Boolean =
        matchesStored(profile, stored) && profile.allowedPackages.isNotEmpty() &&
            unavailablePackages(profile, available).isEmpty()

    /** Null represents an explicitly unlimited profile, never an invented timer. */
    fun sessionDuration(profile: MonitoringProfile): Int? =
        profile.takeIf(::valid)?.durationMinutes

    /** An unlimited template must not inherit a previously selected duration. */
    fun durationInput(profile: MonitoringProfile): String = profile.durationMinutes?.toString().orEmpty()

    fun unavailablePackages(profile: MonitoringProfile, available: Set<String>): Set<String> =
        profile.allowedPackages - available

    /** A draft must not recreate a deleted profile or overwrite an intervening edit. */
    fun matchesEditSnapshot(draft: MonitoringProfile, expected: MonitoringProfile?, stored: List<MonitoringProfile>): Boolean =
        (expected == null || expected.id == draft.id) && stored.firstOrNull { it.id == draft.id } == expected

    fun matchesStored(profile: MonitoringProfile, stored: List<MonitoringProfile>): Boolean =
        valid(profile) && stored.firstOrNull { it.id == profile.id } == profile
}
