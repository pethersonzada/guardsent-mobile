package com.guardsent.app.child

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Persisted templates only. Authorization belongs to the parental controller. */
internal class MonitoringProfileStore(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences(
        "guardsent_monitoring_profiles", Context.MODE_PRIVATE
    )

    private companion object { val storageLock = Any() }

    fun read(): List<MonitoringProfile> = synchronized(storageLock) {
        val encoded = preferences.getString("profiles_v1", null) ?: return@synchronized emptyList()
        require(encoded.isNotBlank()) { "Arquivo de perfis vazio ou inválido" }
        MonitoringProfileCodec.decode(encoded)
    }

    fun save(profile: MonitoringProfile, expected: MonitoringProfile? = null): Boolean = synchronized(storageLock) {
        val current = try { read() } catch (_: Exception) { return@synchronized false }
        if (!MonitoringProfilePolicy.canSave(current, profile) ||
            !MonitoringProfilePolicy.matchesEditSnapshot(profile, expected, current)) return@synchronized false
        val updated = current.filterNot { it.id == profile.id } + profile
        try {
            preferences.edit().putString("profiles_v1", MonitoringProfileCodec.encode(updated)).commit()
        } catch (_: RuntimeException) { false }
    }

    fun delete(id: String): Boolean = synchronized(storageLock) {
        val current = try { read() } catch (_: Exception) { return@synchronized false }
        if (current.none { it.id == id }) return@synchronized false
        try {
            preferences.edit().putString("profiles_v1",
                MonitoringProfileCodec.encode(current.filterNot { it.id == id })).commit()
        } catch (_: RuntimeException) { false }
    }
}

internal object MonitoringProfileCodec {
    fun encode(profiles: List<MonitoringProfile>): String {
        require(profiles.size <= MonitoringProfilePolicy.MAX_PROFILES)
        require(profiles.all(MonitoringProfilePolicy::valid))
        requireUniqueProfiles(profiles)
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

    private fun JSONObject.strictString(key: String): String =
        get(key) as? String ?: error("Campo de texto inválido")

    private fun JSONObject.strictInt(key: String): Int =
        get(key) as? Int ?: error("Campo numérico inválido")

    private fun requireUniqueProfiles(profiles: List<MonitoringProfile>) {
        require(profiles.map { it.id }.distinct().size == profiles.size)
        require(profiles.all { profile -> MonitoringProfilePolicy.canSave(profiles, profile) })
    }

    fun decode(encoded: String): List<MonitoringProfile> {
        require(encoded.length <= 1_000_000)
        val root = JSONObject(encoded)
        require(root.get("version") == 1)
        val array = root.getJSONArray("profiles")
        require(array.length() <= MonitoringProfilePolicy.MAX_PROFILES)
        val profiles = (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            val allowedArray = item.getJSONArray("allowed")
            require(allowedArray.length() <= ChildSessionEngine.MAX_PACKAGES)
            val allowed = (0 until allowedArray.length()).mapTo(mutableSetOf()) {
                allowedArray.get(it) as? String ?: error("Aplicativo do perfil inválido")
            }
            require(allowed.size == allowedArray.length())
            MonitoringProfile(
                id = item.strictString("id"),
                name = item.strictString("name"),
                minimumAge = item.strictInt("minAge"),
                maximumAge = item.strictInt("maxAge"),
                allowedPackages = allowed,
                durationMinutes = if (item.get("durationMinutes") === JSONObject.NULL) null else item.strictInt("durationMinutes"),
                timeMode = ChildTimeMode.valueOf(item.strictString("timeMode"))
            ).also { require(MonitoringProfilePolicy.valid(it)) }
        }
        requireUniqueProfiles(profiles)
        return profiles
    }
}
