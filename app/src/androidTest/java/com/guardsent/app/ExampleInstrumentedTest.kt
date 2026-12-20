package com.guardsent.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {
    @Test
    fun applicationIdIsStable() {
        assertEquals("com.guardsent.app", androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.packageName)
    }
}
