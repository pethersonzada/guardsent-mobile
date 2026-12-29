package com.guardsent.app.updates

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UpdateControllerRetentionInstrumentedTest {
    @Test
    fun controllerIsSharedByIndependentContextWrappers() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val first = UpdateController.get(context)
        val second = UpdateController.get(android.content.ContextWrapper(context))
        assertSame(first, second)
    }
}
