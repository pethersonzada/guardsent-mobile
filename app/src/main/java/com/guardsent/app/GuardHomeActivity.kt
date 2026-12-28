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
        val allowed = queryHideableApps(context).mapTo(mutableSetOf()) { it.packageName }
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putStringSet(KEY, packages.intersect(allowed)).commit()
    }

    fun effectiveHidden(context: Context): Set<String> =
        hiddenForLauncher(read(context), recoveryPackages(context))
}

@Suppress("DEPRECATION")
internal fun recoveryPackages(context: Context): Set<String> {
    val pm = context.packageManager
    val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val settings = Intent(Settings.ACTION_SETTINGS)
    return buildSet {
        add(context.packageName)
        pm.queryIntentActivities(home, PackageManager.MATCH_DEFAULT_ONLY).forEach { add(it.activityInfo.packageName) }
        pm.resolveActivity(settings, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.let { add(it) }
        try {
            context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let { add(it) }
        } catch (_: SecurityException) {
            // The static safety filter still excludes standard dialers and system settings.
        }
    }
}

internal fun hiddenForLauncher(stored: Set<String>, recovery: Set<String>): Set<String> =
    stored.filterTo(mutableSetOf()) { GuardState.isSelectablePackage(it) && it !in recovery }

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
    private val childRuntime by lazy { ChildRuntime.get(this) }
    private var recovery by mutableStateOf<Set<String>>(emptySet())
    private val packageChanges = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refresh(resetSearch = false)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
        setContent {
            val childState by childRuntime.state.collectAsState()
            val monitoring by GuardState.connected.collectAsState()
            val projected = remember(childState, revision) { childRuntime.projected() }
            val eligible = remember(apps, recovery) {
                apps.map { it.packageName }.filterTo(mutableSetOf()) { GuardState.isSelectablePackage(it) && it !in recovery }
            }
            val restrictions = remember(projected, eligible) { childRestrictedPackages(projected, eligible) }
            key(revision) {
                GuardsentSavedAppearance {
                    GuardHomeScreen(
                        apps = apps,
                        hidden = hidden + restrictions,
                        childState = projected,
                        monitoring = monitoring,
                        openApp = ::openApp,
                        openGuardsent = { startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)) },
                        changeHome = ::authenticateHomeChange
                    )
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
        // Boot/process recovery: the already configured foreground service can
        // be restarted while the chosen HOME Activity is visible.
        if (childRuntime.needsManagement() && isGuardsentHome(this) && !GuardState.connected.value &&
            UsageGuardService.hasUsageAccess(this) && Settings.canDrawOverlays(this)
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
        if (childRuntime.needsManagement()) return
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
                    try {
                        startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
                    } catch (_: ActivityNotFoundException) {
                        android.widget.Toast.makeText(this@GuardHomeActivity, "Seleção de tela inicial indisponível.", android.widget.Toast.LENGTH_SHORT).show()
                    } catch (_: SecurityException) {
                        android.widget.Toast.makeText(this@GuardHomeActivity, "Seleção de tela inicial indisponível.", android.widget.Toast.LENGTH_SHORT).show()
                    }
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
    changeHome: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    var launchError by remember { mutableStateOf(false) }
    val visible = remember(apps, hidden, search) { filterHomeApps(apps, hidden, search) }
    Scaffold(containerColor = androidx.compose.ui.graphics.Color.Transparent, contentColor = androidx.compose.ui.graphics.Color.White) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().padding(top = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Aplicativos", modifier = Modifier.weight(1f).semantics { heading() },
                    color = androidx.compose.ui.graphics.Color.White,
                    style = MaterialTheme.typography.headlineMedium.copy(shadow = androidx.compose.ui.graphics.Shadow(color = androidx.compose.ui.graphics.Color.Black, blurRadius = 6f)))
                TextButton(onClick = openGuardsent) { Text(if (childSessionNeedsManagement(childState)) "Gerenciar sessão" else "Guardsent") }
            }
            if (childSessionNeedsManagement(childState)) {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.large) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
            OutlinedTextField(
                value = search,
                onValueChange = { search = it; launchError = false },
                label = { Text("Pesquisar aplicativos") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            )
            if (launchError) Surface(color = MaterialTheme.colorScheme.errorContainer, shape = MaterialTheme.shapes.medium) {
                Text("Não foi possível abrir o aplicativo. Tente novamente.",
                    modifier = Modifier.fillMaxWidth().padding(12.dp), color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium)
            }
            if (visible.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium) {
                        Text(if (search.isBlank()) "Nenhum aplicativo disponível." else "Nenhum aplicativo encontrado. Tente outra busca.",
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                            color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center)
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 92.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(visible, key = { it.packageName }) { app ->
                        Column(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 104.dp)
                                .clickable(role = Role.Button) { launchError = !openApp(app.packageName) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            HomeAppIcon(app.packageName, 48)
                            Text(app.label, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium.copy(
                                shadow = androidx.compose.ui.graphics.Shadow(color = androidx.compose.ui.graphics.Color.Black, blurRadius = 5f)),
                                color = androidx.compose.ui.graphics.Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            if (!childSessionNeedsManagement(childState)) TextButton(onClick = changeHome, modifier = Modifier.fillMaxWidth()) { Text("Trocar tela inicial") }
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
    val apps = remember(context) { queryHideableApps(context) }
    var search by rememberSaveable { mutableStateOf("") }
    val filtered = remember(apps, search) {
        apps.filter { search.isBlank() || it.label.contains(search.trim(), ignoreCase = true) || it.packageName.contains(search.trim(), ignoreCase = true) }
    }
    Column(modifier.padding(horizontal = 20.dp)) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text("Ocultar aplicativos", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                Text("Os ícones selecionados ficam ocultos apenas na Guardsent Home.",
                    modifier = Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                androidx.compose.material3.Card(
                    colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
                ) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) { Text(if (roleHeld) "Trocar tela inicial" else "Escolher tela inicial") }
                        if (roleError) Text("Não foi possível abrir a seleção de tela inicial.", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = search, onValueChange = { search = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text("Pesquisar aplicativos") }, leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Selecionados: ${pending.size}", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = onClear, enabled = pending.isNotEmpty()) { Text("Mostrar todos") }
                }
                if (filtered.isEmpty()) Text(if (search.isBlank()) "Nenhum aplicativo disponível." else "Nenhum aplicativo encontrado. Tente outra busca.",
                    modifier = Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(filtered, key = { it.packageName }) { app ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp)
                        .toggleable(value = app.packageName in pending, role = Role.Checkbox,
                            onValueChange = { onToggle(app.packageName) })
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    HomeAppIcon(app.packageName, 40)
                    Column(Modifier.weight(1f)) {
                        Text(app.label, style = MaterialTheme.typography.bodyLarge)
                    }
                    Checkbox(checked = app.packageName in pending, onCheckedChange = null)
                }
                HorizontalDivider()
            }
        }
        if (error) Text("Não foi possível salvar. Tente novamente.", color = MaterialTheme.colorScheme.error)
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onDiscard, modifier = Modifier.weight(1f).heightIn(min = 48.dp), enabled = pending != saved) { Text("Descartar") }
            Button(onClick = onSave, modifier = Modifier.weight(1f).heightIn(min = 48.dp), enabled = pending != saved) { Text("Salvar") }
        }
    }
}
