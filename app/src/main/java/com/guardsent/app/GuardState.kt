package com.guardsent.app

import android.content.Context
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Experimental selection persists locally. No screen content is stored.
 * Accessibility callbacks run on the main thread; the state machine also synchronizes its own methods.
 */
object GuardState {
    private val selectedMutable = MutableStateFlow<Set<String>>(emptySet())
    val selected = selectedMutable.asStateFlow()

    private val connectedMutable = MutableStateFlow(false)
    val connected = connectedMutable.asStateFlow()
    private val degradedMutable = MutableStateFlow(false)
    val degraded = degradedMutable.asStateFlow()

    internal fun monitoringDegraded(degraded: Boolean) {
        degradedMutable.value = degraded
    }

    val machine = GuardMachine(BuildConfig.APPLICATION_ID, SystemClock::elapsedRealtime)
    private val relockMutable = MutableStateFlow<Map<String, Int>>(emptyMap())
    val relockMinutes = relockMutable.asStateFlow()
    private var preferences: android.content.SharedPreferences? = null

    @Synchronized fun initialize(context: Context) {
        if (preferences != null) return
        val prefs = context.applicationContext.getSharedPreferences("guardsent_protection", Context.MODE_PRIVATE)
        val stored = prefs.getStringSet("protected_packages", emptySet()).orEmpty().toSet()
        val restored = filterSelectablePackages(stored)
        if (restored != stored) {
            // Keep the safe in-memory selection even if disk cleanup fails.
            // The next successful toggle persists the sanitized set.
            prefs.edit().putStringSet("protected_packages", restored).commit()
        }
        selectedMutable.value = restored
        machine.updateProtected(restored)
        val limits = RelockRulesStore(prefs).read().filterKeys { it in restored }
        relockMutable.value = limits
        machine.updateRelockMinutes(limits)
        preferences = prefs
    }

    @Synchronized fun toggle(packageName: String) {
        if (!isSelectablePackage(packageName)) return
        val next = selectedMutable.value.toMutableSet()
        if (!next.add(packageName)) next.remove(packageName)
        val prefs = preferences ?: return
        val editor = prefs.edit().putStringSet("protected_packages", next.toSet())
        val removed = packageName !in next
        if (removed) editor.remove(RelockRulesStore.PREFIX + packageName)
        if (!editor.commit()) return
        selectedMutable.value = next
        machine.updateProtected(next)
        if (removed && packageName in relockMutable.value) {
            val retained = relockMutable.value - packageName
            relockMutable.value = retained
            machine.updateRelockMinutes(retained)
        }
    }

    /** Persist a complete selection atomically, without partially applying changes. */
    @Synchronized fun replaceSelected(packages: Set<String>): Boolean {
        val next = filterSelectablePackages(packages)
        val prefs = preferences ?: return false
        val editor = prefs.edit().putStringSet("protected_packages", next)
        val staleRules = relockMutable.value.keys - next
        staleRules.forEach { editor.remove(RelockRulesStore.PREFIX + it) }
        if (!editor.commit()) return false
        selectedMutable.value = next
        machine.updateProtected(next)
        if (staleRules.isNotEmpty()) {
            val retained = relockMutable.value.filterKeys { it in next }
            relockMutable.value = retained
            machine.updateRelockMinutes(retained)
        }
        return true
    }

    @Synchronized fun serviceConnected(yes: Boolean) {
        // A rebind starts a fresh session; temporary releases must never survive it.
        machine.reset()
        degradedMutable.value = false
        connectedMutable.value = yes
    }

    /** Zero keeps the default: authentication lasts until leaving the app. */
    @Synchronized fun setRelockMinutes(packageName: String, minutes: Int): Boolean {
        if (packageName !in selectedMutable.value) return false
        val prefs = preferences ?: return false
        if (!RelockRulesStore(prefs).save(packageName, minutes)) return false
        val next = relockMutable.value.toMutableMap()
        if (minutes == 0) next.remove(packageName) else next[packageName] = minutes
        relockMutable.value = next
        machine.updateRelockMinutes(next)
        return true
    }

    internal fun filterSelectablePackages(packages: Set<String>): Set<String> =
        packages.filterTo(mutableSetOf(), ::isSelectablePackage)

    /** Reusable safety filter. The launcher and operating system must stay recoverable. */
    fun isSelectablePackage(pkg: String): Boolean =
        pkg.isNotBlank() &&
        pkg != BuildConfig.APPLICATION_ID &&
        pkg != "android" &&
        pkg != "com.android.systemui" &&
        pkg != "com.android.settings" &&
        pkg != "com.google.android.permissioncontroller" &&
        pkg != "com.samsung.android.permissioncontroller" &&
        pkg != "com.android.phone" &&
        pkg != "com.android.server.telecom" &&
        pkg != "com.android.dialer" &&
        pkg != "com.google.android.dialer" &&
        pkg != "com.samsung.android.dialer" &&
        pkg != "com.samsung.android.incallui" &&
        pkg != "com.android.incallui" &&
        pkg != "com.android.emergency" &&
        pkg != "com.google.android.emergency" &&
        pkg != "com.samsung.android.emergency" &&
        !pkg.contains("launcher", ignoreCase = true) &&
        !pkg.contains("settings", ignoreCase = true) &&
        !pkg.contains("permissioncontroller", ignoreCase = true) &&
        !pkg.contains("emergency", ignoreCase = true) &&
        !pkg.contains("incallui", ignoreCase = true)
}

/** Deterministic event-driven lock state; no screen content is ever consumed. */
class GuardMachine(private val ownPackage: String, private val clock: () -> Long = { System.nanoTime() / 1_000_000L }) {
    private var protectedPackages = emptySet<String>()
    private var parentalRestricted = emptySet<String>()
    private var foreground: String? = null
    private var released: String? = null
    private var releasedAt: Long? = null
    private var relockMinutes = emptyMap<String, Int>()
    private var blocked: String? = null
    private var blockSession = 0L

    @Synchronized fun updateProtected(packages: Set<String>) {
        protectedPackages = packages.filterTo(mutableSetOf()) { pkg ->
            pkg != ownPackage && GuardState.isSelectablePackage(pkg)
        }
        if (blocked != null && blocked !in protectedPackages && blocked !in parentalRestricted) blocked = null
        if (released !in protectedPackages) { released = null; releasedAt = null }
        // Every selection update invalidates an in-flight biometric prompt.
        // A fresh foreground event must establish a new blocked session.
        blockSession++
        // Reevaluate the current app on the next window event after selection changes.
        foreground = null
    }

    /** Parental restrictions are independent of the user's saved block list. */
    @Synchronized fun updateParentalRestricted(packages: Set<String>): Boolean {
        val next = packages.filterTo(mutableSetOf()) { it != ownPackage && GuardState.isSelectablePackage(it) }
        if (next == parentalRestricted) return false
        parentalRestricted = next
        released = null
        releasedAt = null
        if (blocked != null && blocked !in protectedPackages && blocked !in parentalRestricted) blocked = null
        blockSession++
        foreground = null
        return true
    }

    @Synchronized fun isParentalRestricted(pkg: String): Boolean = pkg in parentalRestricted

    /** Selection changes invalidate the cached foreground without requiring a new OS event. */
    @Synchronized internal fun needsForegroundReevaluation(currentPackage: String?): Boolean =
        !currentPackage.isNullOrBlank() && foreground != currentPackage

    @Synchronized fun onForeground(pkg: String?): Decision {
        if (pkg.isNullOrBlank()) return Decision.IGNORE
        // Repeated blocked-app events may retry an overlay that Android failed to attach.
        if (pkg == foreground) return if (pkg == blocked) Decision.SHOW else Decision.IGNORE
        foreground = pkg
        if (released != null && released != pkg) { released = null; releasedAt = null }
        if (pkg !in protectedPackages && pkg !in parentalRestricted) {
            if (blocked != null) blockSession++
            blocked = null
            return Decision.HIDE
        }
        if (pkg == released && pkg !in parentalRestricted) return Decision.HIDE
        if (pkg == blocked) return Decision.SHOW
        blocked = pkg
        blockSession++
        return Decision.SHOW
    }

    @Synchronized fun blockedPackage(): String? = blocked

    /** A new blocked session invalidates callbacks from an older biometric prompt. */
    @Synchronized fun blockedSession(): Long = blockSession

    @Synchronized fun releaseAfterAuthentication(expectedPackage: String, expectedSession: Long): Boolean {
        if (expectedSession != blockSession) return false
        return releaseAfterAuthentication(expectedPackage)
    }

    @Synchronized fun releaseAfterAuthentication(expectedPackage: String): Boolean {
        if (blocked != expectedPackage || foreground != expectedPackage || expectedPackage in parentalRestricted) return false
        released = expectedPackage
        releasedAt = clock()
        blocked = null
        return true
    }

    @Synchronized fun updateRelockMinutes(limits: Map<String, Int>) {
        relockMinutes = limits.filter { (pkg, minutes) -> pkg != ownPackage && minutes in RelockRulesStore.allowedMinutes }
    }

    /** Re-lock only the app already known to be in the foreground. */
    @Synchronized fun relockIfDue(): Decision {
        val pkg = released ?: return Decision.IGNORE
        if (foreground != pkg) return Decision.IGNORE
        val minutes = relockMinutes[pkg] ?: return Decision.IGNORE
        val start = releasedAt
        val now = clock()
        if (start != null && now >= start && now - start < minutes * 60_000L) return Decision.IGNORE
        released = null
        releasedAt = null
        foreground = null
        return onForeground(pkg)
    }

    @Deprecated("Unsafe unlock disabled")
    @Synchronized fun releaseForTesting(): String? = null

    /** Check a navigation request without releasing the protected application. */
    @Synchronized fun isBlockedSession(expectedPackage: String, expectedSession: Long): Boolean =
        blocked == expectedPackage && blockSession == expectedSession

    /** Atomically reject delayed overlay actions from an obsolete lock session. */
    @Synchronized fun returnHomeIfBlocked(expectedPackage: String, expectedSession: Long): Boolean {
        if (blocked != expectedPackage || blockSession != expectedSession) return false
        returnHome()
        return true
    }

    @Synchronized fun returnHome() {
        blockSession++
        foreground = null
        released = null
        releasedAt = null
        blocked = null
    }

    @Synchronized fun reset() {
        blockSession++
        foreground = null
        released = null
        releasedAt = null
        blocked = null
    }

    enum class Decision { IGNORE, SHOW, HIDE }
}
