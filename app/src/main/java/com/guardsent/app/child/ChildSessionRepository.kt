package com.guardsent.app.child

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject

/** One atomic local record; null means no session, not an expired session. */
internal interface ChildSessionStorage {
    fun read(): String?
    fun write(encoded: String?): Boolean
}

internal class ChildSessionPreferences(context: Context, name: String = "guardsent_child_session") : ChildSessionStorage {
    private val prefs = context.applicationContext.getSharedPreferences(name, Context.MODE_PRIVATE)
    override fun read(): String? = prefs.getString("session_v1", null)
    override fun write(encoded: String?): Boolean =
        prefs.edit().apply {
            if (encoded == null) remove("session_v1") else putString("session_v1", encoded)
        }.commit()
}

internal fun readChildClock(context: Context): ChildClock {
    val bootCount = try {
        Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1).takeIf { it >= 0 }
    } catch (_: SecurityException) { null }
    return ChildClock(SystemClock.elapsedRealtime(), System.currentTimeMillis().coerceAtLeast(0L), bootCount)
}

internal object ChildSessionCodec {
    fun encode(session: ChildSession): String = JSONObject()
        .put("version", 1).put("id", session.id).put("revision", session.revision)
        .put("mode", session.mode.name)
        .put("allowed", JSONArray(session.allowedPackages.sorted()))
        .put("remaining", session.remainingMillis)
        .put("elapsed", session.anchor.elapsedMillis).put("wall", session.anchor.wallMillis)
        .put("boot", session.anchor.bootCount ?: JSONObject.NULL)
        .put("wallFloor", session.wallFloorMillis).put("counting", session.counting)
        .put("unlimited", session.unlimited)
        .put("progressBudget", session.progressBudgetMillis ?: JSONObject.NULL)
        .put("warnings", JSONArray(session.deliveredWarnings.sorted()))
        .toString()

    fun decode(encoded: String): ChildSession {
        // Bound parsing work even if local storage is damaged.
        require(encoded.length <= 1_000_000)
        val json = JSONObject(encoded)
        require(json.getInt("version") == 1)
        val allowedJson = json.getJSONArray("allowed")
        require(allowedJson.length() <= ChildSessionEngine.MAX_PACKAGES)
        val allowed = (0 until allowedJson.length()).mapTo(mutableSetOf()) {
            allowedJson.get(it) as? String ?: throw IllegalArgumentException("Invalid package")
        }
        val warningsJson = json.getJSONArray("warnings")
        require(warningsJson.length() <= ChildSessionEngine.warningMinutes.size)
        val warnings = (0 until warningsJson.length()).mapTo(mutableSetOf()) { warningsJson.getInt(it) }
        val id = json.getString("id")
        val revision = json.getLong("revision")
        val remaining = json.getLong("remaining")
        val anchor = ChildClock(json.getLong("elapsed"), json.getLong("wall"),
            if (json.isNull("boot")) null else json.getInt("boot"))
        val wallFloor = json.getLong("wallFloor")
        require(id.isNotBlank() && id.length <= 64 && revision >= 0)
        require(ChildSessionEngine.validPackages(allowed))
        require(remaining in 0L..ChildSessionEngine.MAX_DURATION_MILLIS)
        require(wallFloor >= anchor.wallMillis)
        require(warnings.all { it in ChildSessionEngine.warningMinutes })
        val counting = json.getBoolean("counting")
        val unlimited = if (json.has("unlimited")) {
            val value = json.get("unlimited")
            require(value is Boolean)
            value
        } else false
        require(remaining > 0L || !counting)
        require(!unlimited || (remaining == 0L && !counting && warnings.isEmpty()))
        // Older records do not know the original budget. Omit the progress bar
        // rather than reconstructing a misleading duration; expiry is unchanged.
        val progressBudget = json.optLong("progressBudget", -1L)
            .takeIf { !unlimited && it > 0L && it in remaining..ChildSessionEngine.MAX_DURATION_MILLIS }
        return ChildSession(id, revision, ChildTimeMode.valueOf(json.getString("mode")), allowed, remaining,
            anchor, wallFloor, counting, warnings, unlimited, progressBudget)
    }
}

internal sealed interface ChildSessionResult {
    data object Idle : ChildSessionResult
    data class Running(val session: ChildSession, val warningMinutes: Int? = null, val justExpired: Boolean = false) : ChildSessionResult
    /** Never interpret corrupted or inaccessible state as an authorized end. */
    data object Corrupt : ChildSessionResult
    data object PersistenceFailed : ChildSessionResult
    data object Conflict : ChildSessionResult
    data object InvalidRequest : ChildSessionResult
}

/**
 * Repository is deliberately independent of the UI and credentials. The
 * parental controller must authenticate every mutation, then pass the ticket
 * obtained when the request was initiated. A delayed prompt cannot mutate a
 * replaced session or apply the same extension twice.
 */
internal class ChildSessionRepository(
    private val storage: ChildSessionStorage,
    private val idFactory: () -> String = ::newChildSessionId
) {
    private var observedSessionId: String? = null

    @Synchronized fun read(): ChildSessionResult =
        try {
            val encoded = storage.read()
            if (encoded == null) ChildSessionResult.Idle
            else ChildSessionResult.Running(ChildSessionCodec.decode(encoded))
        } catch (_: Exception) { ChildSessionResult.Corrupt }

    @Synchronized fun start(
        mode: ChildTimeMode, allowed: Set<String>, minutes: Int?,
        now: ChildClock, interactiveUnlocked: Boolean
    ): ChildSessionResult {
        val current = read()
        if (current != ChildSessionResult.Idle) return if (current is ChildSessionResult.Running) ChildSessionResult.Conflict else current
        val session = try {
            ChildSessionEngine.start(idFactory(), mode, allowed, minutes, now, interactiveUnlocked)
        } catch (_: IllegalArgumentException) { return ChildSessionResult.InvalidRequest }
        return persist(session)
    }

    @Synchronized fun checkpoint(now: ChildClock, interactiveUnlocked: Boolean): ChildSessionResult {
        val current = read()
        if (current !is ChildSessionResult.Running) return current
        val session = current.session
        val tick = ChildSessionEngine.tick(session, now, interactiveUnlocked, observedSessionId != session.id)
        val persisted = persist(tick.session)
        return if (persisted is ChildSessionResult.Running) persisted.copy(warningMinutes = tick.warningMinutes, justExpired = tick.justExpired)
            else persisted
    }

    @Synchronized fun extend(
        ticket: ChildSessionTicket, minutes: Int, now: ChildClock, interactiveUnlocked: Boolean
    ): ChildSessionResult {
        val current = read()
        if (current !is ChildSessionResult.Running) return if (current == ChildSessionResult.Idle) ChildSessionResult.Conflict else current
        if (!ChildSessionEngine.matches(current.session, ticket)) return ChildSessionResult.Conflict
        val tick = ChildSessionEngine.tick(current.session, now, interactiveUnlocked, observedSessionId != current.session.id)
        val next = ChildSessionEngine.extend(tick.session, minutes, now, interactiveUnlocked) ?: return ChildSessionResult.InvalidRequest
        return persist(next)
    }

    @Synchronized fun updateAllowed(
        ticket: ChildSessionTicket, allowed: Set<String>, now: ChildClock, interactiveUnlocked: Boolean
    ): ChildSessionResult {
        val current = read()
        if (current !is ChildSessionResult.Running) return if (current == ChildSessionResult.Idle) ChildSessionResult.Conflict else current
        if (!ChildSessionEngine.matches(current.session, ticket)) return ChildSessionResult.Conflict
        if (allowed.isEmpty() || !ChildSessionEngine.validPackages(allowed) || current.session.revision == Long.MAX_VALUE)
            return ChildSessionResult.InvalidRequest
        val tick = ChildSessionEngine.tick(current.session, now, interactiveUnlocked, observedSessionId != current.session.id)
        if (tick.session.expired) return ChildSessionResult.InvalidRequest
        val next = tick.session.copy(allowedPackages = allowed.toSet(), revision = tick.session.revision + 1)
        val persisted = persist(next)
        return if (persisted is ChildSessionResult.Running)
            persisted.copy(warningMinutes = tick.warningMinutes, justExpired = tick.justExpired) else persisted
    }

    @Synchronized fun end(ticket: ChildSessionTicket): ChildSessionResult {
        val current = read()
        if (current !is ChildSessionResult.Running) return if (current == ChildSessionResult.Idle) ChildSessionResult.Conflict else current
        if (!ChildSessionEngine.matches(current.session, ticket)) return ChildSessionResult.Conflict
        if (!write(null)) return ChildSessionResult.PersistenceFailed
        observedSessionId = null
        return ChildSessionResult.Idle
    }

    private fun persist(session: ChildSession): ChildSessionResult {
        if (!write(ChildSessionCodec.encode(session))) return ChildSessionResult.PersistenceFailed
        observedSessionId = session.id
        return ChildSessionResult.Running(session)
    }

    private fun write(value: String?): Boolean =
        try { storage.write(value) } catch (_: Exception) { false }
}
