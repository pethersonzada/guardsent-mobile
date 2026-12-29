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

@Composable
internal fun UpdateSettingsScreen(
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
