package com.guardsent.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateFormat
import androidx.fragment.app.FragmentActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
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
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.BrightnessAuto
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Update
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.guardsent.app.updates.UpdateController
import com.guardsent.app.updates.UpdateScreenState
import java.util.Date

class MainActivity : FragmentActivity() {
    private val authenticated = mutableStateOf(false)
    private var authenticationPromptActive = false
    private val authenticationAvailable = mutableStateOf(false)
    private val active = mutableStateOf(false)
    private lateinit var updateController: UpdateController

    override fun onResume() {
        super.onResume()
        authenticationAvailable.value = BiometricManager.from(this).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS
        active.value = UsageGuardService.hasUsageAccess(this) && android.provider.Settings.canDrawOverlays(this)
        if (::updateController.isInitialized) updateController.onResume()
        window.decorView.post { requestAuthentication() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        active.value = UsageGuardService.hasUsageAccess(this) && Settings.canDrawOverlays(this)
        GuardState.initialize(this)
        updateController = UpdateController(this)
        val allowed = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        authenticationAvailable.value = BiometricManager.from(this).canAuthenticate(allowed) == BiometricManager.BIOMETRIC_SUCCESS
        setContent {
            val stateHolder = rememberSaveableStateHolder()
            if (authenticated.value) {
                stateHolder.SaveableStateProvider("guardsent") {
                    GuardsentApp(active.value, updateController)
                }
            } else {
                MaterialTheme {
                    // Keep essential information in the upper part of the screen.
                    // Android owns the biometric prompt and may cover the center or
                    // lower portion, particularly on phones with under-display sensors.
                    Box(
                        modifier = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 24.dp),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Column(
                            modifier = Modifier.widthIn(max = 420.dp).padding(top = 44.dp),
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
                            if (authenticationAvailable.value) {
                                Button(
                                    onClick = { requestAuthentication() },
                                    modifier = Modifier.fillMaxWidth().height(52.dp)
                                ) { Text("Desbloquear Guardsent") }
                            } else {
                                Text(
                                    "Configure uma senha, PIN ou biometria nas configurações do Android.",
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.height(12.dp))
                                Button(onClick = { startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }) {
                                    Text("Configurar segurança")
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
        if (authenticated.value || authenticationPromptActive || !authenticationAvailable.value || isFinishing || isDestroyed) return
        authenticationPromptActive = true
        val allowed = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    authenticationPromptActive = false
                    authenticated.value = true
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    authenticationPromptActive = false
                }
            })
        try {
            prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
                .setTitle("Desbloquear Guardsent")
                .setSubtitle("Use a biometria ou a senha do seu dispositivo")
                .setAllowedAuthenticators(allowed)
                .build())
        } catch (_: IllegalArgumentException) { authenticationPromptActive = false }
        catch (_: IllegalStateException) { authenticationPromptActive = false }
    }

    override fun onDestroy() {
        updateController.close()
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GuardsentApp(enabled: Boolean, updates: UpdateController) {
    val context = LocalContext.current
    val updateState by updates.state.collectAsState()
    val selected by GuardState.selected.collectAsState()
    val connected by GuardState.connected.collectAsState()
    val apps = remember { queryLaunchableApps(context) }
    var page by rememberSaveable { mutableStateOf("inicio") }
    var appSearch by rememberSaveable { mutableStateOf("") }
    var pendingApps by rememberSaveable(stateSaver = listSaver<Set<String>, String>(
        save = { it.toList() }, restore = { it.toSet() }
    )) { mutableStateOf(selected) }
    var selectionError by rememberSaveable { mutableStateOf(false) }
    var showAllProtected by rememberSaveable { mutableStateOf(false) }
    var pendingDestination by rememberSaveable { mutableStateOf<String?>(null) }
    fun navigate(destination: String) {
        if (page == "aplicativos" && destination != page && pendingApps != selected) {
            pendingDestination = destination
        } else {
            if (destination == "aplicativos" && page != destination) {
                pendingApps = selected
                selectionError = false
            }
            page = destination
        }
    }
    BackHandler(enabled = page == "aplicativos") {
        navigate("inicio")
    }
    val usageGranted = UsageGuardService.hasUsageAccess(context)
    val overlayGranted = Settings.canDrawOverlays(context)
    val ready = usageGranted && overlayGranted
    val protectionActive = ready && connected && selected.isNotEmpty()
    val selectedAppsTitle = if (protectionActive) "Aplicativos protegidos" else "Aplicativos selecionados"
    var theme by remember { mutableStateOf(context.getSharedPreferences("appearance", Context.MODE_PRIVATE).getString("theme", "system") ?: "system") }
    val dark = if (theme == "system") isSystemInDarkTheme() else theme == "dark"
    val palettes = listOf(
        Triple("violeta", "Violeta", 0xFF6244B5L),
        Triple("azul", "Azul", 0xFF245DABL),
        Triple("verde", "Verde", 0xFF216B50L),
        Triple("terracota", "Terracota", 0xFF99452DL),
        Triple("grafite", "Grafite", 0xFF505B68L)
    )
    var palette by remember { mutableStateOf(context.getSharedPreferences("appearance", Context.MODE_PRIVATE).getString("palette", "violeta") ?: "violeta") }
    val accent = Color(palettes.firstOrNull { it.first == palette }?.third ?: palettes.first().third)
    val softAccent = androidx.compose.ui.graphics.lerp(accent, Color.White, 0.65f)
    val colors = if (dark) darkColorScheme(
        primary = softAccent, onPrimary = Color(0xFF151515),
        background = Color(0xFF121316), surface = Color(0xFF1C1D21),
        primaryContainer = androidx.compose.ui.graphics.lerp(accent, Color.Black, 0.55f),
        onPrimaryContainer = Color.White
    ) else lightColorScheme(
        primary = accent, onPrimary = Color.White,
        background = Color(0xFFF7F8FA), surface = Color.White,
        primaryContainer = androidx.compose.ui.graphics.lerp(accent, Color.White, 0.85f),
        onPrimaryContainer = Color(0xFF17191C)
    )
    var dismissedUpdate by remember { mutableStateOf<Int?>(null) }
    var dismissedPermissions by remember { mutableStateOf(false) }
    val newRelease = updateState.available?.takeIf { it.versionCode > updateState.installedVersionCode && it.versionCode != dismissedUpdate }
    MaterialTheme(colorScheme = colors) {
        if (showAllProtected) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showAllProtected = false },
                title = { Text(selectedAppsTitle) },
                text = {
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        items(apps.filter { it.packageName in selected }, key = { it.packageName }) { app ->
                            Text(app.label, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp))
                            HorizontalDivider()
                        }
                    }
                },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        showAllProtected = false
                        navigate("aplicativos")
                    }) { Text("Editar seleção") }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { showAllProtected = false }) { Text("Fechar") }
                }
            )
        }
        if (pendingDestination != null) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { pendingDestination = null },
                title = { Text("Alterações não salvas") },
                text = { Text("Você alterou a lista de aplicativos protegidos. Deseja salvar antes de sair?") },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        if (GuardState.replaceSelected(pendingApps)) {
                            selectionError = false
                            page = pendingDestination ?: page
                            pendingDestination = null
                        } else {
                            selectionError = true
                            pendingDestination = null
                        }
                    }) { Text("Salvar e sair") }
                },
                dismissButton = {
                    Row {
                        androidx.compose.material3.TextButton(onClick = {
                            page = pendingDestination ?: page
                            pendingDestination = null
                        }) { Text("Descartar") }
                        androidx.compose.material3.TextButton(onClick = { pendingDestination = null }) {
                            Text("Continuar editando")
                        }
                    }
                }
            )
        }
        if (newRelease != null) {
            androidx.compose.material3.AlertDialog(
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
        if (!enabled && !dismissedPermissions && newRelease == null) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { dismissedPermissions = true },
                title = { Text("Ativar proteção") },
                text = { Text("A Guardsent precisa de duas permissões do Android para identificar e bloquear os aplicativos escolhidos.") },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        dismissedPermissions = true
                        context.startActivity(
                            if (!usageGranted) Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                            else Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + context.packageName))
                        )
                    }) { Text("Configurar") }
                },
                dismissButton = {
                    androidx.compose.material3.TextButton(onClick = { dismissedPermissions = true }) { Text("Depois") }
                }
            )
        }
        Scaffold(
            bottomBar = {
                NavigationBar(tonalElevation = 4.dp) {
                    listOf(
                        Triple("inicio", "Início", Icons.Outlined.Home),
                        Triple("aplicativos", "Bloquear", Icons.Outlined.Apps),
                        Triple("configuracoes", "Ajustes", Icons.Outlined.Settings)
                    ).forEach { (destination, label, icon) ->
                        NavigationBarItem(
                            selected = page == destination || ((page == "atualizacoes" || page == "seguranca") && destination == "configuracoes"),
                            onClick = { navigate(destination) },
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
                        Column {
                            Text("GUARDSENT", style = MaterialTheme.typography.titleLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            Text("Proteção de aplicativos", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    actions = {
                        if (page == "seguranca" || page == "atualizacoes") {
                            androidx.compose.material3.TextButton(onClick = { page = "configuracoes" }) {
                                Text("Voltar aos ajustes")
                            }
                        } else if (page != "inicio") {
                            androidx.compose.material3.TextButton(onClick = { navigate("inicio") }) {
                                Text("Início")
                            }
                        }
                    }
                )
            }
        ) { padding ->
            when (page) {
                "atualizacoes" -> UpdateSettingsScreen(
                    state = updateState,
                    onBack = { page = "configuracoes" },
                    onCheck = updates::checkForUpdates,
                    onAutomaticChecksChanged = updates::setAutomaticChecks,
                    onIntervalChanged = updates::setIntervalDays,
                    onDownload = updates::startDownload,
                    onCancelDownload = updates::cancelDownload,
                    onInstall = { updates.install(context as Activity) },
                    modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)
                )
                "configuracoes" -> Column(
                    Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Ajustes", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                    androidx.compose.material3.OutlinedCard(
                        onClick = { page = "seguranca" },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(14.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Outlined.Shield, contentDescription = null)
                            Column(Modifier.weight(1f)) {
                                Text("Segurança e permissões", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    if (ready) "Permissões de proteção concedidas"
                                    else "Configuração necessária para bloquear aplicativos",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }

                    androidx.compose.material3.OutlinedCard(
                        onClick = { navigate("aparencia") },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            Icon(Icons.Outlined.Brush, contentDescription = null)
                            Column(Modifier.weight(1f)) {
                                Text("Aparência", style = MaterialTheme.typography.titleMedium)
                                Text("Modo e paleta de cores", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    HorizontalDivider()
                    androidx.compose.material3.Surface(
                        onClick = { navigate("atualizacoes") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ) {
                        Row(
                            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Outlined.Update, contentDescription = null)
                            Column(Modifier.weight(1f)) {
                                Text("Atualizações", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Versão ${updateState.installedVersionName}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Icon(Icons.Outlined.OpenInNew, contentDescription = null)
                        }
                    }
                    androidx.compose.material3.OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Icon(Icons.Outlined.Info, contentDescription = null)
                                Text("Sobre o Guardsent", style = MaterialTheme.typography.titleMedium)
                            }
                            Text("Projeto independente, gratuito e sem fins lucrativos.", style = MaterialTheme.typography.bodySmall)
                            androidx.compose.material3.OutlinedButton(onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://github.com/pethersonzada")))
                            }) {
                                Icon(Icons.Outlined.OpenInNew, contentDescription = null)
                                Spacer(Modifier.size(8.dp))
                                Text("Perfil do desenvolvedor")
                            }
                            androidx.compose.material3.OutlinedButton(onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://github.com/pethersonzada/guardsent-mobile")))
                            }) { Text("Código-fonte do projeto") }
                        }
                    }
                    androidx.compose.material3.OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Icon(Icons.Outlined.BugReport, contentDescription = null)
                                Text("Diagnóstico", style = MaterialTheme.typography.titleMedium)
                            }
                            Text("Prévia da tela preta imersiva. Verifique se as barras do sistema desaparecem. O bloqueio real usa sobreposição.", style = MaterialTheme.typography.bodySmall)
                            androidx.compose.material3.OutlinedButton(onClick = {
                                context.startActivity(Intent(context, LockActivityDiagnostic::class.java))
                            }) { Text("Testar tela imersiva") }
                        }
                    }
                }
                "aparencia" -> Column(
                    Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BackHandler { navigate("configuracoes") }
                    androidx.compose.material3.TextButton(onClick = { navigate("configuracoes") }) { Text("Voltar aos ajustes") }
                    Text("Aparência", style = MaterialTheme.typography.headlineMedium)
                    Text("Modo", style = MaterialTheme.typography.titleMedium)
                    listOf("system" to "Sistema", "light" to "Claro", "dark" to "Escuro").forEach { (value, label) ->
                        androidx.compose.material3.OutlinedCard(onClick = {
                            theme = value
                            context.getSharedPreferences("appearance", Context.MODE_PRIVATE).edit().putString("theme", value).apply()
                        }, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                androidx.compose.material3.RadioButton(selected = theme == value, onClick = null)
                                Spacer(Modifier.size(12.dp))
                                Text(label, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                    Text("Paleta de cores", style = MaterialTheme.typography.titleMedium)
                    palettes.forEach { (value, label, color) ->
                        androidx.compose.material3.OutlinedCard(onClick = {
                            palette = value
                            context.getSharedPreferences("appearance", Context.MODE_PRIVATE).edit().putString("palette", value).apply()
                        }, modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                androidx.compose.material3.RadioButton(selected = palette == value, onClick = null)
                                androidx.compose.material3.Surface(color = Color(color), shape = MaterialTheme.shapes.small, modifier = Modifier.size(32.dp)) {}
                                Text(label, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
                "seguranca" -> Column(
                    Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Segurança e permissões", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                    androidx.compose.material3.OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Biometria e PIN do dispositivo", style = MaterialTheme.typography.titleLarge)
                            Text("Use sua biometria ou senha do Android para acessar a Guardsent.")
                        }
                    }
                    androidx.compose.material3.OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Outlined.Shield, contentDescription = null)
                            Text("Desinstalação e limites de proteção", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                            Text("A Guardsent exige autenticação para acessar suas configurações, mas não pode exigir biometria ou PIN antes de ser desinstalada pelo Android.")
                            Text("Quem tem acesso às configurações do dispositivo pode remover a Guardsent ou revogar suas permissões. Nesses casos, o monitoramento deixa de funcionar.")
                            Text("Para supervisão familiar, configure os recursos oficiais de controle parental do Android. A Guardsent não interfere na tela de desinstalação do sistema.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text("Permissões", style = MaterialTheme.typography.titleLarge)
                    PermissionActionRow(
                        title = "Dados de uso",
                        subtitle = "Detecta aplicativos abertos",
                        granted = usageGranted,
                        onClick = { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                    )
                    PermissionActionRow(
                        title = "Sobreposição",
                        subtitle = "Mostra a tela de bloqueio",
                        granted = overlayGranted,
                        onClick = {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + context.packageName)))
                        }
                    )
                }
                "aplicativos" -> Column(
                    Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)
                ) {
                    Spacer(Modifier.height(12.dp))
                    Text("Bloquear aplicativos", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Escolha os aplicativos que vão pedir biometria ou PIN ao abrir. Selecionados: ${pendingApps.size}.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    if (!ready) {
                        androidx.compose.material3.OutlinedCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    OutlinedTextField(
                        value = appSearch,
                        onValueChange = { appSearch = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Pesquisar aplicativos") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        singleLine = true
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(Modifier.weight(1f)) {
                        items(apps.filter { appSearch.isBlank() || it.label.contains(appSearch, ignoreCase = true) || it.packageName.contains(appSearch, ignoreCase = true) }, key = { it.packageName }) { app ->
                            androidx.compose.material3.Surface(
                                onClick = { pendingApps = if (app.packageName in pendingApps) pendingApps - app.packageName else pendingApps + app.packageName },
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small
                            ) {
                            androidx.compose.foundation.layout.Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp, horizontal = 8.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                            ) {
                                val iconBitmap = remember(app.packageName) {
                                    try {
                                        val drawable = context.packageManager.getApplicationIcon(app.packageName)
                                        val bitmap = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888)
                                        val canvas = android.graphics.Canvas(bitmap)
                                        drawable.setBounds(0, 0, 96, 96)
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
                                    Text(
                                        app.packageName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Checkbox(
                                    checked = app.packageName in pendingApps,
                                    onCheckedChange = null
                                )
                            }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                    if (selectionError) {
                        Text("Não foi possível salvar. Tente novamente.", color = MaterialTheme.colorScheme.error)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        androidx.compose.material3.OutlinedButton(
                            onClick = { pendingApps = selected },
                            modifier = Modifier.weight(1f),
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
                            modifier = Modifier.weight(1f),
                            enabled = pendingApps != selected
                        ) { Text("Salvar alterações") }
                    }
                }
                else -> Column(
                    Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Visão geral", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                    androidx.compose.material3.Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = androidx.compose.material3.CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                when {
                                    !ready -> "Permissões pendentes"
                                    connected -> "Monitoramento ativo"
                                    else -> "Monitoramento desativado"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            if (!ready || selected.isEmpty() || !connected) {
                                Text(
                                    when {
                                        !ready -> "Conceda as permissões necessárias para bloquear aplicativos."
                                        selected.isEmpty() -> "Selecione os aplicativos que deseja bloquear."
                                        else -> "Ative o monitoramento para proteger os aplicativos selecionados."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            Button(
                                onClick = {
                                    when {
                                        !ready -> navigate("seguranca")
                                        connected -> context.stopService(Intent(context, UsageGuardService::class.java))
                                        selected.isEmpty() -> navigate("aplicativos")
                                        else -> androidx.core.content.ContextCompat.startForegroundService(
                                            context, Intent(context, UsageGuardService::class.java)
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    when {
                                        !ready -> "Configurar permissões"
                                        connected -> "Parar monitoramento"
                                        selected.isEmpty() -> "Selecionar aplicativos"
                                        else -> "Iniciar monitoramento"
                                    }
                                )
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(selectedAppsTitle, modifier = Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                        androidx.compose.material3.TextButton(onClick = {
                            if (selected.isEmpty()) navigate("aplicativos")
                            else showAllProtected = true
                        }) { Text(if (selected.isEmpty()) "Adicionar" else "Ver mais") }
                    }
                    if (selected.isEmpty()) {
                        Text(
                            "Nenhum aplicativo selecionado. Adicione os que precisam de proteção.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            apps.filter { it.packageName in selected }.take(8).forEach { app ->
                                androidx.compose.material3.Surface(
                                    onClick = { showAllProtected = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = MaterialTheme.shapes.medium,
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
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
                                        Column(Modifier.weight(1f)) {
                                            Text(app.label, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
                                            Text(if (protectionActive) "Protegido" else "Selecionado", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                        if (selected.size > 8) {
                            Text("Mostrando 8 de ${selected.size} aplicativos. Toque em Ver mais para visualizar todos.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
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
    onClick: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        androidx.compose.foundation.layout.Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(
                if (granted) "Concedido" else "Pendente",
                style = MaterialTheme.typography.labelMedium,
                color = if (granted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        androidx.compose.material3.TextButton(onClick = onClick) {
            Text("Abrir configurações")
        }
    }
}

@Composable
private fun UpdateSettingsScreen(
    state: UpdateScreenState,
    onBack: () -> Unit,
    onCheck: () -> Unit,
    onAutomaticChecksChanged: (Boolean) -> Unit,
    onIntervalChanged: (Int) -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onInstall: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Atualizações", style = MaterialTheme.typography.headlineMedium)
        Text("Versão instalada: ${state.installedVersionName} (${state.installedVersionCode})")
        Text(
            "Canal: GitHub Releases (estável). A instalação exige confirmação no Android.",
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            when {
                state.preparingInstall -> "Validando APK para instalação…"
                state.checking -> "Verificando atualizações…"
                state.downloading -> "Baixando atualização…"
                state.error != null -> "Falha: ${state.error}"
                state.downloadedFile != null -> "Atualização validada, pronta para instalar"
                state.available != null -> "Versão ${state.available.versionName} disponível"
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
        val updateAvailable = state.available?.versionCode?.let { it > state.installedVersionCode } == true
        Button(
            onClick = {
                when {
                    state.downloading || state.preparingInstall -> Unit
                    state.error != null && state.errorStage == "check" -> onCheck()
                    updateAvailable && state.downloadedFile != null -> onInstall()
                    updateAvailable -> onDownload()
                    else -> onCheck()
                }
            },
            enabled = !state.checking && !state.downloading && !state.preparingInstall,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                when {
                    state.preparingInstall -> "Validando…"
                    state.checking -> "Verificando…"
                    state.downloading -> "Baixando…"
                    state.error != null && state.errorStage == "check" -> "Tentar verificar novamente"
                    updateAvailable && state.downloadedFile != null ->
                        if (state.canInstallUnknownApps) "Instalar atualização" else "Permitir instalação"
                    updateAvailable -> if (state.error != null) "Tentar baixar novamente" else "Baixar e instalar"
                    else -> "Verificar agora"
                }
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
        state.available?.let { release ->
            HorizontalDivider()
            Text("Versão disponível: ${release.versionName} (VersionCode ${release.versionCode})")
            Text("Novidades", style = MaterialTheme.typography.titleMedium)
            Text(release.changelog.ifBlank { "Sem changelog publicado." })
            if (state.downloading) {
                if (state.totalBytes > 0L) {
                    LinearProgressIndicator(
                        progress = { (state.downloadedBytes.toFloat() / state.totalBytes.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "${formatBytes(state.downloadedBytes)} / ${formatBytes(state.totalBytes)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text("${formatBytes(state.downloadedBytes)} baixados", style = MaterialTheme.typography.bodySmall)
                }
                Button(onClick = onCancelDownload, modifier = Modifier.fillMaxWidth()) {
                    Text("Cancelar download")
                }
            }
        }
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Voltar") }
    }
}

private fun formatBytes(bytes: Long): String =
    if (bytes < 1024 * 1024) "${bytes / 1024} KB" else "%.1f MB".format(bytes / (1024f * 1024f))
