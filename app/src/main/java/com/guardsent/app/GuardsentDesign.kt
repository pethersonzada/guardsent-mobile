package com.guardsent.app

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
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
