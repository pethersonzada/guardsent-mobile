package com.guardsent.app.child

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Persisted templates only. Authorization belongs to the parental controller. */
internal class MonitoringProfileStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "guardsent_monitoring_profiles", Context.MODE_PRIVATE
    )

    @Synchronized fun read(): List<MonitoringProfile> {
        val encoded = preferences.getString("profiles_v1", null) ?: return emptyList()
        require(encoded.isNotBlank()) { "Arquivo de perfis vazio ou inválido" }
        return MonitoringProfileCodec.decode(encoded)
    }

    @Synchronized fun save(profile: MonitoringProfile): Boolean {
        val current = try { read() } catch (_: Exception) { return false }
        if (!MonitoringProfilePolicy.canSave(current, profile)) return false
        val updated = current.filterNot { it.id == profile.id } + profile
        return try {
            preferences.edit().putString("profiles_v1", MonitoringProfileCodec.encode(updated)).commit()
        } catch (_: RuntimeException) { false }
    }

    @Synchronized fun delete(id: String): Boolean {
        val current = try { read() } catch (_: Exception) { return false }
        if (current.none { it.id == id }) return false
        return try {
            preferences.edit().putString("profiles_v1",
                MonitoringProfileCodec.encode(current.filterNot { it.id == id })).commit()
        } catch (_: RuntimeException) { false }
    }
}

internal object MonitoringProfileCodec {
    fun encode(profiles: List<MonitoringProfile>): String {
        require(profiles.size <= MonitoringProfilePolicy.MAX_PROFILES)
        require(profiles.all(MonitoringProfilePolicy::valid))
        require(profiles.map { it.id }.distinct().size == profiles.size)
        return JSONObject().put("version", 1).put("profiles", JSONArray().apply {
            profiles.forEach { profile ->
                put(JSONObject()
                    .put("id", profile.id)
                    .put("name", profile.name)
                    .put("minAge", profile.minimumAge)
                    .put("maxAge", profile.maximumAge)
                    .put("allowed", JSONArray(profile.allowedPackages.sorted()))
                    .put("durationMinutes", profile.durationMinutes ?: JSONObject.NULL)
                    .put("timeMode", profile.timeMode.name))
            }
        }).toString()
    }

    fun decode(encoded: String): List<MonitoringProfile> {
        require(encoded.length <= 1_000_000)
        val root = JSONObject(encoded)
        require(root.getInt("version") == 1)
        val array = root.getJSONArray("profiles")
        require(array.length() <= MonitoringProfilePolicy.MAX_PROFILES)
        val profiles = (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            val allowedArray = item.getJSONArray("allowed")
            require(allowedArray.length() <= ChildSessionEngine.MAX_PACKAGES)
            val allowed = (0 until allowedArray.length()).mapTo(mutableSetOf()) {
                allowedArray.getString(it)
            }
            MonitoringProfile(
                id = item.getString("id"),
                name = item.getString("name"),
                minimumAge = item.getInt("minAge"),
                maximumAge = item.getInt("maxAge"),
                allowedPackages = allowed,
                durationMinutes = if (item.isNull("durationMinutes")) null else item.getInt("durationMinutes"),
                timeMode = ChildTimeMode.valueOf(item.getString("timeMode"))
            ).also { require(MonitoringProfilePolicy.valid(it)) }
        }
        require(profiles.map { it.id }.distinct().size == profiles.size)
        require(profiles.map { it.name.lowercase() }.distinct().size == profiles.size)
        return profiles
    }
}
