package com.guardsent.app.child

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MonitoringProfileTest {
    private fun profile(name: String = "Eduarda", duration: Int? = 45) =
        MonitoringProfile("profile-1", name, 6, 12, setOf("com.example.education"),
            duration, ChildTimeMode.CONTINUOUS)

    @Test fun acceptsNamedProfileWithCustomAgeRangeAndApps() {
        assertTrue(MonitoringProfilePolicy.valid(profile()))
    }

    @Test fun identifiesAppsMissingFromTheAvailableSelection() {
        val saved = profile().copy(allowedPackages = setOf("app.visible", "app.missing"))
        assertEquals(setOf("app.missing"), MonitoringProfilePolicy.unavailablePackages(saved, setOf("app.visible")))
        assertEquals(emptySet<String>(), MonitoringProfilePolicy.unavailablePackages(saved, saved.allowedPackages))
        assertEquals(setOf("app.visible", "app.missing"), saved.allowedPackages)
    }

    @Test fun quickStartRejectsChangedRemovedOrInvalidProfiles() {
        val saved = profile()
        assertTrue(MonitoringProfilePolicy.matchesStored(saved, listOf(saved)))
        assertFalse(MonitoringProfilePolicy.matchesStored(saved, emptyList()))
        assertFalse(MonitoringProfilePolicy.matchesStored(saved, listOf(saved.copy(durationMinutes = 60))))
        assertFalse(MonitoringProfilePolicy.matchesStored(saved.copy(name = ""), listOf(saved.copy(name = ""))))
    }

    @Test fun quickStartRequiresExactProfileAndAllAppsIncludingUnlimited() {
        val saved = profile(duration = null)
        assertTrue(MonitoringProfilePolicy.canStart(saved, listOf(saved), saved.allowedPackages))
        assertFalse(MonitoringProfilePolicy.canStart(saved, listOf(saved), emptySet()))
        assertFalse(MonitoringProfilePolicy.canStart(saved, listOf(saved.copy(durationMinutes = 30)), saved.allowedPackages))
        val empty = saved.copy(allowedPackages = emptySet())
        assertFalse(MonitoringProfilePolicy.canStart(empty, listOf(empty), emptySet()))
    }

    @Test fun acceptsUnlimitedTemplateButDoesNotInventTimer() {
        val unlimited = profile(duration = null)
        assertTrue(MonitoringProfilePolicy.valid(unlimited))
        assertNull(MonitoringProfilePolicy.sessionDuration(unlimited))
        assertEquals("", MonitoringProfilePolicy.durationInput(unlimited))
        assertEquals("45", MonitoringProfilePolicy.durationInput(profile()))
    }

    @Test fun rejectsInvalidAgeRangesAndEmptyNames() {
        assertFalse(MonitoringProfilePolicy.valid(profile().copy(minimumAge = 13, maximumAge = 6)))
        assertFalse(MonitoringProfilePolicy.valid(profile(name = " ")))
        assertFalse(MonitoringProfilePolicy.valid(profile().copy(maximumAge = 18)))
    }

    @Test fun rejectsDuplicateNamesEvenWithDifferentIds() {
        assertFalse(MonitoringProfilePolicy.canSave(
            listOf(profile()), profile("eduarda").copy(id = "profile-2")
        ))
    }

    @Test fun renameKeepsIdentityAndCannotOverwriteAnotherProfile() {
        val first = profile()
        val second = profile("Pedro").copy(id = "profile-2")
        assertTrue(MonitoringProfilePolicy.canSave(listOf(first, second), first.copy(name = "Ana")))
        assertFalse(MonitoringProfilePolicy.canSave(listOf(first, second), first.copy(name = "PEDRO")))
        assertFalse(MonitoringProfilePolicy.canSave(listOf(first), first.copy(id = "profile-new")))
    }

    @Test fun editingRequiresTheOriginalProfileSnapshot() {
        val original = profile()
        val draft = original.copy(name = "Ana")
        assertTrue(MonitoringProfilePolicy.matchesEditSnapshot(draft, original, listOf(original)))
        assertFalse(MonitoringProfilePolicy.matchesEditSnapshot(draft, original, emptyList()))
        assertFalse(MonitoringProfilePolicy.matchesEditSnapshot(draft, original, listOf(original.copy(durationMinutes = 60))))
        assertFalse(MonitoringProfilePolicy.matchesEditSnapshot(draft, null, listOf(original)))
        assertTrue(MonitoringProfilePolicy.matchesEditSnapshot(draft.copy(id = "new"), null, listOf(original)))
    }

    @Test fun preservesSavedPoliciesAcrossSerialization() {
        val original = listOf(profile(), profile("Miguel", 120).copy(id = "profile-2"))
        assertEquals(original, MonitoringProfileCodec.decode(MonitoringProfileCodec.encode(original)))
    }

    @Test fun rejectsUnsupportedDuration() {
        assertFalse(MonitoringProfilePolicy.valid(profile(duration = 0)))
        assertFalse(MonitoringProfilePolicy.valid(profile(duration = 1441)))
    }

    @Test fun profileMutationRequiresIdleSessionAndSuccessfulAuthentication() {
        var authentications = 0
        var writes = 0
        val blocked = mutateProfileWhenAuthorized(ChildSessionResult.Corrupt,
            { authentications++; ParentPinResult.Accepted }, { writes++; true })
        assertEquals(ParentPinResult.Unavailable, blocked)
        assertEquals(0, authentications)
        assertEquals(0, writes)

        val active = ChildSessionResult.Running(ChildSessionEngine.start(
            "active", ChildTimeMode.CONTINUOUS, setOf("app.allowed"), 2,
            ChildClock(10L, 1000L, 1), true
        ))
        assertEquals(ParentPinResult.Unavailable, mutateProfileWhenAuthorized(active,
            { authentications++; ParentPinResult.Accepted }, { writes++; true }))
        assertEquals(0, authentications)
        assertEquals(0, writes)

        val rejected = mutateProfileWhenAuthorized(ChildSessionResult.Idle,
            { authentications++; ParentPinResult.InvalidFormat }, { writes++; true })
        assertEquals(ParentPinResult.InvalidFormat, rejected)
        assertEquals(0, writes)

        val failed = mutateProfileWhenAuthorized(ChildSessionResult.Idle,
            { ParentPinResult.Accepted }, { writes++; false })
        assertEquals(ParentPinResult.PersistenceFailed, failed)
        assertEquals(1, writes)
        val success = mutateProfileWhenAuthorized(ChildSessionResult.Idle,
            { ParentPinResult.Accepted }, { writes++; true })
        assertEquals(ParentPinResult.Accepted, success)
        assertEquals(2, writes)
    }
}
