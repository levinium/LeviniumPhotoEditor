package com.levinium.photoeditor.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.levinium.photoeditor.StepNote
import kotlinx.coroutines.delay

private const val NOTE_MS = 1600L
private const val DIM_ALPHA = 0.38f
private const val UNDONE_ALPHA = 0.55f

/** An icon button that also answers a long press; [dimmed] greys it while it stays pressable. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LongPressIconButton(
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    enabled: Boolean,
    dimmed: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val color = LocalContentColor.current
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .combinedClickable(enabled = enabled, role = Role.Button, onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center,
    ) {
        val faded = !enabled || dimmed
        CompositionLocalProvider(LocalContentColor provides if (faded) color.copy(alpha = DIM_ALPHA) else color) {
            content()
        }
    }
}

/** "Undo: Arrow" for a moment over the photo, so an undo of something off screen is not silent. */
@Composable
fun StepNoteBanner(note: StepNote?, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(note?.seq) {
        if (note == null) return@LaunchedEffect
        visible = true
        delay(NOTE_MS)
        visible = false
    }
    AnimatedVisibility(visible && note != null, modifier, enter = fadeIn(), exit = fadeOut()) {
        Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.inverseSurface,
            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        ) {
            Text(note?.text.orEmpty(), Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        }
    }
}

/**
 * Every step of the edit, oldest first under "Original". Tapping one goes back or forward to
 * just after it; steps past the current one stay listed, as redo keeps them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistorySheet(steps: List<String>, applied: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val list = rememberLazyListState(initialFirstVisibleItemIndex = maxOf(0, applied - 3))
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            "Edit history",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        Text(
            "Tap a step to go back to just after it. Later steps stay here until you make a new edit.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        LazyColumn(state = list, modifier = Modifier.navigationBarsPadding().padding(vertical = 8.dp)) {
            items(steps.size + 1) { i ->
                HistoryRow(
                    label = if (i == 0) "Original" else "$i. ${steps[i - 1]}",
                    current = i == applied,
                    undone = i > applied,
                    onClick = { onPick(i) },
                )
            }
        }
    }
}

@Composable
private fun HistoryRow(label: String, current: Boolean, undone: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val bg = if (current) colors.secondaryContainer else colors.surfaceContainerLow
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(onClick = onClick)
            .height(48.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(32.dp)) {
            if (current) Icon(Icons.Filled.Check, contentDescription = "Current")
        }
        Text(
            if (undone) "$label (undone)" else label,
            fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
            color = if (undone) LocalContentColor.current.copy(alpha = UNDONE_ALPHA) else LocalContentColor.current,
        )
    }
}
