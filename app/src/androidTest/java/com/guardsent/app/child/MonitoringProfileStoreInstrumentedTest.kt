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
