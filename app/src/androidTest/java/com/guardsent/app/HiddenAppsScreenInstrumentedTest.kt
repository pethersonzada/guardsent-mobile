package com.guardsent.app

import android.app.role.RoleManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assume.assumeFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HiddenAppsScreenInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun savedHiddenSelectionWarnsWhenGuardsentIsNotDefaultLauncher() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val roles = context.getSystemService(RoleManager::class.java)
        assumeFalse("Guardsent Home is the active launcher", roles?.isRoleHeld(RoleManager.ROLE_HOME) == true)
        compose.setContent {
            HiddenAppsScreen(
                modifier = androidx.compose.ui.Modifier,
                saved = setOf("com.example.hidden"),
                pending = setOf("com.example.hidden"),
                error = false,
                onToggle = {},
                onClear = {},
                onDiscard = {},
                onSave = {}
            )
        }
        compose.onNodeWithText(
            "Há 1 aplicativo(s) selecionado(s), mas nenhum ícone está oculto no launcher atual por esta função."
        ).assertIsDisplayed()
    }
}
