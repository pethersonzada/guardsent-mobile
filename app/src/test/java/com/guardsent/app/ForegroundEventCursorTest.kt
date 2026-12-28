package com.guardsent.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundEventCursorTest {
    private fun event(time: Long, pkg: String) = ForegroundEvent(time, pkg, "Main")

    @Test fun newTransitionAtSameTimestampIsNotLost() {
        val cursor = ForegroundEventCursor()
        val first = event(100L, "app.a")
        val second = event(100L, "app.b")
        assertEquals(listOf(first), cursor.consume(listOf(first)))
        assertEquals(100L, cursor.queryStart(500L, 15_000L))
        assertEquals(listOf(second), cursor.consume(listOf(first, second)))
        assertTrue(cursor.consume(listOf(first, second)).isEmpty())
    }

    @Test fun repeatsAtSameTimestampRetainEventOrderAndMultiplicity() {
        val cursor = ForegroundEventCursor()
        val a = event(100L, "app.a")
        val b = event(100L, "app.b")
        cursor.consume(listOf(a))
        assertEquals(listOf(b, a), cursor.consume(listOf(a, b, a)))
        assertTrue(cursor.consume(listOf(a, b, a)).isEmpty())
    }

    @Test fun partialQueryDoesNotForgetPreviouslyConsumedBoundaryEvents() {
        val cursor = ForegroundEventCursor()
        val a = event(100L, "app.a")
        val b = event(100L, "app.b")
        cursor.consume(listOf(a, b))
        assertTrue(cursor.consume(listOf(b)).isEmpty())
        assertTrue(cursor.consume(listOf(a, b)).isEmpty())
    }

    @Test fun olderEventsIgnoredAndClockResetReopensCursor() {
        val cursor = ForegroundEventCursor()
        val recent = event(200L, "app.a")
        val old = event(100L, "app.b")
        cursor.consume(listOf(recent))
        assertTrue(cursor.consume(listOf(old)).isEmpty())
        cursor.reset()
        assertEquals(listOf(old), cursor.consume(listOf(old)))
    }

    @Test fun queryWindowDoesNotGrowIndefinitely() {
        val cursor = ForegroundEventCursor()
        cursor.consume(listOf(event(100L, "app.a")))
        assertEquals(25_000L, cursor.queryStart(40_000L, 15_000L))
    }
    @Test fun unsortedBatchPreservesAllSameMillisecondTransitions() {
        val cursor = ForegroundEventCursor()
        val first = event(100L, "app.first")
        val second = event(100L, "app.second")
        val later = event(101L, "app.later")
        assertEquals(listOf(first, second, later), cursor.consume(listOf(later, first, second)))
        assertTrue(cursor.consume(listOf(second, first, later)).isEmpty())
        assertEquals(101L, cursor.lastTimestamp)
    }

    @Test fun overlappingQueryAcceptsOnlyNewEventsAtLatestBoundary() {
        val cursor = ForegroundEventCursor()
        val old = event(100L, "app.old")
        val boundary = event(200L, "app.boundary")
        val newlyObserved = event(200L, "app.new")
        assertEquals(listOf(old, boundary), cursor.consume(listOf(old, boundary)))
        assertEquals(listOf(newlyObserved), cursor.consume(listOf(old, boundary, newlyObserved)))
        assertTrue(cursor.consume(listOf(boundary, newlyObserved)).isEmpty())
    }

    @Test fun resetReacceptsPreviouslyConsumedBoundaryEvents() {
        val cursor = ForegroundEventCursor()
        val first = event(100L, "app.first")
        val second = event(100L, "app.second")
        cursor.consume(listOf(first, second))
        cursor.reset()
        assertEquals(null, cursor.lastTimestamp)
        assertEquals(listOf(first, second), cursor.consume(listOf(first, second)))
    }

    @Test fun recoveryReplaysFromPermissionLossBeyondNormalLookback() {
        val now = 1_000_000L
        assertEquals(900_000L, recoveryQueryStart(now, 985_000L, 900_000L))
    }

    @Test fun recoveryIsBoundedToSixHours() {
        val now = 30_000_000L
        assertEquals(now - 21_600_000L, recoveryQueryStart(now, now - 15_000L, 1L))
    }

    @Test fun recoveryWithoutGapUsesNormalWindow() {
        assertEquals(985_000L, recoveryQueryStart(1_000_000L, 985_000L, null))
        assertEquals(985_000L, recoveryQueryStart(1_000_000L, 985_000L, 1_000_001L))
    }

    @Test fun recoveryNeverQueriesNegativeTimestamp() {
        assertEquals(0L, recoveryQueryStart(10_000L, 0L, 0L))
    }

    @Test fun screenRecoveryIncludesLastResumeOlderThanNormalWindow() {
        val now = 1_000_000L
        val lastResume = 100_000L
        val start = reconciliationQueryStart(now, now - 15_000L, lastResume)
        assertEquals(lastResume, start)
        val events = listOf(ActivityTransition(lastResume, "app.protected", "Main", true))
        assertEquals("app.protected", lastActiveActivity(events.filter { it.timestamp >= start })?.packageName)
    }

    @Test fun reconciliationKeepsHistoryBoundedAndRejectsFutureTimestamp() {
        val now = 30_000_000L
        assertEquals(now - 21_600_000L, reconciliationQueryStart(now, now - 15_000L, 1L))
        assertEquals(now - 15_000L, reconciliationQueryStart(now, now - 15_000L, now + 1L))
        assertEquals(now - 15_000L, reconciliationQueryStart(now, now - 15_000L, null))
    }

    @Test fun permissionLossAnchorKeepsEarlierKnownResumeForRecovery() {
        val lostAt = 1_000_000L
        val anchor = reconciliationQueryStart(lostAt, lostAt - 15_000L, 100_000L)
        val restoredAt = 1_120_000L
        assertEquals(100_000L, recoveryQueryStart(restoredAt, restoredAt - 15_000L, anchor))
    }

    @Test fun recoveredOldResumeBlocksAndInvalidatesPreviousAuthentication() {
        val machine = GuardMachine("com.guardsent.app")
        machine.updateProtected(setOf("com.example.protected"))
        machine.onForeground("com.example.protected")
        val oldSession = machine.blockedSession()
        machine.reset()
        val now = 1_000_000L
        val start = reconciliationQueryStart(now, now - 15_000L, 100_000L)
        val events = listOf(ActivityTransition(100_000L, "com.example.protected", "Main", true))
        val current = lastActiveActivity(events.filter { it.timestamp >= start })
        assertEquals(GuardMachine.Decision.SHOW, machine.onForeground(current?.packageName))
        assertEquals(false, machine.releaseAfterAuthentication("com.example.protected", oldSession))
    }

    @Test fun recoveryDoesNotBlockAnAppThatWasPausedAfterItsLastResume() {
        val start = reconciliationQueryStart(1_000_000L, 985_000L, 100_000L)
        val events = listOf(
            ActivityTransition(100_000L, "com.example.protected", "Main", true),
            ActivityTransition(200_000L, "com.example.protected", "Main", false)
        )
        assertEquals(null, lastActiveActivity(events.filter { it.timestamp >= start }))
    }

    @Test fun startupReplaysAnActiveAppOpenedBeforeTheNormalWindow() {
        val now = 1_000_000L
        val events = listOf(ActivityTransition(100_000L, "com.example.protected", "Main", true))
        val start = initialReconciliationQueryStart(now)
        val machine = GuardMachine("com.guardsent.app")
        machine.updateProtected(setOf("com.example.protected"))
        val current = lastActiveActivity(events.filter { it.timestamp >= start })
        assertEquals(GuardMachine.Decision.SHOW, machine.onForeground(current?.packageName))
    }

    @Test fun startupDoesNotBlockAnAppThatAlreadyPaused() {
        val events = listOf(
            ActivityTransition(100_000L, "com.example.protected", "Main", true),
            ActivityTransition(200_000L, "com.example.protected", "Main", false)
        )
        val start = initialReconciliationQueryStart(1_000_000L)
        assertEquals(null, lastActiveActivity(events.filter { it.timestamp >= start }))
    }

    @Test fun startupWindowIsBoundedAndNeverNegative() {
        assertEquals(0L, initialReconciliationQueryStart(1_000L))
        assertEquals(30_000_000L - 21_600_000L, initialReconciliationQueryStart(30_000_000L))
    }

    @Test fun emptyBatchKeepsCursorAndBoundaryForNextQuery() {
        val cursor = ForegroundEventCursor()
        val first = event(100L, "app.first")
        val second = event(100L, "app.second")
        assertEquals(listOf(first), cursor.consume(listOf(first)))
        assertTrue(cursor.consume(emptyList()).isEmpty())
        assertEquals(100L, cursor.lastTimestamp)
        assertEquals(listOf(second), cursor.consume(listOf(first, second)))
    }

    @Test fun orderedBatchRetainsOriginalOrderWithEqualTimestamps() {
        val cursor = ForegroundEventCursor()
        val a = event(100L, "app.a")
        val b = event(100L, "app.b")
        val c = event(101L, "app.c")
        assertEquals(listOf(a, b, c), cursor.consume(listOf(a, b, c)))
    }

}
