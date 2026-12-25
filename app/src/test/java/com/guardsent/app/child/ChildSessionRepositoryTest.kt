package com.guardsent.app.child

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChildSessionRepositoryTest {
    private class MemoryStorage : ChildSessionStorage {
        var value: String? = null
        var failWrites = false
        override fun read() = value
        override fun write(encoded: String?): Boolean {
            if (failWrites) return false
            value = encoded
            return true
        }
    }

    private val minute = ChildSessionEngine.MINUTE_MILLIS
    private val now = ChildClock(1000L, 1_000_000L, 1)
    private fun later(minutes: Long) = ChildClock(now.elapsedMillis + minutes * minute, now.wallMillis + minutes * minute, 1)
    private fun ChildSessionResult.session() = (this as ChildSessionResult.Running).session

    @Test fun processRestartDoesNotResetContinuousOrEffectiveClock() {
        for (mode in ChildTimeMode.entries) {
            val storage = MemoryStorage()
            val original = ChildSessionRepository(storage) { "first" }
            val session = original.start(mode, setOf("app.allowed"), 120, now, false).session()
            val recreated = ChildSessionRepository(storage) { "second" }
            val resumed = recreated.checkpoint(later(25), true).session()
            assertEquals(session.id, resumed.id)
            assertEquals(95 * minute, resumed.remainingMillis)
            assertEquals(setOf("app.allowed"), resumed.allowedPackages)
        }
    }

    @Test fun expiredSessionNotConvertedToIdleAcrossRestart() {
        val storage = MemoryStorage()
        val repo = ChildSessionRepository(storage)
        repo.start(ChildTimeMode.CONTINUOUS, emptySet(), 5, now, true)
        assertTrue(repo.checkpoint(later(5), true).session().expired)
        assertTrue(ChildSessionRepository(storage).read().session().expired)
    }

    @Test fun duplicatedExtensionAndOldEndTicketCannotMutateSession() {
        val repo = ChildSessionRepository(MemoryStorage())
        val first = repo.start(ChildTimeMode.CONTINUOUS, emptySet(), 30, now, true).session()
        val next = repo.extend(first.ticket, 5, later(1), true).session()
        assertEquals(34 * minute, next.remainingMillis)
        assertEquals(ChildSessionResult.Conflict, repo.extend(first.ticket, 5, later(1), true))
        assertEquals(ChildSessionResult.Conflict, repo.end(first.ticket))
        assertEquals(next, repo.read().session())
        assertEquals(ChildSessionResult.Idle, repo.end(next.ticket))
    }

    @Test fun oldTicketCannotEndReplacementSession() {
        val storage = MemoryStorage()
        var serial = 0
        val repo = ChildSessionRepository(storage) { "id-${++serial}" }
        val first = repo.start(ChildTimeMode.CONTINUOUS, emptySet(), 30, now, true).session()
        assertEquals(ChildSessionResult.Idle, repo.end(first.ticket))
        val second = repo.start(ChildTimeMode.CONTINUOUS, emptySet(), 30, now, true).session()
        assertEquals(ChildSessionResult.Conflict, repo.end(first.ticket))
        assertEquals(second.id, repo.read().session().id)
    }

    @Test fun corruptionDoesNotSilentlyEndOrOverwriteSession() {
        val storage = MemoryStorage().apply { value = "{broken" }
        val repo = ChildSessionRepository(storage)
        assertEquals(ChildSessionResult.Corrupt, repo.read())
        assertEquals(ChildSessionResult.Corrupt, repo.start(ChildTimeMode.CONTINUOUS, emptySet(), 10, now, true))
        assertEquals("{broken", storage.value)
    }

    @Test fun writeFailurePreservesPreviousRecordAndDoesNotReportExpiredOrExtended() {
        val storage = MemoryStorage()
        val repo = ChildSessionRepository(storage)
        val session = repo.start(ChildTimeMode.CONTINUOUS, emptySet(), 10, now, true).session()
        val original = storage.value
        storage.failWrites = true
        assertEquals(ChildSessionResult.PersistenceFailed, repo.checkpoint(later(10), true))
        assertEquals(ChildSessionResult.PersistenceFailed, repo.extend(session.ticket, 5, later(10), true))
        assertEquals(ChildSessionResult.PersistenceFailed, repo.end(session.ticket))
        assertEquals(original, storage.value)
        storage.failWrites = false
        assertTrue(repo.checkpoint(later(10), true).session().expired)
    }

    @Test fun rejectedStartDoesNotReplaceActiveSessionOrInvalidDuration() {
        val storage = MemoryStorage()
        val repo = ChildSessionRepository(storage)
        assertEquals(ChildSessionResult.InvalidRequest, repo.start(ChildTimeMode.CONTINUOUS, emptySet(), 0, now, true))
        val session = repo.start(ChildTimeMode.CONTINUOUS, emptySet(), 120, now, true).session()
        assertEquals(ChildSessionResult.Conflict, repo.start(ChildTimeMode.ACTIVE_USE, emptySet(), 60, now, true))
        assertEquals(session, repo.read().session())
    }

    @Test fun roundTripKeepsBootAndWarningState() {
        val session = ChildSessionEngine.start("clock", ChildTimeMode.ACTIVE_USE, setOf("app.a"), 120,
            ChildClock(12, 50, null), false)
        val decoded = ChildSessionCodec.decode(ChildSessionCodec.encode(session))
        assertEquals(session, decoded)
        assertFalse(decoded.counting)
        assertEquals(null, decoded.anchor.bootCount)
    }
}
