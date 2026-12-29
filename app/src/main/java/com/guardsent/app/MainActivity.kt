package com.guardsent.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import androidx.fragment.app.FragmentActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.draw.rotate
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.view.WindowCompat
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.guardsent.app.updates.UpdateController
import com.guardsent.app.updates.UpdateChannel
import com.guardsent.app.child.ChildRuntime
import com.guardsent.app.child.ChildSessionSetupScreen
import com.guardsent.app.child.ChildSessionActiveScreen
import com.guardsent.app.child.childSessionNeedsManagement
import androidx.compose.material.icons.outlined.Timer
import com.guardsent.app.updates.UpdateScreenState
import java.util.Date

class MainActivity : FragmentActivity() {
    private val authenticated = mutableStateOf(false)
    private var authenticationPromptActive = false
    private val authenticationAvailable = mutableStateOf(false)
    private val authenticationMessage = mutableStateOf("")
    private val securitySettingsError = mutableStateOf(false)
    private val active = mutableStateOf(false)
    private val notificationsAllowed = mutableStateOf(false)
    private val childNotificationsAllowed = mutableStateOf(false)
    private val permissionRevision = androidx.compose.runtime.mutableIntStateOf(0)
    private lateinit var updateController: UpdateController
    private lateinit var childRuntime: ChildRuntime

    override fun onResume() {
        super.onResume()
        authenticationAvailable.value = BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS
        active.value = permissionGranted { UsageGuardService.hasUsageAccess(this) } &&
            permissionGranted { Settings.canDrawOverlays(this) }
        notificationsAllowed.value = monitoringNotificationsAvailable(this)
        childNotificationsAllowed.value = notificationsAvailable(this, ChildRuntime.CHANNEL)
        permissionRevision.intValue++
        if (::updateController.isInitialized) updateController.onResume()
        window.decorView.post { requestAuthentication() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Do not leave the selected applications or security settings in our own
        // Recents preview. This does not control snapshots of other applications.
        setRecentsScreenshotEnabled(false)
        active.value = permissionGranted { UsageGuardService.hasUsageAccess(this) } &&
            permissionGranted { Settings.canDrawOverlays(this) }
        notificationsAllowed.value = monitoringNotificationsAvailable(this)
        childNotificationsAllowed.value = notificationsAvailable(this, ChildRuntime.CHANNEL)
        GuardState.initialize(this)
        childRuntime = ChildRuntime.get(this)
        updateController = UpdateController.get(this)
        val allowed = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        authenticationAvailable.value = BiometricManager.from(this).canAuthenticate(allowed) == BiometricManager.BIOMETRIC_SUCCESS
        setContent {
            val stateHolder = rememberSaveableStateHolder()
            val childState by childRuntime.state.collectAsState()
            if (childSessionNeedsManagement(childState)) {
                GuardsentSavedAppearance {
                    ChildSessionActiveScreen(runtime = childRuntime, observed = childState,
                        onHome = {
                            try { startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            catch (_: android.content.ActivityNotFoundException) { finish() }
                        },
                        onEnd = { authenticated.value = false; window.decorView.post { requestAuthentication() } })
                }
            } else if (authenticated.value) {
                stateHolder.SaveableStateProvider("guardsent") {
                    GuardsentApp(active.value, updateController, notificationsAllowed.value, childNotificationsAllowed.value, permissionRevision.intValue)
                }
            } else {
                val appearance = getSharedPreferences("appearance", Context.MODE_PRIVATE)
                val dark = appearanceDark(appearance.getString("theme", "system"), isSystemInDarkTheme())
                val palette = appearancePalette(appearance.getString("palette", "violeta"))
                ApplySystemBarContrast(dark)
                MaterialTheme(colorScheme = guardsentColors(dark, palette.accent)) {
                    // Keep essential information in the upper part of the screen.
                    // Android owns the biometric prompt and may cover the center or
                    // lower portion, particularly on phones with under-display sensors.
                    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        Box(
                            modifier = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp),
                            contentAlignment = Alignment.TopCenter
                        ) {
                            Column(
                                modifier = Modifier.widthIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(top = 44.dp, bottom = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    Icons.Outlined.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(Modifier.height(16.dp))
                                Text(
                                    "Guardsent protegida",
                                    modifier = Modifier.semantics { heading() },
                                    style = MaterialTheme.typography.headlineSmall,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Confirme sua identidade para acessar suas proteções.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(20.dp))
                                if (authenticationMessage.value.isNotEmpty()) {
                                    StateNotice(authenticationMessage.value, error = true)
                                    Spacer(Modifier.height(12.dp))
                                }
                                if (securitySettingsError.value) {
                                    StateNotice("Não foi possível abrir os ajustes de segurança do Android.", error = true)
                                    Spacer(Modifier.height(12.dp))
                                }
                                if (authenticationAvailable.value) {
                                    Button(
                                        onClick = { requestAuthentication() },
                                        modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)
                                    ) { Text("Desbloquear Guardsent") }
                                } else {
                                    Text(
                                        "Configure uma senha, PIN ou biometria nas configurações do Android.",
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Button(onClick = {
                                        securitySettingsError.value = !permissionGranted {
                                            try {
                                                startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
                                                true
                                            } catch (_: android.content.ActivityNotFoundException) { false }
                                        }
                                    }) { Text("Configurar segurança") }
                                }
                            }
                        }
                    }
                }
            }
        }
        updateController.onAppOpened()
    }

    override fun onStop() {
        // The system biometric prompt may temporarily obscure this activity.
        // Re-lock only after authentication has completed and the user leaves.
        if (authenticated.value) authenticated.value = false
        super.onStop()
    }

    private fun requestAuthentication() {
        if (authenticated.value || authenticationPromptActive || !authenticationAvailable.value || isFinishing || isDestroyed ||
            (::childRuntime.isInitialized && childRuntime.needsManagement())) return
        authenticationPromptActive = true
        authenticationMessage.value = ""
        val allowed = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    authenticationPromptActive = false
                    if (isFinishing || isDestroyed || (::childRuntime.isInitialized && childRuntime.needsManagement())) return
                    authenticationMessage.value = ""
                    authenticated.value = true
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    authenticationPromptActive = false
                    authenticationMessage.value = "Autenticação não concluída. Tente novamente."
                }
            })
        try {
            prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
                .setTitle("Desbloquear Guardsent")
                .setSubtitle("Use a biometria ou a senha do seu dispositivo")
                .setAllowedAuthenticators(allowed)
                .build())
        } catch (_: IllegalArgumentException) {
            authenticationPromptActive = false
            authenticationMessage.value = "Autenticação indisponível. Tente novamente."
        } catch (_: IllegalStateException) {
            authenticationPromptActive = false
            authenticationMessage.value = "Autenticação indisponível. Tente novamente."
        }
    }

    override fun onDestroy() {
        // ViewModel owns the update job through configuration changes.
        super.onDestroy()
    }
}
