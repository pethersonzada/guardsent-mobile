package com.guardsent.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.guardsent.app.updates.UpdateController
import com.guardsent.app.updates.UpdateScreenState
import java.util.Date

class MainActivity : ComponentActivity() {
    private val active = mutableStateOf(false)
    private lateinit var updateController: UpdateController

    override fun onResume() {
        super.onResume()
        active.value = UsageGuardService.hasUsageAccess(this) && android.provider.Settings.canDrawOverlays(this)
        if (::updateController.isInitialized) updateController.onResume()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        active.value = UsageGuardService.hasUsageAccess(this) && Settings.canDrawOverlays(this)
        GuardState.initialize(this)
        updateController = UpdateController(this)
        setContent { GuardsentApp(active.value, updateController) }
        updateController.onAppOpened()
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
    var page by remember { mutableStateOf("inicio") }
    val usageGranted = UsageGuardService.hasUsageAccess(context)
    val overlayGranted = Settings.canDrawOverlays(context)
    val ready = usageGranted && overlayGranted
    var theme by remember { mutableStateOf(context.getSharedPreferences("appearance", Context.MODE_PRIVATE).getString("theme", "system") ?: "system") }
    val dark = if (theme == "system") isSystemInDarkTheme() else theme == "dark"
    val colors = if (dark) darkColorScheme(
        primary = Color(0xFFBCA9FF), background = Color(0xFF101018),
        surface = Color(0xFF1B1925), primaryContainer = Color(0xFF35265D),
        onPrimaryContainer = Color(0xFFF0E8FF)
    ) else lightColorScheme(
        primary = Color(0xFF6244B5), background = Color(0xFFF5F3FA),
        surface = Color(0xFFFFFBFF), primaryContainer = Color(0xFFE6DFFF)
    )
    var dismissedUpdate by remember { mutableStateOf<Int?>(null) }
    var dismissedPermissions by remember { mutableStateOf(false) }
    val newRelease = updateState.available?.takeIf { it.versionCode > updateState.installedVersionCode && it.versionCode != dismissedUpdate }
    MaterialTheme(colorScheme = colors) {
        if (newRelease != null) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { dismissedUpdate = newRelease.versionCode },
                title = { Text("Atualização disponível") },
                text = { Text("Uma nova versão da Guardsent está disponível. Deseja ver os detalhes e instalar?") },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = {
                        dismissedUpdate = newRelease.versionCode
                        page = "atualizacoes"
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
                title = { Text("Permissões necessárias") },
                text = { Text("Autorize o acesso aos dados de uso e a sobreposição nas configurações do Android para ativar a proteção.") },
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
                androidx.compose.material3.Surface(tonalElevation = 3.dp) {
                    androidx.compose.foundation.layout.Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        listOf("inicio" to "Início", "aplicativos" to "Apps", "seguranca" to "Segurança", "atualizacoes" to "Ajustes").forEach { item ->
                            androidx.compose.material3.TextButton(onClick = { page = item.first }) {
                                Text(
                                    item.second,
                                    color = if (page == item.first) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("GUARDSENT", style = MaterialTheme.typography.titleLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            Text("Controle de aplicativos", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    actions = {
                        if (page != "inicio") androidx.compose.material3.TextButton(onClick = { page = "inicio" }) {
                            Text("Voltar")
                        }
                    }
                )
            }
        ) { padding ->
            when (page) {
                "atualizacoes" -> UpdateSettingsScreen(
                    state = updateState,
                    onBack = { page = "inicio" },
                    onCheck = updates::checkForUpdates,
                    onAutomaticChecksChanged = updates::setAutomaticChecks,
                    onIntervalChanged = updates::setIntervalDays,
                    onDownload = updates::startDownload,
                    onCancelDownload = updates::cancelDownload,
                    onInstall = { updates.install(context as Activity) },
                    modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)
                )
                "seguranca" -> Column(
                    Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Segurança", style = MaterialTheme.typography.headlineMedium)
                    androidx.compose.material3.OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Biometria e PIN do dispositivo", style = MaterialTheme.typography.titleLarge)
                            Text("Integração em desenvolvimento. A proteção atual ainda é experimental.")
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
                    Text("Aplicativos", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "${selected.size} selecionados · seleção salva neste aparelho",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    androidx.compose.material3.OutlinedCard(Modifier.fillMaxWidth()) {
                        Text(
                            "O bloqueio automático exige as duas permissões. Não selecione aplicativos essenciais.",
                            modifier = Modifier.padding(14.dp),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    LazyColumn(Modifier.weight(1f)) {
                        items(apps, key = { it.packageName }) { app ->
                            androidx.compose.foundation.layout.Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(app.label, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        app.packageName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Checkbox(
                                    checked = app.packageName in selected,
                                    onCheckedChange = { GuardState.toggle(app.packageName) }
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
                else -> Column(
                    Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text("Visão geral", style = MaterialTheme.typography.headlineMedium)
                    androidx.compose.material3.OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp)) {
                            Text("Aparência", style = MaterialTheme.typography.titleMedium)
                            androidx.compose.foundation.layout.Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("system" to "Sistema", "light" to "Claro", "dark" to "Escuro").forEach { (value, label) ->
                                    androidx.compose.material3.FilterChip(
                                        selected = theme == value,
                                        onClick = {
                                            theme = value
                                            context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
                                                .edit().putString("theme", value).apply()
                                        },
                                        label = { Text(label) }
                                    )
                                }
                            }
                        }
                    }
                    androidx.compose.material3.Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = androidx.compose.material3.CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    ) {
                        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                if (connected) "PROTEÇÃO EM EXECUÇÃO" else if (ready) "PRONTO PARA INICIAR" else "CONFIGURAÇÃO PENDENTE",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                if (connected) "Monitoramento ativo"
                                else if (ready) "Permissões concedidas"
                                else "Permissões bloqueadas",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
                            )
                            Text(
                                if (ready) "${selected.size} aplicativos selecionados."
                                else "O Android ainda não autorizou o acesso necessário para detectar e bloquear outros aplicativos.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            if (ready) {
                                Button(
                                    onClick = {
                                        if (connected) context.stopService(Intent(context, UsageGuardService::class.java))
                                        else androidx.core.content.ContextCompat.startForegroundService(
                                            context, Intent(context, UsageGuardService::class.java)
                                        )
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text(if (connected) "Parar monitoramento" else "Iniciar monitoramento") }
                            }
                        }
                    }
                    Text("Permissões", style = MaterialTheme.typography.titleLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    androidx.compose.material3.OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            PermissionActionRow(
                                title = "Acesso aos dados de uso",
                                subtitle = "Detecta qual aplicativo está em primeiro plano",
                                granted = usageGranted,
                                onClick = { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                            )
                            HorizontalDivider()
                            PermissionActionRow(
                                title = "Sobreposição",
                                subtitle = "Permite exibir a tela de bloqueio sobre outros apps",
                                granted = overlayGranted,
                                onClick = {
                                    context.startActivity(Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        android.net.Uri.parse("package:${context.packageName}")
                                    ))
                                }
                            )
                        }
                    }
                    if (!ready) {
                        Text(
                            "Se os controles estiverem cinza nas configurações, a restrição vem do Android. Este aplicativo não pode desbloqueá-los sozinho.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text("Ferramentas", style = MaterialTheme.typography.titleLarge, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    androidx.compose.material3.OutlinedCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Prévia da tela de bloqueio", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Teste visual manual. Funciona sem permissões, mas não ativa o bloqueio automático.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { context.startActivity(Intent(context, LockActivityDiagnostic::class.java)) },
                                modifier = Modifier.fillMaxWidth()
                            ) { Text("Abrir prévia") }
                        }
                    }
                    androidx.compose.material3.OutlinedButton(
                        onClick = { page = "aplicativos" },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Gerenciar aplicativos (${selected.size})") }
                    androidx.compose.material3.OutlinedButton(
                        onClick = { page = "atualizacoes" },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Atualizações") }
                    Text(
                        "Versão experimental · sem PIN ou biometria · não desative o Play Protect.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                state.checking -> "Verificando atualizações…"
                state.downloading -> "Baixando atualização…"
                state.error != null -> "Falha: ${state.error}"
                state.available != null -> "Versão ${state.available.versionName} disponível"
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
        Button(
            onClick = onCheck,
            enabled = !state.checking && !state.downloading,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (state.checking) "Verificando…" else "Verificar agora")
        }
        androidx.compose.foundation.layout.Row(
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            Checkbox(
                checked = state.automaticChecks,
                onCheckedChange = onAutomaticChecksChanged
            )
            Text("Verificação automática periódica")
        }
        androidx.compose.foundation.layout.Row(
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
                        progress = { state.downloadedBytes.toFloat() / state.totalBytes.toFloat() },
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
            } else if (state.downloadedFile != null) {
                Button(onClick = onInstall, modifier = Modifier.fillMaxWidth()) {
                    Text(if (state.canInstallUnknownApps) "Instalar atualização" else "Permitir instalação")
                }
            } else {
                Button(onClick = onDownload, modifier = Modifier.fillMaxWidth()) {
                    Text(if (state.error == null) "Baixar atualização" else "Tentar novamente")
                }
            }
        }
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Voltar") }
    }
}

private fun formatBytes(bytes: Long): String =
    if (bytes < 1024 * 1024) "${bytes / 1024} KB" else "%.1f MB".format(bytes / (1024f * 1024f))
