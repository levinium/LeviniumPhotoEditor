package com.levinium.photoeditor.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.levinium.photoeditor.GalleryTab
import com.levinium.photoeditor.GalleryViewModel
import com.levinium.photoeditor.io.MediaAccess
import com.levinium.photoeditor.io.MediaFolder
import com.levinium.photoeditor.io.MediaImage
import com.levinium.photoeditor.io.Thumbnails

private val PHOTO_CELL = 104.dp
private val FOLDER_CELL = 160.dp

/** What the start screen can ask the activity to do. */
class GalleryActions(
    val openPhoto: (Uri) -> Unit,
    val askAccess: () -> Unit,
    val pickWithSystem: () -> Unit,
    val browseFiles: () -> Unit,
)

/** The start screen: recent photos and folders, tap one to edit it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(vm: GalleryViewModel, actions: GalleryActions, modifier: Modifier = Modifier) {
    var menuOpen by remember { mutableStateOf(false) }
    var aboutOpen by remember { mutableStateOf(false) }
    val folder = vm.openFolder
    BackHandler(enabled = folder != null) { vm.open(null) }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(folder?.name ?: "Levinium Photo Editor", maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                navigationIcon = {
                    if (folder != null) {
                        IconButton(onClick = { vm.open(null) }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "All folders")
                        }
                    }
                },
                actions = {
                    IconButton(onClick = actions.browseFiles) {
                        Icon(Icons.Filled.FolderOpen, contentDescription = "Browse files")
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("Pick with Android's photo picker") },
                                onClick = {
                                    menuOpen = false
                                    actions.pickWithSystem()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("About") },
                                onClick = {
                                    menuOpen = false
                                    aboutOpen = true
                                },
                            )
                        }
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when {
                vm.access == MediaAccess.NONE -> NoAccess(actions)
                folder != null -> PhotoGrid(vm.openFolderImages, actions.openPhoto, partialBanner(vm, actions))
                else -> {
                    PrimaryTabRow(selectedTabIndex = vm.tab.ordinal) {
                        GalleryTab.entries.forEach { t ->
                            Tab(selected = vm.tab == t, onClick = { vm.pickTab(t) }, text = { Text(t.label) })
                        }
                    }
                    when {
                        vm.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
                        vm.images.isEmpty() -> Empty(actions, vm.access == MediaAccess.PARTIAL)
                        vm.tab == GalleryTab.RECENT ->
                            PhotoGrid(vm.images, actions.openPhoto, partialBanner(vm, actions))
                        else -> FolderGrid(vm.folders, vm::open, partialBanner(vm, actions))
                    }
                }
            }
        }
    }

    if (aboutOpen) AboutDialog(onDismiss = { aboutOpen = false })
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
private fun PhotoGrid(images: List<MediaImage>, onOpen: (Uri) -> Unit, header: (@Composable () -> Unit)?) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(PHOTO_CELL),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        header?.let { h -> item(span = { GridItemSpan(maxLineSpan) }) { h() } }
        items(images, key = { it.id }) { img ->
            Thumb(img, PHOTO_CELL, Modifier.aspectRatio(1f).clickable { onOpen(img.uri) })
        }
        item(span = { GridItemSpan(maxLineSpan) }) { NavBarSpace() }
    }
}

@Composable
private fun NavBarSpace() {
    Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
}

@Composable
private fun FolderGrid(
    folders: List<MediaFolder>,
    onOpen: (MediaFolder) -> Unit,
    header: (@Composable () -> Unit)?,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(FOLDER_CELL),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        header?.let { h -> item(span = { GridItemSpan(maxLineSpan) }) { h() } }
        items(folders, key = { it.id }) { f ->
            Column(Modifier.clip(RoundedCornerShape(12.dp)).clickable { onOpen(f) }) {
                Thumb(f.cover, FOLDER_CELL, Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)))
                Text(
                    f.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp, start = 2.dp),
                )
                Text(
                    if (f.count == 1) "1 photo" else "${f.count} photos",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 2.dp),
                )
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { NavBarSpace() }
    }
}

@Composable
private fun Thumb(image: MediaImage, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val bitmap by produceState(Thumbnails.cached(image, px), image.id, px) {
        value = Thumbnails.load(context, image, px)
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        bitmap?.let {
            Image(
                it.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun NoAccess(actions: GalleryActions) {
    CenteredMessage(
        title = "See your photos here",
        body = "Allow access to your photos to browse them by folder and open one to edit. " +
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
