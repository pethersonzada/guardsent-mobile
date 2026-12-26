package com.guardsent.app

import org.junit.Assert.assertEquals
import org.junit.Test

class OverlayHealthTrackerTest {
    @Test fun threeFailuresDegradeProtection() {
        val tracker = OverlayHealthTracker()
        tracker.begin("app.a", 1)
        repeat(2) { tracker.attachmentFailed("app.a", 1) }
        assertEquals(OverlayHealthTracker.Status.PENDING, tracker.status)
        tracker.attachmentFailed("app.a", 1)
        assertEquals(OverlayHealthTracker.Status.DEGRADED, tracker.status)
    }

    @Test fun successRecoversAfterPersistentFailure() {
        val tracker = OverlayHealthTracker()
        tracker.begin("app.a", 1)
        repeat(3) { tracker.attachmentFailed("app.a", 1) }
        tracker.attached("app.a", 1)
        assertEquals(OverlayHealthTracker.Status.ACTIVE, tracker.status)
        assertEquals(0, tracker.consecutiveFailures)
    }

    @Test fun obsoleteSessionCannotChangeNewStatus() {
        val tracker = OverlayHealthTracker()
        tracker.begin("app.a", 1)
        tracker.begin("app.b", 2)
        tracker.attachmentFailed("app.a", 1)
        tracker.attached("app.a", 1)
        assertEquals(OverlayHealthTracker.Status.PENDING, tracker.status)
        assertEquals(0, tracker.consecutiveFailures)
    }

    @Test fun repeatedBeginDoesNotEraseFailureHistory() {
        val tracker = OverlayHealthTracker()
        tracker.begin("app.a", 1)
        tracker.attachmentFailed("app.a", 1)
        tracker.begin("app.a", 1)
        assertEquals(1, tracker.consecutiveFailures)
    }

    @Test fun clearRemovesOldSession() {
        val tracker = OverlayHealthTracker()
        tracker.begin("app.a", 1)
        tracker.attachmentFailed("app.a", 1)
        tracker.clear()
        tracker.attached("app.a", 1)
        assertEquals(OverlayHealthTracker.Status.IDLE, tracker.status)
        assertEquals(0, tracker.consecutiveFailures)
    }

    @Test fun newSessionResetsDegradedState() {
        val tracker = OverlayHealthTracker()
        tracker.begin("app.a", 1)
        repeat(3) { tracker.attachmentFailed("app.a", 1) }
        tracker.begin("app.a", 2)
        assertEquals(OverlayHealthTracker.Status.PENDING, tracker.status)
        assertEquals(0, tracker.consecutiveFailures)
    }

    @Test fun oldSessionDetachCannotAffectNewOverlay() {
        val tracker = OverlayHealthTracker()
        tracker.begin("app.a", 1)
        tracker.begin("app.b", 2)
        tracker.attached("app.b", 2)
        tracker.detached("app.a", 1)
        assertEquals(OverlayHealthTracker.Status.ACTIVE, tracker.status)
    }

    @Test fun newFailureAfterRecoveryStartsNewSequence() {
        val tracker = OverlayHealthTracker()
        tracker.begin("app.a", 1)
        repeat(3) { tracker.attachmentFailed("app.a", 1) }
        tracker.attached("app.a", 1)
        tracker.attachmentFailed("app.a", 1)
        assertEquals(OverlayHealthTracker.Status.PENDING, tracker.status)
        assertEquals(1, tracker.consecutiveFailures)
    }
}
