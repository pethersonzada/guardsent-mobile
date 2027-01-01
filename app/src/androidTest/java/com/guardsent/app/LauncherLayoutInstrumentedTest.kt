package com.guardsent.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.guardsent.app.child.ChildClock
import com.guardsent.app.child.ChildSessionEngine
import com.guardsent.app.child.ChildSessionResult
import com.guardsent.app.child.ChildTimeMode
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LauncherLayoutInstrumentedTest {
    @get:Rule val compose = createComposeRule()

    @Test fun unlimitedSessionShowsManagementWithoutExposingHiddenApps() {
        val session = ChildSessionEngine.start("test", ChildTimeMode.CONTINUOUS,
            setOf("app.allowed"), null, ChildClock(10, 20, 1), true)
        var managementOpened = 0
        var launched = ""
        compose.setContent {
            GuardHomeScreen(
                apps = listOf(LaunchableApp("Leitura", "app.allowed"), LaunchableApp("Configurações", "app.hidden")),
                hidden = setOf("app.hidden"),
                childState = ChildSessionResult.Running(session),
                monitoring = true,
                openApp = { launched = it; true },
                openGuardsent = { managementOpened++ },
                changeHome = {}
            )
        }
        compose.onNodeWithText("Sem limite de tempo").assertIsDisplayed()
        compose.onNodeWithText("Configurações").assertDoesNotExist()
        compose.onNodeWithText("Leitura").performClick()
        compose.onNodeWithContentDescription("Gerenciar sessão").performClick()
        compose.runOnIdle {
            assertEquals("app.allowed", launched)
            assertEquals(1, managementOpened)
        }
    }
}
