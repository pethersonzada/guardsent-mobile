package com.guardsent.app

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Shared dimensions from Aparência and Atualizações. Material 3 supplies shape and type roles. */
internal object GuardsentDesign {
    val pageHorizontal = 20.dp
    val pageVertical = 16.dp
    val sectionGap = 16.dp
    val rowHorizontal = 16.dp
    val rowGap = 14.dp
    val cardPadding = 18.dp
    val actionHeight = 52.dp
    val selectionHeight = 64.dp
    val dialogGap = 12.dp
}

/** Filled, neutral section card, matching the selection groups in Aparência. */
@Composable
internal fun GuardsentCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        content = content
    )
}


/** The same neutral container, shape and type roles used by settings section cards. */
@Composable
internal fun GuardsentDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = title,
        text = text,
        confirmButton = confirmButton,
        dismissButton = dismissButton,
        shape = MaterialTheme.shapes.medium,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        titleContentColor = MaterialTheme.colorScheme.onSurface,
        textContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        tonalElevation = 0.dp
    )
}
