package com.guardsent.app.child

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MonitoringProfileStoreInstrumentedTest {
    @Test fun deletingOneProfileKeepsTheOthers() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("guardsent_monitoring_profiles", Context.MODE_PRIVATE)
        val previous = prefs.getString("profiles_v1", null)
        try {
            assertTrue(prefs.edit().remove("profiles_v1").commit())
            val store = MonitoringProfileStore(context)
            val first = MonitoringProfilePolicy.newProfile("Um", 6, 12, setOf("com.example.one"), 60)
            val second = MonitoringProfilePolicy.newProfile("Dois", 6, 12, setOf("com.example.two"), 30)
            assertTrue(store.save(first))
            assertTrue(store.save(second))
            assertTrue(store.delete(first.id))
            assertEquals(listOf(second), store.read())
            assertFalse(store.delete(first.id))
            assertEquals(listOf(second), store.read())
        } finally {
            val editor = prefs.edit()
            if (previous == null) editor.remove("profiles_v1") else editor.putString("profiles_v1", previous)
            editor.commit()
        }
    }

    @Test fun saveCannotOverwriteAnotherIdentityOrStaleSnapshot() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("guardsent_monitoring_profiles", Context.MODE_PRIVATE)
        val previous = prefs.getString("profiles_v1", null)
        try {
            assertTrue(prefs.edit().remove("profiles_v1").commit())
            val store = MonitoringProfileStore(context)
            val first = MonitoringProfilePolicy.newProfile("Um", 6, 12, setOf("app.one"), 60)
            val second = MonitoringProfilePolicy.newProfile("Dois", 6, 12, setOf("app.two"), null)
            assertTrue(store.save(first))
            assertTrue(store.save(second))
            assertFalse(store.save(first.copy(name = "DOIS"), first))
            assertFalse(store.save(first.copy(name = "Novo")))
            val renamed = first.copy(name = "Novo")
            assertTrue(store.save(renamed, first))
            assertFalse(store.save(first.copy(name = "Antigo"), first))
            assertEquals(setOf(renamed, second), store.read().toSet())
        } finally {
            val editor = prefs.edit()
            if (previous == null) editor.remove("profiles_v1") else editor.putString("profiles_v1", previous)
            editor.commit()
        }
    }

    @Test fun missingOrCoercedDurationCannotBecomeUnlimited() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("guardsent_monitoring_profiles", Context.MODE_PRIVATE)
        val previous = prefs.getString("profiles_v1", null)
        val profile = MonitoringProfilePolicy.newProfile("Perfil", 6, 12, setOf("com.example.one"), 60)
        val encoded = MonitoringProfileCodec.encode(listOf(profile))
        val invalid = listOf(
            encoded.replace(",\"durationMinutes\":60", ""),
            encoded.replace("\"durationMinutes\":60", "\"durationMinutes\":\"60\""),
            encoded.replace("\"durationMinutes\":60", "\"durationMinutes\":60.5")
        )
        try {
            val store = MonitoringProfileStore(context)
            invalid.forEach { document ->
                assertTrue(document != encoded)
                assertTrue(prefs.edit().putString("profiles_v1", document).commit())
                assertTrue(runCatching { store.read() }.isFailure)
                assertFalse(store.save(profile))
                assertFalse(store.delete(profile.id))
                assertEquals(document, prefs.getString("profiles_v1", null))
            }
            val unlimited = profile.copy(durationMinutes = null)
            assertEquals(listOf(unlimited), MonitoringProfileCodec.decode(MonitoringProfileCodec.encode(listOf(unlimited))))
        } finally {
            val editor = prefs.edit()
            if (previous == null) editor.remove("profiles_v1") else editor.putString("profiles_v1", previous)
            editor.commit()
        }
    }

    @Test fun corruptProfilesCannotBeOverwrittenOrDeleted() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("guardsent_monitoring_profiles", Context.MODE_PRIVATE)
        val previous = prefs.getString("profiles_v1", null)
        val corrupted = "{invalid"
        try {
            assertTrue(prefs.edit().putString("profiles_v1", corrupted).commit())
            val store = MonitoringProfileStore(context)
            val profile = MonitoringProfilePolicy.newProfile(
                "Perfil", 6, 12, setOf("com.example.education"), 60
            )
            assertFalse(store.save(profile))
            assertFalse(store.delete(profile.id))
            assertEquals(corrupted, prefs.getString("profiles_v1", null))
        } finally {
            val editor = prefs.edit()
            if (previous == null) editor.remove("profiles_v1") else editor.putString("profiles_v1", previous)
            editor.commit()
        }
    }
}
