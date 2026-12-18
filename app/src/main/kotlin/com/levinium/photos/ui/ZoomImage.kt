package com.levinium.photos.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.animate
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import com.levinium.photos.model.P
import com.levinium.photos.model.Zoom
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * A photo to pinch, double-tap and drag around. It sits in a pager: one finger on a photo that is
 * not zoomed, or that is already at its edge, is left for the pager to turn the page.
 */
@Composable
fun ZoomImage(
    bitmap: Bitmap,
    description: String,
    active: Boolean,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var zoom by remember { mutableStateOf(Zoom()) }
    val photo by rememberUpdatedState(bitmap)
    val tapped by rememberUpdatedState(onTap)
    val scope = rememberCoroutineScope()
    // A photo swiped away starts fitted again.
    LaunchedEffect(active) { if (!active) zoom = Zoom() }

    fun PointerInputScope.moved(from: Zoom, factor: Float, at: Offset, pan: Offset): Zoom {
        val view = P(size.width.toFloat(), size.height.toFloat())
        val focus = P(at.x - view.x / 2, at.y - view.y / 2)
        return from.by(factor, focus, P(pan.x, pan.y), Zoom.fitted(photo.width, photo.height, view), view)
    }

    Image(
        bitmap.asImageBitmap(),
        contentDescription = description,
        contentScale = ContentScale.Fit,
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { tapped() },
                    onDoubleTap = { at ->
                        val from = zoom
                        val to = if (from.scale > 1f) Zoom() else moved(from, Zoom.DOUBLE_TAP, at, Offset.Zero)
                        scope.launch { animate(0f, 1f) { t, _ -> zoom = from.towards(to, t) } }
                    },
                )
            }
            .pointerInput(Unit) {
                dragAndPinch(zoomed = { zoom.scale > 1f }) { factor, at, pan, fingers ->
                    val next = moved(zoom, factor, at, pan)
                    val atEdge = fingers == 1 && next.x == zoom.x && abs(pan.x) > abs(pan.y)
                    if (!atEdge) zoom = next
                    !atEdge
                }
            }
            .graphicsLayer {
                scaleX = zoom.scale
                scaleY = zoom.scale
                translationX = zoom.x
                translationY = zoom.y
            },
    )
}

/**
 * Reports two-finger moves, and one-finger moves while [zoomed], once past the touch slop.
 * [onMove] gets the zoom factor, the fingers' middle, the movement and the number of fingers, and
 * says whether it used the move.
 */
private suspend fun PointerInputScope.dragAndPinch(
    zoomed: () -> Boolean,
    onMove: (factor: Float, at: Offset, pan: Offset, fingers: Int) -> Boolean,
) = awaitEachGesture {
    awaitFirstDown(requireUnconsumed = false)
    var travelled = Offset.Zero
    do {
        val event = awaitPointerEvent()
        val fingers = event.changes.count { it.pressed }
        val at = event.calculateCentroid(useCurrent = false)
        val pan = event.calculatePan()
        travelled += pan
        val started = fingers > 1 || (zoomed() && travelled.getDistance() > viewConfiguration.touchSlop)
        if (started && at.isSpecified && onMove(event.calculateZoom(), at, pan, fingers)) {
            event.changes.forEach { it.consume() }
        }
    } while (event.changes.any { it.pressed })
}
