package com.levinium.photos.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.levinium.photos.GalleryTab
import com.levinium.photos.GalleryViewModel
import com.levinium.photos.Removal
import com.levinium.photos.io.MediaAccess

/** The start screen: recent photos, folders and the trash. Tap a photo to view it, hold to select. */
@Composable
fun GalleryScreen(vm: GalleryViewModel, actions: GalleryActions, modifier: Modifier = Modifier) {
    val selecting = vm.selectedIds.isNotEmpty()
    val folder = vm.openFolder
    BackHandler(enabled = vm.back != null) { vm.back?.invoke() }
    // Each place keeps its own scroll position.
    val places = rememberSaveableStateHolder()
    val banner = partialBanner(vm, actions)
    val photos = @Composable { header: (@Composable () -> Unit)? ->
        PhotoGrid(
            vm.shown,
            vm.selectedIds,
            onTap = vm::tap,
            onHold = vm::toggle,
            header = header,
        )
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            if (selecting) {
                SelectionBar(
                    vm.selected,
                    inTrash = vm.trashOpen,
                    onClear = { vm.select(emptyList()) },
                    onSelectAll = { vm.select(vm.shown) },
                    actions,
                )
            } else {
                GalleryBar(
                    title = vm.placeName ?: "Levinium Photos",
                    onBack = vm.back,
                    onTrash = { vm.openTrash(true) }.takeIf { vm.offersTrash },
                    actions,
                )
            }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when {
                vm.access == MediaAccess.NONE -> NoAccess(actions)
                vm.trashOpen -> if (vm.shown.isEmpty()) TrashEmpty() else photos {
                    TrashNote(onEmpty = { actions.remove(vm.shown, Removal.FOREVER) }.takeUnless { selecting })
                }
                folder != null -> places.SaveableStateProvider("folder ${folder.id}") { photos(banner) }
                else -> {
                    Tabs(vm.tab, vm::pickTab)
                    when {
                        vm.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                        vm.images.isEmpty() -> Empty(actions, vm.access == MediaAccess.PARTIAL)
                        else -> places.SaveableStateProvider(vm.tab.name) {
                            when (vm.tab) {
                                GalleryTab.RECENT -> photos(banner)
                                GalleryTab.FOLDERS -> FolderGrid(vm.folders, vm::open, header = banner)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Tabs(current: GalleryTab, onPick: (GalleryTab) -> Unit) {
    PrimaryTabRow(selectedTabIndex = current.ordinal) {
        GalleryTab.entries.forEach { t ->
            Tab(selected = current == t, onClick = { onPick(t) }, text = { Text(t.label) })
        }
    }
}

/** On "Select photos" access, a line saying so above the grid, with a way to pick more. */
private fun partialBanner(vm: GalleryViewModel, actions: GalleryActions): (@Composable () -> Unit)? =
    if (vm.access != MediaAccess.PARTIAL) {
        null
    } else {
        {
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Showing only the photos you chose.",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = actions.askAccess) { Text("Change") }
            }
        }
    }

@Composable
private fun TrashNote(onEmpty: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "Android deletes these for good after about 30 days. Tap photos to restore them.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        // Off while selecting, when Delete in the top bar takes only the ticked photos.
        FilledTonalButton(onClick = { onEmpty?.invoke() }, enabled = onEmpty != null) {
            Icon(
                Icons.Filled.DeleteForever,
                contentDescription = null,
                modifier = Modifier.size(ButtonDefaults.IconSize),
            )
            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
            Text("Empty trash")
        }
    }
}

@Composable
private fun TrashEmpty() = CenteredMessage("The trash is empty", "Photos you delete stay here for about 30 days.") {}

@Composable
private fun NoAccess(actions: GalleryActions) {
    CenteredMessage(
        title = "See your photos here",
        body = "Allow access to your photos to browse, share and edit them. " +
            "They stay on this phone: the app has no network permission.",
    ) {
        Button(onClick = actions.askAccess) { Text("Allow access") }
        OutlinedButton(onClick = actions.pickWithSystem) { Text("Pick one photo instead") }
        OutlinedButton(onClick = actions.browseFiles) { Text("Browse files") }
    }
}

@Composable
private fun Empty(actions: GalleryActions, partial: Boolean) {
    CenteredMessage(
        title = "No photos",
        body = if (partial) {
            "You have not chosen any photos to show here yet."
        } else {
            "There are no photos on this phone yet."
        },
    ) {
        if (partial) Button(onClick = actions.askAccess) { Text("Choose photos") }
        OutlinedButton(onClick = actions.browseFiles) { Text("Browse files") }
    }
}

@Composable
private fun CenteredMessage(title: String, body: String, buttons: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) {
        Column(
            Modifier.widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(56.dp))
            Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(body, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            buttons()
        }
    }
}
