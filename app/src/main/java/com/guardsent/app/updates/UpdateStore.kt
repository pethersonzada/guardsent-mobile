package com.guardsent.app.updates

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import org.json.JSONException
import org.json.JSONObject

internal class UpdateStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    data class Selection(val channel: UpdateChannel, val revision: Long)

    fun selection(): Selection = synchronized(LOCK) {
        Selection(
            if (preferences.getString(KEY_CHANNEL, null) == UpdateChannel.EXPERIMENTAL.name)
                UpdateChannel.EXPERIMENTAL else UpdateChannel.STABLE,
            preferences.getLong(KEY_REVISION, 0L)
        )
    }

    fun setChannel(channel: UpdateChannel) = synchronized(LOCK) {
        val current = selection()
        if (current.channel != channel) {
            preferences.edit().putString(KEY_CHANNEL, channel.name)
                .putLong(KEY_REVISION, current.revision + 1)
                .remove(KEY_RELEASE).remove(KEY_CHECKED_AT).apply()
        }
    }

    fun save(release: ReleaseInfo?, expected: Selection): Boolean = synchronized(LOCK) {
        if (selection() != expected || (release != null && !expected.channel.accepts(release.tagName)))
            return@synchronized false
        val editor = preferences.edit().putLong(KEY_CHECKED_AT, System.currentTimeMillis())
        if (release == null) {
            editor.remove(KEY_RELEASE)
        } else {
            editor.putString(KEY_RELEASE, JSONObject().apply {
                put("versionCode", release.versionCode)
                put("versionName", release.versionName)
                put("tagName", release.tagName)
                put("changelog", release.changelog)
                put("apkFileName", release.apkFileName)
                put("apkUrl", release.apkUrl)
                put("checksumUrl", release.checksumUrl)
                put("sha256", release.sha256)
            }.toString())
        }
        editor.apply()
        true
    }

    fun readRelease(installedVersionCode: Long): ReleaseInfo? = synchronized(LOCK) {
        val encoded = preferences.getString(KEY_RELEASE, null) ?: return@synchronized null
        try {
            val json = JSONObject(encoded)
            ReleaseInfo(
                versionCode = json.getInt("versionCode"),
                versionName = json.getString("versionName"),
                tagName = json.getString("tagName"),
                changelog = json.getString("changelog"),
                apkFileName = json.getString("apkFileName"),
                apkUrl = json.getString("apkUrl"),
                checksumUrl = json.getString("checksumUrl"),
                sha256 = json.getString("sha256")
            ).takeIf {
                UpdateSecurity.isNewer(it.versionCode.toLong(), installedVersionCode) &&
                    UpdateSecurity.isOfficialAsset(it) && selection().channel.accepts(it.tagName)
            }
        } catch (failure: JSONException) {
            Log.w(TAG, "Discarding malformed cached update metadata", failure)
            preferences.edit().remove(KEY_RELEASE).apply()
            null
        }
    }

    fun lastCheckedAt(): Long = preferences.getLong(KEY_CHECKED_AT, 0L)

    fun observe(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        preferences.registerOnSharedPreferenceChangeListener(listener)
    }

    fun stopObserving(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        preferences.unregisterOnSharedPreferenceChangeListener(listener)
    }

    companion object {
        private val LOCK = Any()
        private const val KEY_CHANNEL = "channel"
        private const val KEY_REVISION = "channel_revision"
        private const val PREFERENCES = "guardsent_updates"
        private const val KEY_RELEASE = "available_release"
        private const val KEY_CHECKED_AT = "last_checked_at"
        private const val TAG = "GuardsentUpdates"
    }
}
