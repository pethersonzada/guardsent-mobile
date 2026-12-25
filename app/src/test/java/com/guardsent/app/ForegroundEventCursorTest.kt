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

}
