package com.levinium.photos.ui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.levinium.photos.io.ImageIo
import com.levinium.photos.io.MediaImage
import com.levinium.photos.io.MediaLibrary
import com.levinium.photos.io.Thumbnails
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Longest side of a photo as shown: sharp when zoomed in, and three of them fit in memory. */
private const val VIEW_SIDE = 3000
private const val PREVIEW_PX = 512
private const val MILLIS = 1000L
private val BARS = Color.Black.copy(alpha = 0.55f)

/** What the viewer can ask for. [delete] is null for a photo another app sent to look at. */
class ViewerActions(
    val close: () -> Unit,
    val edit: (MediaImage) -> Unit,
    val share: (MediaImage) -> Unit,
    val delete: ((MediaImage) -> Unit)?,
)

private sealed interface Shown {
    data object Loading : Shown
    data object Failed : Shown
    data class Ready(val bitmap: Bitmap) : Shown
}

/** One photo at a time, full screen: swipe for the next, pinch to zoom, tap to hide the buttons. */
@Composable
fun ViewerScreen(
    images: List<MediaImage>,
    startId: Long,
    onPage: (MediaImage) -> Unit,
    actions: ViewerActions,
    modifier: Modifier = Modifier,
) {
    val start = remember { images.indexOfFirst { it.id == startId }.coerceAtLeast(0) }
    val pager = rememberPagerState(initialPage = start) { images.size }
    var barsShown by rememberSaveable { mutableStateOf(true) }
    var details by remember { mutableStateOf<MediaImage?>(null) }
    val current = images.getOrNull(pager.currentPage)

    BackHandler(onBack = actions.close)
    val pageShown by rememberUpdatedState(onPage)
    LaunchedEffect(images) {
        snapshotFlow { pager.settledPage }.collect { page -> images.getOrNull(page)?.let { pageShown(it) } }
    }
    SystemBars(shown = barsShown)

    Box(modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            state = pager,
            key = { images.getOrNull(it)?.id ?: it },
            beyondViewportPageCount = 1,
            pageSpacing = 16.dp,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            images.getOrNull(page)?.let {
                Page(it, active = page == pager.settledPage, onTap = { barsShown = !barsShown })
            }
        }
        AnimatedVisibility(barsShown, Modifier.align(Alignment.TopCenter), fadeIn(), fadeOut()) {
            TopBar(current, actions.close, onDetails = { details = current })
        }
        AnimatedVisibility(barsShown, Modifier.align(Alignment.BottomCenter), fadeIn(), fadeOut()) {
            current?.let { BottomBar(it, actions) }
        }
    }
    details?.let { DetailsDialog(it, onDismiss = { details = null }) }
}

@Composable
private fun Page(image: MediaImage, active: Boolean, onTap: () -> Unit) {
    val context = LocalContext.current
    val first = Thumbnails.cached(image, PREVIEW_PX)?.let(Shown::Ready) ?: Shown.Loading
    val shown by produceState<Shown>(first, image.uri, image.dateModified) {
        if (value !is Shown.Ready) Thumbnails.load(context, image, PREVIEW_PX)?.let { value = Shown.Ready(it) }
        val full = withContext(Dispatchers.IO) {
            runCatching { ImageIo.decode(context, image.uri, VIEW_SIDE) }.getOrNull()
        }
        value = full?.let(Shown::Ready) ?: Shown.Failed
    }
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        when (val s = shown) {
            Shown.Loading -> CircularProgressIndicator(color = Color.White)
            Shown.Failed -> Text("This photo cannot be opened.", color = Color.White)
            is Shown.Ready -> ZoomImage(s.bitmap, "Photo ${dateText(context, image)}".trim(), active, onTap)
        }
    }
}

private fun dateText(context: Context, image: MediaImage): String = if (image.dateModified == 0L) {
    ""
} else {
    DateUtils.formatDateTime(
        context,
        image.dateModified * MILLIS,
        DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME,
    )
}

@Composable
private fun insets(edge: WindowInsetsSides) = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + edge)

@Composable
private fun TopBar(image: MediaImage?, onClose: () -> Unit, onDetails: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(BARS).windowInsetsPadding(insets(WindowInsetsSides.Top)).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
        }
        Text(
            image?.let { dateText(LocalContext.current, it) }.orEmpty(),
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        IconButton(onClick = onDetails) {
            Icon(Icons.Outlined.Info, contentDescription = "Details", tint = Color.White)
        }
    }
}

@Composable
private fun BottomBar(image: MediaImage, actions: ViewerActions) {
    Row(
        Modifier.fillMaxWidth().background(BARS).windowInsetsPadding(insets(WindowInsetsSides.Bottom)).padding(12.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        FilledTonalButton(onClick = { actions.share(image) }) { ButtonLabel(Icons.Filled.Share, "Share") }
        Button(onClick = { actions.edit(image) }) { ButtonLabel(Icons.Filled.Edit, "Edit") }
        actions.delete?.let { delete ->
            FilledTonalButton(onClick = { delete(image) }) { ButtonLabel(Icons.Filled.Delete, "Delete") }
        }
    }
}

@Composable
private fun ButtonLabel(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
        Spacer(Modifier.width(ButtonDefaults.IconSpacing))
        Text(text)
    }
}

@Composable
private fun DetailsDialog(image: MediaImage, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val rows by produceState(emptyList<Pair<String, String>>(), image.uri) {
        value = withContext(Dispatchers.IO) { MediaLibrary.details(context, image.uri) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Details") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                rows.forEach { (label, value) ->
                    Column {
                        Text(label, style = MaterialTheme.typography.labelMedium)
                        Text(value, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

/** White icons on the viewer's black, hidden with the buttons, and put back on leaving. */
@Composable
private fun SystemBars(shown: Boolean) {
    val activity: Activity = LocalActivity.current ?: return
    val bars = remember(activity) { WindowCompat.getInsetsController(activity.window, activity.window.decorView) }
    DisposableEffect(bars) {
        val lightStatus = bars.isAppearanceLightStatusBars
        val lightNavigation = bars.isAppearanceLightNavigationBars
        bars.isAppearanceLightStatusBars = false
        // Before Android 10 the bar keeps its own light or dark shade, and icons to match.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) bars.isAppearanceLightNavigationBars = false
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        onDispose {
            bars.isAppearanceLightStatusBars = lightStatus
            bars.isAppearanceLightNavigationBars = lightNavigation
            bars.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    LaunchedEffect(bars, shown) {
        val both = WindowInsetsCompat.Type.systemBars()
        if (shown) bars.show(both) else bars.hide(both)
    }
}
