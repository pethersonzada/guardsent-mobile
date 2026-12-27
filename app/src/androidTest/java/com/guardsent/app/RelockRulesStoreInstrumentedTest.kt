package com.guardsent.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RelockRulesStoreInstrumentedTest {
    @Test fun rulesSurviveStoreRecreationAndInvalidValuesAreRejected() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "guardsent_test_relock_${UUID.randomUUID()}"
        val prefs = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        try {
            val first = RelockRulesStore(prefs)
            assertTrue(first.save("com.example.app", 5))
            assertFalse(first.save("com.example.app", 2))
            assertFalse(first.save("com.android.settings", 1))
            val restored = RelockRulesStore(context.getSharedPreferences(name, Context.MODE_PRIVATE))
            assertEquals(mapOf("com.example.app" to 5), restored.read())
            assertTrue(restored.save("com.example.app", 0))
            assertTrue(restored.read().isEmpty())
        } finally { context.deleteSharedPreferences(name) }
    }
}
