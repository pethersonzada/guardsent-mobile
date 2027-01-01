package com.guardsent.app

import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.guardsent.app.child.ChildClock
import com.guardsent.app.child.ChildSessionEngine
import com.guardsent.app.child.ChildSessionResult
import com.guardsent.app.child.ChildTimeMode
import com.guardsent.app.child.childRestrictedPackages
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChildLauncherInstrumentedTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test fun launcherHidesDeniedAppsDuringSessionAndAllowedAppsAtExpiry() {
        val allowed = LaunchableApp("Jogo permitido", "test.game")
        val denied = LaunchableApp("Banco restrito", "test.bank")
        val recovery = LaunchableApp("Telefone", "test.dialer")
        val base = ChildSessionEngine.start("session", ChildTimeMode.CONTINUOUS, setOf(allowed.packageName),
            1, ChildClock(100, 1000, 1), true)
        val state = mutableStateOf<ChildSessionResult>(ChildSessionResult.Running(base))
        var managementClicks = 0
        ActivityScenario.launch(GuardHomeActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    MaterialTheme {
                        GuardHomeScreen(
                            apps = listOf(allowed, denied, recovery),
                            hidden = childRestrictedPackages(state.value, setOf(allowed.packageName, denied.packageName)),
                            childState = state.value, monitoring = true,
                            openApp = { true }, openGuardsent = { managementClicks++ }, changeHome = {}
                        )
                    }
                }
            }
            compose.onNodeWithText("Jogo permitido").assertIsDisplayed()
            compose.onNodeWithText("Banco restrito").assertDoesNotExist()
            compose.onNodeWithText("Telefone").assertIsDisplayed()
            compose.onNodeWithText("Trocar tela inicial").assertDoesNotExist()
            compose.onNodeWithText("Trocar tela inicial com PIN").assertIsDisplayed()
            compose.runOnIdle {
                state.value = ChildSessionResult.Running(base.copy(remainingMillis = 0, counting = false))
            }
            compose.onNodeWithText("Tempo encerrado").assertIsDisplayed()
            compose.onNodeWithText("Jogo permitido").assertDoesNotExist()
            compose.onNodeWithText("Banco restrito").assertDoesNotExist()
            compose.onNodeWithText("Telefone").assertIsDisplayed()
            compose.onNodeWithContentDescription("Gerenciar sessão").performClick()
            compose.runOnIdle { assertEquals(1, managementClicks); state.value = ChildSessionResult.Idle }
            compose.onNodeWithText("Jogo permitido").assertIsDisplayed()
            compose.onNodeWithText("Banco restrito").assertIsDisplayed()
            compose.onNodeWithText("Trocar tela inicial").assertIsDisplayed()
        }
    }
}
