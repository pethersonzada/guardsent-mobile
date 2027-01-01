package com.guardsent.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GuardHomeInstrumentedTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Suppress("DEPRECATION")
    @Test fun launcherIsDiscoverableAsHomeWithoutReplacingMainEntry() {
        val pm = context.packageManager
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage(context.packageName)
        val homeActivity = pm.queryIntentActivities(home, PackageManager.MATCH_DEFAULT_ONLY)
        assertTrue(homeActivity.any { it.activityInfo.name == GuardHomeActivity::class.java.name && it.activityInfo.exported })
        val launch = pm.getLaunchIntentForPackage(context.packageName)
        assertEquals(MainActivity::class.java.name, launch?.component?.className)
    }

    @Test fun launcherShowsRecoveryActionsAndSearchEmptyState() {
        ActivityScenario.launch(GuardHomeActivity::class.java).use {
            compose.onNodeWithText("Buscar apps").assertIsDisplayed()
            compose.onNodeWithContentDescription("Guardsent").assertIsDisplayed()
            compose.onNodeWithText("Trocar tela inicial").assertIsDisplayed()
            compose.onNode(hasSetTextAction()).performTextInput("gu4rd-test-no-match-913c")
            compose.onNodeWithText("Nenhum aplicativo encontrado. Tente outra busca.").assertIsDisplayed()
            compose.onNodeWithContentDescription("Limpar pesquisa").performClick()
            compose.onNodeWithText("Nenhum aplicativo encontrado. Tente outra busca.").assertDoesNotExist()
        }
    }

    @Test fun settingsIconCanBeHiddenAndRestoredWithoutBlockingSystemSettings() {
        val prefs = context.getSharedPreferences("guardsent_home", Context.MODE_PRIVATE)
        val original = HiddenAppsStore.read(context)
        val settings = settingsPackage(context)
        assumeTrue("Settings has a launcher entry", settings != null &&
            queryLauncherHideableApps(context).any { it.packageName == settings })
        val pkg = checkNotNull(settings)
        try {
            assertTrue(HiddenAppsStore.save(context, original + pkg))
            assertTrue(pkg in HiddenAppsStore.effectiveHidden(context))
            assertTrue(queryHideableApps(context).none { it.packageName == pkg })
            assertTrue(context.packageManager.resolveActivity(Intent(android.provider.Settings.ACTION_SETTINGS), 0) != null)
            assertTrue(HiddenAppsStore.save(context, original - pkg))
            assertTrue(pkg !in HiddenAppsStore.effectiveHidden(context))
        } finally {
            assertTrue(prefs.edit().putStringSet("hidden_packages", original).commit())
        }
    }

    @Test fun hiddenSelectionPersistsSeparatelyFromBlockingAndCanBeRestored() {
        val prefs = context.getSharedPreferences("guardsent_home", Context.MODE_PRIVATE)
        val original = HiddenAppsStore.read(context)
        GuardState.initialize(context)
        val originallyBlocked = GuardState.selected.value
        try {
            val candidates = queryLaunchableApps(context).mapTo(mutableSetOf()) { it.packageName }
            assertTrue(HiddenAppsStore.save(context, candidates))
            val stored = HiddenAppsStore.read(context)
            assumeTrue("The emulator exposes at least one hideable personal app", stored.isNotEmpty())
            assertTrue(stored.all { it in candidates })
            assertEquals(stored, HiddenAppsStore.effectiveHidden(context))
            assertEquals(originallyBlocked, GuardState.selected.value)
            assertTrue(HiddenAppsStore.save(context, emptySet()))
            assertTrue(HiddenAppsStore.read(context).isEmpty())
            assertEquals(originallyBlocked, GuardState.selected.value)
        } finally {
            assertTrue(prefs.edit().putStringSet("hidden_packages", original).commit())
        }
    }
}
