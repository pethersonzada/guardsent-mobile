package com.guardsent.app

import android.content.SharedPreferences

/** Each rule adds a time limit to the normal release-until-exit behavior. */
internal class RelockRulesStore(private val preferences: SharedPreferences) {
    companion object {
        internal const val PREFIX = "relock_minutes."
        internal val allowedMinutes = setOf(1, 5, 15)
    }

    fun read(): Map<String, Int> = preferences.all.mapNotNull { (key, value) ->
        val pkg = key.removePrefix(PREFIX)
        val minutes = value as? Int
        if (key.startsWith(PREFIX) && GuardState.isSelectablePackage(pkg) && minutes in allowedMinutes)
            pkg to requireNotNull(minutes) else null
    }.toMap()

    /** Zero restores the default; failures leave the in-memory policy unchanged. */
    fun save(packageName: String, minutes: Int): Boolean {
        if (!GuardState.isSelectablePackage(packageName) || minutes != 0 && minutes !in allowedMinutes) return false
        return try {
            val editor = preferences.edit()
            if (minutes == 0) editor.remove(PREFIX + packageName) else editor.putInt(PREFIX + packageName, minutes)
            editor.commit()
        } catch (_: Exception) { false }
    }
}
