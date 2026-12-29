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
internal fun ClearPinsOnStop(clear: () -> Unit) {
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
internal fun ProtectPinScreen() {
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
internal fun SecretPinField(value: String, onChange: (String) -> Unit, label: String, enabled: Boolean = true, isError: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter { c -> c in '0'..'9' }.take(ParentPinPolicy.MAX_DIGITS)) },
        label = { Text(label) }, singleLine = true, enabled = enabled, isError = isError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        visualTransformation = PasswordVisualTransformation(),
        modifier = Modifier.fillMaxWidth()
    )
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
internal fun ChangeParentPinDialog(runtime: ChildRuntime, onDismiss: () -> Unit) {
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
internal fun CreateRecoveryDialog(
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
internal fun RecoverParentPinDialog(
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

