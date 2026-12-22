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
    var info by remember { mutableStateOf(false) }
    var showUpdates by remember { mutableStateOf(false) }
    MaterialTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Scaffold(topBar = { TopAppBar(title = { Text("Guardsent") }) }) { padding ->
                if (showUpdates) {
                    UpdateSettingsScreen(
                        state = updateState,
                        onBack = { showUpdates = false },
                        onCheck = updates::checkForUpdates,
                        onAutomaticChecksChanged = updates::setAutomaticChecks,
                        onIntervalChanged = updates::setIntervalDays,
                        onDownload = updates::startDownload,
                        onCancelDownload = updates::cancelDownload,
                        onInstall = { updates.install(context as Activity) },
                        modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)
                    )
                } else Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp).verticalScroll(rememberScrollState())) {
                    if (info) {
                        Text("Privacidade e testes", style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(12.dp))
                        Text("A seleção de aplicativos é salva apenas neste aparelho. Sem coleta de conteúdo dos aplicativos ou autenticação. O bloqueio é experimental e pode falhar em algumas transições.")
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { info = false }) { Text("Voltar") }
                    } else {
                        Text("Proteção em desenvolvimento", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(10.dp))
                        Text(if (enabled && connected) "Monitoramento ativo" else if (enabled) "Permissões concedidas; inicie o monitoramento" else "Conceda acesso ao uso e permissão de sobreposição")
                        Spacer(Modifier.height(8.dp))
                        Text("O Guardsent consulta os eventos de uso para identificar o aplicativo em primeiro plano e mostra uma sobreposição de bloqueio. Não usa acessibilidade. O monitoramento funciona somente enquanto o serviço estiver ativo.")
                        Spacer(Modifier.height(8.dp))
                        Text("As duas permissões são sensíveis. O Android pode restringir seu uso. Não desative o Play Protect. O bloqueio continua experimental e sem autenticação.")
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = {
                            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                        }, modifier = Modifier.fillMaxWidth()) { Text("Conceder acesso ao uso") }
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:${context.packageName}"))) }, modifier = Modifier.fillMaxWidth()) { Text("Conceder sobreposição") }
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { if (UsageGuardService.hasUsageAccess(context) && Settings.canDrawOverlays(context)) { androidx.core.content.ContextCompat.startForegroundService(context, Intent(context, UsageGuardService::class.java)) } }, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text("Iniciar monitoramento") }
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { context.stopService(Intent(context, UsageGuardService::class.java)) }, modifier = Modifier.fillMaxWidth()) { Text("Parar monitoramento") }
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { context.startActivity(Intent(context, LockActivityDiagnostic::class.java)) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Testar tela sem sobreposição") }
                        Text("Teste manual de Activity. Não comprova abertura automática em segundo plano.", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(12.dp))
                        Text("Aplicativos protegidos (experimental)", style = MaterialTheme.typography.titleMedium)
                        Text("Nunca selecione apps essenciais. A liberação não valida identidade.", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(8.dp))
                        LazyColumn(Modifier.fillMaxWidth().height(300.dp)) {
                            items(apps, key = { it.packageName }) { app ->
                                androidx.compose.foundation.layout.Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = app.packageName in selected,
                                        onCheckedChange = { GuardState.toggle(app.packageName) }
                                    )
                                    Column(Modifier.weight(1f)) {
                                        Text(app.label)
                                        Text(app.packageName, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                HorizontalDivider()
                            }
                        }
                        Button(onClick = { showUpdates = true }, modifier = Modifier.fillMaxWidth()) {
                            Text("Atualizações")
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { info = true }, modifier = Modifier.fillMaxWidth()) { Text("Informações e limitações") }
                    }
                }
            }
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
