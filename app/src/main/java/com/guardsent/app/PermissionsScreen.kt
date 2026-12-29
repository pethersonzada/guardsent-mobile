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
internal fun PermissionsScreen(modifier: Modifier, usageGranted: Boolean, overlayGranted: Boolean, ready: Boolean, degraded: Boolean, notificationGranted: Boolean, childNotificationsAllowed: Boolean, appNotificationsGranted: Boolean, guideStep: PermissionGuideStep, permissionSettingsError: Boolean, notificationSettingsError: Boolean, onResumeGuide: () -> Unit, openPermissionSettings: (Intent) -> Unit, openNotificationSettings: () -> Unit, onNotificationSettingsError: (Boolean) -> Unit) {
    val context = LocalContext.current
    Column(
                    modifier.verticalScroll(rememberScrollState())
                        .padding(horizontal = GuardsentDesign.pageHorizontal, vertical = GuardsentDesign.pageVertical),
                    verticalArrangement = Arrangement.spacedBy(GuardsentDesign.sectionGap)
                ) {
                    Text("Segurança e permissões", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                    Text("Acesso essencial", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    val grantedCount = listOf(usageGranted, overlayGranted).count { it }
                    Text("$grantedCount de 2 permissões essenciais concedidas",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LinearProgressIndicator(progress = { grantedCount / 2f }, modifier = Modifier.fillMaxWidth())
                    if (degraded) StateNotice("A proteção está indisponível. Revise as permissões e o monitoramento.", error = true)
                    if (!ready) {
                        Text("Conceda acesso de uso e sobreposição para ativar o bloqueio.",
                            style = MaterialTheme.typography.bodySmall)
                    } else if (!notificationGranted) {
                        Text("O bloqueio está disponível. Revise as notificações para receber avisos.",
                            style = MaterialTheme.typography.bodySmall)
                    }
                    if (guideStep != PermissionGuideStep.COMPLETE) {
                        androidx.compose.material3.OutlinedButton(onClick = {
                            onResumeGuide()
                        }, modifier = Modifier.fillMaxWidth().heightIn(min = GuardsentDesign.actionHeight)) {
                            Text("Retomar guia de permissões")
                        }
                    }
                    if (permissionSettingsError) {
                        StateNotice("Não foi possível abrir a configuração. Revise as permissões nos Ajustes do Android.", error = true)
                    }
                    PermissionActionRow(
                        title = "Dados de uso",
                        subtitle = "Detecta aplicativos abertos",
                        granted = usageGranted,
                        onClick = { openPermissionSettings(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                    )
                    PermissionActionRow(
                        title = "Sobreposição",
                        subtitle = "Mostra a tela de bloqueio",
                        granted = overlayGranted,
                        onClick = {
                            openPermissionSettings(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, android.net.Uri.parse("package:" + context.packageName)))
                        }
                    )
                    Text("Notificações opcionais", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        PermissionActionRow(
                            title = "Permissão de notificações",
                            subtitle = "Autoriza o aplicativo a publicar avisos",
                            granted = appNotificationsGranted,
                            onClick = { openNotificationSettings() }
                        )
                    }
                    val monitoringHealth = readNotificationHealth(context, UsageGuardService.CHANNEL)
                    val childHealth = readNotificationHealth(context, ChildRuntime.CHANNEL)
                    fun statusLabel(health: NotificationHealth): String = when (health) {
                        NotificationHealth.AVAILABLE -> "Ativos"
                        NotificationHealth.APP_BLOCKED -> "App bloqueado"
                        NotificationHealth.CHANNEL_BLOCKED -> "Canal bloqueado"
                        NotificationHealth.GROUP_BLOCKED -> "Grupo bloqueado"
                        NotificationHealth.UNAVAILABLE -> "Não verificado"
                    }
                    PermissionActionRow(
                        title = "Avisos de monitoramento",
                        subtitle = "Canal de avisos sobre a proteção",
                        granted = monitoringHealth.available,
                        grantedLabel = "Ativos",
                        pendingLabel = statusLabel(monitoringHealth),
                        onClick = { openNotificationSettings() }
                    )
                    PermissionActionRow(
                        title = "Avisos do modo criança",
                        subtitle = "Canal de lembretes de tempo",
                        granted = childHealth.available,
                        grantedLabel = "Ativos",
                        pendingLabel = statusLabel(childHealth),
                        onClick = { openNotificationSettings() }
                    )
                    run {
                        if (notificationSettingsError) {
                            StateNotice("Não foi possível abrir as notificações diretamente. Tente os detalhes do aplicativo.", error = true)
                            Button(onClick = {
                                try {
                                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        android.net.Uri.parse("package:" + context.packageName)))
                                    onNotificationSettingsError(false)
                                } catch (_: Exception) {
                                    onNotificationSettingsError(true)
                                }
                            }) { Text("Abrir detalhes do Guardsent") }
                        }
                    }
                    Text("Segurança do dispositivo", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    GuardsentCard() {
                        Column(Modifier.padding(GuardsentDesign.cardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Biometria e PIN do dispositivo", style = MaterialTheme.typography.titleMedium)
                            Text("Use sua biometria ou senha do Android para acessar a Guardsent.")
                        }
                    }
                    GuardsentCard() {
                        Column(Modifier.padding(GuardsentDesign.cardPadding), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(Icons.Outlined.Shield, contentDescription = null)
                            Text("Desinstalação e limites de proteção", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                            Text("A Guardsent exige autenticação para acessar suas configurações, mas não pode exigir biometria ou PIN antes de ser desinstalada pelo Android.")
                            Text("Quem tem acesso às configurações do dispositivo pode remover a Guardsent ou revogar suas permissões. Nesses casos, o monitoramento deixa de funcionar.")
                            Text("Para supervisão familiar, configure os recursos oficiais de controle parental do Android. A Guardsent não interfere na tela de desinstalação do sistema.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
}
