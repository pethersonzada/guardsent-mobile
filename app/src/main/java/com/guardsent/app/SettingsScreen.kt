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
internal fun SettingsScreen(modifier: Modifier, ready: Boolean, degraded: Boolean, connected: Boolean, notificationGranted: Boolean, appNotificationsGranted: Boolean, theme: String, paletteLabel: String, versionName: String, navigate: (String) -> Unit) {
    val context = LocalContext.current
    Column(
                    modifier.verticalScroll(rememberScrollState())
                        .padding(horizontal = GuardsentDesign.pageHorizontal, vertical = GuardsentDesign.pageVertical),
                    verticalArrangement = Arrangement.spacedBy(GuardsentDesign.sectionGap)
                ) {
                    Text("Ajustes", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
                    Text("Gerencie o bloqueio, o modo criança e as preferências do aplicativo.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    StateNotice(when {
                        !ready -> "Proteção aguardando permissões essenciais."
                        degraded -> "Monitoramento com falha. Verifique Segurança e permissões."
                        connected -> "Monitoramento em execução."
                        else -> "Monitoramento parado. Ative-o na tela Início."
                    }, error = !ready || degraded)
                    Text("Proteção e acesso", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    GuardsentCard() {
                        SettingsEntry(Icons.Outlined.Apps, "Configurar bloqueios",
                            "Aplicativos, reautenticação, sessões e conteúdo", onClick = { navigate("bloqueios") })
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsEntry(Icons.Outlined.Shield, "Segurança e permissões",
                            if (!ready) "Permissões essenciais pendentes" else if (!notificationGranted && appNotificationsGranted) "Revise o canal de monitoramento" else if (!notificationGranted) "Avisos indisponíveis" else "Permissões e avisos disponíveis",
                            onClick = { navigate("seguranca") })
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsEntry(Icons.Outlined.Timer, "Modo criança",
                            "Sessões temporárias e PIN parental", onClick = { navigate("crianca") })
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsEntry(Icons.Outlined.VisibilityOff, "Ocultar aplicativos",
                            "Tela inicial opcional da Guardsent", onClick = { navigate("ocultar") })
                    }
                    Text("Preferências", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    GuardsentCard() {
                        SettingsEntry(Icons.Outlined.Brush, "Aparência",
                            "${appearanceModeLabel(theme)} · ${paletteLabel}",
                            onClick = { navigate("aparencia") })
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsEntry(Icons.Outlined.Update, "Atualizações",
                            "Versão ${versionName}",
                            onClick = { navigate("atualizacoes") })
                    }
                    Text("Sobre e suporte", modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    GuardsentCard() {
                        SettingsEntry(Icons.Outlined.Info, "Perfil do desenvolvedor",
                            "Projeto independente e gratuito", external = true, onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://github.com/pethersonzada")))
                            })
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsEntry(Icons.AutoMirrored.Outlined.OpenInNew, "Código-fonte",
                            "Repositório no GitHub", external = true, onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW,
                                    android.net.Uri.parse("https://github.com/pethersonzada/guardsent-mobile")))
                            })
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsEntry(Icons.Outlined.BugReport, "Diagnóstico",
                            "Testar tela de bloqueio imersiva", onClick = {
                                context.startActivity(Intent(context, LockActivityDiagnostic::class.java))
                            })
                    }
                }
}
