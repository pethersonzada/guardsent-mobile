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

data class LaunchableApp(val label: String, val packageName: String)

@Suppress("DEPRECATION")
fun queryLaunchableApps(context: Context): List<LaunchableApp> {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val pm = context.packageManager
    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val homePackages = pm.queryIntentActivities(home, PackageManager.MATCH_DEFAULT_ONLY)
        .map { it.activityInfo.packageName }.toSet()
    return pm.queryIntentActivities(intent, 0)
        .map { LaunchableApp(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
        .filter { GuardState.isSelectablePackage(it.packageName) && it.packageName !in homePackages }
        .distinctBy { it.packageName }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
}

/** Prefer the generic Settings screen to avoid OEM notification-page crashes. */
internal fun notificationSettingsDestinations(packageName: String): List<Intent> = listOf(
    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        android.net.Uri.parse("package:" + packageName)),
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GuardsentApp(enabled: Boolean, updates: UpdateController, notificationsAllowed: Boolean, childNotificationsAllowed: Boolean, permissionRevision: Int = 0) {
    val context = LocalContext.current
    val notificationGranted = notificationsAllowed
    val appNotificationsGranted = remember(permissionRevision) {
        try { androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled() }
        catch (_: SecurityException) { false }
        catch (_: IllegalStateException) { false }
    }
    var notificationSettingsError by rememberSaveable { mutableStateOf(false) }
    var permissionSettingsError by rememberSaveable { mutableStateOf(false) }
    fun openNotificationSettings() {
        notificationSettingsError = false
        // Some OEM Settings implementations reject the notification-specific intent.
        // Try the app details page before showing a recoverable error.
        // Galaxy A15 reports a crash after the OEM notification-specific page
        // launches successfully, which synchronous exception handling cannot catch.
        // Open the standard app details page first; users can enter Notifications there.
        val destinations = notificationSettingsDestinations(context.packageName)
        var opened = false
        for (destination in destinations) {
            if (opened) break
            try {
                context.startActivity(destination)
                opened = true
            } catch (_: android.content.ActivityNotFoundException) {
                // Fall back to the next Settings destination.
            } catch (_: SecurityException) {
                // OEM policy can reject the specific destination.
            } catch (_: IllegalArgumentException) {
                // Invalid or unsupported Settings intent.
            } catch (_: IllegalStateException) {
                // Activity no longer in a state that can launch Settings.
            }
        }
        notificationSettingsError = !opened
    }
    fun openPermissionSettings(intent: Intent) {
        permissionSettingsError = false
        try {
            context.startActivity(intent)
        } catch (_: android.content.ActivityNotFoundException) {
            permissionSettingsError = true
        } catch (_: SecurityException) {
            permissionSettingsError = true
        } catch (_: IllegalArgumentException) {
            permissionSettingsError = true
        } catch (_: IllegalStateException) {
            permissionSettingsError = true
        }
    }
    var monitoringStartError by rememberSaveable { mutableStateOf(false) }
    fun startMonitoring(): Boolean {
        monitoringStartError = false
        return try {
            if (!monitoringPermissionsAvailable(context)) {
                monitoringStartError = true
                false
            } else {
                ContextCompat.startForegroundService(context, Intent(context, UsageGuardService::class.java))
                true
            }
        } catch (_: SecurityException) {
            monitoringStartError = true
            false
        } catch (_: IllegalStateException) {
            monitoringStartError = true
            false
        }
    }
    val updateState by updates.state.collectAsState()
    val selected by GuardState.selected.collectAsState()
    val relockMinutes by GuardState.relockMinutes.collectAsState()
    val connected by GuardState.connected.collectAsState()
    val degraded by GuardState.degraded.collectAsState()
    var apps by remember { mutableStateOf<List<LaunchableApp>>(emptyList()) }
    var catalogLoading by remember { mutableStateOf(true) }
    var catalogFailed by remember { mutableStateOf(false) }
    var catalogRetry by remember { mutableStateOf(0) }
    LaunchedEffect(context, catalogRetry) {
        catalogLoading = true
        catalogFailed = false
        try {
            apps = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                queryLaunchableApps(context.applicationContext)
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            catalogFailed = true
        } finally {
            catalogLoading = false
        }
    }
    var page by rememberSaveable { mutableStateOf("inicio") }
    val pageStateHolder = rememberSaveableStateHolder()
    var homeProfileSummary by remember { mutableStateOf("Carregando perfis…") }
    LaunchedEffect(page) {
        if (page == "inicio") {
            homeProfileSummary = try {
                val profiles = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    ChildRuntime.get(context.applicationContext).readProfiles()
                }
                if (profiles.isEmpty()) "Nenhum perfil salvo"
                else if (profiles.size <= 3) profiles.joinToString(", ") { it.name }
                else profiles.take(3).joinToString(", ") { it.name } + " e mais ${profiles.size - 3}"
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                "Perfis indisponíveis. Abra o modo criança para revisar."
            }
        }
    }
    var appSearch by rememberSaveable { mutableStateOf("") }
    val filteredApps = remember(apps, appSearch) {
        val term = appSearch.trim()
        apps.filter { term.isEmpty() || it.label.contains(term, ignoreCase = true) || it.packageName.contains(term, ignoreCase = true) }
    }
    var pendingApps by rememberSaveable(stateSaver = listSaver<Set<String>, String>(
        save = { it.toList() }, restore = { it.toSet() }
    )) { mutableStateOf(selected) }
    var selectionError by rememberSaveable { mutableStateOf(false) }
    var configuredApp by remember { mutableStateOf<LaunchableApp?>(null) }
    var hidden by remember { mutableStateOf(HiddenAppsStore.read(context)) }
    var pendingHidden by rememberSaveable(stateSaver = listSaver<Set<String>, String>(
        save = { it.toList() }, restore = { it.toSet() }
    )) { mutableStateOf(hidden) }
    var hiddenError by rememberSaveable { mutableStateOf(false) }
    var hiddenReturnTo by rememberSaveable { mutableStateOf("configuracoes") }
    var settingsReturnTo by rememberSaveable { mutableStateOf("configuracoes") }
    var lastSettingsPage by rememberSaveable { mutableStateOf("configuracoes") }
    var pendingDestination by rememberSaveable { mutableStateOf<String?>(null) }
    fun openPage(destination: String, fromSettingsTab: Boolean = false) {
        if (destination == "aplicativos" && page != destination) {
            pendingApps = selected
            selectionError = false
        }
        if (destination == "ocultar" && page != destination) {
            hiddenReturnTo = if (page in setOf("inicio", "aplicativos")) page else "configuracoes"
            hidden = HiddenAppsStore.read(context)
            pendingHidden = hidden
            hiddenError = false
        }
        if (destination in setOf("crianca", "seguranca", "aparencia", "atualizacoes", "bloqueios") &&
            page in setOf("inicio", "configuracoes")) {
            settingsReturnTo = if (fromSettingsTab) "configuracoes" else page
        }
        if (fromSettingsTab && destination in setOf("crianca", "seguranca", "aparencia", "atualizacoes", "bloqueios")) settingsReturnTo = "configuracoes"
        page = destination
        if (destination == "configuracoes" || (destination in setOf("crianca", "seguranca", "aparencia", "atualizacoes", "bloqueios") && settingsReturnTo == "configuracoes")) {
            lastSettingsPage = destination
        }
    }
    fun saveHidden(): Boolean {
        if (!HiddenAppsStore.save(context, pendingHidden)) {
            hiddenError = true
            return false
        }
        hidden = HiddenAppsStore.read(context)
        pendingHidden = hidden
        hiddenError = false
        return true
    }
    var pendingFromSettingsTab by rememberSaveable { mutableStateOf(false) }
    fun navigate(destination: String, fromSettingsTab: Boolean = false) {
        val unsaved = (page == "aplicativos" && pendingApps != selected) ||
            (page == "ocultar" && pendingHidden != hidden)
        if (destination != page && unsaved) {
            pendingDestination = destination
            pendingFromSettingsTab = fromSettingsTab
        } else openPage(destination, fromSettingsTab)
    }
    val hiddenFromCatalog = page == "ocultar" && hiddenReturnTo == "aplicativos"
    val settingsSubpage = page in setOf("aparencia", "seguranca", "atualizacoes", "crianca", "bloqueios") ||
        (page == "ocultar" && !hiddenFromCatalog)
    BackHandler(enabled = settingsSubpage || hiddenFromCatalog || page == "aplicativos") {
        navigate(when {
            page == "ocultar" -> hiddenReturnTo
            settingsSubpage -> settingsReturnTo
            else -> "inicio"
        })
    }
    val usageGranted = remember(permissionRevision, degraded) { permissionGranted { UsageGuardService.hasUsageAccess(context) } }
    val overlayGranted = remember(permissionRevision, degraded) { permissionGranted { Settings.canDrawOverlays(context) } }
    val ready = usageGranted && overlayGranted
    val protectionActive = ready && connected && !degraded && selected.isNotEmpty()
    val selectedAppsTitle = if (protectionActive) "Aplicativos protegidos" else "Aplicativos selecionados"
    val appearance = remember(context) { context.getSharedPreferences("appearance", Context.MODE_PRIVATE) }
    var theme by remember { mutableStateOf(appearance.getString("theme", "system") ?: "system") }
    var palette by remember { mutableStateOf(appearancePalette(appearance.getString("palette", "violeta")).id) }
    val dark = appearanceDark(theme, isSystemInDarkTheme())
    val activePalette = appearancePalette(palette)
    val colors = remember(dark, activePalette) { guardsentColors(dark, activePalette.accent) }
    ApplySystemBarContrast(dark)
    var dismissedUpdate by remember { mutableStateOf<Int?>(null) }
    val onboarding = remember(context) { context.getSharedPreferences("onboarding", Context.MODE_PRIVATE) }
    var dismissedPermissions by rememberSaveable { mutableStateOf(onboarding.getBoolean("permissions_reviewed", false)) }
    var awaitingGuideStep by rememberSaveable { mutableStateOf<String?>(null) }
    var awaitingGuideRevision by rememberSaveable { mutableStateOf(-1) }
    fun dismissPermissionIntro() {
        dismissedPermissions = true
        awaitingGuideStep = null
        onboarding.edit().putBoolean("permissions_reviewed", true).apply()
    }
    val newRelease = updateState.available?.takeIf { it.versionCode > updateState.installedVersionCode && it.versionCode != dismissedUpdate }
    MaterialTheme(colorScheme = colors) {
        configuredApp?.let { app ->
            var draft by remember(app.packageName) { mutableStateOf(relockMinutes[app.packageName] ?: 0) }
            var failed by remember(app.packageName) { mutableStateOf(false) }
            GuardsentDialog(
                onDismissRequest = { configuredApp = null },
                title = { Text("Bloquear novamente") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(GuardsentDesign.dialogGap)) {
                        Text(app.label, style = MaterialTheme.typography.titleMedium)
                        Text("Ao sair, o aplicativo volta a ser protegido.", style = MaterialTheme.typography.bodyMedium)
                        (listOf(0) + RelockRulesStore.allowedMinutes.sorted()).forEach { value ->
                            val label = relockRuleLabel(value)
                            Row(Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.selectionHeight)
                                .background(if (draft == value) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent, MaterialTheme.shapes.medium)
                                .selectable(selected = draft == value, onClick = { draft = value; failed = false }, role = Role.RadioButton)
                                .padding(horizontal = GuardsentDesign.rowHorizontal), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                RadioButton(selected = draft == value, onClick = null)
                                Spacer(Modifier.width(8.dp))
                                Text(label)
                            }
                        }
                        Text("Salvar altera apenas a regra deste aplicativo.", style = MaterialTheme.typography.bodySmall)
                        if (failed) StateNotice("Não foi possível salvar esta opção.", error = true)
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        if (GuardState.setRelockMinutes(app.packageName, draft)) configuredApp = null else failed = true
                    }) { Text("Salvar") }
                },
                dismissButton = { androidx.compose.material3.TextButton(onClick = { configuredApp = null }) { Text("Cancelar") } }
            )
        }
        if (pendingDestination != null) {
            GuardsentDialog(
                onDismissRequest = { pendingDestination = null },
                title = { Text("Alterações não salvas") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(GuardsentDesign.dialogGap)) {
                        Text(if (page == "ocultar") "Você alterou os aplicativos ocultos. Deseja salvar antes de sair?" else "Você alterou a lista de aplicativos protegidos. Deseja salvar antes de sair?")
                        androidx.compose.material3.OutlinedButton(onClick = {
                            val destination = pendingDestination ?: page
                            pendingDestination = null
                            if (page == "ocultar") {
                                pendingHidden = hidden
                                hiddenError = false
                            } else {
                                pendingApps = selected
                                selectionError = false
                            }
                            openPage(destination, pendingFromSettingsTab)
                        }, modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) {
                            Text("Descartar alterações", color = MaterialTheme.colorScheme.error)
                        }
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        val destination = pendingDestination ?: page
                        val saved = if (page == "ocultar") saveHidden() else GuardState.replaceSelected(pendingApps).also { selectionError = !it }
                        pendingDestination = null
                        if (saved) openPage(destination, pendingFromSettingsTab)
                    }) { Text("Salvar e sair") }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { pendingDestination = null }) {
                        Text("Continuar editando")
                    }
                }
            )
        }
        if (newRelease != null) {
            GuardsentDialog(
                onDismissRequest = { dismissedUpdate = newRelease.versionCode },
                title = { Text("Atualização disponível") },
                text = { Text("Uma nova versão da Guardsent está disponível. Deseja ver os detalhes e instalar?") },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        dismissedUpdate = newRelease.versionCode
                        navigate("atualizacoes")
                    }) { Text("Ver atualização") }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { dismissedUpdate = newRelease.versionCode }) {
                        Text("Agora não")
                    }
                }
            )
        }
        val guideStep = nextPermissionGuideStep(usageGranted, overlayGranted, notificationGranted)
        val showPermissionGuide = guideStep != PermissionGuideStep.COMPLETE &&
            !dismissedPermissions && newRelease == null && page == "inicio"
        LaunchedEffect(guideStep, permissionRevision, awaitingGuideStep) {
            val requested = awaitingGuideStep?.let { PermissionGuideStep.valueOf(it) }
            if (guideStep == PermissionGuideStep.COMPLETE) dismissPermissionIntro()
            else if (requested != null && (permissionRevision != awaitingGuideRevision || guideStep != requested)) {
                awaitingGuideStep = null
                // Continue only after the requested permission was actually granted.
                dismissedPermissions = !permissionGuideAdvanced(requested, guideStep)
            }
        }
        LaunchedEffect(showPermissionGuide) {
            // Automatic presentation is one-time; an interrupted process must not
            // start it again. Explicit resume remains available in Permissions.
            if (showPermissionGuide) onboarding.edit().putBoolean("permissions_reviewed", true).apply()
        }
        if (showPermissionGuide) {
            val stepIndex = when (guideStep) {
                PermissionGuideStep.USAGE -> 1
                PermissionGuideStep.OVERLAY -> 2
                PermissionGuideStep.NOTIFICATIONS -> 3
                PermissionGuideStep.COMPLETE -> 3
            }
            GuardsentDialog(
                onDismissRequest = { dismissPermissionIntro() },
                title = { Text("Ativar proteção") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text("Etapa $stepIndex de 3", style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary)
                        LinearProgressIndicator(progress = { (stepIndex - 1) / 3f }, modifier = Modifier.fillMaxWidth())
                        Text(when (guideStep) {
                            PermissionGuideStep.USAGE -> "Dados de uso"
                            PermissionGuideStep.OVERLAY -> "Sobreposição"
                            PermissionGuideStep.NOTIFICATIONS -> "Avisos de monitoramento"
                            PermissionGuideStep.COMPLETE -> "Tudo pronto"
                        }, style = MaterialTheme.typography.titleLarge)
                        Text(when (guideStep) {
                            PermissionGuideStep.USAGE -> "Permite identificar quando um aplicativo protegido é aberto."
                            PermissionGuideStep.OVERLAY -> "Permite mostrar a proteção sobre o aplicativo aberto."
                            PermissionGuideStep.NOTIFICATIONS -> if (appNotificationsGranted)
                                "As notificações do aplicativo já estão autorizadas. Confira se o canal Monitoramento Guardsent está ativo. O bloqueio funciona sem esses avisos."
                            else "Ative notificações para receber avisos. O bloqueio funciona sem elas."
                            PermissionGuideStep.COMPLETE -> "As permissões estão configuradas."
                        }, style = MaterialTheme.typography.bodyMedium)
                        Text("Ao voltar dos ajustes do Android, confira a próxima etapa aqui.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (notificationSettingsError && guideStep == PermissionGuideStep.NOTIFICATIONS)
                            StateNotice("Não foi possível abrir os ajustes de notificações.", error = true)
                        if (permissionSettingsError) StateNotice("Não foi possível abrir a configuração. Tente novamente ou revise as permissões nos Ajustes do Android.", error = true)
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        val intent = when (guideStep) {
                            PermissionGuideStep.USAGE -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                            PermissionGuideStep.OVERLAY -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + context.packageName))
                            PermissionGuideStep.NOTIFICATIONS -> null
                            PermissionGuideStep.COMPLETE -> null
                        }
                        if (guideStep == PermissionGuideStep.NOTIFICATIONS) openNotificationSettings()
                        else if (intent != null) openPermissionSettings(intent)
                        val opened = if (guideStep == PermissionGuideStep.NOTIFICATIONS) !notificationSettingsError
                            else intent != null && !permissionSettingsError
                        if (opened) {
                            dismissPermissionIntro()
                            awaitingGuideStep = guideStep.name
                            awaitingGuideRevision = permissionRevision
                        }
                    }) { Text("Abrir configurações") }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { dismissPermissionIntro() }) { Text("Depois") }
                }
            )
        }
        Scaffold(
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 0.dp) {
                    listOf(
                        Triple("inicio", "Início", Icons.Outlined.Home),
                        Triple("aplicativos", "Bloquear", Icons.Outlined.Apps),
                        Triple("configuracoes", "Ajustes", Icons.Outlined.Settings)
                    ).forEach { (destination, label, icon) ->
                        NavigationBarItem(
                            selected = page == destination || (settingsSubpage && destination == "configuracoes") ||
                                (hiddenFromCatalog && destination == "aplicativos"),
                            onClick = {
                                if (destination == "configuracoes" && !settingsSubpage) {
                                    navigate(lastSettingsPage, fromSettingsTab = true)
                                } else if (!(destination == "configuracoes" && settingsSubpage)) {
                                    navigate(destination)
                                }
                            },
                            icon = { Icon(icon, contentDescription = null) },
                            label = { Text(label) },
                            alwaysShowLabel = true
                        )
                    }
                }
            },
            topBar = {
                TopAppBar(
                    title = {
                        Text("GUARDSENT", style = MaterialTheme.typography.titleLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                    },
                    navigationIcon = {
                        if (settingsSubpage || hiddenFromCatalog) {
                            IconButton(onClick = { navigate(if (page == "ocultar") hiddenReturnTo else settingsReturnTo) }) {
                                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Voltar")
                            }
                        }
                    },
                    actions = {
                        if (page == "aplicativos") {
                            androidx.compose.material3.TextButton(onClick = { navigate("ocultar") }) { Text("Ocultar") }
                        }
                    }
                )
            }
        ) { padding ->
            pageStateHolder.SaveableStateProvider(page) {
            when (page) {
                "atualizacoes" -> UpdateSettingsScreen(
                    state = updateState,
                    onCheck = updates::checkForUpdates,
                    onChannelChanged = updates::setChannel,
                    onAutomaticChecksChanged = updates::setAutomaticChecks,
                    onIntervalChanged = updates::setIntervalDays,
                    onDownload = updates::startDownload,
                    onCancelDownload = updates::cancelDownload,
                    onInstall = { updates.install(context as Activity) },
                    modifier = Modifier.fillMaxSize().padding(padding)
                )
                "bloqueios" -> Column(
                    Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                        .padding(horizontal = GuardsentDesign.pageHorizontal, vertical = GuardsentDesign.pageVertical),
                    verticalArrangement = Arrangement.spacedBy(GuardsentDesign.sectionGap)
                ) {
                    Text("Configurar bloqueios", modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineMedium)
                    Text("Defina quais aplicativos exigem autenticação e quando a proteção deve voltar a bloquear.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    GuardsentCard() {
                        SettingsEntry(Icons.Outlined.Apps, "Aplicativos protegidos",
                            if (selected.isEmpty()) "Nenhum selecionado" else "${selected.size} selecionado(s). Toque na engrenagem de cada aplicativo para ajustar o bloqueio.",
                            onClick = { navigate("aplicativos") })
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsEntry(Icons.Outlined.Shield, "Estado da proteção",
                            when {
                                !ready -> "Permissões essenciais pendentes"
                                degraded -> "Proteção indisponível. Revise as permissões e o monitoramento."
                                protectionActive -> "Ativa"
                                connected && selected.isEmpty() -> "Monitoramento ligado, mas nenhum aplicativo protegido"
                                else -> "Inativa. Inicie o monitoramento no Início."
                            }, onClick = { navigate("seguranca") })
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        Button(
                            onClick = {
                                when {
                                    !ready -> navigate("seguranca")
                                    connected -> context.stopService(Intent(context, UsageGuardService::class.java))
                                    selected.isEmpty() -> navigate("aplicativos")
                                    else -> startMonitoring()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(min = GuardsentDesign.actionHeight)
                        ) {
                            Text(when {
                                !ready -> "Configurar permissões"
                                connected -> "Parar monitoramento"
                                selected.isEmpty() -> "Escolher aplicativos"
                                else -> "Ativar monitoramento"
                            })
                        }
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsEntry(Icons.Outlined.Timer, "Sessões infantis",
                            "Perfis, aplicativos permitidos e limite de tempo",
                            onClick = { navigate("crianca") })
                    }
                    if (monitoringStartError && !connected) StateNotice("Não foi possível iniciar o monitoramento. Revise as permissões e tente novamente.", error = true)
                    Text("Visibilidade de aplicativos", modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium)
                    GuardsentCard() {
                        SettingsEntry(Icons.Outlined.VisibilityOff, "Ocultar na Guardsent Home",
                            "Ocultação visual apenas na Guardsent Home. Alterar a tela inicial nas configurações do Android pode revelar os ícones; o bloqueio exige monitoramento ativo.",
                            onClick = { navigate("ocultar") })
                    }
                    Text("Condições para proteger", modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium)
                    GuardsentCard() {
                        SettingsEntry(Icons.Outlined.Shield, "Acesso de uso e sobreposição",
                            if (ready) "Ambos concedidos" else "Revise as permissões essenciais",
                            onClick = { navigate("seguranca") })
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsEntry(Icons.Outlined.Info, "Avisos do monitoramento",
                            if (notificationGranted) "Disponíveis" else if (appNotificationsGranted) "Notificações autorizadas. Revise o canal Monitoramento Guardsent." else "Indisponíveis. Revise as notificações.",
                            onClick = { navigate("seguranca") })
                    }
                    Text("Proteção de conteúdo", modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium)
                    GuardsentCard() {
                        Column(Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Filtrar conteúdo adulto", style = MaterialTheme.typography.titleMedium)
                            Text("Ainda indisponível. Bloquear aplicativos não filtra sites ou conteúdo dentro deles. A filtragem de rede exigirá consentimento e configuração próprios.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Estado: não ativado", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                "configuracoes" -> Column(
                    Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                        .padding(horizontal = GuardsentDesign.pageHorizontal, vertical = GuardsentDesign.pageVertical),
                    verticalArrangement = Arrangement.spacedBy(GuardsentDesign.sectionGap)
                ) {
                    Text("Ajustes", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                    Text("Gerencie o bloqueio, o modo criança e as preferências do aplicativo.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    StateNotice(when {
                        !ready -> "Proteção aguardando permissões essenciais."
                        degraded -> "Monitoramento com falha. Verifique Segurança e permissões."
                        connected -> "Monitoramento em execução."
                        else -> "Monitoramento parado. Ative-o na tela Início."
                    }, error = !ready || degraded)
                    Text("Proteção e acesso", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    GuardsentCard() {
                        SettingsEntry(Icons.Outlined.Apps, "Configurar bloqueios",
                            "Aplicativos, reautenticação, sessões e conteúdo", onClick = { navigate("bloqueios") })
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsEntry(Icons.Outlined.Shield, "Segurança e permissões",
                            if (!ready) "Permissões essenciais pendentes" else if (!notificationGranted && appNotificationsGranted) "Revise o canal de monitoramento" else if (!notificationGranted) "Avisos indisponíveis" else "Permissões e avisos disponíveis",
                            onClick = { navigate("seguranca") })
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsEntry(Icons.Outlined.Timer, "Modo criança",
                            "Sessões temporárias e PIN parental", onClick = { navigate("crianca") })
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsEntry(Icons.Outlined.VisibilityOff, "Ocultar aplicativos",
                            "Tela inicial opcional da Guardsent", onClick = { navigate("ocultar") })
                    }
                    Text("Preferências", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    GuardsentCard() {
                        SettingsEntry(Icons.Outlined.Brush, "Aparência",
                            "${appearanceModeLabel(theme)} · ${activePalette.label}",
                            onClick = { navigate("aparencia") })
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsEntry(Icons.Outlined.Update, "Atualizações",
                            "Versão ${updateState.installedVersionName}",
                            onClick = { navigate("atualizacoes") })
                    }
                    Text("Sobre e suporte", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    GuardsentCard() {
                        SettingsEntry(Icons.Outlined.Info, "Perfil do desenvolvedor",
                            "Projeto independente e gratuito", external = true, onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://github.com/pethersonzada")))
                            })
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsEntry(Icons.AutoMirrored.Outlined.OpenInNew, "Código-fonte",
                            "Repositório no GitHub", external = true, onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://github.com/pethersonzada/guardsent-mobile")))
                            })
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsEntry(Icons.Outlined.BugReport, "Diagnóstico",
                            "Testar tela de bloqueio imersiva", onClick = {
                                context.startActivity(Intent(context, LockActivityDiagnostic::class.java))
                            })
                    }
                }
                "crianca" -> ChildSessionSetupScreen(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    runtime = ChildRuntime.get(context), ready = ready, monitoring = connected && !degraded,
                    onPermissions = { navigate("seguranca") },
                    onStartMonitoring = { startMonitoring() }
                )
                "ocultar" -> HiddenAppsScreen(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    saved = hidden,
                    pending = pendingHidden,
                    error = hiddenError,
                    onToggle = { pkg ->
                        pendingHidden = if (pkg in pendingHidden) pendingHidden - pkg else pendingHidden + pkg
                        hiddenError = false
                    },
                    onClear = { pendingHidden = emptySet(); hiddenError = false },
                    onDiscard = { pendingHidden = hidden; hiddenError = false },
                    onSave = { saveHidden() }
                )
                "aparencia" -> AppearanceScreen(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    theme = theme,
                    palette = palette,
                    dark = dark,
                    onThemeChange = {
                        theme = it
                        appearance.edit().putString("theme", it).apply()
                    },
                    onPaletteChange = {
                        palette = it
                        appearance.edit().putString("palette", it).apply()
                    }
                )
                "seguranca" -> Column(
                    Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                        .padding(horizontal = GuardsentDesign.pageHorizontal, vertical = GuardsentDesign.pageVertical),
                    verticalArrangement = Arrangement.spacedBy(GuardsentDesign.sectionGap)
                ) {
                    Text("Segurança e permissões", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                    Text("Permissões", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    val grantedCount = listOf(usageGranted, overlayGranted).count { it }
                    Text("$grantedCount de 2 permissões essenciais concedidas",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LinearProgressIndicator(progress = { grantedCount / 2f }, modifier = Modifier.fillMaxWidth())
                    if (degraded) StateNotice("A proteção está indisponível. Revise as permissões e o monitoramento.", error = true)
                    if (!ready) {
                        Text("Conceda acesso de uso e sobreposição para ativar o bloqueio.",
                            style = MaterialTheme.typography.bodySmall)
                    } else if (!notificationGranted) {
                        Text("O bloqueio está disponível. Autorize notificações para receber avisos.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    if (guideStep != PermissionGuideStep.COMPLETE) {
                        androidx.compose.material3.OutlinedButton(onClick = {
                            awaitingGuideStep = null
                            dismissedPermissions = false
                            navigate("inicio")
                        }, modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) {
                            Text("Retomar guia de permissões")
                        }
                    }
                    if (permissionSettingsError) {
                        StateNotice("Não foi possível abrir a configuração. Revise as permissões nos Ajustes do Android.", error = true)
                    }
                    PermissionActionRow(
                        title = "Dados de uso",
                        subtitle = "Detecta aplicativos abertos",
                        granted = usageGranted,
                        onClick = { openPermissionSettings(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                    )
                    PermissionActionRow(
                        title = "Sobreposição",
                        subtitle = "Mostra a tela de bloqueio",
                        granted = overlayGranted,
                        onClick = {
                            openPermissionSettings(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + context.packageName)))
                        }
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        PermissionActionRow(
                            title = "Avisos de monitoramento",
                            subtitle = "Avisos sobre o monitoramento. Confira também os canais de notificação.",
                            granted = notificationGranted,
                            grantedLabel = "Disponíveis",
                            pendingLabel = "Indisponíveis",
                            onClick = { openNotificationSettings() }
                        )
                        PermissionActionRow(
                            title = "Avisos do modo criança",
                            subtitle = "Avisos sobre o tempo da sessão. Confira o canal Tempo do modo criança.",
                            granted = childNotificationsAllowed,
                            grantedLabel = "Disponíveis",
                            pendingLabel = "Indisponíveis",
                            onClick = { openNotificationSettings() }
                        )
                        if (notificationSettingsError) {
                            StateNotice("Não foi possível abrir as notificações diretamente. Tente os detalhes do aplicativo.", error = true)
                            Button(onClick = {
                                try {
                                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        android.net.Uri.parse("package:" + context.packageName)))
                                    notificationSettingsError = false
                                } catch (_: Exception) {
                                    notificationSettingsError = true
                                }
                            }) { Text("Abrir detalhes do Guardsent") }
                        }
                    }
                    Text("Segurança do dispositivo", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    GuardsentCard() {
                        Column(Modifier.padding(GuardsentDesign.cardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Biometria e PIN do dispositivo", style = MaterialTheme.typography.titleMedium)
                            Text("Use sua biometria ou senha do Android para acessar a Guardsent.")
                        }
                    }
                    GuardsentCard() {
                        Column(Modifier.padding(GuardsentDesign.cardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Outlined.Shield, contentDescription = null)
                            Text("Desinstalação e limites de proteção", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                            Text("A Guardsent exige autenticação para acessar suas configurações, mas não pode exigir biometria ou PIN antes de ser desinstalada pelo Android.")
                            Text("Quem tem acesso às configurações do dispositivo pode remover a Guardsent ou revogar suas permissões. Nesses casos, o monitoramento deixa de funcionar.")
                            Text("Para supervisão familiar, configure os recursos oficiais de controle parental do Android. A Guardsent não interfere na tela de desinstalação do sistema.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                "aplicativos" -> Column(
                    Modifier.fillMaxSize().padding(padding).padding(horizontal = GuardsentDesign.pageHorizontal)
                ) {
                    LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = GuardsentDesign.pageVertical),
                        verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        item {
                    Text("Bloquear aplicativos", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Escolha os aplicativos que vão pedir biometria ou PIN ao abrir. Selecionados: ${pendingApps.size}.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    if (!ready) {
                        GuardsentCard() {
                            Column(Modifier.padding(GuardsentDesign.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Permissões necessárias",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    "Autorize o acesso de uso e a sobreposição para bloquear os aplicativos escolhidos.",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                androidx.compose.material3.TextButton(onClick = { navigate("seguranca") }) {
                                    Text("Configurar permissões")
                                }
                            }
                        }
                    } else if (pendingApps.isEmpty()) {
                        Text(
                            "Toque em um aplicativo abaixo para começar a protegê-lo.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    AppSearchField(value = appSearch, onValueChange = { appSearch = it })
                    Spacer(Modifier.height(8.dp))
                    if (catalogLoading || catalogFailed) {
                        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium,
                            color = if (catalogFailed) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainer) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(if (catalogLoading) "Carregando aplicativos…" else "Não foi possível carregar os aplicativos.",
                                    color = if (catalogFailed) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyMedium)
                                if (catalogLoading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                if (catalogFailed) androidx.compose.material3.TextButton(onClick = { catalogRetry++ }) { Text("Tentar novamente") }
                            }
                        }
                    }
                    if (!catalogLoading && !catalogFailed && filteredApps.isEmpty()) {
                        StateNotice(if (appSearch.isBlank()) "Nenhum aplicativo disponível para proteção."
                            else "Nenhum aplicativo encontrado. Tente outra busca.", modifier = Modifier.padding(vertical = 8.dp))
                    }
                        }
                        items(filteredApps, key = { it.packageName }) { app ->
                            androidx.compose.material3.Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.medium,
                                color = if (app.packageName in pendingApps) MaterialTheme.colorScheme.secondaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainer
                            ) {
                            androidx.compose.foundation.layout.Row(
                                modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.selectionHeight).padding(horizontal = GuardsentDesign.rowHorizontal),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f).heightIn(min = GuardsentDesign.selectionHeight).toggleable(
                                        value = app.packageName in pendingApps, role = Role.Checkbox,
                                        onValueChange = { checked -> pendingApps = if (checked) pendingApps + app.packageName else pendingApps - app.packageName }
                                    ).padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                val iconBitmap = remember(app.packageName) {
                                    try {
                                        val drawable = context.packageManager.getApplicationIcon(app.packageName)
                                        val bitmap = android.graphics.Bitmap.createBitmap(64, 64, android.graphics.Bitmap.Config.ARGB_8888)
                                        val canvas = android.graphics.Canvas(bitmap)
                                        drawable.setBounds(0, 0, 64, 64)
                                        drawable.draw(canvas)
                                        bitmap.asImageBitmap()
                                    } catch (_: Exception) { null }
                                }
                                if (iconBitmap != null) {
                                    Image(bitmap = iconBitmap, contentDescription = null, modifier = Modifier.size(40.dp))
                                    Spacer(Modifier.size(12.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(app.label, style = MaterialTheme.typography.bodyLarge)
                                    if (app.packageName in selected && app.packageName in pendingApps) {
                                        Text(relockRuleLabel(relockMinutes[app.packageName] ?: 0),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                Checkbox(checked = app.packageName in pendingApps, onCheckedChange = null)
                                }
                                if (app.packageName in selected && app.packageName in pendingApps && pendingApps == selected) {
                                    IconButton(onClick = { configuredApp = app }) {
                                        Icon(Icons.Outlined.Settings, contentDescription = "Configurar proteção de ${app.label}")
                                    }
                                }
                            }
                            }
                        }
                    }
                    if (selectionError) {
                        StateNotice("Não foi possível salvar. Tente novamente.", error = true)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        androidx.compose.material3.OutlinedButton(
                            onClick = { pendingApps = selected },
                            modifier = Modifier.weight(1f).heightIn(min = GuardsentDesign.actionHeight),
                            enabled = pendingApps != selected
                        ) { Text("Descartar") }
                        Button(
                            onClick = {
                                if (GuardState.replaceSelected(pendingApps)) {
                                    selectionError = false
                                } else {
                                    selectionError = true
                                }
                            },
                            modifier = Modifier.weight(1f).heightIn(min = GuardsentDesign.actionHeight),
                            enabled = pendingApps != selected && !catalogLoading && !catalogFailed
                        ) { Text("Salvar alterações") }
                    }
                }
                else -> {
                    val visibleApps = remember(apps, selected) { apps.filter { it.packageName in selected } }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(padding),
                        contentPadding = PaddingValues(horizontal = GuardsentDesign.pageHorizontal, vertical = GuardsentDesign.pageVertical)
                    ) {
                        item {
                            Text("Visão geral", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                            Spacer(Modifier.height(16.dp))
                            val statusColor = when {
                                !ready || degraded -> MaterialTheme.colorScheme.errorContainer
                                protectionActive -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surfaceContainer
                            }
                            val statusContentColor = when {
                                !ready || degraded -> MaterialTheme.colorScheme.onErrorContainer
                                protectionActive -> MaterialTheme.colorScheme.onPrimaryContainer
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                            Surface(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
                                color = statusColor, contentColor = statusContentColor) {
                                Column(Modifier.padding(GuardsentDesign.cardPadding), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Icon(if (protectionActive) Icons.Outlined.Shield else Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(28.dp), tint = statusContentColor)
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                when {
                                                    !ready -> "Permissões pendentes"
                                                    degraded -> "Proteção indisponível"
                                                    protectionActive -> "Proteção ativa"
                                                    connected -> "Monitoramento ativo"
                                                    else -> "Proteção desativada"
                                                },
                                                style = MaterialTheme.typography.titleLarge
                                            )
                                            Text(
                                                when {
                                                    !ready -> "Configure o acesso necessário."
                                                    degraded -> "Revise as permissões e o monitoramento."
                                                    selected.isEmpty() -> "Nenhum aplicativo selecionado."
                                                    protectionActive -> if (selected.size == 1) "1 aplicativo protegido" else "${selected.size} aplicativos protegidos"
                                                    else -> if (selected.size == 1) "1 aplicativo aguardando proteção" else "${selected.size} aplicativos aguardando proteção"
                                                },
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            when {
                                                !ready -> navigate("seguranca")
                                                connected -> context.stopService(Intent(context, UsageGuardService::class.java))
                                                selected.isEmpty() -> navigate("aplicativos")
                                                else -> startMonitoring()
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)
                                    ) {
                                        Text(when {
                                            !ready -> "Configurar permissões"
                                            connected -> "Parar monitoramento"
                                            selected.isEmpty() -> "Selecionar aplicativos"
                                            else -> "Iniciar monitoramento"
                                        })
                                    }
                                }
                            }
                            if (monitoringStartError && !connected) StateNotice("Não foi possível iniciar o monitoramento. Revise as permissões e tente novamente.", error = true, modifier = Modifier.padding(top = 8.dp))
                            Spacer(Modifier.height(20.dp))
                            Text("Central de recursos", modifier = Modifier.semantics { heading() },
                                style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            val shortcuts = listOf(
                                Triple("aplicativos", "Aplicativos", "${selected.size} selecionados"),
                                Triple("bloqueios", "Bloqueios", "Gerenciar regras"),
                                Triple("crianca", "Modo criança", homeProfileSummary),
                                Triple("ocultar", "Ocultar apps", "Guardsent Home"),
                                Triple("seguranca", "Permissões", if (ready) "Essenciais concedidas" else "Revisão necessária"),
                                Triple("atualizacoes", "Atualizações", if (newRelease != null) "Nova versão disponível" else "Verificar versões"),
                                Triple("aparencia", "Aparência", "Tema e cores")
                            )
                            GuardsentCard {
                                shortcuts.forEachIndexed { index, (destination, title, description) ->
                                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = GuardsentDesign.rowHorizontal))
                                    val icon = when (destination) {
                                        "aplicativos" -> Icons.Outlined.Apps
                                        "bloqueios", "seguranca" -> Icons.Outlined.Shield
                                        "crianca" -> Icons.Outlined.Timer
                                        "ocultar" -> Icons.Outlined.VisibilityOff
                                        "atualizacoes" -> Icons.Outlined.Update
                                        "aparencia" -> Icons.Outlined.Brush
                                        else -> Icons.Outlined.Settings
                                    }
                                    SettingsEntry(icon, title, description, onClick = { navigate(destination) })
                                }
                            }
                            Spacer(Modifier.height(20.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(selectedAppsTitle, modifier = Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                                androidx.compose.material3.TextButton(onClick = { navigate("aplicativos") }) {
                                    Text(if (selected.isEmpty()) "Adicionar" else "Editar")
                                }
                            }
                            if (catalogLoading) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                            } else if (catalogFailed) {
                                StateNotice("Não foi possível carregar os aplicativos selecionados.", error = true)
                                androidx.compose.material3.TextButton(onClick = { catalogRetry++ }) { Text("Tentar novamente") }
                            } else if (selected.isEmpty()) {
                                StateNotice("Selecione os aplicativos que precisam de proteção.")
                            }
                        }
                        items(visibleApps, key = { it.packageName }) { app ->
                            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                            Row(
                                modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.selectionHeight).padding(vertical = 10.dp, horizontal = GuardsentDesign.rowHorizontal),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(GuardsentDesign.rowGap)
                            ) {
                                val iconBitmap = remember(app.packageName) {
                                    try {
                                        val drawable = context.packageManager.getApplicationIcon(app.packageName)
                                        val bitmap = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888)
                                        drawable.setBounds(0, 0, 96, 96)
                                        drawable.draw(android.graphics.Canvas(bitmap))
                                        bitmap.asImageBitmap()
                                    } catch (_: Exception) { null }
                                }
                                if (iconBitmap != null) {
                                    Image(bitmap = iconBitmap, contentDescription = null, modifier = Modifier.size(40.dp))
                                } else {
                                    Icon(Icons.Outlined.Apps, contentDescription = null, modifier = Modifier.size(40.dp))
                                }
                                Text(app.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            }
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                        if (!catalogLoading && !catalogFailed && selected.size > visibleApps.size) {
                            item {
                                Text("Aplicativos selecionados fora do catálogo: ${selected.size - visibleApps.size}.",
                                    modifier = Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            }
        }
    }
}


private data class AppearancePalette(val id: String, val label: String, val accent: Color)

private val appearancePalettes = listOf(
    AppearancePalette("violeta", "Violeta", Color(0xFF6244B5)),
    AppearancePalette("azul", "Azul", Color(0xFF245DAB)),
    AppearancePalette("verde", "Verde", Color(0xFF216B50)),
    AppearancePalette("terracota", "Terracota", Color(0xFF99452D)),
    AppearancePalette("grafite", "Grafite", Color(0xFF505B68))
)

private fun appearancePalette(id: String?): AppearancePalette =
    appearancePalettes.firstOrNull { it.id == id } ?: appearancePalettes.first()

private fun appearanceDark(mode: String?, systemDark: Boolean): Boolean =
    when (mode) { "light" -> false; "dark" -> true; else -> systemDark }

private fun appearanceModeLabel(mode: String): String =
    when (mode) { "light" -> "Claro"; "dark" -> "Escuro"; else -> "Sistema" }

private fun guardsentColors(dark: Boolean, accent: Color): ColorScheme {
    val primary = if (dark) lerp(accent, Color.White, 0.65f) else accent
    val secondary = lerp(primary, if (dark) Color(0xFFD1D5DB) else Color(0xFF41464E), 0.55f)
    val container = if (dark) lerp(accent, Color.Black, 0.55f) else lerp(accent, Color.White, 0.85f)
    val onAccent = if (dark) Color(0xFF151515) else Color.White
    val onContainer = if (dark) Color(0xFFF4F4F5) else Color(0xFF17191C)
    return if (dark) darkColorScheme(
        primary = primary, onPrimary = onAccent, primaryContainer = container, onPrimaryContainer = onContainer,
        secondary = secondary, onSecondary = onAccent, secondaryContainer = container, onSecondaryContainer = onContainer,
        tertiary = secondary, onTertiary = onAccent, tertiaryContainer = container, onTertiaryContainer = onContainer,
        background = Color(0xFF121316), onBackground = Color(0xFFF0F1F3),
        surface = Color(0xFF1B1D21), onSurface = Color(0xFFF0F1F3),
        surfaceVariant = Color(0xFF292D33), onSurfaceVariant = Color(0xFFC4C8CF),
        surfaceDim = Color(0xFF121316), surfaceBright = Color(0xFF34373D),
        surfaceContainerLowest = Color(0xFF101114), surfaceContainerLow = Color(0xFF191B1F),
        surfaceContainer = Color(0xFF202227), surfaceContainerHigh = Color(0xFF292C31),
        surfaceContainerHighest = Color(0xFF32353B),
        outline = Color(0xFF9299A3), outlineVariant = Color(0xFF41464E),
        inversePrimary = accent, inverseSurface = Color(0xFFE5E7EB), inverseOnSurface = Color(0xFF24272C),
        surfaceTint = primary
    ) else lightColorScheme(
        primary = primary, onPrimary = onAccent, primaryContainer = container, onPrimaryContainer = onContainer,
        secondary = secondary, onSecondary = onAccent, secondaryContainer = container, onSecondaryContainer = onContainer,
        tertiary = secondary, onTertiary = onAccent, tertiaryContainer = container, onTertiaryContainer = onContainer,
        background = Color(0xFFF7F8FA), onBackground = Color(0xFF17191C),
        surface = Color.White, onSurface = Color(0xFF17191C),
        surfaceVariant = Color(0xFFE7E9ED), onSurfaceVariant = Color(0xFF4C535D),
        surfaceDim = Color(0xFFE0E3E8), surfaceBright = Color.White,
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF9FAFB),
        surfaceContainer = Color(0xFFF1F3F6), surfaceContainerHigh = Color(0xFFE9ECF0),
        surfaceContainerHighest = Color(0xFFE1E5EA),
        outline = Color(0xFF717882), outlineVariant = Color(0xFFD0D4DB),
        inversePrimary = lerp(accent, Color.White, 0.65f), inverseSurface = Color(0xFF282B31), inverseOnSurface = Color(0xFFF1F3F6),
        surfaceTint = primary
    )
}

@Composable
internal fun GuardsentSavedAppearance(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    val dark = appearanceDark(prefs.getString("theme", "system"), isSystemInDarkTheme())
    val palette = appearancePalette(prefs.getString("palette", "violeta"))
    ApplySystemBarContrast(dark)
    MaterialTheme(colorScheme = guardsentColors(dark, palette.accent), content = content)
}

@Composable
private fun ApplySystemBarContrast(dark: Boolean) {
    val activity = LocalActivity.current
    SideEffect {
        activity?.let {
            WindowCompat.getInsetsController(it.window, it.window.decorView).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
}

@Composable
private fun SettingsEntry(
    icon: ImageVector, title: String, subtitle: String, external: Boolean = false, onClick: () -> Unit
) {
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth(), color = Color.Transparent) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GuardsentDesign.sectionGap)
        ) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium,
                modifier = Modifier.size(44.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp))
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(if (external) Icons.AutoMirrored.Outlined.OpenInNew else Icons.Outlined.ChevronRight, contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun AppearanceScreen(
    modifier: Modifier,
    theme: String,
    palette: String,
    dark: Boolean,
    onThemeChange: (String) -> Unit,
    onPaletteChange: (String) -> Unit
) {
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = GuardsentDesign.pageHorizontal, vertical = GuardsentDesign.pageVertical),
        verticalArrangement = Arrangement.spacedBy(GuardsentDesign.sectionGap)
    ) {
        Text("Aparência", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
        Text("As alterações são aplicadas imediatamente.", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(
            modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        ) {
            Row(Modifier.padding(GuardsentDesign.cardPadding), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(GuardsentDesign.rowGap)) {
                Icon(Icons.Outlined.Brush, contentDescription = null, modifier = Modifier.size(28.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Prévia da aparência", style = MaterialTheme.typography.titleMedium)
                    Text("${appearanceModeLabel(theme)} · ${appearancePalette(palette).label}",
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Text("Modo", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        GuardsentCard() {
            Column(Modifier.fillMaxWidth().selectableGroup()) {
                listOf("system" to Icons.Outlined.BrightnessAuto, "light" to Icons.Outlined.LightMode, "dark" to Icons.Outlined.DarkMode).forEachIndexed { index, (value, icon) ->
                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 60.dp)
                            .background(if (theme == value) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                            .selectable(selected = theme == value, onClick = { onThemeChange(value) }, role = Role.RadioButton)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(GuardsentDesign.rowGap)
                    ) {
                        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(appearanceModeLabel(value), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        RadioButton(selected = theme == value, onClick = null)
                    }
                }
            }
        }
        Text("Paleta de cores", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text("Escolha a cor usada nos destaques e controles.", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        GuardsentCard() {
            Column(Modifier.fillMaxWidth().selectableGroup()) {
                appearancePalettes.forEachIndexed { index, option ->
                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    val preview = remember(dark, option) { guardsentColors(dark, option.accent) }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 68.dp)
                            .background(if (palette == option.id) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                            .selectable(selected = palette == option.id, onClick = { onPaletteChange(option.id) }, role = Role.RadioButton)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Surface(color = preview.primary, shape = MaterialTheme.shapes.small, modifier = Modifier.size(24.dp)) {}
                            Surface(color = preview.primaryContainer, shape = MaterialTheme.shapes.small, modifier = Modifier.size(24.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, preview.outlineVariant)) {}
                        }
                        Text(option.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        RadioButton(selected = palette == option.id, onClick = null)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionActionRow(
    title: String,
    subtitle: String,
    granted: Boolean,
    grantedLabel: String = "Concedida",
    pendingLabel: String = "Pendente",
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer
    ) {
    Column(Modifier.padding(horizontal = GuardsentDesign.rowHorizontal, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(
                if (granted) grantedLabel else pendingLabel,
                style = MaterialTheme.typography.labelMedium,
                color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        androidx.compose.material3.TextButton(onClick = onClick, modifier = Modifier.semantics {
            contentDescription = "Abrir configurações: $title"
        }) {
            Text("Abrir configurações")
        }
    }
    }
}

@Composable
private fun UpdateSettingsScreen(
    state: UpdateScreenState,
    onCheck: () -> Unit,
    onChannelChanged: (UpdateChannel) -> Unit,
    onAutomaticChecksChanged: (Boolean) -> Unit,
    onIntervalChanged: (Int) -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val updateAvailable = state.available?.versionCode?.let { it > state.installedVersionCode } == true
    var preferencesExpanded by rememberSaveable { mutableStateOf(false) }
    val busy = state.checking || state.downloading || state.preparingInstall
    Column(modifier) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = GuardsentDesign.pageHorizontal, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(GuardsentDesign.sectionGap)) {
            Text("Atualizações", style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.semantics { heading() })
            Surface(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(Modifier.padding(GuardsentDesign.cardPadding), horizontalArrangement = Arrangement.spacedBy(GuardsentDesign.rowGap),
                    verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = androidx.compose.foundation.shape.CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(48.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(if (updateAvailable) Icons.Outlined.Update else Icons.Outlined.Shield,
                                contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(24.dp))
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(when {
                            state.checking -> "Verificando atualizações"
                            state.downloading -> "Baixando atualização"
                            state.preparingInstall -> "Preparando instalação"
                            state.error != null -> "Não foi possível concluir a atualização"
                            updateAvailable -> "Atualização disponível"
                            state.lastCheckedAt > 0L -> "Seu Guardsent está atualizado"
                            else -> "Verifique se há atualizações"
                        }, style = MaterialTheme.typography.titleLarge)
                        Text("Versão instalada: ${state.installedVersionName}",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (state.checking || state.preparingInstall) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
            if (state.error != null) {
                StateNotice("Falha: ${state.error}", error = true)
            }
            if (state.downloading) {
                if (state.totalBytes > 0L) {
                    LinearProgressIndicator(progress = { (state.downloadedBytes.toFloat() / state.totalBytes.toFloat()).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                    Text("${formatBytes(state.downloadedBytes)} / ${formatBytes(state.totalBytes)}")
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text("${formatBytes(state.downloadedBytes)} baixados")
                }
                androidx.compose.material3.TextButton(onClick = onCancelDownload) { Text("Cancelar download") }
            }
            androidx.compose.material3.TextButton(
                onClick = { preferencesExpanded = !preferencesExpanded },
                modifier = Modifier.fillMaxWidth().semantics {
                    stateDescription = if (preferencesExpanded) "Expandido" else "Recolhido"
                }
            ) {
                Text("Preferências de atualização", modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Start)
                Icon(Icons.Outlined.ChevronRight, modifier = Modifier.rotate(if (preferencesExpanded) 90f else 0f),
                    contentDescription = null)
            }
            if (preferencesExpanded) {
        var confirmExperimental by remember { mutableStateOf(false) }
        val canSwitch = !state.checking && !state.downloading && !state.preparingInstall
        Text("Canal de atualizações", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            UpdateChannel.entries.forEach { channel ->
                androidx.compose.material3.FilterChip(
                    selected = state.channel == channel,
                    enabled = canSwitch,
                    onClick = {
                        if (channel != state.channel) {
                            if (channel == UpdateChannel.EXPERIMENTAL) confirmExperimental = true
                            else onChannelChanged(channel)
                        }
                    },
                    label = { Text(channel.label) }
                )
            }
        }
        Text(
            if (state.channel == UpdateChannel.EXPERIMENTAL)
                "Recebe versões de teste e estáveis. Ao voltar ao canal estável, aguarde uma versão mais recente."
            else "Recebe apenas versões estáveis do GitHub.",
            style = MaterialTheme.typography.bodySmall
        )
        if (confirmExperimental) GuardsentDialog(
            onDismissRequest = { confirmExperimental = false },
            title = { Text("Ativar canal experimental?") },
            text = { Text("Versões de teste podem conter falhas. Voltar ao canal estável não reinstala versões anteriores.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    confirmExperimental = false
                    onChannelChanged(UpdateChannel.EXPERIMENTAL)
                }, enabled = canSwitch) { Text("Ativar") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirmExperimental = false }) { Text("Cancelar") }
            }
        )
        Text(
            when {
                state.preparingInstall -> "Validando APK para instalação…"
                state.checking -> "Verificando atualizações…"
                state.downloading -> "Baixando atualização…"
                state.error != null -> "Atualização precisa de atenção"
                state.downloadedFile != null -> "Atualização validada, pronta para instalar"
                updateAvailable && state.available != null -> "Versão ${state.available.versionName} disponível"
                state.lastCheckedAt <= 0L -> "Nenhuma verificação realizada"
                else -> "Nenhuma atualização disponível"
            },
            style = MaterialTheme.typography.bodyLarge
        )
        state.lastCheckedAt.takeIf { it > 0L }?.let {
            Text(
                "Última verificação: ${DateFormat.getDateFormat(context).format(Date(it))} ${DateFormat.getTimeFormat(context).format(Date(it))}",
                style = MaterialTheme.typography.bodySmall
            )
        }
        HorizontalDivider()
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("Verificar atualizações automaticamente", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            androidx.compose.material3.Switch(
                checked = state.automaticChecks,
                onCheckedChange = onAutomaticChecksChanged
            )
        }
        if (state.automaticChecks) androidx.compose.foundation.layout.Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(onClick = { onIntervalChanged(1) }, enabled = state.intervalDays != 1) {
                Text("Diária")
            }
            Button(onClick = { onIntervalChanged(7) }, enabled = state.intervalDays != 7) {
                Text("Semanal")
            }
        }
            }
        state.available?.takeIf { updateAvailable }?.let { release ->
            HorizontalDivider()
            Text("Versão disponível: ${release.versionName} · ${UpdateChannel.fromTag(release.tagName)?.label ?: state.channel.label}")
            Text("Novidades", style = MaterialTheme.typography.titleMedium)
            Text(release.changelog.ifBlank { "Sem changelog publicado." })

        }
        }

        Surface(color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(horizontal = GuardsentDesign.pageHorizontal, vertical = 12.dp)) {
            Button(onClick = {
                when {
                    state.checking || state.downloading || state.preparingInstall -> Unit
                    state.error != null && (state.errorStage == "check" || !updateAvailable) -> onCheck()
                    updateAvailable && state.downloadedFile != null -> onInstall()
                    updateAvailable -> onDownload()
                    else -> onCheck()
                }
            }, enabled = !busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) {
                Text(when {
                    state.checking -> "Verificando…"
                    state.preparingInstall -> "Validando…"
                    state.downloading -> "Baixando…"
                    state.error != null && (state.errorStage == "check" || !updateAvailable) -> "Tentar novamente"
                    updateAvailable && state.downloadedFile != null -> "Instalar atualização"
                    updateAvailable -> "Baixar e instalar"
                    else -> "Verificar atualizações"
                })
            }
            }
        }

    }
}

private fun formatBytes(bytes: Long): String =
    if (bytes < 1024 * 1024) "${bytes / 1024} KB" else "%.1f MB".format(bytes / (1024f * 1024f))
