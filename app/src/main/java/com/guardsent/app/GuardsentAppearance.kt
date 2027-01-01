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

internal data class AppearancePalette(val id: String, val label: String, val accent: Color)

internal val appearancePalettes = listOf(
    AppearancePalette("violeta", "Violeta", Color(0xFF6244B5)),
    AppearancePalette("azul", "Azul", Color(0xFF245DAB)),
    AppearancePalette("verde", "Verde", Color(0xFF216B50)),
    AppearancePalette("terracota", "Terracota", Color(0xFF99452D)),
    AppearancePalette("grafite", "Grafite", Color(0xFF505B68))
)

internal fun appearancePalette(id: String?): AppearancePalette =
    appearancePalettes.firstOrNull { it.id == id } ?: appearancePalettes.first()

internal fun appearanceDark(mode: String?, systemDark: Boolean): Boolean =
    when (mode) { "light" -> false; "dark" -> true; else -> systemDark }

internal fun appearanceModeLabel(mode: String): String =
    when (mode) { "light" -> "Claro"; "dark" -> "Escuro"; else -> "Sistema" }

internal fun guardsentColors(dark: Boolean, accent: Color): ColorScheme {
    val primary = if (dark) lerp(accent, Color.White, 0.65f) else accent
    val secondary = lerp(primary, if (dark) Color(0xFFD1D5DB) else Color(0xFF41464E), 0.55f)
    val container = if (dark) lerp(accent, Color.Black, 0.55f) else lerp(accent, Color.White, 0.85f)
    val onAccent = if (dark) Color(0xFF151515) else Color.White
    val onContainer = if (dark) Color(0xFFF4F4F5) else Color(0xFF17191C)
    return if (dark) darkColorScheme(
        primary = primary, onPrimary = onAccent, primaryContainer = container, onPrimaryContainer = onContainer,
        secondary = secondary, onSecondary = onAccent, secondaryContainer = container, onSecondaryContainer = onContainer,
        tertiary = secondary, onTertiary = onAccent, tertiaryContainer = container, onTertiaryContainer = onContainer,
        background = Color(0xFF121316), onBackground = Color(0xFFF0F1F3),
        surface = Color(0xFF1B1D21), onSurface = Color(0xFFF0F1F3),
        surfaceVariant = Color(0xFF292D33), onSurfaceVariant = Color(0xFFC4C8CF),
        surfaceDim = Color(0xFF121316), surfaceBright = Color(0xFF34373D),
        surfaceContainerLowest = Color(0xFF101114), surfaceContainerLow = Color(0xFF191B1F),
        surfaceContainer = Color(0xFF202227), surfaceContainerHigh = Color(0xFF292C31),
        surfaceContainerHighest = Color(0xFF32353B),
        outline = Color(0xFF9299A3), outlineVariant = Color(0xFF41464E),
        inversePrimary = accent, inverseSurface = Color(0xFFE5E7EB), inverseOnSurface = Color(0xFF24272C),
        surfaceTint = primary
    ) else lightColorScheme(
        primary = primary, onPrimary = onAccent, primaryContainer = container, onPrimaryContainer = onContainer,
        secondary = secondary, onSecondary = onAccent, secondaryContainer = container, onSecondaryContainer = onContainer,
        tertiary = secondary, onTertiary = onAccent, tertiaryContainer = container, onTertiaryContainer = onContainer,
        background = Color(0xFFF7F8FA), onBackground = Color(0xFF17191C),
        surface = Color.White, onSurface = Color(0xFF17191C),
        surfaceVariant = Color(0xFFE7E9ED), onSurfaceVariant = Color(0xFF4C535D),
        surfaceDim = Color(0xFFE0E3E8), surfaceBright = Color.White,
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF9FAFB),
        surfaceContainer = Color(0xFFF1F3F6), surfaceContainerHigh = Color(0xFFE9ECF0),
        surfaceContainerHighest = Color(0xFFE1E5EA),
        outline = Color(0xFF717882), outlineVariant = Color(0xFFD0D4DB),
        inversePrimary = lerp(accent, Color.White, 0.65f), inverseSurface = Color(0xFF282B31), inverseOnSurface = Color(0xFFF1F3F6),
        surfaceTint = primary
    )
}

@Composable
internal fun GuardsentSavedAppearance(systemBarsDark: Boolean? = null, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)
    val dark = appearanceDark(prefs.getString("theme", "system"), isSystemInDarkTheme())
    val palette = appearancePalette(prefs.getString("palette", "violeta"))
    ApplySystemBarContrast(systemBarsDark ?: dark)
    MaterialTheme(colorScheme = guardsentColors(dark, palette.accent), content = content)
}

@Composable
internal fun ApplySystemBarContrast(dark: Boolean) {
    val activity = LocalActivity.current
    SideEffect {
        activity?.let {
            WindowCompat.getInsetsController(it.window, it.window.decorView).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
}

@Composable
internal fun AppearanceScreen(
    modifier: Modifier,
    theme: String,
    palette: String,
    dark: Boolean,
    onThemeChange: (String) -> Unit,
    onPaletteChange: (String) -> Unit
) {
    Column(
        modifier.verticalScroll(rememberScrollState()).padding(horizontal = GuardsentDesign.pageHorizontal, vertical = GuardsentDesign.pageVertical),
        verticalArrangement = Arrangement.spacedBy(GuardsentDesign.sectionGap)
    ) {
        Text("Aparência", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.semantics { heading() })
        Text("As alterações são aplicadas imediatamente.", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(
            modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        ) {
            Row(Modifier.padding(GuardsentDesign.cardPadding), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(GuardsentDesign.rowGap)) {
                Icon(Icons.Outlined.Brush, contentDescription = null, modifier = Modifier.size(28.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Prévia da aparência", style = MaterialTheme.typography.titleMedium)
                    Text("${appearanceModeLabel(theme)} · ${appearancePalette(palette).label}",
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Text("Modo", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        GuardsentCard() {
            Column(Modifier.fillMaxWidth().selectableGroup()) {
                listOf("system" to Icons.Outlined.BrightnessAuto, "light" to Icons.Outlined.LightMode, "dark" to Icons.Outlined.DarkMode).forEachIndexed { index, (value, icon) ->
                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 60.dp)
                            .background(if (theme == value) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                            .selectable(selected = theme == value, onClick = { onThemeChange(value) }, role = Role.RadioButton)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(GuardsentDesign.rowGap)
                    ) {
                        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(appearanceModeLabel(value), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        RadioButton(selected = theme == value, onClick = null)
                    }
                }
            }
        }
        Text("Paleta de cores", style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text("Escolha a cor usada nos destaques e controles.", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        GuardsentCard() {
            Column(Modifier.fillMaxWidth().selectableGroup()) {
                appearancePalettes.forEachIndexed { index, option ->
                    if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    val preview = remember(dark, option) { guardsentColors(dark, option.accent) }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 68.dp)
                            .background(if (palette == option.id) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                            .selectable(selected = palette == option.id, onClick = { onPaletteChange(option.id) }, role = Role.RadioButton)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            Surface(color = preview.primary, shape = MaterialTheme.shapes.small, modifier = Modifier.size(24.dp)) {}
                            Surface(color = preview.primaryContainer, shape = MaterialTheme.shapes.small, modifier = Modifier.size(24.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, preview.outlineVariant)) {}
                        }
                        Text(option.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        RadioButton(selected = palette == option.id, onClick = null)
                    }
                }
            }
        }
    }
}

