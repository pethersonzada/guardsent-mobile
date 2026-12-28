package com.guardsent.app

/** Only package/activity metadata; no content from the target app. */
internal data class ForegroundEvent(val timestamp: Long, val packageName: String, val className: String)

/**
 * UsageEvents can contain more than one transition at the same millisecond.
 * Keep the inclusive boundary and the observed multiplicity of each event at
 * that instant instead of advancing the next query by one millisecond.
 */
internal class ForegroundEventCursor {
    var lastTimestamp: Long? = null
        private set
    private var boundaryCounts = emptyMap<ForegroundEvent, Int>()

    fun queryStart(now: Long, lookbackMillis: Long): Long =
        maxOf(0L, now - lookbackMillis, minOf(now, lastTimestamp ?: now - lookbackMillis))

    fun reset() {
        lastTimestamp = null
        boundaryCounts = emptyMap()
    }

    fun consume(events: List<ForegroundEvent>): List<ForegroundEvent> {
        if (events.isEmpty()) return emptyList()
        val previousTimestamp = lastTimestamp
        val previousCounts = boundaryCounts
        val occurrences = mutableMapOf<ForegroundEvent, Int>()
        val accepted = mutableListOf<ForegroundEvent>()
        // UsageStats supplies time-ordered events. Stable sorting also preserves
        // Android's relative order when different windows share a timestamp.
        var alreadyOrdered = true
        for (index in 1 until events.size) {
            if (events[index - 1].timestamp > events[index].timestamp) {
                alreadyOrdered = false
                break
            }
        }
        val ordered = if (alreadyOrdered) events else events.sortedBy { it.timestamp }
        for (event in ordered) {
            if (previousTimestamp != null && event.timestamp < previousTimestamp) continue
            val occurrence = (occurrences[event] ?: 0) + 1
            occurrences[event] = occurrence
            if (event.timestamp == previousTimestamp && occurrence <= (previousCounts[event] ?: 0)) continue
            accepted.add(event)
        }
        val newest = ordered.lastOrNull()?.timestamp ?: return accepted
        if (previousTimestamp == null || newest > previousTimestamp) {
            lastTimestamp = newest
            boundaryCounts = occurrences.filterKeys { it.timestamp == newest }
        } else if (newest == previousTimestamp) {
            // A partial query must not erase duplicates already consumed at the boundary.
            boundaryCounts = (previousCounts.keys + occurrences.keys)
                .filter { it.timestamp == newest }
                .associateWith { maxOf(previousCounts[it] ?: 0, occurrences[it] ?: 0) }
        }
        return accepted
    }
}

/** Bounded event replay after a permission gap; never queries before epoch zero. */
internal fun recoveryQueryStart(now: Long, cursorStart: Long, permissionLostAt: Long?): Long {
    if (permissionLostAt == null || permissionLostAt > now) return cursorStart
    val maximumReplay = 6L * 60 * 60 * 1000
    return minOf(cursorStart, maxOf(0L, now - maximumReplay, permissionLostAt))
}

/** Include the last known resume during a reconciliation, bounded to six hours. */
internal fun reconciliationQueryStart(now: Long, normalStart: Long, lastResume: Long?): Long {
    if (lastResume == null || lastResume > now) return normalStart
    val maximumReplay = 6L * 60 * 60 * 1000
    return minOf(normalStart, maxOf(0L, now - maximumReplay, lastResume))
}

/** At service startup there is no cursor; reconstruct the latest active window. */
internal fun initialReconciliationQueryStart(now: Long): Long =
    maxOf(0L, now - 6L * 60 * 60 * 1000)
