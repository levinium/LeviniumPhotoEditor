package com.levinium.photos.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.levinium.photos.io.MediaFolder
import com.levinium.photos.io.MediaImage
import com.levinium.photos.io.Thumbnails

private val PHOTO_CELL = 104.dp
private val FOLDER_CELL = 160.dp

/** [images] in date order; while any are selected, each shows whether it is one of them. */
@Composable
fun PhotoGrid(
    images: List<MediaImage>,
    selectedIds: Set<Long>,
    onTap: (MediaImage) -> Unit,
    onHold: (MediaImage) -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
) {
    val selecting = selectedIds.isNotEmpty()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(PHOTO_CELL),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        header?.let { h -> item(span = { GridItemSpan(maxLineSpan) }) { h() } }
        items(images, key = { it.id }) { img ->
            val ticked = img.id in selectedIds
            Box(
                Modifier
                    .aspectRatio(1f)
                    .semantics { if (selecting) selected = ticked }
                    .combinedClickable(
                        onLongClickLabel = "Select",
                        onLongClick = { onHold(img) },
                        onClick = { onTap(img) },
                    ),
            ) {
                Thumb(img, PHOTO_CELL, Modifier.fillMaxSize(), description = "Photo")
                if (selecting) Tick(ticked)
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { NavBarSpace() }
    }
}

/** The mark on each photo while selecting: filled when ticked, with the photo dimmed. */
@Composable
private fun Tick(ticked: Boolean) {
    val shade = if (ticked) Color.Black.copy(alpha = 0.4f) else Color.Transparent
    Box(Modifier.fillMaxSize().background(shade).padding(6.dp), Alignment.TopEnd) {
        Icon(
            if (ticked) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.background(Color.Black.copy(alpha = 0.35f), CircleShape),
        )
    }
}

@Composable
private fun NavBarSpace() {
    Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
}

@Composable
fun FolderGrid(
    folders: List<MediaFolder>,
    onOpen: (MediaFolder) -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(FOLDER_CELL),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxSize(),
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
private fun Thumb(image: MediaImage, size: Dp, modifier: Modifier = Modifier, description: String? = null) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val bitmap by produceState(Thumbnails.cached(image, px), image, px) {
        value = Thumbnails.load(context, image, px)
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh)) {
        bitmap?.let {
            Image(
                it.asImageBitmap(),
                contentDescription = description,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
