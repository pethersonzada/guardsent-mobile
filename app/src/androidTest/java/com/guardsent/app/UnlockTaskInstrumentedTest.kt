package com.guardsent.app

import android.content.ComponentName
import android.content.Intent
import android.view.WindowManager
import androidx.test.core.app.ActivityScenario
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UnlockTaskInstrumentedTest {
    @Suppress("DEPRECATION")
    @Test fun authenticationUsesPrivateSeparateTask() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val info = context.packageManager.getActivityInfo(
            ComponentName(context, UnlockActivity::class.java), 0
        )
        assertEquals(context.packageName + ".unlock", info.taskAffinity)
        assertFalse(info.exported)
        assertTrue(info.flags and android.content.pm.ActivityInfo.FLAG_EXCLUDE_FROM_RECENTS != 0)
    }
    @Test fun lockWindowPreventsScreenshotsWhileSessionIsBlocked() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        GuardState.initialize(context)
        val original = GuardState.selected.value
        val target = "com.example.protected"
        try {
            GuardState.machine.reset()
            GuardState.machine.updateProtected(setOf(target))
            assertEquals(GuardMachine.Decision.SHOW, GuardState.machine.onForeground(target))
            val session = GuardState.machine.blockedSession()
            val intent = Intent(context, UnlockActivity::class.java)
                .putExtra(UnlockActivity.EXTRA_PACKAGE, target)
                .putExtra(UnlockActivity.EXTRA_BLOCK_SESSION, session)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ActivityScenario.launch<UnlockActivity>(intent).use { scenario ->
                scenario.onActivity { activity ->
                    assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
                    // Avoid dispatching an obsolete cancellation to a service not started by this test.
                    GuardState.machine.reset()
                }
            }
        } finally {
            GuardState.machine.reset()
            GuardState.machine.updateProtected(original)
        }
    }

}
