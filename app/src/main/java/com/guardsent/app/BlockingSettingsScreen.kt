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
internal fun BlockingSettingsScreen(modifier: Modifier, selectedCount: Int, ready: Boolean, degraded: Boolean, protectionActive: Boolean, connected: Boolean, monitoringStartError: Boolean, notificationGranted: Boolean, appNotificationsGranted: Boolean, navigate: (String) -> Unit, onStopMonitoring: () -> Unit, onStartMonitoring: () -> Unit) {
    Column(
                    modifier.verticalScroll(rememberScrollState())
                        .padding(horizontal = GuardsentDesign.pageHorizontal, vertical = GuardsentDesign.pageVertical),
                    verticalArrangement = Arrangement.spacedBy(GuardsentDesign.sectionGap)
                ) {
                    Text("Configurar bloqueios", modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineMedium)
                    Text("Defina quais aplicativos exigem autenticação e quando a proteção deve voltar a bloquear.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    GuardsentCard() {
                        SettingsEntry(Icons.Outlined.Apps, "Aplicativos protegidos",
                            if (selectedCount == 0) "Nenhum selecionado" else "${selectedCount} selecionado(s). Toque na engrenagem de cada aplicativo para ajustar o bloqueio.",
                            onClick = { navigate("aplicativos") })
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsEntry(Icons.Outlined.Shield, "Estado da proteção",
                            when {
                                !ready -> "Permissões essenciais pendentes"
                                degraded -> "Proteção indisponível. Revise as permissões e o monitoramento."
                                protectionActive -> "Ativa"
                                connected && selectedCount == 0 -> "Monitoramento ligado, mas nenhum aplicativo protegido"
                                else -> "Inativa. Inicie o monitoramento no Início."
                            }, onClick = { navigate("seguranca") })
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        Button(
                            onClick = {
                                when {
                                    !ready -> navigate("seguranca")
                                    connected -> onStopMonitoring()
                                    selectedCount == 0 -> navigate("aplicativos")
                                    else -> onStartMonitoring()
                                }
                            },
                            modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(min = GuardsentDesign.actionHeight)
                        ) {
                            Text(when {
                                !ready -> "Configurar permissões"
                                connected -> "Parar monitoramento"
                                selectedCount == 0 -> "Escolher aplicativos"
                                else -> "Ativar monitoramento"
                            })
                        }
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsEntry(Icons.Outlined.Timer, "Sessões infantis",
                            "Perfis, aplicativos permitidos e limite de tempo",
                            onClick = { navigate("crianca") })
                    }
                    if (monitoringStartError && !connected) StateNotice("Não foi possível iniciar o monitoramento. Revise as permissões e tente novamente.", error = true)
                    Text("Visibilidade de aplicativos", modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium)
                    GuardsentCard() {
                        SettingsEntry(Icons.Outlined.VisibilityOff, "Ocultar na Guardsent Home",
                            "Ocultação visual apenas na Guardsent Home. Alterar a tela inicial nas configurações do Android pode revelar os ícones; o bloqueio exige monitoramento ativo.",
                            onClick = { navigate("ocultar") })
                    }
                    Text("Condições para proteger", modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium)
                    GuardsentCard() {
                        SettingsEntry(Icons.Outlined.Shield, "Acesso de uso e sobreposição",
                            if (ready) "Ambos concedidos" else "Revise as permissões essenciais",
                            onClick = { navigate("seguranca") })
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                        SettingsEntry(Icons.Outlined.Info, "Avisos do monitoramento",
                            if (notificationGranted) "Disponíveis" else if (appNotificationsGranted) "Notificações autorizadas. Revise o canal Monitoramento Guardsent." else "Indisponíveis. Revise as notificações.",
                            onClick = { navigate("seguranca") })
                    }
                    Text("Proteção de conteúdo", modifier = Modifier.semantics { heading() },
                        style = MaterialTheme.typography.titleMedium)
                    GuardsentCard() {
                        Column(Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Filtrar conteúdo adulto", style = MaterialTheme.typography.titleMedium)
                            Text("Ainda indisponível. Bloquear aplicativos não filtra sites ou conteúdo dentro deles. A filtragem de rede exigirá consentimento e configuração próprios.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Estado: não ativado", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
}
