package com.guardsent.app.updates

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import org.json.JSONException
import org.json.JSONObject

internal class UpdateStore(context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)

    fun save(release: ReleaseInfo?) {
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
    }

    fun readRelease(installedVersionCode: Long): ReleaseInfo? {
        val encoded = preferences.getString(KEY_RELEASE, null) ?: return null
        return try {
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
                    UpdateSecurity.isOfficialAsset(it)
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
        private const val PREFERENCES = "guardsent_updates"
        private const val KEY_RELEASE = "available_release"
        private const val KEY_CHECKED_AT = "last_checked_at"
        private const val TAG = "GuardsentUpdates"
    }
}
