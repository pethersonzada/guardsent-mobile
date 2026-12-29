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

internal fun childTimeText(millis: Long): String {
    val seconds = (millis.coerceAtLeast(0L) + 999L) / 1000L
    return if (seconds >= 3600L) String.format(Locale.ROOT, "%d:%02d:%02d", seconds / 3600L, seconds / 60L % 60L, seconds % 60L)
        else String.format(Locale.ROOT, "%02d:%02d", seconds / 60L, seconds % 60L)
}

private fun modeLabel(mode: ChildTimeMode): String =
    if (mode == ChildTimeMode.CONTINUOUS) "Tempo contínuo" else "Tempo de uso efetivo"

internal fun pinMessage(result: ParentPinResult): String = when (result) {
    ParentPinResult.Accepted -> ""
    ParentPinResult.InvalidFormat -> "Use de 6 a 12 dígitos."
    ParentPinResult.NotConfigured -> "Configure o PIN parental primeiro."
    ParentPinResult.RecoveryNotConfigured -> "Nenhum código de recuperação está ativo."
    ParentPinResult.AlreadyConfigured -> "Já existe um PIN parental."
    is ParentPinResult.Rejected -> if (result.retryAfterMillis > 0) "PIN incorreto. Aguarde ${childTimeText(result.retryAfterMillis)}."
        else "PIN incorreto. Restam ${result.remainingBeforeCooldown} tentativa(s) antes da pausa."
    is ParentPinResult.Locked -> "Aguarde ${childTimeText(result.retryAfterMillis)} para tentar novamente."
    ParentPinResult.Unavailable -> "Credencial indisponível. A Guardsent não vai redefinir o PIN automaticamente."
    ParentPinResult.PersistenceFailed -> "Não foi possível gravar a credencial. Nenhuma autorização foi concedida."
}

private fun actionMessage(result: ParentSessionActionResult): String = when (result) {
    is ParentSessionActionResult.Authentication -> pinMessage(result.result)
    is ParentSessionActionResult.Session -> when (result.result) {
        ChildSessionResult.Idle, is ChildSessionResult.Running -> ""
        ChildSessionResult.Conflict -> "A sessão mudou. Feche esta confirmação e tente novamente."
        ChildSessionResult.InvalidRequest -> "A ação não está mais disponível. Verifique a sessão, os aplicativos e as permissões."
        ChildSessionResult.PersistenceFailed -> "Não foi possível salvar a sessão. Tente novamente."
        ChildSessionResult.Corrupt -> "O registro da sessão está indisponível."
    }
}

@Composable
private fun ClearPinsOnStop(clear: () -> Unit) {
    val activity = LocalActivity.current
    val latestClear by rememberUpdatedState(clear)
    DisposableEffect(activity) {
        val owner = activity as? LifecycleOwner
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) latestClear() }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
}

@Composable
private fun ProtectPinScreen() {
    val activity = LocalActivity.current
    DisposableEffect(activity) {
        val window = activity?.window
        val flag = WindowManager.LayoutParams.FLAG_SECURE
        val alreadySecure = window?.attributes?.flags?.and(flag) == flag
        window?.addFlags(flag)
        onDispose { if (!alreadySecure) window?.clearFlags(flag) }
    }
}

@Composable
private fun SecretPinField(value: String, onChange: (String) -> Unit, label: String, enabled: Boolean = true, isError: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter { c -> c in '0'..'9' }.take(ParentPinPolicy.MAX_DIGITS)) },
        label = { Text(label) }, singleLine = true, enabled = enabled, isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        visualTransformation = PasswordVisualTransformation(),
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChildSessionSetupScreen(
    modifier: Modifier,
    runtime: ChildRuntime,
    ready: Boolean,
    monitoring: Boolean,
    onPermissions: () -> Unit,
    onStartMonitoring: () -> Boolean
) {
    ProtectPinScreen()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pinStatus by runtime.pinStatus.collectAsState()
    val recoveryConfigured by runtime.recoveryConfigured.collectAsState()
    val biometricEnabled by runtime.biometricEnabled.collectAsState()
    val biometricAvailable = BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS
    val roleManager = remember(context) { context.getSystemService(RoleManager::class.java) }
    val adminManager = remember(context) { context.getSystemService(DevicePolicyManager::class.java) }
    val adminComponent = remember(context) { ComponentName(context, GuardsentDeviceAdminReceiver::class.java) }
    var adminEnabled by remember { mutableStateOf(adminManager?.isAdminActive(adminComponent) == true) }
    val adminHistory = remember(context) { context.getSharedPreferences("guardsent_admin_status", android.content.Context.MODE_PRIVATE) }
    var adminWasDisabled by remember { mutableStateOf(adminHistory.getBoolean("disabled_since_activation", false)) }
    fun reconcileAdminHistory(active: Boolean) {
        val current = AdminProtectionHistory(
            adminHistory.getBoolean("previously_enabled", false),
            adminHistory.getBoolean("disabled_since_activation", false)
        )
        val next = current.reconcile(active)
        if (next != current) {
            adminHistory.edit()
                .putBoolean("previously_enabled", next.previouslyEnabled)
                .putBoolean("disabled_since_activation", next.disabledSinceActivation)
                .commit()
        }
        adminWasDisabled = next.disabledSinceActivation
    }
    LaunchedEffect(adminEnabled) { reconcileAdminHistory(adminEnabled) }

    val activity = LocalActivity.current
    var deviceOwnerEnabled by remember { mutableStateOf(adminManager?.isDeviceOwnerApp(context.packageName) == true) }
    DisposableEffect(activity, adminManager, adminComponent) {
        val owner = activity as? LifecycleOwner
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                adminEnabled = adminManager?.isAdminActive(adminComponent) == true
                reconcileAdminHistory(adminEnabled)
                deviceOwnerEnabled = adminManager?.isDeviceOwnerApp(context.packageName) == true
            }
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
    val requestAdmin = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        adminEnabled = adminManager?.isAdminActive(adminComponent) == true
        reconcileAdminHistory(adminEnabled)
        deviceOwnerEnabled = adminManager?.isDeviceOwnerApp(context.packageName) == true
    }

    var roleHeld by remember { mutableStateOf(isGuardsentHome(context)) }
    var notifications by remember { mutableStateOf(com.guardsent.app.readNotificationHealth(context, ChildRuntime.CHANNEL)) }
    DisposableEffect(activity, context) {
        val owner = activity as? LifecycleOwner
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                roleHeld = isGuardsentHome(context)
                notifications = com.guardsent.app.readNotificationHealth(context, ChildRuntime.CHANNEL)
            }
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
    val chooseHome = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        roleHeld = isGuardsentHome(context)
    }
    var pin by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    ClearPinsOnStop { pin = ""; confirmation = "" }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var changePin by remember { mutableStateOf(false) }
    var showAdvancedProtection by rememberSaveable { mutableStateOf(false) }
    var showParentCredentials by rememberSaveable { mutableStateOf(false) }
    var showSessionEditor by rememberSaveable { mutableStateOf(false) }
    var showProfileForm by rememberSaveable { mutableStateOf(false) }
    var createRecovery by remember { mutableStateOf(false) }
    var revokeRecovery by remember { mutableStateOf(false) }
    var recoverPin by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf("") }
    var biometricChange by remember { mutableStateOf<Boolean?>(null) }
    var confirmStart by remember { mutableStateOf(false) }
    var modeName by rememberSaveable { mutableStateOf(ChildTimeMode.CONTINUOUS.name) }
    val mode = ChildTimeMode.valueOf(modeName)
    var duration by rememberSaveable { mutableStateOf("120") }
    var customDuration by rememberSaveable { mutableStateOf(false) }
    var unlimitedDuration by rememberSaveable { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf("") }
    var allowed by rememberSaveable(stateSaver = listSaver<Set<String>, String>(
        save = { it.toList() }, restore = { it.toSet() }
    )) { mutableStateOf(emptySet<String>()) }
    var apps by remember(context) { mutableStateOf<List<LaunchableApp>>(emptyList()) }
    var catalogLoading by remember { mutableStateOf(true) }
    var catalogFailed by remember { mutableStateOf(false) }
    var refreshRevision by remember { mutableIntStateOf(0) }
    DisposableEffect(activity, context) {
        val owner = activity as? LifecycleOwner
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                catalogLoading = true
                refreshRevision++
            }
        }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
    LaunchedEffect(refreshRevision) {
        catalogLoading = true
        try {
            apps = withContext(Dispatchers.IO) {
                val hidden = HiddenAppsStore.effectiveHidden(context)
                queryHideableApps(context).filterNot { it.packageName in hidden }
            }
            catalogFailed = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            catalogFailed = true
        } finally {
            catalogLoading = false
        }
    }
    val catalogReady = !catalogLoading && !catalogFailed
    val availablePackages = remember(apps) { apps.mapTo(mutableSetOf()) { it.packageName } }
    val selected = allowed.intersect(availablePackages)
    val filtered = remember(apps, search) { apps.filter { search.isBlank() || it.label.contains(search.trim(), true) || it.packageName.contains(search.trim(), true) } }
    val minutes = duration.toIntOrNull()
    val validDuration = unlimitedDuration || minutes != null && minutes in 1..ChildSessionEngine.MAX_DURATION_MINUTES
    var savedProfiles by remember { mutableStateOf<List<MonitoringProfile>>(emptyList()) }
    var loadingProfiles by remember { mutableStateOf(true) }
    var profileLoadFailed by remember { mutableStateOf(false) }
    val unavailableProfileApps = if (catalogReady) allowed - availablePackages else emptySet()
    var readGeneration by remember { mutableIntStateOf(0) }
    var profileName by rememberSaveable { mutableStateOf("") }
    var editingProfileId by rememberSaveable { mutableStateOf<String?>(null) }
    // Keep the snapshot captured at the start of editing, even across Activity recreation.
    var editingProfileSnapshot by rememberSaveable { mutableStateOf<String?>(null) }
    val originalProfile = remember(editingProfileSnapshot) {
        editingProfileSnapshot?.let { runCatching { MonitoringProfileCodec.decode(it).single() }.getOrNull() }
    }
    var minimumAge by rememberSaveable { mutableStateOf("6") }
    var maximumAge by rememberSaveable { mutableStateOf("12") }
    var profileToSave by remember { mutableStateOf<MonitoringProfile?>(null) }
    var expectedProfileToSave by remember { mutableStateOf<MonitoringProfile?>(null) }
    var profileToDelete by remember { mutableStateOf<MonitoringProfile?>(null) }
    var profileToStart by remember { mutableStateOf<MonitoringProfile?>(null) }
    suspend fun reloadProfiles() {
        val generation = ++readGeneration
        loadingProfiles = true
        try {
            val loaded = runtime.readProfiles()
            if (generation != readGeneration) return
            savedProfiles = loaded
            profileLoadFailed = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (generation == readGeneration) {
                savedProfiles = emptyList()
                profileLoadFailed = true
            }
        } finally {
            if (generation == readGeneration) loadingProfiles = false
        }
    }
    LaunchedEffect(refreshRevision) { reloadProfiles() }
    val profilesReady = !loadingProfiles && !profileLoadFailed
    val nameConflict = savedProfiles.any {
        it.id != editingProfileId && it.name.equals(profileName.trim(), ignoreCase = true)
    }
    val missingEditedProfile = profilesReady && editingProfileId != null &&
        savedProfiles.none { it.id == editingProfileId }
    val changedEditedProfile = profilesReady && editingProfileId != null &&
        !missingEditedProfile && (originalProfile == null ||
            savedProfiles.firstOrNull { it.id == editingProfileId } != originalProfile)
    val draft = MonitoringProfile(
        id = editingProfileId ?: "new-profile-draft",
        name = profileName.trim(),
        minimumAge = minimumAge.toIntOrNull() ?: -1,
        maximumAge = maximumAge.toIntOrNull() ?: -1,
        allowedPackages = selected,
        durationMinutes = if (unlimitedDuration) null else minutes,
        timeMode = mode
    )
    val canSaveDraft = profilesReady && catalogReady && !missingEditedProfile && !changedEditedProfile && !nameConflict &&
        validDuration && unavailableProfileApps.isEmpty() && selected.isNotEmpty() &&
        MonitoringProfilePolicy.canSave(savedProfiles, draft)

    LaunchedEffect(monitoring) {
        if (monitoring && notice.startsWith("Iniciando monitoramento")) {
            notice = "Monitoramento ativo. A sessão pode ser configurada."
            message = ""
        }
    }
    val canConfigure = pinStatus == ParentPinStatus.CONFIGURED && roleHeld && ready && monitoring
    val editorVisible = showSessionEditor || (!loadingProfiles && !profileLoadFailed && savedProfiles.isEmpty())
    BackHandler(enabled = busy) { }

    if (changePin) ChangeParentPinDialog(runtime = runtime, onDismiss = { changePin = false })
    biometricChange?.let { enable ->
        CredentialDialog(
            title = if (enable) "Ativar biometria parental" else "Exigir apenas PIN",
            description = if (enable)
                "Qualquer biometria forte cadastrada neste Android poderá encerrar ou estender sessões. Se a criança tem uma digital cadastrada, mantenha apenas o PIN. O PIN do Android não será aceito."
            else "Somente o PIN parental poderá encerrar ou estender sessões.",
            confirmLabel = if (enable) "Ativar biometria" else "Desativar",
            onDismiss = { biometricChange = null },
            action = { entered ->
                val result = runtime.setBiometric(entered, enable)
                if (result == ParentPinResult.Accepted) notice = if (enable) "Biometria parental ativada." else "Apenas PIN parental."
                if (result == ParentPinResult.Unavailable && enable) "Não foi possível cadastrar a biometria forte. O PIN continua disponível."
                else pinMessage(result)
            }
        )
    }
    if (createRecovery) CreateRecoveryDialog(runtime, recoveryConfigured, onDismiss = { createRecovery = false },
        onCreated = { notice = "Código de recuperação ativado."; createRecovery = false })
    if (recoverPin) RecoverParentPinDialog(runtime, onDismiss = { recoverPin = false },
        onRecovered = { notice = "PIN alterado. Gere um novo código de recuperação."; recoverPin = false })
    if (revokeRecovery) CredentialDialog(
        title = "Desativar recuperação",
        description = "O código atual deixará de funcionar. Se esquecer o PIN, não será possível recuperá-lo sem um novo código.",
        confirmLabel = "Desativar",
        onDismiss = { revokeRecovery = false },
        action = { entered ->
            val result = runtime.revokeRecovery(entered)
            if (result == ParentPinResult.Accepted) notice = "Código de recuperação desativado."
            pinMessage(result)
        }
    )
    profileToSave?.let { profile ->
        CredentialDialog(
            title = "Salvar perfil",
            description = "Confirme o PIN parental para salvar as regras de ${profile.name}.",
            confirmLabel = "Salvar",
            onDismiss = { profileToSave = null },
            action = { entered ->
                if (!profilesReady || !catalogReady || unavailableProfileApps.isNotEmpty() ||
                    !canSaveDraft) return@CredentialDialog "Revise o perfil antes de salvar."
                val result = runtime.saveProfile(entered, profile, expectedProfileToSave)
                if (result == ParentPinResult.Accepted) {
                    reloadProfiles()
                    editingProfileId = profile.id
                    editingProfileSnapshot = MonitoringProfileCodec.encode(listOf(profile))
                    notice = "Perfil ${profile.name} salvo."
                    profileToSave = null
                }
                pinMessage(result)
            }
        )
    }
    profileToDelete?.let { profile ->
        CredentialDialog(
            title = "Excluir perfil",
            description = "Confirme o PIN parental para excluir ${profile.name}.",
            confirmLabel = "Excluir",
            onDismiss = { profileToDelete = null },
            action = { entered ->
                if (!profilesReady || savedProfiles.none { it.id == profile.id })
                    return@CredentialDialog "O perfil não está disponível. Atualize a lista."
                val result = runtime.deleteProfile(entered, profile.id)
                if (result == ParentPinResult.Accepted) {
                    reloadProfiles()
                    if (editingProfileId == profile.id) {
                        editingProfileId = null
                        editingProfileSnapshot = null
                        profileName = ""
                    }
                    notice = "Perfil ${profile.name} excluído."
                    profileToDelete = null
                }
                pinMessage(result)
            }
        )
    }
    profileToStart?.let { profile ->
        CredentialDialog(
            title = "Iniciar ${profile.name}",
            description = "${profile.durationMinutes?.let { "$it min" } ?: "Sem limite de tempo"} · ${profile.allowedPackages.size} aplicativo(s) permitido(s)" +
                if (profile.durationMinutes != null && !notifications.available) "\n\n${notifications.childWarning}" else "",
            confirmLabel = "Iniciar",
            onDismiss = { profileToStart = null },
            action = { entered ->
                if (!profilesReady || !catalogReady ||
                    MonitoringProfilePolicy.unavailablePackages(profile, availablePackages).isNotEmpty())
                    return@CredentialDialog "Revise os aplicativos disponíveis."
                val result = runtime.startProfile(entered, profile)
                if (result == ParentSessionActionResult.Session(ChildSessionResult.InvalidRequest))
                    "O perfil mudou ou há aplicativos e permissões indisponíveis. Revise as regras."
                else actionMessage(result)
            }
        )
    }
    if (confirmStart) CredentialDialog(
        title = "Iniciar sessão",
        description = "${if (unlimitedDuration) "Sem limite de tempo" else "${minutes ?: 0} min"} · ${selected.size} aplicativo(s) permitido(s)",
        confirmLabel = "Iniciar",
        onDismiss = { confirmStart = false },
        action = { entered ->
            if (!catalogReady || unavailableProfileApps.isNotEmpty() || !validDuration)
                return@CredentialDialog "Revise os aplicativos e a duração da sessão."
            val result = runtime.start(entered, mode, selected, if (unlimitedDuration) null else minutes ?: 0)
            actionMessage(result)
        }
    )
    Column(modifier.padding(horizontal = GuardsentDesign.pageHorizontal)) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = GuardsentDesign.pageVertical),
            verticalArrangement = Arrangement.spacedBy(GuardsentDesign.sectionGap)) {
            item {
                Text("Modo criança", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                Text("Escolha um perfil ou configure uma sessão.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            }
            if (pinStatus == ParentPinStatus.NONE) {
                item {
                    GuardsentCard() {
                        Column(Modifier.fillMaxWidth().padding(GuardsentDesign.cardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Crie um PIN parental", style = MaterialTheme.typography.titleMedium)
                            Text("Use de 6 a 12 dígitos que a criança não conheça. Guarde o PIN: ele não é o PIN do Android.", style = MaterialTheme.typography.bodyMedium)
                            SecretPinField(pin, { pin = it; message = "" }, "PIN parental", !busy)
                            SecretPinField(confirmation, { confirmation = it; message = "" }, "Confirmar PIN", !busy,
                                isError = confirmation.isNotEmpty() && pin != confirmation)
                            if (confirmation.isNotEmpty() && pin != confirmation) {
                                Text("Os PINs ainda não coincidem.", color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            Button(onClick = {
                                if (busy || pin != confirmation) return@Button
                                val entered = pin.toCharArray()
                                pin = ""; confirmation = ""; busy = true
                                scope.launch {
                                    try { message = pinMessage(runtime.configurePin(entered)) }
                                    finally { entered.fill('\u0000'); busy = false }
                                }
                            }, enabled = !busy && pin.length >= ParentPinPolicy.MIN_DIGITS && pin == confirmation,
                                modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) { Text(if (busy) "Protegendo PIN…" else "Criar PIN") }
                        }
                    }
                }
            } else if (pinStatus == ParentPinStatus.UNAVAILABLE) {
                item { StateNotice("PIN parental indisponível. A Guardsent não substituirá uma credencial existente sem autenticação.", error = true) }
            }


            if (notice.isNotBlank()) item { StateNotice(notice) }
            if (message.isNotBlank()) item { StateNotice(message, error = true) }
            if (pinStatus == ParentPinStatus.CONFIGURED && !canConfigure) {
                item {
                    StateNotice(when {
                        !roleHeld -> "Escolha a Guardsent Home como tela inicial para preparar a sessão."
                        !ready -> "Conceda acesso de uso e sobreposição para permitir o monitoramento."
                        !monitoring -> "Monitoramento inativo. Ative-o e aguarde a confirmação antes de iniciar a sessão."
                        else -> "Conclua a preparação da sessão."
                    }, error = !ready || !monitoring)
                }
                item {
                    GuardsentCard() {
                        Column(Modifier.fillMaxWidth().padding(GuardsentDesign.cardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Preparação", style = MaterialTheme.typography.titleMedium)
                            Text("Conclua os requisitos abaixo para iniciar uma sessão com segurança.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (!roleHeld) {
                                Text("Escolha a Guardsent Home como tela inicial para aplicar a lista de aplicativos permitidos.", style = MaterialTheme.typography.bodyMedium)
                                OutlinedButton(onClick = {
                                    try {
                                        val intent = if (roleManager?.isRoleAvailable(RoleManager.ROLE_HOME) == true)
                                            roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME) else Intent(Settings.ACTION_HOME_SETTINGS)
                                        chooseHome.launch(intent)
                                    } catch (_: Exception) {
                                        // Some OEMs expose the Home settings page but reject the role picker.
                                        try {
                                            context.startActivity(Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                            notice = "Selecione a Guardsent Home nas configurações de tela inicial e volte ao aplicativo."
                                        } catch (_: Exception) {
                                            try {
                                                context.startActivity(Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                                notice = "Abra Aplicativo de início e escolha a Guardsent Home."
                                            } catch (_: Exception) {
                                                message = "Não foi possível abrir as configurações de tela inicial. Acesse Configurações > Aplicativos > Apps padrão > App de início."
                                            }
                                        }
                                    }
                                }, modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) { Text("Escolher tela inicial") }
                            }
                            if (!ready) {
                                Text("O monitoramento precisa das permissões de uso e sobreposição.", style = MaterialTheme.typography.bodyMedium)
                                OutlinedButton(onClick = onPermissions, modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) { Text("Configurar permissões") }
                            } else if (!monitoring) {
                                OutlinedButton(onClick = {
                                    try {
                                        if (onStartMonitoring()) {
                                            message = ""
                                            notice = "Iniciando monitoramento. Aguarde a confirmação do estado ativo."
                                        } else {
                                            notice = ""
                                            message = "Não foi possível solicitar o monitoramento. Revise as permissões."
                                        }
                                    } catch (_: Exception) { message = "Não foi possível iniciar o monitoramento. Revise as permissões e tente novamente." }
                                }, modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) { Text("Ativar monitoramento") }
                            }
                        }
                    }
                }
            }
            if (pinStatus == ParentPinStatus.CONFIGURED) {
                item {
                    Text("Perfis salvos", style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() })
                    if (loadingProfiles) {
                        Text("Carregando perfis salvos…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                    } else if (profileLoadFailed) {
                        StateNotice("Não foi possível carregar os perfis salvos. Nenhuma alteração será permitida até a leitura funcionar. Os dados existentes foram preservados.", error = true)
                        TextButton(onClick = { scope.launch { reloadProfiles() } }) { Text("Tentar novamente") }
                    } else if (savedProfiles.isEmpty()) {
                        StateNotice("Nenhum perfil salvo. Configure a sessão abaixo para criar um.")
                    }
                    if (!profileLoadFailed && !loadingProfiles) savedProfiles.forEach { profile ->
                        GuardsentCard(modifier = Modifier.padding(vertical = 4.dp)) {
                        Column(Modifier.padding(GuardsentDesign.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(profile.name, style = MaterialTheme.typography.titleMedium)
                        Text("${profile.minimumAge}–${profile.maximumAge} anos · " + (profile.durationMinutes?.let { "$it min" } ?: "Sem limite"), style = MaterialTheme.typography.bodyMedium)
                        val missingApps = if (catalogReady) MonitoringProfilePolicy.unavailablePackages(profile, availablePackages) else emptySet()
                        if (missingApps.isNotEmpty()) StateNotice(
                            "${missingApps.size} aplicativo(s) indisponíveis. Edite o perfil para revisar.", error = true
                        )
                        Button(
                            onClick = { profileToStart = profile },
                            enabled = canConfigure && !busy && profilesReady && catalogReady &&
                                MonitoringProfilePolicy.canStart(profile, savedProfiles, availablePackages),
                            modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)
                        ) { Text("Iniciar sessão") }
                        OutlinedButton(
                            onClick = {
                                profileName = profile.name
                                editingProfileId = profile.id
                                editingProfileSnapshot = MonitoringProfileCodec.encode(listOf(profile))
                                showSessionEditor = true
                                showProfileForm = true
                                minimumAge = profile.minimumAge.toString()
                                maximumAge = profile.maximumAge.toString()
                                allowed = profile.allowedPackages
                                modeName = profile.timeMode.name
                                duration = MonitoringProfilePolicy.durationInput(profile)
                                unlimitedDuration = profile.durationMinutes == null
                                if (profile.durationMinutes != null) {
                                    customDuration = profile.durationMinutes !in setOf(30, 60, 120)
                                } else {
                                    customDuration = false
                                }
                            },
                            enabled = canConfigure && !loadingProfiles && !profileLoadFailed,
                            modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)
                        ) {
                            Text("Editar perfil")
                        }
                        TextButton(
                            onClick = { profileToDelete = profile },
                            enabled = canConfigure && !busy && !loadingProfiles && !profileLoadFailed,
                            modifier = Modifier.heightIn(min = GuardsentDesign.actionHeight)
                        ) { Text("Excluir perfil", color = MaterialTheme.colorScheme.error) }
                        }
                        }
                    }
                    if (catalogLoading) StateNotice("Atualizando aplicativos disponíveis…")
                    if (catalogFailed) {
                        StateNotice("Não foi possível consultar os aplicativos. Revise antes de continuar.", error = true)
                        TextButton(onClick = { catalogLoading = true; refreshRevision++ }) { Text("Tentar novamente") }
                    }
                    if (editorVisible && unavailableProfileApps.isNotEmpty()) {
                        StateNotice("${unavailableProfileApps.size} aplicativo(s) selecionados estão ocultos ou indisponíveis. Revise a seleção antes de iniciar ou salvar.", error = true)
                        TextButton(onClick = { allowed = allowed.intersect(availablePackages) }) {
                            Text("Usar apenas aplicativos disponíveis")
                        }
                    }
                    if (canConfigure && !loadingProfiles && !profileLoadFailed && savedProfiles.isNotEmpty()) {
                        OutlinedButton(onClick = { showSessionEditor = !editorVisible },
                            modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) {
                            Text(if (editorVisible) "Fechar configuração" else "Configurar sessão personalizada")
                        }
                    }
                }
            }
            if (pinStatus == ParentPinStatus.CONFIGURED) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("PIN parental configurado", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { showParentCredentials = !showParentCredentials }) {
                            Text(if (showParentCredentials) "Ocultar" else "Gerenciar")
                        }
                    }
                }
                if (showParentCredentials) item {
                    TextButton(onClick = { changePin = true }) { Text("Alterar PIN") }
                    GuardsentCard() {
                        Column(Modifier.fillMaxWidth().padding(GuardsentDesign.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Biometria parental", style = MaterialTheme.typography.titleMedium)
                            Text(if (biometricEnabled) "Ativa. Qualquer biometria forte cadastrada pode autorizar o gerenciamento."
                                else "Desativada. O gerenciamento exige o PIN parental.",
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (biometricAvailable) OutlinedButton(onClick = { biometricChange = true; notice = "" },
                                modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) {
                                Text(if (biometricEnabled) "Reconfigurar biometria" else "Ativar biometria")
                            } else Text("Biometria forte indisponível neste aparelho. Use o PIN parental.", style = MaterialTheme.typography.bodySmall)
                            if (biometricEnabled) TextButton(onClick = { biometricChange = false; notice = "" },
                                modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) { Text("Exigir apenas PIN") }
                        }
                    }
                    GuardsentCard() {
                        Column(Modifier.fillMaxWidth().padding(GuardsentDesign.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Recuperação do PIN", style = MaterialTheme.typography.titleMedium)
                            Text(if (recoveryConfigured) "Código ativo, de uso único." else
                                "Gere um código de uso único e guarde-o fora deste aparelho.",
                                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedButton(onClick = { createRecovery = true; notice = "" },
                                modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) {
                                Text(if (recoveryConfigured) "Substituir código" else "Gerar código")
                            }
                            if (recoveryConfigured) {
                                TextButton(onClick = { recoverPin = true; notice = "" },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) { Text("Esqueci meu PIN") }
                                TextButton(onClick = { revokeRecovery = true; notice = "" },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) { Text("Desativar recuperação") }
                            }
                        }
                    }
                }
            }
            if (canConfigure && editorVisible) {
                item {
                    Text("Configurar sessão", style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() })
                }
            }
            if (pinStatus == ParentPinStatus.CONFIGURED && canConfigure && editorVisible && !loadingProfiles && !profileLoadFailed) {
                item {
                    TextButton(onClick = { showProfileForm = !showProfileForm },
                        modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) {
                        Text(if (showProfileForm) "Ocultar dados do perfil" else "Salvar esta configuração como perfil")
                    }
                    if (showProfileForm) {
                        if (editingProfileId != null) {
                            Text("Editando perfil salvo", style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = { editingProfileId = null; editingProfileSnapshot = null; profileName = "" }) {
                                Text("Criar outro perfil com esta seleção")
                            }
                        }
                        OutlinedTextField(value = profileName, onValueChange = { profileName = it.take(MonitoringProfilePolicy.MAX_NAME_LENGTH) },
                            label = { Text("Nome do perfil") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                            isError = nameConflict,
                            supportingText = if (nameConflict) ({ Text("Já existe um perfil com este nome.") }) else null)
                        if (missingEditedProfile) StateNotice("Este perfil foi removido. Crie outro explicitamente para salvar.", error = true)
                        if (changedEditedProfile) StateNotice("O perfil mudou desde o início da edição. Abra-o novamente para não sobrescrever alterações.", error = true)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = minimumAge, onValueChange = { minimumAge = it.filter(Char::isDigit).take(2) },
                                label = { Text("Idade mínima") }, modifier = Modifier.weight(1f), singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                            OutlinedTextField(value = maximumAge, onValueChange = { maximumAge = it.filter(Char::isDigit).take(2) },
                                label = { Text("Idade máxima") }, modifier = Modifier.weight(1f), singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        }
                        Button(
                            onClick = {
                                if (canSaveDraft) {
                                    expectedProfileToSave = originalProfile
                                    profileToSave = draft.copy(id = editingProfileId ?: newChildSessionId())
                                }
                            },
                            enabled = canSaveDraft,
                            modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)
                        ) { Text(if (editingProfileId == null) "Salvar novo perfil com PIN" else "Atualizar perfil com PIN") }
                    }
                }
            }
            if (canConfigure && editorVisible) {
                item {
                    Text("Duração da sessão", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Text("Escolha quanto tempo a sessão pode durar.", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        listOf("30" to "30 min", "60" to "1 h", "120" to "2 h").forEach { (value, label) ->
                            FilterChip(selected = !unlimitedDuration && !customDuration && duration == value,
                                onClick = { duration = value; customDuration = false; unlimitedDuration = false }, label = { Text(label) })
                        }
                        FilterChip(selected = customDuration && !unlimitedDuration,
                            onClick = { customDuration = true; unlimitedDuration = false }, label = { Text("Personalizado") })
                        FilterChip(selected = unlimitedDuration,
                            onClick = { unlimitedDuration = true; customDuration = false }, label = { Text("Sem limite") })
                    }
                    if (unlimitedDuration) Text("A sessão continuará até o responsável encerrá-la com autenticação.")
                    if (customDuration && !unlimitedDuration) OutlinedTextField(
                        value = duration, onValueChange = { duration = it.filter(Char::isDigit).take(4) },
                        label = { Text("Minutos (1 a 1440)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = !validDuration, singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                }
                if (!unlimitedDuration) item {
                    Text("Quando contar o tempo", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    ChildTimeMode.entries.forEach { option ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.selectionHeight)
                                .background(if (mode == option) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                                    MaterialTheme.shapes.medium)
                                .selectable(selected = mode == option, onClick = { modeName = option.name }, role = Role.RadioButton)
                                .padding(vertical = 8.dp, horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            RadioButton(selected = mode == option, onClick = null)
                            Column(Modifier.weight(1f)) {
                                Text(modeLabel(option), style = MaterialTheme.typography.bodyLarge)
                                Text(if (option == ChildTimeMode.CONTINUOUS) "Mesmo com a tela apagada" else "Enquanto a tela estiver interativa e desbloqueada", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (!notifications.available) {
                        StateNotice(notifications.childWarning, error = true)
                        TextButton(onClick = {
                            if (!com.guardsent.app.openChildNotificationSettings(context, notifications)) onPermissions()
                        }) { Text("Revisar avisos de tempo") }
                    }
                }
                item {
                    Text("Aplicativos permitidos (${selected.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
                    Text("Bloqueios existentes continuam valendo. Telefone e recursos de recuperação permanecem acessíveis.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 6.dp))
                    AppSearchField(value = search, onValueChange = { search = it })
                    if (catalogReady && filtered.isEmpty()) StateNotice(if (search.isBlank()) "Nenhum aplicativo disponível." else "Nenhum aplicativo encontrado. Tente outra busca.",
                        modifier = Modifier.padding(vertical = 8.dp))
                }
                items(if (catalogReady) filtered else emptyList(), key = { it.packageName }) { app ->
                    Row(Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.selectionHeight)
                        .background(if (app.packageName in selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                            MaterialTheme.shapes.medium)
                        .toggleable(app.packageName in selected, role = Role.Checkbox, onValueChange = { checked ->
                            allowed = if (checked) allowed + app.packageName else allowed - app.packageName
                        }).padding(vertical = 10.dp, horizontal = GuardsentDesign.rowHorizontal),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        HomeAppIcon(app.packageName, 40)
                        Column(Modifier.weight(1f)) {
                            Text(app.label, style = MaterialTheme.typography.bodyLarge)
                        }
                        Checkbox(checked = app.packageName in selected, onCheckedChange = null)
                    }
                    HorizontalDivider()
                }
            item {
                    Text("A restrição usa a Guardsent Home e o monitoramento. As configurações e rotas de recuperação do Android continuam acessíveis; não é um bloqueio administrativo do dispositivo.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                TextButton(onClick = { showAdvancedProtection = !showAdvancedProtection },
                    modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) {
                    Text(if (showAdvancedProtection) "Ocultar proteção administrativa" else "Proteção administrativa · ${if (adminEnabled) "ativa" else "opcional"}")
                }
                if (adminWasDisabled && !adminEnabled && !showAdvancedProtection) {
                    Text("Proteção administrativa desativada. Revise as configurações.",
                        color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (showAdvancedProtection) item {
                GuardsentCard() {
                    Column(Modifier.fillMaxWidth().padding(GuardsentDesign.cardPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Proteção contra desinstalação", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (deviceOwnerEnabled) "Dispositivo gerenciado: Guardsent reconhecido como Device Owner. O bloqueio de remoção exige uma política administrativa específica."
                            else if (adminEnabled) "Administrador do dispositivo ativo. Para desinstalar, será necessário desativá-lo nas configurações do Android."
                            else "Ative voluntariamente o administrador do dispositivo para exigir uma etapa extra antes da desinstalação.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (adminWasDisabled && !adminEnabled) {
                            Text("A proteção administrativa foi desativada desde sua última ativação. O responsável deve revisar as configurações.",
                                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                        }
                        Text("Esta proteção pode ser desativada pelo proprietário do aparelho e não impede a atuação do Google Play Protect.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (!adminEnabled) OutlinedButton(
                            onClick = {
                                try {
                                    requestAdmin.launch(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                                        putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                                        putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                                            "Opcional: exige desativar o administrador antes de desinstalar o Guardsent.")
                                    })
                                } catch (_: Exception) { message = "Não foi possível abrir a ativação do administrador." }
                            },
                            modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)
                        ) { Text("Ativar proteção opcional") }
                        else TextButton(onClick = {
                            try { context.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS)) }
                            catch (_: Exception) { message = "Não foi possível abrir as configurações de segurança." }
                        }) { Text("Gerenciar nas configurações do Android") }
                    }
                }
            }
        }
        if (canConfigure && editorVisible) Button(
            onClick = { confirmStart = true },
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp).heightIn(min = GuardsentDesign.actionHeight),
            enabled = catalogReady && selected.isNotEmpty() && validDuration && !busy && unavailableProfileApps.isEmpty()
        ) { Text("Iniciar sessão personalizada") }
    }
}

@Composable
internal fun CredentialDialog(
    title: String,
    description: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    action: suspend (CharArray) -> String,
    biometricAction: (suspend () -> String)? = null
) {
    ProtectPinScreen()
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    ClearPinsOnStop { pin = "" }
    GuardsentDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(GuardsentDesign.dialogGap)) {
                Text(description)
                SecretPinField(pin, { pin = it; message = "" }, "PIN parental", !busy)
                if (biometricAction != null) {
                    OutlinedButton(onClick = {
                        if (busy) return@OutlinedButton
                        pin = ""; message = ""; busy = true
                        scope.launch {
                            try {
                                message = biometricAction()
                                if (message.isBlank()) onDismiss()
                            } finally { busy = false }
                        }
                    }, enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) {
                        Text("Usar biometria")
                    }
                }
                if (message.isNotBlank()) StateNotice(message, error = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (busy) return@TextButton
                val entered = pin.toCharArray()
                pin = ""; busy = true
                scope.launch {
                    try {
                        message = action(entered)
                        if (message.isBlank()) onDismiss()
                    } finally { entered.fill('\u0000'); busy = false }
                }
            }, enabled = !busy && pin.length >= ParentPinPolicy.MIN_DIGITS) { Text(if (busy) "Verificando…" else confirmLabel) }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancelar") } }
    )
}

@Composable
private fun ChangeParentPinDialog(runtime: ChildRuntime, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var old by remember { mutableStateOf("") }
    var new by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    ClearPinsOnStop { old = ""; new = ""; confirmation = "" }
    GuardsentDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Alterar PIN parental") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(GuardsentDesign.dialogGap)) {
                Text("Ao alterar o PIN, o código de recuperação anterior e a biometria parental serão desativados.")
                SecretPinField(old, { old = it }, "PIN atual", !busy)
                SecretPinField(new, { new = it }, "Novo PIN", !busy)
                SecretPinField(confirmation, { confirmation = it }, "Confirmar novo PIN", !busy,
                    isError = confirmation.isNotEmpty() && new != confirmation)
                if (confirmation.isNotEmpty() && new != confirmation) {
                    Text("Os PINs ainda não coincidem.", color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall)
                }
                if (message.isNotBlank()) StateNotice(message, error = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (busy || new != confirmation) return@TextButton
                val previous = old.toCharArray(); val replacement = new.toCharArray()
                old = ""; new = ""; confirmation = ""; busy = true
                scope.launch {
                    try {
                        message = pinMessage(runtime.changePin(previous, replacement))
                        if (message.isBlank()) onDismiss()
                    } finally { previous.fill('\u0000'); replacement.fill('\u0000'); busy = false }
                }
            }, enabled = !busy && old.length >= ParentPinPolicy.MIN_DIGITS && new.length >= ParentPinPolicy.MIN_DIGITS && new == confirmation) { Text(if (busy) "Verificando…" else "Alterar") }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancelar") } }
    )
}

@Composable
private fun CreateRecoveryDialog(
    runtime: ChildRuntime,
    replacing: Boolean,
    onDismiss: () -> Unit,
    onCreated: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val code = remember { ParentRecoveryCode.generate() }
    val printed = remember(code) { code.concatToString().chunked(8).chunked(2).joinToString("\n") { it.joinToString("-") } }
    var pin by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    DisposableEffect(code) { onDispose { code.fill('\u0000') } }
    ClearPinsOnStop { pin = ""; saved = false; onDismiss() }
    GuardsentDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(if (replacing) "Substituir código" else "Código de recuperação") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(GuardsentDesign.dialogGap)) {
                Text("Anote os 32 caracteres em um lugar seguro, fora deste aparelho. O código não ficará visível depois de ativado.")
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = MaterialTheme.shapes.medium) {
                    Text(printed, modifier = Modifier.fillMaxWidth().padding(12.dp),
                        fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.titleMedium)
                }
                if (replacing) Text("O código anterior só será invalidado depois de salvar o novo.")
                Row(Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)
                    .toggleable(saved, enabled = !busy, role = Role.Checkbox, onValueChange = { saved = it }),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Checkbox(checked = saved, onCheckedChange = null, enabled = !busy)
                    Text("Guardei o código em local seguro.")
                }
                SecretPinField(pin, { pin = it; message = "" }, "PIN parental", !busy)
                if (message.isNotBlank()) StateNotice(message, error = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (busy || !saved) return@TextButton
                val entered = pin.toCharArray()
                val replacement = code.copyOf()
                pin = ""; busy = true
                scope.launch {
                    try {
                        val result = runtime.setRecovery(entered, replacement)
                        message = pinMessage(result)
                        if (result == ParentPinResult.Accepted) onCreated()
                    } finally { entered.fill('\u0000'); replacement.fill('\u0000'); busy = false }
                }
            }, enabled = saved && !busy && pin.length >= ParentPinPolicy.MIN_DIGITS) {
                Text(if (busy) "Verificando…" else "Ativar código")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancelar") } }
    )
}

private fun recoveryMessage(result: ParentPinResult): String = when (result) {
    ParentPinResult.InvalidFormat -> "Confira os 32 caracteres e o novo PIN de 6 a 12 dígitos."
    is ParentPinResult.Rejected -> if (result.retryAfterMillis > 0) "Código incorreto. Aguarde ${childTimeText(result.retryAfterMillis)}."
        else "Código incorreto. Restam ${result.remainingBeforeCooldown} tentativa(s) antes da pausa."
    else -> pinMessage(result)
}

@Composable
private fun RecoverParentPinDialog(
    runtime: ChildRuntime,
    onDismiss: () -> Unit,
    onRecovered: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    ClearPinsOnStop { code = ""; replacement = ""; confirmation = ""; onDismiss() }
    GuardsentDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Recuperar PIN parental") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(GuardsentDesign.dialogGap)) {
                Text("Use o código guardado. Ele será consumido e a biometria parental será desativada ao criar o novo PIN. Uma sessão em andamento continuará bloqueada.")
                OutlinedTextField(value = code, onValueChange = { text ->
                    code = text.filter { it in '0'..'9' || it in 'A'..'F' || it in 'a'..'f' || it == '-' || it == ' ' }.take(64)
                    message = ""
                }, label = { Text("Código de recuperação") }, singleLine = true, enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                    visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                SecretPinField(replacement, { replacement = it }, "Novo PIN", !busy)
                SecretPinField(confirmation, { confirmation = it }, "Confirmar novo PIN", !busy)
                if (message.isNotBlank()) StateNotice(message, error = true)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (busy || replacement != confirmation) return@TextButton
                val entered = code.toCharArray()
                val newPin = replacement.toCharArray()
                code = ""; replacement = ""; confirmation = ""; busy = true
                scope.launch {
                    try {
                        val result = runtime.recoverPin(entered, newPin)
                        message = recoveryMessage(result)
                        if (result == ParentPinResult.Accepted) onRecovered()
                    } finally { entered.fill('\u0000'); newPin.fill('\u0000'); busy = false }
                }
            }, enabled = !busy && code.count { it != '-' && it != ' ' } == ParentRecoveryCode.HEX_LENGTH &&
                replacement.length >= ParentPinPolicy.MIN_DIGITS && replacement == confirmation) {
                Text(if (busy) "Verificando…" else "Criar novo PIN")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Cancelar") } }
    )
}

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
