package com.guardsent.app

import android.text.format.DateFormat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.guardsent.app.child.ChildSessionResult
import com.guardsent.app.child.childSessionNeedsManagement
import com.guardsent.app.child.childTimeText
import kotlinx.coroutines.delay
import java.util.Date
import java.util.Locale

// A dark translucent layer guarantees legible controls even over pale wallpapers.
// The wallpaper itself stays owned by Android; no image is copied or replaced.
private val WallpaperScrim = Color.Black.copy(alpha = 0.56f)
private val LauncherGlass = Color.White.copy(alpha = 0.16f)
private val LauncherSecondary = Color.White.copy(alpha = 0.88f)

@Composable
internal fun GuardHomeScreen(
    apps: List<LaunchableApp>,
    hidden: Set<String>,
    childState: ChildSessionResult,
    monitoring: Boolean,
    openApp: (String) -> Boolean,
    openGuardsent: () -> Unit,
    changeHome: () -> Unit,
    roleHeld: Boolean = true
) {
    var search by remember { mutableStateOf("") }
    var launchError by remember { mutableStateOf(false) }
    val visible = remember(apps, hidden, search) { filterHomeApps(apps, hidden, search) }
    val childActive = childSessionNeedsManagement(childState)
    Scaffold(
        containerColor = WallpaperScrim,
        contentColor = Color.White,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { insets ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(insets)
            .padding(horizontal = GuardsentDesign.pageHorizontal)) {
            val compact = maxHeight < 520.dp
            val columns = when {
                maxWidth < 300.dp -> 3
                maxWidth >= 600.dp -> 6
                else -> 4
            }
            Column(Modifier.fillMaxSize().padding(top = 12.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (!compact && search.isBlank()) {
                    LauncherClock()
                    if (childActive) ChildSessionIndicator(childState, monitoring)
                    if (!roleHeld) LauncherMessage("A Guardsent Home não está definida como tela inicial padrão.")
                }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.Bottom)
                ) {
                    if (compact && search.isBlank()) item(span = { GridItemSpan(maxLineSpan) }) {
                        LauncherClock(compact = true)
                    }
                    if (compact && childActive) item(span = { GridItemSpan(maxLineSpan) }) {
                        ChildSessionIndicator(childState, monitoring)
                    }
                    if (compact && !roleHeld && search.isBlank()) item(span = { GridItemSpan(maxLineSpan) }) {
                        LauncherMessage("A Guardsent Home não está definida como tela inicial padrão.")
                    }
                    if (launchError) item(span = { GridItemSpan(maxLineSpan) }) {
                        LauncherMessage("Não foi possível abrir o aplicativo. Tente novamente.")
                    }
                    if (visible.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                        LauncherMessage(if (search.isBlank()) "Nenhum aplicativo disponível."
                            else "Nenhum aplicativo encontrado. Tente outra busca.")
                    }
                    items(visible, key = { it.packageName }) { app ->
                        LauncherAppTile(app) { launchError = !openApp(app.packageName) }
                    }
                }
                LauncherSearchBar(search, { search = it; launchError = false }, openGuardsent, childActive)
                if (childState == ChildSessionResult.Idle || childState is ChildSessionResult.Running) {
                    TextButton(onClick = changeHome, modifier = Modifier.align(Alignment.CenterHorizontally),
                        colors = ButtonDefaults.textButtonColors(contentColor = LauncherSecondary)) {
                        Text(if (childState is ChildSessionResult.Running) "Trocar tela inicial com PIN"
                            else "Trocar tela inicial")
                    }
                }
            }
        }
    }
}

@Composable
private fun LauncherClock(compact: Boolean = false) {
    val context = LocalContext.current
    // Format on every tick to respect locale, timezone and the system's 12/24-hour preference.
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000L)
        }
    }
    val date = Date(now)
    val locale = Locale.getDefault()
    val pattern = DateFormat.getBestDateTimePattern(locale, "EEEE d MMMM")
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(DateFormat.getTimeFormat(context).format(date),
            color = Color.White,
            fontSize = if (compact) 40.sp else 64.sp,
            fontWeight = FontWeight.Light,
            lineHeight = if (compact) 48.sp else 72.sp,
            modifier = Modifier.semantics { heading() })
        Text(java.text.SimpleDateFormat(pattern, locale).format(date),
            style = MaterialTheme.typography.titleMedium, color = LauncherSecondary)
    }
}

@Composable
private fun ChildSessionIndicator(state: ChildSessionResult, monitoring: Boolean) {
    val session = (state as? ChildSessionResult.Running)?.session
    val remaining = when {
        session == null -> "Sessão indisponível"
        session.unlimited -> "Sem limite de tempo"
        session.expired -> "Tempo encerrado"
        else -> "${childTimeText(session.remainingMillis)} restantes"
    }
    Surface(color = LauncherGlass, contentColor = Color.White, shape = RoundedCornerShape(24.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))) {
        Column(Modifier.fillMaxWidth().padding(GuardsentDesign.cardPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Modo criança", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text(remaining, modifier = Modifier.weight(1.2f), textAlign = TextAlign.End,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            session?.remainingFraction?.let { fraction ->
                val animated by animateFloatAsState(fraction, label = "Tempo restante")
                LinearProgressIndicator(progress = { animated }, modifier = Modifier.fillMaxWidth().height(5.dp),
                    color = Color.White, trackColor = Color.White.copy(alpha = 0.24f))
            }
            if (session == null) Text("Peça ajuda ao responsável.", style = MaterialTheme.typography.bodySmall)
            if (!monitoring) Text("Monitoramento externo interrompido", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun LauncherAppTile(app: LaunchableApp, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().heightIn(min = 86.dp)
        .clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = onClick)
        .padding(vertical = 4.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HomeAppIcon(app.packageName, 58)
        Text(app.label, color = Color.White, style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun LauncherMessage(message: String) {
    Surface(shape = MaterialTheme.shapes.medium, color = Color.Black.copy(alpha = 0.55f),
        contentColor = Color.White) {
        Text(message, modifier = Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun LauncherSearchBar(search: String, onSearch: (String) -> Unit, openGuardsent: () -> Unit, childActive: Boolean) {
    Surface(shape = RoundedCornerShape(32.dp), color = LauncherGlass, contentColor = Color.White) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            BasicTextField(
                value = search, onValueChange = onSearch, modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { contentDescription = "Buscar aplicativos" },
                singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = Color.White),
                cursorBrush = SolidColor(Color.White),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                        if (search.isEmpty()) Text("Buscar apps", color = LauncherSecondary,
                            style = MaterialTheme.typography.bodyLarge)
                        inner()
                    }
                }
            )
            if (search.isNotEmpty()) IconButton(onClick = { onSearch("") }) {
                Icon(Icons.Outlined.Close, contentDescription = "Limpar pesquisa")
            }
            IconButton(onClick = openGuardsent) {
                Icon(Icons.Outlined.Shield, contentDescription = if (childActive) "Gerenciar sessão" else "Guardsent")
            }
        }
    }
}
