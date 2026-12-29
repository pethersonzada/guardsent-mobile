package com.guardsent.app.child

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.guardsent.app.AdminProtectionHistory
import com.guardsent.app.GuardsentDeviceAdminReceiver
import com.guardsent.app.GuardsentCard
import com.guardsent.app.GuardsentDesign
import com.guardsent.app.GuardsentDialog
import com.guardsent.app.GuardState
import com.guardsent.app.AppSearchField
import com.guardsent.app.StateNotice
import com.guardsent.app.HiddenAppsStore
import com.guardsent.app.HomeAppIcon
import com.guardsent.app.LaunchableApp
import com.guardsent.app.UsageGuardService
import com.guardsent.app.queryHideableApps
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

@Composable
internal fun ChildSessionActiveScreen(
    runtime: ChildRuntime, observed: ChildSessionResult, onHome: () -> Unit, onEnd: () -> Unit
) {
    ProtectPinScreen()
    val context = LocalContext.current
    val connected by GuardState.connected.collectAsState()
    val degraded by GuardState.degraded.collectAsState()
    val recoveryConfigured by runtime.recoveryConfigured.collectAsState()
    val biometricEnabled by runtime.biometricEnabled.collectAsState()
    val activity = LocalActivity.current as? FragmentActivity
    var recoverPin by remember { mutableStateOf(false) }
    var recoveryNotice by remember { mutableStateOf("") }
    var monitoringError by remember { mutableStateOf(false) }
    val roleHeld by runtime.homeRoleHeld.collectAsState()
    var notifications by remember { mutableStateOf(com.guardsent.app.readNotificationHealth(context, ChildRuntime.CHANNEL)) }
    DisposableEffect(activity, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                runtime.refreshHomeRole()
                notifications = com.guardsent.app.readNotificationHealth(context, ChildRuntime.CHANNEL)
            }
        }
        activity?.lifecycle?.addObserver(observer)
        onDispose { activity?.lifecycle?.removeObserver(observer) }
    }

    var pulse by remember { mutableLongStateOf(0L) }
    val needsClock = (observed as? ChildSessionResult.Running)?.session?.let { !it.expired && !it.unlimited } == true
    LaunchedEffect(needsClock) {
        if (needsClock) while (true) { delay(1_000L); pulse++ }
    }
    val projected = remember(observed, pulse) { runtime.projected() }
    val session = (projected as? ChildSessionResult.Running)?.session
    var action by remember { mutableStateOf("") }
    var extension by remember { mutableStateOf(15) }
    var editingApps by remember { mutableStateOf(false) }
    var editTicket by remember { mutableStateOf<ChildSessionTicket?>(null) }
    var pendingAllowed by remember { mutableStateOf<Set<String>>(emptySet()) }
    var editApps by remember { mutableStateOf<List<LaunchableApp>>(emptyList()) }
    var editLoading by remember { mutableStateOf(false) }
    var editFailed by remember { mutableStateOf(false) }
    var editSearch by remember { mutableStateOf("") }
    LaunchedEffect(editingApps) {
        if (editingApps) {
            editLoading = true
            try {
                editApps = withContext(Dispatchers.IO) {
                    val hidden = HiddenAppsStore.effectiveHidden(context)
                    queryHideableApps(context).filterNot { it.packageName in hidden }
                }
                editFailed = false
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                editApps = emptyList()
                editFailed = true
            } finally { editLoading = false }
        }
    }
    val monitored = connected && !degraded && try {
        UsageGuardService.hasUsageAccess(context) && Settings.canDrawOverlays(context)
    } catch (_: SecurityException) {
        false
    } catch (_: IllegalStateException) {
        false
    }
    BackHandler { onHome() }
    if (recoverPin) RecoverParentPinDialog(runtime, onDismiss = { recoverPin = false },
        onRecovered = { recoverPin = false; recoveryNotice = "PIN atualizado. Use o novo PIN para gerenciar a sessão." })
    if (editingApps && session != null && !session.expired) {
        val available = editApps.mapTo(mutableSetOf()) { it.packageName }
        val unavailable = pendingAllowed - available
        val shown = editApps.filter { editSearch.isBlank() || it.label.contains(editSearch.trim(), true) || it.packageName.contains(editSearch.trim(), true) }
        GuardsentDialog(
            onDismissRequest = { editingApps = false },
            title = { Text("Aplicativos permitidos") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Escolha os aplicativos permitidos nesta sessão. A alteração exige o PIN parental.")
                    OutlinedTextField(value = editSearch, onValueChange = { editSearch = it },
                        label = { Text("Pesquisar aplicativos") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (editLoading) StateNotice("Carregando aplicativos…")
                    else if (editFailed) StateNotice("Não foi possível carregar os aplicativos. Feche e tente novamente.", error = true)
                    else {
                        if (unavailable.isNotEmpty()) {
                            StateNotice("${unavailable.size} aplicativo(s) da sessão estão ocultos ou indisponíveis.", error = true)
                            TextButton(onClick = { pendingAllowed = pendingAllowed.intersect(available) }) {
                                Text("Remover indisponíveis da seleção")
                            }
                        }
                        if (shown.isEmpty()) StateNotice(if (editSearch.isBlank()) "Nenhum aplicativo disponível." else "Nenhum aplicativo encontrado.")
                        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(shown, key = { it.packageName }) { app ->
                                Row(Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.selectionHeight)
                                    .background(if (app.packageName in pendingAllowed) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.background, MaterialTheme.shapes.medium)
                                    .toggleable(
                                    value = app.packageName in pendingAllowed,
                                    role = Role.Checkbox,
                                    onValueChange = { checked ->
                                        pendingAllowed = if (checked) pendingAllowed + app.packageName else pendingAllowed - app.packageName
                                    }
                                ), verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = app.packageName in pendingAllowed, onCheckedChange = null)
                                    HomeAppIcon(app.packageName, 32)
                                    Text(app.label, modifier = Modifier.weight(1f).padding(start = 8.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { editingApps = false; action = "apps" },
                    enabled = !editLoading && !editFailed && pendingAllowed.isNotEmpty() && unavailable.isEmpty() &&
                        pendingAllowed != session.allowedPackages && editTicket != null) { Text("Continuar") }
            },
            dismissButton = { TextButton(onClick = { editingApps = false }) { Text("Cancelar") } }
        )
    }
    if (action.isNotBlank() && session != null) {
        // Keep the ticket tied to the session revision when the request was opened.
        val ticket = remember(action) { if (action == "apps") editTicket ?: session.ticket else session.ticket }
        CredentialDialog(
            title = when (action) { "end" -> "Encerrar sessão"; "apps" -> "Alterar aplicativos"; else -> "Adicionar $extension minutos" },
            description = when (action) { "end" -> "Confirme a autorização parental para encerrar a sessão e restaurar o controle habitual."; "apps" -> "Confirme o PIN para permitir ${pendingAllowed.size} aplicativo(s)."; else -> "Confirme a autorização parental para ampliar o tempo." },
            confirmLabel = when (action) { "end" -> "Encerrar"; "apps" -> "Salvar"; else -> "Adicionar" },
            onDismiss = { action = "" },
            action = { entered ->
                val result = when (action) { "end" -> runtime.end(ticket, entered); "apps" -> runtime.updateAllowed(ticket, entered, pendingAllowed); else -> runtime.extend(ticket, extension, entered) }
                if (result == ParentSessionActionResult.Session(ChildSessionResult.Idle)) onEnd()
                actionMessage(result)
            },
            biometricAction = if (action != "apps" && biometricEnabled && activity != null) {
                suspend {
                    val requested = if (action == "end") ParentBiometricAction.End(ticket)
                        else ParentBiometricAction.Extend(ticket, extension)
                    val request = runtime.prepareBiometric(requested)
                    if (request == null) "Biometria indisponível. Use o PIN parental."
                    else try {
                        val cipher = authenticateParentBiometric(activity, request)
                        if (cipher == null) "Biometria não concluída. Use o PIN parental."
                        else {
                            val result = runtime.completeBiometric(request, cipher)
                            if (result == ParentSessionActionResult.Session(ChildSessionResult.Idle)) onEnd()
                            if (result == ParentSessionActionResult.Authentication(ParentPinResult.Unavailable))
                                "Biometria não confirmada. Use o PIN parental." else actionMessage(result)
                        }
                    } finally { runtime.cancelBiometric(request) }
                }
            } else null
        )
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = GuardsentDesign.pageHorizontal, vertical = 24.dp), verticalArrangement = Arrangement.spacedBy(GuardsentDesign.sectionGap)) {
            Text("Modo criança", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
            if (session == null) {
                Text("Registro da sessão indisponível", style = MaterialTheme.typography.titleLarge)
                Text("A Guardsent não considera uma falha de leitura como autorização para encerrar. As rotas de recuperação do Android continuam disponíveis.")
            } else {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(GuardsentDesign.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (session.unlimited) "Sessão sem limite" else if (session.expired) "Tempo encerrado" else "Tempo restante", color = MaterialTheme.colorScheme.onPrimaryContainer)
                        if (!session.unlimited) {
                            Text(childTimeText(session.remainingMillis), style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                            Text(modeLabel(session.mode), color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.bodyMedium)
                        } else Text("Encerre com o PIN parental ou biometria autorizada.", color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                if (!monitored || !roleHeld) {
                    StateNotice(if (!roleHeld) "A Guardsent Home deixou de ser a tela inicial padrão. A proteção pelo launcher está interrompida."
                        else "O monitoramento está desativado. A restrição fora do launcher pode estar interrompida.", error = true)
                    if (!connected && try {
                        UsageGuardService.hasUsageAccess(context) && Settings.canDrawOverlays(context)
                    } catch (_: SecurityException) { false } catch (_: IllegalStateException) { false }) {
                        OutlinedButton(onClick = {
                            try {
                                ContextCompat.startForegroundService(context, Intent(context, UsageGuardService::class.java))
                                monitoringError = false
                            } catch (_: Exception) { monitoringError = true }
                        }, modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) { Text("Reativar monitoramento") }
                    }
                    if (monitoringError) StateNotice("Não foi possível reativar o monitoramento. Revise as permissões e tente novamente.", error = true)
                }
                if (!session.unlimited && !session.expired && !notifications.available) {
                    StateNotice(notifications.childWarning, error = true)
                    Text("O responsável pode revisar os avisos nas configurações do Android.", style = MaterialTheme.typography.bodySmall)
                }
                Text("Ações do responsável", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                if (session.expired) Text("O tempo terminou. Os aplicativos continuam restritos até adicionar tempo ou encerrar a sessão.")
                if (!session.expired) OutlinedButton(onClick = {
                    pendingAllowed = session.allowedPackages.toSet()
                    editTicket = session.ticket
                    editSearch = ""
                    editLoading = true
                    editFailed = false
                    editingApps = true
                }, modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) { Text("Alterar aplicativos permitidos") }
                if (!session.unlimited) {
                    Text("Adicionar tempo", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    listOf(listOf(5, 15), listOf(30, 60)).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            row.forEach { amount ->
                                OutlinedButton(onClick = { extension = amount; action = "extend" }, modifier = Modifier.weight(1f).heightIn(min = GuardsentDesign.actionHeight)) { Text("+ $amount min") }
                            }
                        }
                    }
                }
                OutlinedButton(onClick = { action = "end" }, modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) { Text("Encerrar sessão") }
                if (recoveryConfigured) TextButton(onClick = { recoverPin = true },
                    modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) { Text("Esqueci meu PIN") }
                if (recoveryNotice.isNotBlank()) Text(recoveryNotice, color = MaterialTheme.colorScheme.primary)
            }
            Button(onClick = onHome, modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) { Text("Voltar à tela inicial") }
        }
    }
}
