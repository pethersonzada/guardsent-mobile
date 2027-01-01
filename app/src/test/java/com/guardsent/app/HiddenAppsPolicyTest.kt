package com.guardsent.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HiddenAppsPolicyTest {
    private val apps = listOf(
        LaunchableApp("Banco", "br.com.bank"),
        LaunchableApp("Galeria", "br.com.gallery"),
        LaunchableApp("Telefone", "com.android.dialer")
    )

    @Test fun hiddenAppsAreMissingFromLauncherAndSearch() {
        val hidden = setOf("br.com.bank")
        assertEquals(listOf("br.com.gallery", "com.android.dialer"), filterHomeApps(apps, hidden, "").map { it.packageName })
        assertTrue(filterHomeApps(apps, hidden, "BANCO").isEmpty())
        assertEquals(listOf("br.com.gallery"), filterHomeApps(apps, hidden, "gal").map { it.packageName })
    }

    @Test fun clearingSelectionRevealsApplicationWithoutChangingBlockPolicy() {
        assertFalse(filterHomeApps(apps, setOf("br.com.bank"), "").any { it.packageName == "br.com.bank" })
        assertTrue(filterHomeApps(apps, emptySet(), "").any { it.packageName == "br.com.bank" })
        assertTrue(GuardState.isSelectablePackage("br.com.bank"))
    }

    @Test fun systemRecoveryAndDefaultDialerCannotBeHidden() {
        val stored = setOf("br.com.bank", "com.android.dialer", "com.android.settings", "com.guardsent.app", "br.com.customphone", "br.com.customhome")
        assertEquals(setOf("br.com.bank"), hiddenForLauncher(stored, setOf("br.com.customphone", "br.com.customhome")))
    }

    @Test fun resolvedSettingsCanBeHiddenOnlyInLauncher() {
        val settings = "com.android.settings"
        val stored = setOf(settings, "com.android.dialer", "br.com.customhome", "br.com.bank")
        val hidden = hiddenForLauncher(stored, setOf("br.com.customhome"), settings)
        assertEquals(setOf(settings, "br.com.bank"), hidden)
        assertFalse(GuardState.isSelectablePackage(settings))
        val catalog = apps + LaunchableApp("Configurações", settings)
        assertTrue(filterHomeApps(catalog, hidden, "Configurações").isEmpty())
        assertEquals(settings, filterHomeApps(catalog, emptySet(), "Configurações").single().packageName)
        assertFalse(settings in hiddenForLauncher(stored, setOf(settings), settings))
    }

    @Test fun switchingHomeOrDialerRestoresVisibilityEvenForOldPreferences() {
        val stored = setOf("br.com.gallery")
        assertEquals(stored, hiddenForLauncher(stored, emptySet()))
        assertTrue(hiddenForLauncher(stored, stored).isEmpty())
    }
}
