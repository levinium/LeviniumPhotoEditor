package com.levinium.photoeditor.ui

import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.levinium.photoeditor.EditorViewModel
import com.levinium.photoeditor.Rendered
import com.levinium.photoeditor.TextDraft
import com.levinium.photoeditor.Tool
import com.levinium.photoeditor.model.ArrowOp
import com.levinium.photoeditor.model.CropMath
import com.levinium.photoeditor.model.DrawOp
import com.levinium.photoeditor.model.OcrWord
import com.levinium.photoeditor.model.Op
import com.levinium.photoeditor.model.P
import com.levinium.photoeditor.model.R
import com.levinium.photoeditor.model.RectOp
import com.levinium.photoeditor.model.RegionOp
import com.levinium.photoeditor.model.StepOp
import com.levinium.photoeditor.model.StrokeKind
import com.levinium.photoeditor.model.StrokeOp
import com.levinium.photoeditor.model.TextOp
import com.levinium.photoeditor.model.distToRect
import com.levinium.photoeditor.model.distToSegment
import com.levinium.photoeditor.render.Renderer
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/** Free space kept around the image on every side, so edges and handles are never at the view edge. */
val IMAGE_MARGIN = 32.dp

/** How far from a handle or edge a touch still takes it. */
val TOUCH_SLOP = 36.dp

private val HANDLE_RADIUS = 9.dp
private val CORNER_LEN = 26.dp
private val MIN_CROP = 40.dp
private const val TAP_MOVE_PX = 24f
private const val SCRIM_ALPHA = 0.6f
private const val MAX_ZOOM = 10f
private const val MIN_SHAPE_PX = 6f
private const val ARROW_MIN_FACTOR = 3

@Composable
fun EditorCanvas(vm: EditorViewModel, modifier: Modifier = Modifier) {
    val rendered = vm.rendered
    var size by remember { mutableStateOf(IntSize.Zero) }
    var liveCrop by remember { mutableStateOf<R?>(null) }
    var draft by remember { mutableStateOf<Op?>(null) }
    val cropMode = vm.tool == Tool.CROP
    val g0 = rendered?.geometry
    // Zoom resets when what is framed changes: crop mode shows the whole image, others the crop.
    var zoom by remember(cropMode, g0?.width, g0?.height) { mutableFloatStateOf(1f) }
    var pan by remember(cropMode, g0?.width, g0?.height) { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val marginPx = with(density) { IMAGE_MARGIN.toPx() }
    val slopPx = with(density) { TOUCH_SLOP.toPx() }
    val minCropPx = with(density) { MIN_CROP.toPx() }

    Box(
        modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .testTag("editor-canvas"),
    ) {
        if (rendered == null) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
            return@Box
        }
        val currentRendered by rememberUpdatedState(rendered)
        val currentSize by rememberUpdatedState(size)

        fun mapNow(): ViewMap {
            val g = currentRendered.geometry
            val content = if (vm.tool == Tool.CROP) {
                R(0f, 0f, g.width.toFloat(), g.height.toFloat())
            } else {
                g.orientedCrop(vm.shownOps)
            }
            return ViewMap(content, currentSize.width.toFloat(), currentSize.height.toFloat(), marginPx, zoom, pan)
        }

        /** Zooms by [factor] about [centroid] and pans by [panBy], keeping the image covering the view. */
        fun transform(factor: Float, panBy: Offset, centroid: Offset) {
            val before = mapNow()
            val anchor = before.toOriented(centroid - panBy)
            val newZoom = (zoom * factor).coerceIn(1f, MAX_ZOOM)
            val w = currentSize.width.toFloat()
            val h = currentSize.height.toFloat()
            val unpanned = ViewMap(before.content, w, h, marginPx, newZoom)
            val wanted = centroid - unpanned.toScreen(anchor)
            zoom = newZoom
            pan = ViewMap.clampPan(before.content, w, h, marginPx, newZoom, wanted)
        }

        val gestures = Modifier.pointerInput(vm.tool) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val map = mapNow()
                val ctx = GestureCtx()
                when (vm.tool) {
                    Tool.CROP -> cropGesture(ctx, vm, currentRendered, map, down, slopPx, minCropPx) { liveCrop = it }
                    Tool.PEN, Tool.HIGHLIGHTER, Tool.RECT, Tool.ARROW, Tool.BLUR, Tool.ERASE ->
                        drawGesture(ctx, vm, currentRendered, map, down) { draft = it }
                    Tool.TEXT -> textGesture(ctx, vm, currentRendered, map, down, slopPx)
                    Tool.STEP -> stepGesture(ctx, vm, currentRendered, map, down)
                    Tool.SELECT -> selectGesture(ctx, vm, currentRendered, map, down, slopPx)
                    Tool.FIND_TEXT -> pickWordsGesture(ctx, vm, currentRendered, map, down, slopPx)
                    Tool.FACES -> faceTapGesture(ctx, vm, currentRendered, map, down)
                    Tool.NONE, Tool.ROTATE, Tool.ADJUST, Tool.FILTERS -> Unit
                }
                // A tool that ignored the touch still lets a second finger turn it into a pinch.
                if (!ctx.done) track(ctx, down) {}
                if (ctx.multi) {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.none { it.pressed }) break
                        val centroid = event.calculateCentroid(useCurrent = true)
                        if (centroid.isSpecified) transform(event.calculateZoom(), event.calculatePan(), centroid)
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                }
            }
        }

        Canvas(Modifier.fillMaxSize().then(gestures)) {
            val map = mapNow()
            val g = rendered.geometry
            val imageRect = map.screenRect(map.content)
            drawIntoCanvas { c ->
                val nc = c.nativeCanvas
                nc.save()
                nc.clipRect(imageRect.left, imageRect.top, imageRect.right, imageRect.bottom)
                // The rendered bitmap is the oriented image at the preview proxy's scale.
                val toScreen = map.orientedMatrix().apply { preScale(1 / rendered.scale, 1 / rendered.scale) }
                nc.drawBitmap(rendered.bitmap, toScreen, Paint(Paint.FILTER_BITMAP_FLAG))
                (draft ?: vm.pendingErase)?.let { d ->
                    if (d is DrawOp && d !is RegionOp) {
                        nc.concat(map.sourceMatrix(g))
                        Renderer.drawOp(nc, d)
                    }
                }
                nc.restore()
            }
            (draft as? RegionOp)?.let { drawDashedRect(sourceRectOnScreen(map, g, it.rect)) }
            when (vm.tool) {
                Tool.CROP -> {
                    val frame = map.screenRect(liveCrop ?: g.orientedCrop(vm.shownOps))
                    // The grid shows while the frame is dragged or the photo is being straightened.
                    drawCropFrame(frame, imageRect, liveCrop != null || vm.liveOps != null)
                }
                Tool.SELECT -> vm.shownOps.firstOrNull { it.id == vm.selectedId }
                    ?.let { drawSelection(map, rendered, it) }
                Tool.FIND_TEXT -> drawFoundText(map, rendered, vm)
                Tool.FACES -> drawFaces(map, rendered, vm)
                else -> Unit
            }
        }
        StepNoteBanner(vm.stepNote, Modifier.align(Alignment.TopCenter).padding(top = 12.dp))
        if (zoom > 1.01f) {
            FilledTonalButton(
                onClick = {
                    zoom = 1f
                    pan = Offset.Zero
                },
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
            ) { Text("Fit") }
        }
    }
}

/** Per-gesture flags: [done] once the pointer was followed to the end, [multi] if a second finger came. */
private class GestureCtx {
    var done = false
    var multi = false
}

private fun sourceRectOnScreen(map: ViewMap, g: com.levinium.photoeditor.model.Geometry, r: R): Rect {
    val rf = RectF(r.l, r.t, r.r, r.b)
    map.sourceMatrix(g).mapRect(rf)
    return Rect(rf.left, rf.top, rf.right, rf.bottom)
}

/**
 * Follows the pointer that went down until it lifts, calling [onMove] for each move, and returns
 * where it lifted. Returns null as soon as a second finger touches: the gesture is a pinch then.
 */
private suspend fun AwaitPointerEventScope.track(
    ctx: GestureCtx,
    down: PointerInputChange,
    onMove: (Offset) -> Unit,
): Offset? {
    ctx.done = true
    var last = down.position
    while (true) {
        val event = awaitPointerEvent()
        if (event.changes.count { it.pressed } > 1) {
            ctx.multi = true
            return null
        }
        val change = event.changes.firstOrNull { it.id == down.id } ?: break
        if (!change.pressed) {
            last = change.position
            break
        }
        if (change.position != last) {
            last = change.position
            change.consume()
            onMove(last)
        }
    }
    return last
}

private suspend fun AwaitPointerEventScope.cropGesture(
    ctx: GestureCtx,
    vm: EditorViewModel,
    rendered: Rendered,
    map: ViewMap,
    down: PointerInputChange,
    slop: Float,
    minCropPx: Float,
    setLive: (R?) -> Unit,
) {
    val g = rendered.geometry
    val start = g.orientedCrop(vm.ops)
    val frame = map.screenRect(start)
    val frameR = R(frame.left, frame.top, frame.right, frame.bottom)
    val handle = CropMath.hit(frameR, down.position.x, down.position.y, slop)
    down.consume()
    val bounds = R(0f, 0f, g.width.toFloat(), g.height.toFloat())
    val minSize = min(minCropPx / map.scale, min(bounds.width, bounds.height) / 2)
    val ratio = vm.lockedRatio(g, start)
    var latest = start
    val end = track(ctx, down) { pos ->
        val dx = (pos.x - down.position.x) / map.scale
        val dy = (pos.y - down.position.y) / map.scale
        latest = if (ratio == null) {
            CropMath.drag(start, handle, dx, dy, bounds, minSize)
        } else {
            CropMath.dragLocked(start, handle, dx, dy, bounds, minSize, ratio)
        }
        setLive(latest)
    }
    setLive(null)
    if (end == null || latest == start) return
    val full = abs(latest.l) < 0.5f && abs(latest.t) < 0.5f &&
        abs(latest.r - bounds.r) < 0.5f && abs(latest.b - bounds.b) < 0.5f
    vm.setCrop(if (full) null else g.toSource(latest))
}

/** The eraser's brush mark: translucent red over what is to go. */
private const val ERASE_MARK = 0x99E53935.toInt()

private suspend fun AwaitPointerEventScope.drawGesture(
    ctx: GestureCtx,
    vm: EditorViewModel,
    rendered: Rendered,
    map: ViewMap,
    down: PointerInputChange,
    setDraft: (Op?) -> Unit,
) {
    val g = rendered.geometry
    val bounds = map.content
    fun src(pos: Offset): P {
        val o = map.toOriented(pos)
        return g.toSource(P(o.x.coerceIn(bounds.l, bounds.r), o.y.coerceIn(bounds.t, bounds.b)))
    }
    val tool = vm.tool
    // One erase at a time: the model is still filling in the last one.
    if (vm.pendingErase != null) return
    val start = src(down.position)
    val points = mutableListOf(start)
    fun build(end: P): Op = when (tool) {
        Tool.PEN, Tool.HIGHLIGHTER -> StrokeOp(
            0, if (tool == Tool.PEN) StrokeKind.PEN else StrokeKind.HIGHLIGHTER, points.toList(), vm.color,
            if (tool == Tool.HIGHLIGHTER) vm.strokeWidth * 3 else vm.strokeWidth,
        )
        Tool.RECT -> RectOp(0, R.of(start, end), vm.color, vm.strokeWidth, vm.shapeKind, vm.shapeFilled)
        Tool.ARROW -> ArrowOp(0, start, end, vm.color, vm.strokeWidth)
        Tool.ERASE -> StrokeOp(0, StrokeKind.PEN, points.toList(), ERASE_MARK, vm.brush.dp.dp.toPx() / map.scale)
        else -> RegionOp(0, R.of(start, end), vm.regionMode)
    }
    down.consume()
    var end = start
    setDraft(build(start))
    val lifted = track(ctx, down) { pos ->
        end = src(pos)
        val last = points.last()
        if (hypot(end.x - last.x, end.y - last.y) * map.scale > 2f) points.add(end)
        setDraft(build(end))
    }
    setDraft(null)
    if (lifted == null) return
    finishDraw(vm, tool, build(end), MIN_SHAPE_PX / map.scale)
}

/** An eraser stroke goes to the eraser; a shape is kept when it is not an accidental tap. */
private fun finishDraw(vm: EditorViewModel, tool: Tool, op: Op, minLen: Float) {
    when {
        op is StrokeOp && tool == Tool.ERASE -> vm.erase(op)
        isBigEnough(op, minLen) -> vm.add(withId(op, vm.newId()))
    }
}

/** Drops accidental taps: shapes need some size, arrows some length. */
private fun isBigEnough(op: Op, minLen: Float): Boolean = when (op) {
    is StrokeOp -> true
    is RectOp -> op.rect.width > minLen && op.rect.height > minLen
    is RegionOp -> op.rect.width > minLen && op.rect.height > minLen
    is ArrowOp -> hypot(op.to.x - op.from.x, op.to.y - op.from.y) > minLen * ARROW_MIN_FACTOR
    else -> false
}

private fun withId(op: Op, id: Long): Op = when (op) {
    is StrokeOp -> op.copy(id = id)
    is RectOp -> op.copy(id = id)
    is ArrowOp -> op.copy(id = id)
    is RegionOp -> op.copy(id = id)
    else -> op
}

private suspend fun AwaitPointerEventScope.textGesture(
    ctx: GestureCtx,
    vm: EditorViewModel,
    rendered: Rendered,
    map: ViewMap,
    down: PointerInputChange,
    slop: Float,
) {
    down.consume()
    val up = track(ctx, down) {} ?: return
    if (hypot(up.x - down.position.x, up.y - down.position.y) > TAP_MOVE_PX) return
    val g = rendered.geometry
    val p = g.toSource(map.toOriented(up))
    val hit = hitTest(vm.ops, p, slop / map.scale)
    if (hit is TextOp) {
        vm.textDraft = TextDraft(hit.at, hit.lin, hit.text, hit.id)
    } else {
        vm.textDraft = TextDraft(p, g.inverseLinear())
    }
}

/** Step tool: a tap places the next numbered marker there, inside the image. */
private suspend fun AwaitPointerEventScope.stepGesture(
    ctx: GestureCtx,
    vm: EditorViewModel,
    rendered: Rendered,
    map: ViewMap,
    down: PointerInputChange,
) {
    down.consume()
    val up = track(ctx, down) {} ?: return
    if (hypot(up.x - down.position.x, up.y - down.position.y) > TAP_MOVE_PX) return
    val g = rendered.geometry
    val b = map.content
    val o = map.toOriented(up)
    val p = g.toSource(P(o.x.coerceIn(b.l, b.r), o.y.coerceIn(b.t, b.b)))
    vm.add(StepOp(vm.newId(), p, vm.nextStep, vm.color, vm.stepRadius, g.inverseLinear()))
}

/**
 * Find text: a tap on a word picks it or lets it go; a drag picks (or lets go) every word it
 * passes over. A touch away from any word is left to pinch and pan.
 */
private suspend fun AwaitPointerEventScope.pickWordsGesture(
    ctx: GestureCtx,
    vm: EditorViewModel,
    rendered: Rendered,
    map: ViewMap,
    down: PointerInputChange,
    slop: Float,
) {
    val words = vm.scanWords
    if (words.isEmpty()) return
    val g = rendered.geometry
    val tol = slop / 3 / map.scale
    fun wordAt(pos: Offset): OcrWord? {
        val p = g.toSource(map.toOriented(pos))
        // Inside a word, or else the nearest word within reach of a fingertip.
        return words.firstOrNull { it.rect.contains(p) }
            ?: words.minByOrNull { distToRect(p, it.rect) }?.takeIf { distToRect(p, it.rect) <= tol }
    }
    val first = wordAt(down.position) ?: return
    down.consume()
    val on = first !in vm.pickedWords
    vm.pickWords(listOf(first), on)
    track(ctx, down) { pos -> wordAt(pos)?.let { vm.pickWords(listOf(it), on) } }
}

@Suppress("MagicNumber") // ARGB colours
private val WORD_OUTLINE = Color(0x9964B5F6)

@Suppress("MagicNumber")
private val PICKED_FILL = Color(0x664FC3F7)

@Suppress("MagicNumber")
private val FOUND_FILL = Color(0x55E53935)

@Suppress("MagicNumber")
private val FOUND_OUTLINE = Color(0xFFE53935)

/** Outlines every word read, fills picked words blue and found personal data red. */
private fun DrawScope.drawFoundText(map: ViewMap, rendered: Rendered, vm: EditorViewModel) {
    val g = rendered.geometry
    val thin = 1.dp.toPx()
    for (w in vm.scanWords) {
        if (vm.isHidden(w.rect)) continue
        val r = sourceRectOnScreen(map, g, w.rect)
        if (w in vm.pickedWords) {
            drawRect(PICKED_FILL, r.topLeft, r.size)
        } else {
            drawRect(WORD_OUTLINE, r.topLeft, r.size, style = Stroke(thin))
        }
    }
    for (area in vm.foundToHide) {
        val r = sourceRectOnScreen(map, g, area)
        drawRect(FOUND_FILL, r.topLeft, r.size)
        drawRect(FOUND_OUTLINE, r.topLeft, r.size, style = Stroke(2 * thin))
    }
}

/** Faces: a tap on a found face leaves it alone, or takes it back. */
private suspend fun AwaitPointerEventScope.faceTapGesture(
    ctx: GestureCtx,
    vm: EditorViewModel,
    rendered: Rendered,
    map: ViewMap,
    down: PointerInputChange,
) {
    val g = rendered.geometry
    val face = vm.foundFaces.lastOrNull { vm.faceArea(it).contains(g.toSource(map.toOriented(down.position))) }
        ?: return
    down.consume()
    val up = track(ctx, down) {} ?: return
    if (hypot(up.x - down.position.x, up.y - down.position.y) <= TAP_MOVE_PX) vm.toggleFace(face)
}

private fun DrawScope.drawFaces(map: ViewMap, rendered: Rendered, vm: EditorViewModel) {
    val g = rendered.geometry
    val thin = 2.dp.toPx()
    val dash = PathEffect.dashPathEffect(floatArrayOf(12.dp.toPx(), 8.dp.toPx()))
    for (face in vm.foundFaces) {
        val area = vm.faceArea(face)
        if (vm.isHidden(area)) continue
        val r = sourceRectOnScreen(map, g, area)
        if (face in vm.skippedFaces) {
            drawRect(Color.Black, r.topLeft, r.size, style = Stroke(thin * 2))
            drawRect(Color.White, r.topLeft, r.size, style = Stroke(thin, pathEffect = dash))
        } else {
            drawRect(FOUND_FILL, r.topLeft, r.size)
            drawRect(FOUND_OUTLINE, r.topLeft, r.size, style = Stroke(thin))
        }
    }
}

private enum class Grab { MOVE, CORNER0, CORNER1, CORNER2, CORNER3, ARROW_FROM, ARROW_TO }

private suspend fun AwaitPointerEventScope.selectGesture(
    ctx: GestureCtx,
    vm: EditorViewModel,
    rendered: Rendered,
    map: ViewMap,
    down: PointerInputChange,
    slop: Float,
) {
    val g = rendered.geometry
    val pSrc = g.toSource(map.toOriented(down.position))
    val selected = vm.ops.firstOrNull { it.id == vm.selectedId }
    var grab: Grab? = selected?.let { grabHandle(it, map, rendered, down.position, slop) }
    val target: Op = if (grab != null && selected != null) {
        selected
    } else {
        val hit = hitTest(vm.ops, pSrc, slop / map.scale)
        vm.selectedId = hit?.id
        grab = Grab.MOVE
        hit ?: return
    }
    down.consume()
    val base = vm.ops
    var changed: Op = target
    val lifted = track(ctx, down) { pos ->
        val o0 = map.toOriented(down.position)
        val o1 = map.toOriented(pos)
        changed = when (grab) {
            Grab.MOVE -> (target as DrawOp).moved(g.vectorToSource(P(o1.x - o0.x, o1.y - o0.y)))
            Grab.ARROW_FROM -> (target as ArrowOp).copy(from = g.toSource(o1))
            Grab.ARROW_TO -> (target as ArrowOp).copy(to = g.toSource(o1))
            else -> resizeRect(target, g, grab.ordinal - Grab.CORNER0.ordinal, o1)
        }
        vm.setLive(vm.withReplaced(base, changed))
    }
    if (lifted != null && changed != target) vm.commit(vm.withReplaced(base, changed)) else vm.setLive(null)
}

/** Corner index in oriented space: 0 top-left, 1 top-right, 2 bottom-right, 3 bottom-left. */
private fun orientedCorners(r: R) = listOf(P(r.l, r.t), P(r.r, r.t), P(r.r, r.b), P(r.l, r.b))

private fun resizeRect(op: Op, g: com.levinium.photoeditor.model.Geometry, corner: Int, to: P): Op {
    val rect = when (op) {
        is RectOp -> op.rect
        is RegionOp -> op.rect
        else -> return op
    }
    val o = g.toOriented(rect)
    val opposite = orientedCorners(o)[(corner + 2) % 4]
    val next = g.toSource(R.of(opposite, to))
    return if (op is RectOp) op.copy(rect = next) else (op as RegionOp).copy(rect = next)
}

private fun grabHandle(op: Op, map: ViewMap, rendered: Rendered, at: Offset, slop: Float): Grab? {
    val g = rendered.geometry
    fun near(p: P): Boolean {
        val s = map.toScreen(g.toOriented(p))
        return hypot(s.x - at.x, s.y - at.y) <= slop
    }
    when (op) {
        is ArrowOp -> {
            if (near(op.to)) return Grab.ARROW_TO
            if (near(op.from)) return Grab.ARROW_FROM
        }
        is RectOp, is RegionOp -> {
            val rect = if (op is RectOp) op.rect else (op as RegionOp).rect
            orientedCorners(g.toOriented(rect)).forEachIndexed { i, c ->
                val s = map.toScreen(c)
                if (hypot(s.x - at.x, s.y - at.y) <= slop) return Grab.entries[Grab.CORNER0.ordinal + i]
            }
        }
        else -> Unit
    }
    val bounds = opBounds(op) ?: return null
    val p = g.toSource(map.toOriented(at))
    return if (distToRect(p, bounds) <= slop / map.scale) Grab.MOVE else null
}

/** The topmost draw op under [p] (source pixels), within [tol] source pixels. */
fun hitTest(ops: List<Op>, p: P, tol: Float): Op? = ops.asReversed().firstOrNull { op ->
    when (op) {
        is StrokeOp -> {
            val reach = tol + op.width / 2
            if (op.points.size == 1) {
                hypot(p.x - op.points[0].x, p.y - op.points[0].y) <= reach
            } else {
                op.points.zipWithNext().any { (a, b) -> distToSegment(p, a, b) <= reach }
            }
        }
        is RectOp -> distToRect(p, op.rect) <= tol + op.width / 2
        is ArrowOp -> distToSegment(p, op.from, op.to) <= tol + op.width * 2
        is RegionOp -> distToRect(p, op.rect) <= tol
        is TextOp -> {
            val inv = Matrix()
            Renderer.textMatrix(op).invert(inv)
            val pts = floatArrayOf(p.x, p.y)
            inv.mapPoints(pts)
            distToRect(P(pts[0], pts[1]), Renderer.textBox(op)) <= tol
        }
        is StepOp -> hypot(p.x - op.at.x, p.y - op.at.y) <= op.radius + tol
        else -> false
    }
}

/** Bounds of a draw op in source pixels. */
fun opBounds(op: Op): R? = when (op) {
    is StrokeOp -> {
        val xs = op.points.map { it.x }
        val ys = op.points.map { it.y }
        R(xs.min(), ys.min(), xs.max(), ys.max()).inflate(op.width / 2)
    }
    is RectOp -> op.rect.inflate(op.width / 2)
    is ArrowOp -> R.of(op.from, op.to).inflate(op.width * 2)
    is RegionOp -> op.rect
    is TextOp -> {
        val box = Renderer.textBox(op)
        val rf = RectF(box.l, box.t, box.r, box.b)
        Renderer.textMatrix(op).mapRect(rf)
        R(rf.left, rf.top, rf.right, rf.bottom)
    }
    is StepOp -> R(op.at.x, op.at.y, op.at.x, op.at.y).inflate(op.radius)
    else -> null
}

private fun DrawScope.drawDashedRect(r: Rect) {
    val dash = PathEffect.dashPathEffect(floatArrayOf(18f, 12f))
    drawRect(Color.Black, r.topLeft, r.size, style = Stroke(5f))
    drawRect(Color.White, r.topLeft, r.size, style = Stroke(3f, pathEffect = dash))
}

private fun DrawScope.drawSelection(map: ViewMap, rendered: Rendered, op: Op) {
    val g = rendered.geometry
    val b = opBounds(op) ?: return
    drawDashedRect(sourceRectOnScreen(map, g, b).inflate(6.dp.toPx()))
    val r = HANDLE_RADIUS.toPx()
    val points = when (op) {
        is ArrowOp -> listOf(op.from, op.to).map { map.toScreen(g.toOriented(it)) }
        is RectOp -> orientedCorners(g.toOriented(op.rect)).map { map.toScreen(it) }
        is RegionOp -> orientedCorners(g.toOriented(op.rect)).map { map.toScreen(it) }
        else -> emptyList()
    }
    points.forEach { drawHandle(it, r) }
}

private fun DrawScope.drawHandle(c: Offset, r: Float) {
    drawCircle(Color.Black.copy(alpha = 0.5f), r + 2.dp.toPx(), c)
    drawCircle(Color.White, r, c)
}

private fun DrawScope.drawCropFrame(frame: Rect, image: Rect, dragging: Boolean) {
    val scrim = Color.Black.copy(alpha = SCRIM_ALPHA)
    clipRect(image.left, image.top, image.right, image.bottom) {
        drawRect(scrim, image.topLeft, Size(image.width, frame.top - image.top))
        drawRect(scrim, Offset(image.left, frame.bottom), Size(image.width, image.bottom - frame.bottom))
        drawRect(scrim, Offset(image.left, frame.top), Size(frame.left - image.left, frame.height))
        drawRect(scrim, Offset(frame.right, frame.top), Size(image.right - frame.right, frame.height))
    }
    if (dragging) {
        val grid = Color.White.copy(alpha = 0.5f)
        for (i in 1..2) {
            val x = frame.left + frame.width * i / 3
            val y = frame.top + frame.height * i / 3
            drawLine(grid, Offset(x, frame.top), Offset(x, frame.bottom), 1.dp.toPx())
            drawLine(grid, Offset(frame.left, y), Offset(frame.right, y), 1.dp.toPx())
        }
    }
    drawRect(Color.White, frame.topLeft, frame.size, style = Stroke(2.dp.toPx()))
    val len = min(CORNER_LEN.toPx(), min(frame.width, frame.height) / 2)
    val w = 4.dp.toPx()
    val corners = listOf(
        frame.topLeft to Offset(1f, 1f), frame.topRight to Offset(-1f, 1f),
        frame.bottomRight to Offset(-1f, -1f), frame.bottomLeft to Offset(1f, -1f),
    )
    for ((c, dir) in corners) {
        drawLine(Color.White, c, Offset(c.x + dir.x * len, c.y), w)
        drawLine(Color.White, c, Offset(c.x, c.y + dir.y * len), w)
    }
    val r = HANDLE_RADIUS.toPx()
    listOf(
        Offset(frame.center.x, frame.top), Offset(frame.center.x, frame.bottom),
        Offset(frame.left, frame.center.y), Offset(frame.right, frame.center.y),
    ).forEach { drawHandle(it, r) }
}
