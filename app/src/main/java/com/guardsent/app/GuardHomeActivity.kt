package com.guardsent.app

import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.telecom.TelecomManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.compose.runtime.collectAsState
import com.guardsent.app.child.ChildRuntime
import com.guardsent.app.child.ChildSessionResult
import com.guardsent.app.child.ChildSessionTicket
import com.guardsent.app.child.ParentPinResult
import com.guardsent.app.child.CredentialDialog
import com.guardsent.app.child.pinMessage
import com.guardsent.app.child.childRestrictedPackages
import com.guardsent.app.child.childSessionNeedsManagement
import com.guardsent.app.child.childTimeText
import com.guardsent.app.child.isGuardsentHome

/** A presentation preference for Guardsent Home, never a system package restriction. */
internal object HiddenAppsStore {
    private const val PREFS = "guardsent_home"
    private const val KEY = "hidden_packages"

    fun read(context: Context): Set<String> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getStringSet(KEY, emptySet()).orEmpty().toSet()

    fun save(context: Context, packages: Set<String>): Boolean {
        val allowed = queryLauncherHideableApps(context).mapTo(mutableSetOf()) { it.packageName }
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet(KEY, packages.intersect(allowed)).commit()
    }

    fun effectiveHidden(context: Context): Set<String> =
        hiddenForLauncher(read(context), recoveryPackages(context, includeSettings = false), settingsPackage(context))
}

@Suppress("DEPRECATION")
internal fun recoveryPackages(context: Context, includeSettings: Boolean = true): Set<String> {
    val pm = context.packageManager
    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    return buildSet {
        add(context.packageName)
        pm.queryIntentActivities(home, PackageManager.MATCH_DEFAULT_ONLY).forEach { add(it.activityInfo.packageName) }
        if (includeSettings) settingsPackage(context)?.let { add(it) }
        try {
            context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let { add(it) }
        } catch (_: SecurityException) {
            // The static safety filter still excludes standard dialers and system settings.
        }
    }
}

@Suppress("DEPRECATION")
internal fun settingsPackage(context: Context): String? =
    context.packageManager.resolveActivity(Intent(Settings.ACTION_SETTINGS), PackageManager.MATCH_DEFAULT_ONLY)
        ?.activityInfo?.packageName?.takeUnless { it == "android" || it == "com.android.systemui" }

internal fun hiddenForLauncher(
    stored: Set<String>, recovery: Set<String>, settings: String? = null
): Set<String> = stored.filterTo(mutableSetOf()) {
    it !in recovery && (GuardState.isSelectablePackage(it) || it == settings)
}

/** The Settings exception is for icon visibility only; child/service eligibility is unchanged. */
internal fun queryLauncherHideableApps(context: Context): List<LaunchableApp> {
    val apps = queryHomeApps(context)
    val candidates = hiddenForLauncher(apps.mapTo(mutableSetOf()) { it.packageName },
        recoveryPackages(context, includeSettings = false), settingsPackage(context))
    return apps.filter { it.packageName in candidates }
}

internal fun queryHideableApps(context: Context): List<LaunchableApp> {
    val recovery = recoveryPackages(context)
    return queryLaunchableApps(context).filterNot { it.packageName in recovery }
}

@Suppress("DEPRECATION")
private fun queryHomeApps(context: Context): List<LaunchableApp> {
    val pm = context.packageManager
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return pm.queryIntentActivities(launcher, 0)
        .map { LaunchableApp(it.loadLabel(pm).toString(), it.activityInfo.packageName) }
        .filterNot { it.packageName == context.packageName }
        .distinctBy { it.packageName }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
}

/** Filter before searching: a hidden application is never disclosed by launcher search. */
internal fun filterHomeApps(apps: List<LaunchableApp>, hidden: Set<String>, query: String): List<LaunchableApp> =
    apps.filter { it.packageName !in hidden && (query.isBlank() || it.label.contains(query.trim(), ignoreCase = true)) }

/** Optional system HOME destination. No authentication state or package contents are accepted from intents. */
class GuardHomeActivity : androidx.fragment.app.FragmentActivity() {
    private var apps by mutableStateOf<List<LaunchableApp>>(emptyList())
    private var hidden by mutableStateOf<Set<String>>(emptySet())
    private var revision by mutableIntStateOf(0)
    private var receiverRegistered = false
    private var homeChangeTicket by mutableStateOf<ChildSessionTicket?>(null)
    private val childRuntime by lazy { ChildRuntime.get(this) }
    private var recovery by mutableStateOf<Set<String>>(emptySet())
    private val packageChanges = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refresh(resetSearch = false)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setRecentsScreenshotEnabled(false)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
        setContent {
            val childState by childRuntime.state.collectAsState()
            val connected by GuardState.connected.collectAsState()
            val degraded by GuardState.degraded.collectAsState()
            val projected = remember(childState, revision) { childRuntime.projected() }
            val eligible = remember(apps, recovery) {
                apps.map { it.packageName }.filterTo(mutableSetOf()) { GuardState.isSelectablePackage(it) && it !in recovery }
            }
            val restrictions = remember(projected, eligible) { childRestrictedPackages(projected, eligible) }
            key(revision) {
                GuardsentSavedAppearance {
                    val roleHeld by childRuntime.homeRoleHeld.collectAsState()
                    GuardHomeScreen(
                        apps = apps,
                        hidden = hidden + restrictions,
                        childState = projected,
                        monitoring = connected && !degraded,
                        openApp = ::openApp,
                        openGuardsent = { startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)) },
                        changeHome = ::authenticateHomeChange,
                        roleHeld = roleHeld
                    )
                    homeChangeTicket?.let { ticket ->
                        CredentialDialog(
                            title = "Trocar tela inicial",
                            description = "Confirme o PIN parental para abrir a configuração do Android. A sessão infantil continua ativa, mas trocar a tela inicial reduz a proteção.",
                            confirmLabel = "Abrir configuração",
                            onDismiss = { homeChangeTicket = null },
                            action = { pin ->
                                val result = childRuntime.authorizeHomeChange(ticket, pin)
                                if (result != ParentPinResult.Accepted) pinMessage(result)
                                else if ((childRuntime.projected() as? ChildSessionResult.Running)?.session?.ticket != ticket ||
                                    isFinishing || isDestroyed) "A sessão mudou. Tente novamente."
                                else if (openHomeSettings()) "" else "Seleção de tela inicial indisponível."
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addAction(Intent.ACTION_PACKAGE_REPLACED)
                addDataScheme("package")
            }
            ContextCompat.registerReceiver(this, packageChanges, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
    }

    override fun onResume() {
        super.onResume()
        refresh(resetSearch = true)
        childRuntime.refreshHomeRole()
        // Boot/process recovery: the already configured foreground service can
        // be restarted while the chosen HOME Activity is visible.
        if (childRuntime.needsManagement() && isGuardsentHome(this) && !GuardState.connected.value &&
            monitoringPermissionsAvailable(this)
        ) {
            try { ContextCompat.startForegroundService(this, Intent(this, UsageGuardService::class.java)) }
            catch (_: Exception) { /* Launcher policy remains applied; status is shown in the UI. */ }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        refresh(resetSearch = true)
    }

    override fun onStop() {
        if (receiverRegistered) {
            unregisterReceiver(packageChanges)
            receiverRegistered = false
        }
        super.onStop()
    }

    private fun authenticateHomeChange() {
        val current = childRuntime.projected()
        if (current is ChildSessionResult.Running) {
            homeChangeTicket = current.session.ticket
            return
        }
        if (current != ChildSessionResult.Idle) return
        val authenticators = androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG or
            androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (androidx.biometric.BiometricManager.from(this).canAuthenticate(authenticators) !=
            androidx.biometric.BiometricManager.BIOMETRIC_SUCCESS) {
            android.widget.Toast.makeText(this, "Configure uma credencial do dispositivo.", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
        val prompt = androidx.biometric.BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : androidx.biometric.BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: androidx.biometric.BiometricPrompt.AuthenticationResult) {
                    if (childRuntime.needsManagement() || isFinishing || isDestroyed) return
                    if (!openHomeSettings()) android.widget.Toast.makeText(this@GuardHomeActivity,
                        "Seleção de tela inicial indisponível.", android.widget.Toast.LENGTH_SHORT).show()
                }
            })
        try {
            prompt.authenticate(androidx.biometric.BiometricPrompt.PromptInfo.Builder()
                .setTitle("Trocar tela inicial")
                .setAllowedAuthenticators(authenticators).build())
        } catch (_: IllegalStateException) {
            android.widget.Toast.makeText(this, "Tente novamente quando a tela estiver ativa.", android.widget.Toast.LENGTH_SHORT).show()
        } catch (_: IllegalArgumentException) {
            android.widget.Toast.makeText(this, "Autenticação indisponível. Verifique a segurança do dispositivo.", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    private fun openHomeSettings(): Boolean = try {
        startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        true
    } catch (_: ActivityNotFoundException) { false }
    catch (_: SecurityException) { false }
    catch (_: IllegalStateException) { false }

    private fun refresh(resetSearch: Boolean) {
        hidden = HiddenAppsStore.effectiveHidden(this)
        recovery = recoveryPackages(this)
        apps = queryHomeApps(this)
        if (resetSearch) revision++
    }

    private fun openApp(pkg: String): Boolean {
        // Revalidate at the point of launch rather than trusting an old list item.
        val parentalRestriction = GuardState.isSelectablePackage(pkg) && pkg !in recoveryPackages(this) &&
            pkg in childRuntime.restrictions(setOf(pkg))
        if (pkg in HiddenAppsStore.effectiveHidden(this) || parentalRestriction) {
            refresh(resetSearch = false)
            return false
        }
        val intent = packageManager.getLaunchIntentForPackage(pkg) ?: return false
        return try {
            startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            refresh(resetSearch = false)
            false
        } catch (_: SecurityException) {
            false
        }
    }
}

@Composable
internal fun GuardHomeScreen(
    apps: List<LaunchableApp>,
    hidden: Set<String>,
    childState: ChildSessionResult,
    monitoring: Boolean,
    openApp: (String) -> Boolean,
    openGuardsent: () -> Unit,
    changeHome: () -> Unit,
    roleHeld: Boolean = true
) {
    var search by remember { mutableStateOf("") }
    var launchError by remember { mutableStateOf(false) }
    val visible = remember(apps, hidden, search) { filterHomeApps(apps, hidden, search) }
    Scaffold(containerColor = androidx.compose.ui.graphics.Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = GuardsentDesign.pageHorizontal, vertical = GuardsentDesign.pageVertical),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header, search and child status scroll with the apps on compact screens.
            // The authenticated recovery action remains reachable at the bottom.
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 80.dp),
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Surface(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainer) {
                        Row(Modifier.padding(horizontal = GuardsentDesign.rowHorizontal, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Aplicativos", modifier = Modifier.weight(1f).semantics { heading() },
                                style = MaterialTheme.typography.headlineSmall)
                            TextButton(onClick = openGuardsent) {
                                Text(if (childSessionNeedsManagement(childState)) "Gerenciar sessão" else "Guardsent")
                            }
                        }
                    }
                }
                if (!roleHeld) item(span = { GridItemSpan(maxLineSpan) }) {
                    StateNotice("A Guardsent Home não está definida como tela inicial padrão.", error = true)
                }
                if (childSessionNeedsManagement(childState)) item(span = { GridItemSpan(maxLineSpan) }) {
                    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.large) {
                        Column(Modifier.fillMaxWidth().padding(GuardsentDesign.cardPadding), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Modo criança", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(
                                if (childState is ChildSessionResult.Running) {
                                    if (childState.session.unlimited) "Sessão sem limite de tempo"
                                    else if (childState.session.expired) "Tempo encerrado" else "Tempo restante: " + childTimeText(childState.session.remainingMillis)
                                } else "Sessão indisponível. Peça ajuda ao responsável.",
                                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            if (!monitoring) Text("Monitoramento externo interrompido", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                    }
                }
                item(span = { GridItemSpan(maxLineSpan) }) {
                    AppSearchField(value = search, onValueChange = { search = it; launchError = false })
                }
                if (launchError) item(span = { GridItemSpan(maxLineSpan) }) {
                    StateNotice("Não foi possível abrir o aplicativo. Tente novamente.", error = true)
                }
                if (visible.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    StateNotice(if (search.isBlank()) "Nenhum aplicativo disponível." else "Nenhum aplicativo encontrado. Tente outra busca.")
                }
                items(visible, key = { it.packageName }) { app ->
                    // Keep the launcher visually lightweight: the icon and label are
                    // the tap target, without a dashboard-style card around every app.
                    Column(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp)
                            .clickable(role = Role.Button) { launchError = !openApp(app.packageName) }
                            .padding(vertical = 10.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HomeAppIcon(app.packageName, 52)
                        Text(app.label, textAlign = TextAlign.Center,
                            modifier = Modifier.background(Color.Black.copy(alpha = 0.68f), MaterialTheme.shapes.small)
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (childState == ChildSessionResult.Idle || childState is ChildSessionResult.Running) {
                Surface(modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer) {
                    OutlinedButton(onClick = changeHome,
                        modifier = Modifier.fillMaxWidth().padding(12.dp).heightIn(min = GuardsentDesign.actionHeight)) {
                        Text(if (childState is ChildSessionResult.Running) "Trocar tela inicial com PIN" else "Trocar tela inicial")
                    }
                }
            }
        }
    }
}

@Composable
internal fun HomeAppIcon(pkg: String, size: Int) {
    val context = LocalContext.current
    val bitmap = remember(pkg) {
        try {
            val drawable = context.packageManager.getApplicationIcon(pkg)
            val image = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888)
            drawable.setBounds(0, 0, 96, 96)
            drawable.draw(android.graphics.Canvas(image))
            image.asImageBitmap()
        } catch (_: Exception) { null }
    }
    if (bitmap != null) {
        Image(bitmap, contentDescription = null, modifier = Modifier.size(size.dp))
    } else {
        Icon(Icons.Outlined.Apps, contentDescription = null, modifier = Modifier.size(size.dp))
    }
}

@Composable
internal fun HiddenAppsScreen(
    modifier: Modifier,
    saved: Set<String>,
    pending: Set<String>,
    error: Boolean,
    onToggle: (String) -> Unit,
    onClear: () -> Unit,
    onDiscard: () -> Unit,
    onSave: () -> Unit
) {
    val context = LocalContext.current
    val roles = remember(context) { context.getSystemService(RoleManager::class.java) }
    fun homeRoleHeld(): Boolean = try {
        roles?.isRoleHeld(RoleManager.ROLE_HOME) == true
    } catch (_: RuntimeException) { false }
    var roleHeld by remember { mutableStateOf(homeRoleHeld()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, roles) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) roleHeld = homeRoleHeld()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val available = try {
        roles?.isRoleAvailable(RoleManager.ROLE_HOME) == true
    } catch (_: RuntimeException) { false }
    var roleError by rememberSaveable { mutableStateOf(false) }
    val requestRole = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        roleHeld = homeRoleHeld()
    }
    var apps by remember(context) { mutableStateOf(queryLauncherHideableApps(context)) }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) apps = queryLauncherHideableApps(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var search by rememberSaveable { mutableStateOf("") }
    val filtered = remember(apps, search) {
        apps.filter { search.isBlank() || it.label.contains(search.trim(), ignoreCase = true) || it.packageName.contains(search.trim(), ignoreCase = true) }
    }
    Column(modifier.padding(horizontal = GuardsentDesign.pageHorizontal)) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = GuardsentDesign.pageVertical),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text("Ocultar aplicativos", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                Text("Os ícones selecionados, inclusive Configurações do Android, ficam ocultos na tela inicial e na busca da Guardsent Home. Isso não bloqueia o acesso pelo sistema.",
                    modifier = Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                GuardsentCard() {
                    Column(Modifier.fillMaxWidth().padding(GuardsentDesign.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (roleHeld) "Guardsent Home ativa" else "Tela inicial opcional", style = MaterialTheme.typography.titleMedium)
                        if (!roleHeld && saved.isNotEmpty()) {
                            Text("${saved.size} selecionado(s). Ative a Guardsent Home para ocultar os ícones.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(if (roleHeld) "Você pode voltar ao launcher anterior nas configurações do Android."
                            else if (saved.isNotEmpty()) "Ocultação inativa: a Guardsent Home não é a tela inicial padrão. Seus aplicativos podem aparecer no launcher atual."
                            else "A troca de tela inicial é opcional e pode ser desfeita nas configurações do Android.",
                            style = MaterialTheme.typography.bodyMedium)
                        Button(
                            onClick = {
                                roleError = false
                                try {
                                    val intent = if (!roleHeld && available && roles != null) roles.createRequestRoleIntent(RoleManager.ROLE_HOME)
                                        else Intent(Settings.ACTION_HOME_SETTINGS)
                                    requestRole.launch(intent)
                                } catch (_: RuntimeException) {
                                    // Some launchers/ROMs reject the role picker. Let the user
                                    // choose a home app through Android settings instead.
                                    try {
                                        context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                                    } catch (_: RuntimeException) {
                                        roleError = true
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)
                        ) { Text(if (roleHeld) "Trocar tela inicial" else "Escolher tela inicial") }
                        if (roleError) StateNotice("Não foi possível abrir a seleção de tela inicial.", error = true)
                    }
                }
            }
            item {
                AppSearchField(value = search, onValueChange = { search = it })
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Selecionados: ${pending.size}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = onClear, enabled = pending.isNotEmpty()) { Text("Mostrar todos") }
                }
                if (filtered.isEmpty()) StateNotice(if (search.isBlank()) "Nenhum aplicativo disponível." else "Nenhum aplicativo encontrado. Tente outra busca.",
                    modifier = Modifier.padding(vertical = 8.dp))
            }
            items(filtered, key = { it.packageName }) { app ->
                Surface(shape = MaterialTheme.shapes.medium,
                    color = if (app.packageName in pending) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer) {
                Row(
                    Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.selectionHeight)
                        .toggleable(value = app.packageName in pending, role = Role.Checkbox,
                            onValueChange = { onToggle(app.packageName) })
                        .padding(vertical = 10.dp, horizontal = GuardsentDesign.rowHorizontal),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HomeAppIcon(app.packageName, 40)
                    Column(Modifier.weight(1f)) {
                        Text(app.label, style = MaterialTheme.typography.bodyLarge)
                    }
                    Checkbox(checked = app.packageName in pending, onCheckedChange = null)
                }
                }
            }
        }
        if (error) StateNotice("Não foi possível salvar. Tente novamente.", error = true)
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onDiscard, modifier = Modifier.weight(1f).heightIn(min = GuardsentDesign.actionHeight), enabled = pending != saved) { Text("Descartar") }
            Button(onClick = onSave, modifier = Modifier.weight(1f).heightIn(min = GuardsentDesign.actionHeight), enabled = pending != saved) { Text("Salvar") }
        }
    }
}
