package com.guardsent.app

import org.junit.Assert.assertEquals
import org.junit.Test

class FoundationTest {
    @Test
    fun applicationPackageIsStable() {
        assertEquals("com.guardsent.app", BuildConfig.APPLICATION_ID)
    }
}
