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
}
