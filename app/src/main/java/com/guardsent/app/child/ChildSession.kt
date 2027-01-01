package com.guardsent.app.child

import java.util.UUID

internal enum class ChildTimeMode { CONTINUOUS, ACTIVE_USE }

/** Monotonic time is authoritative within a boot; wall time is only a recovery fallback. */
internal data class ChildClock(val elapsedMillis: Long, val wallMillis: Long, val bootCount: Int?) {
    init {
        require(elapsedMillis >= 0L && wallMillis >= 0L)
        require(bootCount == null || bootCount >= 0)
    }
}

internal data class ChildSessionTicket(val id: String, val revision: Long)

internal data class ChildSession(
    val id: String,
    val revision: Long,
    val mode: ChildTimeMode,
    val allowedPackages: Set<String>,
    val remainingMillis: Long,
    val anchor: ChildClock,
    val wallFloorMillis: Long,
    val counting: Boolean,
    val deliveredWarnings: Set<Int> = emptySet(),
    val unlimited: Boolean = false,
    // Presentation only; never used to calculate expiry or grant time.
    val progressBudgetMillis: Long? = null
) {
    val expired: Boolean get() = !unlimited && remainingMillis == 0L
    val ticket: ChildSessionTicket get() = ChildSessionTicket(id, revision)
    val remainingFraction: Float? get() = when {
        unlimited -> null
        expired -> 0f
        else -> progressBudgetMillis?.takeIf { it >= remainingMillis && it > 0L }
            ?.let { remainingMillis.toFloat() / it }
    }
}

internal data class ChildSessionTick(
    val session: ChildSession,
    /** At most one actionable warning; skipped thresholds are marked delivered. */
    val warningMinutes: Int?,
    val justExpired: Boolean
)

internal object ChildSessionEngine {
    const val MINUTE_MILLIS = 60_000L
    const val MAX_DURATION_MINUTES = 24 * 60
    const val MAX_DURATION_MILLIS = MAX_DURATION_MINUTES * MINUTE_MILLIS
    val extensionMinutes = setOf(5, 15, 30, 60)
    val warningMinutes = setOf(15, 5, 1)
    const val MAX_PACKAGES = 2048

    fun start(
        id: String,
        mode: ChildTimeMode,
        allowedPackages: Set<String>,
        durationMinutes: Int?,
        now: ChildClock,
        interactiveUnlocked: Boolean
    ): ChildSession {
        require(id.isNotBlank() && id.length <= 64)
        require(durationMinutes == null || durationMinutes in 1..MAX_DURATION_MINUTES)
        require(validPackages(allowedPackages))
        return ChildSession(
            id = id, revision = 0, mode = mode, allowedPackages = allowedPackages.toSet(),
            remainingMillis = (durationMinutes ?: 0) * MINUTE_MILLIS, anchor = now,
            wallFloorMillis = now.wallMillis,
            counting = durationMinutes != null && (mode == ChildTimeMode.CONTINUOUS || interactiveUnlocked),
            unlimited = durationMinutes == null,
            progressBudgetMillis = durationMinutes?.times(MINUTE_MILLIS)
        )
    }

    /**
     * The previous observation determines whether the interval counted. Callers
     * must checkpoint on screen-state changes as well as timed observations.
     * In a new process or boot, an unobserved interval is charged conservatively.
     */
    fun tick(
        session: ChildSession,
        now: ChildClock,
        interactiveUnlocked: Boolean,
        uncertainInterval: Boolean = false
    ): ChildSessionTick {
        if (session.unlimited) return ChildSessionTick(session, null, false)
        val sameBoot = session.anchor.bootCount != null && session.anchor.bootCount == now.bootCount
        val monotonicValid = sameBoot && now.elapsedMillis >= session.anchor.elapsedMillis
        val clockInvalid = if (sameBoot) !monotonicValid else now.wallMillis < session.wallFloorMillis
        val elapsed = when {
            clockInvalid -> session.remainingMillis
            monotonicValid -> now.elapsedMillis - session.anchor.elapsedMillis
            else -> {
                val wallDelta = now.wallMillis - session.wallFloorMillis
                // Unknown boot count must not create extra time when a monotonic
                // observation independently proves that more time has passed.
                if (session.anchor.bootCount == null || now.bootCount == null) {
                    maxOf(wallDelta, (now.elapsedMillis - session.anchor.elapsedMillis).coerceAtLeast(0L))
                } else wallDelta
            }
        }
        val charge = clockInvalid || session.mode == ChildTimeMode.CONTINUOUS ||
            session.counting || uncertainInterval || !monotonicValid
        val remaining = if (charge) (session.remainingMillis - elapsed.coerceAtMost(session.remainingMillis)).coerceAtLeast(0L)
            else session.remainingMillis
        val floor = if (monotonicValid) maxOf(now.wallMillis, saturatingAdd(session.wallFloorMillis, elapsed))
            else maxOf(now.wallMillis, session.wallFloorMillis)
        val crossed = warningMinutes.filterTo(mutableSetOf()) { threshold ->
            val at = threshold * MINUTE_MILLIS
            session.remainingMillis > at && remaining <= at && threshold !in session.deliveredWarnings
        }
        val updated = session.copy(
            remainingMillis = remaining, anchor = now, wallFloorMillis = floor,
            counting = remaining > 0L && (session.mode == ChildTimeMode.CONTINUOUS || interactiveUnlocked),
            deliveredWarnings = session.deliveredWarnings + crossed
        )
        return ChildSessionTick(updated, if (remaining > 0L) crossed.minOrNull() else null,
            justExpired = !session.expired && updated.expired)
    }

    fun extend(session: ChildSession, minutes: Int, now: ChildClock, interactiveUnlocked: Boolean): ChildSession? {
        if (session.unlimited || minutes !in extensionMinutes || session.revision == Long.MAX_VALUE) return null
        val extra = minutes * MINUTE_MILLIS
        if (session.remainingMillis > MAX_DURATION_MILLIS - extra) return null
        val remaining = session.remainingMillis + extra
        return session.copy(
            revision = session.revision + 1L, remainingMillis = remaining, anchor = now,
            progressBudgetMillis = maxOf(session.progressBudgetMillis ?: remaining, remaining),
            wallFloorMillis = maxOf(now.wallMillis, session.wallFloorMillis),
            counting = session.mode == ChildTimeMode.CONTINUOUS || interactiveUnlocked,
            deliveredWarnings = session.deliveredWarnings.filterTo(mutableSetOf()) { remaining <= it * MINUTE_MILLIS }
        )
    }

    fun matches(session: ChildSession, ticket: ChildSessionTicket): Boolean =
        session.id == ticket.id && session.revision == ticket.revision

    fun validPackages(packages: Set<String>): Boolean =
        packages.size <= MAX_PACKAGES && packages.all { it.isNotBlank() && it.length <= 255 }

    private fun saturatingAdd(a: Long, b: Long): Long =
        if (b > Long.MAX_VALUE - a) Long.MAX_VALUE else a + b
}

internal fun newChildSessionId(): String = UUID.randomUUID().toString()
