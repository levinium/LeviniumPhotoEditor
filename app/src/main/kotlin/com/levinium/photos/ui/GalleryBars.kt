package com.levinium.photos.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import com.levinium.photos.Removal
import com.levinium.photos.io.MediaImage

/** The gallery's top bar: where you are, the way back, and the menu. A null way is not offered. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryBar(
    title: String,
    onBack: (() -> Unit)?,
    onTrash: (() -> Unit)?,
    actions: GalleryActions,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var aboutOpen by remember { mutableStateOf(false) }

    @Composable
    fun Entry(text: String, onClick: () -> Unit) = DropdownMenuItem(
        text = { Text(text) },
        onClick = {
            menuOpen = false
            onClick()
        },
    )

    TopAppBar(
        modifier = modifier,
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            onBack?.let { BarButton(Icons.AutoMirrored.Filled.ArrowBack, "Back", it) }
        },
        actions = {
            BarButton(Icons.Filled.FolderOpen, "Browse files", actions.browseFiles)
            Box {
                BarButton(Icons.Filled.MoreVert, "More options") { menuOpen = true }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    onTrash?.let { Entry("Trash", it) }
                    Entry("Pick with Android's photo picker", actions.pickWithSystem)
                    Entry("About") { aboutOpen = true }
                }
            }
        },
    )
    if (aboutOpen) AboutDialog(onDismiss = { aboutOpen = false })
}

/** Replaces the top bar while photos are [selected]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectionBar(
    selected: List<MediaImage>,
    inTrash: Boolean,
    onClear: () -> Unit,
    onSelectAll: () -> Unit,
    actions: GalleryActions,
    modifier: Modifier = Modifier,
) {
    TopAppBar(
        modifier = modifier,
        title = { Text("${selected.size} selected") },
        navigationIcon = { BarButton(Icons.Filled.Close, "Stop selecting", onClear) },
        actions = {
            BarButton(Icons.Filled.SelectAll, "Select all", onSelectAll)
            if (inTrash) {
                BarButton(Icons.Filled.RestoreFromTrash, "Restore") { actions.remove(selected, Removal.RESTORE) }
                BarButton(Icons.Filled.DeleteForever, "Delete for good") {
                    actions.remove(selected, Removal.FOREVER)
                }
            } else {
                BarButton(Icons.Filled.Share, "Share") { actions.share(selected) }
                BarButton(Icons.Filled.Delete, "Delete") { actions.remove(selected, Removal.TRASH) }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
        ),
    )
}

@Composable
private fun BarButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick) { Icon(icon, contentDescription = label) }
}

/** Android 10 and older have no trash, so the app asks before deleting [count] photos for good. */
@Composable
fun DeleteDialog(count: Int, onDelete: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (count == 1) "Delete this photo?" else "Delete $count photos?") },
        text = { Text("This version of Android has no trash, so this cannot be undone.") },
        confirmButton = {
            Button(
                onClick = onDelete,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) { Text("Delete") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
