package com.guardsent.app

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.content.Context

class MainActivity : ComponentActivity() {
    private val active = mutableStateOf(false)
    override fun onResume() {
        super.onResume()
        active.value = isAccessibilityEnabled(this)
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        active.value = isAccessibilityEnabled(this)
        setContent { GuardsentApp(active.value) }
    }
}

/** Queries the actual enabled services, not a stored preference. */
fun isAccessibilityEnabled(context: Context): Boolean {
    val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    val expected = ComponentName(context, GuardAccessibilityService::class.java)
    return am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        .any { it.resolveInfo.serviceInfo.let { info -> info.packageName == expected.packageName && info.name == expected.className } }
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
fun GuardsentApp(enabled: Boolean) {
    val context = LocalContext.current
    val selected by GuardState.selected.collectAsState()
    val connected by GuardState.connected.collectAsState()
    val apps = remember { queryLaunchableApps(context) }
    var info by remember { mutableStateOf(false) }
    MaterialTheme {
        Surface(color = MaterialTheme.colorScheme.background) {
            Scaffold(topBar = { TopAppBar(title = { Text("Guardsent") }) }) { padding ->
                Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)) {
                    if (info) {
                        Text("Privacidade e testes", style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(12.dp))
                        Text("Seleção apenas em memória. Sem coleta de conteúdo, internet ou autenticação. O bloqueio é experimental e pode falhar em algumas transições.")
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { info = false }) { Text("Voltar") }
                    } else {
                        Text("Proteção em desenvolvimento", style = MaterialTheme.typography.headlineSmall)
                        Spacer(Modifier.height(10.dp))
                        Text(if (enabled && connected) "Serviço ativo e conectado" else if (enabled) "Serviço habilitado; aguardando conexão" else "Serviço de acessibilidade desativado")
                        Spacer(Modifier.height(8.dp))
                        Text("Para ativar, abra Acessibilidade nas configurações, procure Guardsent em aplicativos instalados e habilite manualmente. Você poderá desativar quando quiser.")
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        }, modifier = Modifier.fillMaxWidth()) { Text("Abrir configurações de acessibilidade") }
                        Spacer(Modifier.height(12.dp))
                        Text("Seleção temporária para testes", style = MaterialTheme.typography.titleMedium)
                        Text("Nunca selecione apps essenciais. A liberação não valida identidade.", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(8.dp))
                        LazyColumn(Modifier.weight(1f)) {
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
                        Button(onClick = { info = true }, modifier = Modifier.fillMaxWidth()) { Text("Informações e limitações") }
                    }
                }
            }
        }
    }
}
