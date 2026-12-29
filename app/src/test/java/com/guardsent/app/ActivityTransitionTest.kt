package com.guardsent.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActivityTransitionTest {
    private fun resume(time: Long, pkg: String, activity: String = "Main") =
        ActivityTransition(time, pkg, activity, true)
    private fun leave(time: Long, pkg: String, activity: String = "Main") =
        ActivityTransition(time, pkg, activity, false)

    @Test fun oldProtectedAppThatPausedIsNotStillForeground() {
        assertNull(lastActiveActivity(listOf(
            resume(10, "protected"), leave(20, "protected")
        )))
    }

    @Test fun mostRecentResumedAppWinsAfterHistoryReplay() {
        assertEquals("other", lastActiveActivity(listOf(
            resume(10, "protected"), leave(20, "protected"),
            resume(30, "other")
        ))?.packageName)
    }

    @Test fun previousActivityPauseDoesNotClearNewForeground() {
        assertEquals("other", lastActiveActivity(listOf(
            resume(10, "protected"), resume(20, "other"),
            leave(30, "protected")
        ))?.packageName)
    }

    @Test fun pauseOfAnotherActivityInSamePackageDoesNotClearCurrentOne() {
        assertEquals("protected", lastActiveActivity(listOf(
            resume(10, "protected", "A"),
            resume(20, "protected", "B"),
            leave(30, "protected", "A")
        ))?.packageName)
    }

    @Test fun outOfOrderEventsAreReconstructedChronologically() {
        assertNull(lastActiveActivity(listOf(
            leave(20, "protected"), resume(10, "protected")
        )))
    }

    @Test fun noEventsCannotProveForeground() {
        assertNull(lastActiveActivity(emptyList()))
    }
    @Test fun sameMillisecondResumeThenPauseDoesNotLeaveAppActive() {
        assertNull(lastActiveActivity(listOf(
            resume(100, "protected"), leave(100, "protected")
        )))
    }

    @Test fun sameMillisecondPauseThenResumeKeepsLatestAppActive() {
        assertEquals("protected", lastActiveActivity(listOf(
            leave(100, "protected"), resume(100, "protected")
        ))?.packageName)
    }

    @Test fun unrelatedActivityStopDoesNotClearResumedProtectedApp() {
        assertEquals("protected", lastActiveActivity(listOf(
            resume(100, "protected", "ShareTarget"),
            leave(101, "protected", "OldScreen")
        ))?.packageName)
    }

    @Test fun cancelledShareReturnsToPreviouslyResumedProtectedApp() {
        assertEquals("protected", lastActiveActivity(listOf(
            resume(100, "protected", "Main"),
            resume(101, "chooser", "Chooser"),
            leave(102, "chooser", "Chooser"),
            resume(103, "protected", "Main")
        ))?.packageName)
    }

    @Test fun reconciliationRetainsProtectedShareWhilePrivateUnlockIsForeground() {
        val transitions = listOf(resume(1, "target", "Share"), leave(2, "target", "Share"),
            resume(3, "guardsent", "Unlock"))
        assertEquals("target", reconciledForegroundPackage(transitions, "guardsent", "Unlock", "target"))
        assertNull(reconciledForegroundPackage(transitions, "guardsent", "Unlock", null))
    }

    @Test fun reconciliationDoesNotRestoreAnOldShareAfterSwitchingApps() {
        val transitions = listOf(resume(1, "target", "Share"), resume(2, "guardsent", "Unlock"),
            resume(3, "other", "Main"))
        assertEquals("other", reconciledForegroundPackage(transitions, "guardsent", "Unlock", "target"))
    }
}
