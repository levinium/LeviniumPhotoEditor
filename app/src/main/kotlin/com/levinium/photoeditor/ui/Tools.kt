package com.levinium.photoeditor.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.LooksOne
import androidx.compose.material.icons.filled.PhotoFilter
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Rotate90DegreesCw
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.levinium.photoeditor.BrushSize
import com.levinium.photoeditor.EditorViewModel
import com.levinium.photoeditor.FaceState
import com.levinium.photoeditor.PALETTE
import com.levinium.photoeditor.ScanState
import com.levinium.photoeditor.SystemBarSizes
import com.levinium.photoeditor.Tool
import com.levinium.photoeditor.model.AdjustOp
import com.levinium.photoeditor.model.AdjustParam
import com.levinium.photoeditor.model.CropRatio
import com.levinium.photoeditor.model.DrawOp
import com.levinium.photoeditor.model.Filter
import com.levinium.photoeditor.model.GeometryOp
import com.levinium.photoeditor.model.PiiKind
import com.levinium.photoeditor.model.RectOp
import com.levinium.photoeditor.model.RegionMode
import com.levinium.photoeditor.model.RegionOp
import com.levinium.photoeditor.model.ShapeKind
import com.levinium.photoeditor.model.StepOp
import com.levinium.photoeditor.model.TextOp
import com.levinium.photoeditor.model.straightenDegrees
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private data class ToolDef(val tool: Tool, val label: String, val icon: ImageVector)

private val TOOLS = listOf(
    ToolDef(Tool.CROP, "Crop", Icons.Filled.Crop),
    ToolDef(Tool.FIND_TEXT, "Find text", Icons.Filled.DocumentScanner),
    ToolDef(Tool.FACES, "Faces", Icons.Filled.Face),
    ToolDef(Tool.ERASE, "Erase", Icons.Filled.AutoFixHigh),
    ToolDef(Tool.ROTATE, "Rotate", Icons.Filled.Rotate90DegreesCw),
    ToolDef(Tool.ADJUST, "Adjust", Icons.Filled.Tune),
    ToolDef(Tool.FILTERS, "Filters", Icons.Filled.PhotoFilter),
    ToolDef(Tool.SELECT, "Select", Icons.Filled.TouchApp),
    ToolDef(Tool.PEN, "Pen", Icons.Filled.Draw),
    ToolDef(Tool.HIGHLIGHTER, "Highlight", Icons.Filled.BorderColor),
    ToolDef(Tool.RECT, "Shape", Icons.Filled.CropSquare),
    ToolDef(Tool.ARROW, "Arrow", Icons.Filled.ArrowOutward),
    ToolDef(Tool.TEXT, "Text", Icons.Filled.TextFields),
    ToolDef(Tool.STEP, "Step", Icons.Filled.LooksOne),
    ToolDef(Tool.BLUR, "Blur", Icons.Filled.BlurOn),
)

private val PANEL_HEIGHT = 76.dp
private const val PAGE_FRACTION = 0.8f
private const val MAX_STRAIGHTEN = 45f
private const val HINT_ALPHA = 0.85f

/** One tool at a time; each target is 72 x 64 dp. */
@Composable
fun ToolBar(vm: EditorViewModel, modifier: Modifier = Modifier) {
    val bg = MaterialTheme.colorScheme.surfaceContainer
    SwipeHintRow(
        bg,
        modifier.fillMaxWidth().background(bg).navigationBarsPadding(),
        Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
    ) {
        TOOLS.forEach { def ->
            val selected = vm.tool == def.tool
            Column(
                Modifier
                    .width(72.dp)
                    .height(64.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
                    .clickable {
                        // Tapping the open tool again closes it, as Back does.
                        vm.tool = if (selected) Tool.NONE else def.tool
                        if (vm.tool != Tool.SELECT) vm.selectedId = null
                    }
                    .testTag("tool-${def.tool.name.lowercase()}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(def.icon, contentDescription = null)
                Text(def.label, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
fun ToolOptions(vm: EditorViewModel, bars: SystemBarSizes, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(min = PANEL_HEIGHT)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        when (vm.tool) {
            Tool.CROP -> {
                OptionRow { CropOptions(vm, bars) }
                OptionRow { CropRatioChoice(vm.cropRatio, onPick = vm::applyCropRatio) }
                StraightenSlider(
                    vm.straightenDegrees,
                    onChange = vm::previewStraighten,
                    onDone = vm::commitStraighten,
                    onReset = { vm.setStraighten(0f) },
                )
            }
            Tool.NONE -> Unit
            Tool.ROTATE -> OptionRow { RotateOptions(vm) }
            Tool.ADJUST -> AdjustOptions(colorPanel(vm))
            Tool.FILTERS -> FilterOptions(colorPanel(vm), vm.filterThumbs)
            // A new selection starts its row at the left, where its own controls are.
            Tool.SELECT -> key(vm.selectedId) { OptionRow { SelectOptions(vm) } }
            Tool.FIND_TEXT -> FindTextOptions(
                FindTextUi(vm.scan, vm.piiKinds, vm.foundToHide.size, vm.pickedWords.size),
                scanKey = (vm.image ?: Unit) to vm.ops.straightenDegrees(),
                actions = foundTextActions(vm),
            )
            Tool.FACES -> FacesOptions(
                FacesUi(vm.faces, vm.facesToHide.size, vm.skippedFaces.size, vm.faceMode),
                scanKey = (vm.image ?: Unit) to vm.ops.straightenDegrees(),
                actions = FacesActions(vm::startFaceScan, vm::hideFaces) { vm.faceMode = it },
            )
            Tool.ERASE -> EraseOptions(vm.pendingErase != null, vm.brush) { vm.brush = it }
            Tool.BLUR -> OptionRow { RegionModeChoice(vm.regionMode) { vm.regionMode = it } }
            else -> {
                // Colours and width on separate rows, so neither scrolls out of sight on a phone.
                OptionRow { ColorChips(vm.color) { vm.color = it } }
                OptionRow {
                    WidthChoice(vm.widthLevel, vm.sizeLabel) { vm.widthLevel = it }
                    MarkupExtraChoices(markupExtras(vm))
                }
            }
        }
    }
}

@Composable
private fun OptionRow(content: @Composable () -> Unit) {
    SwipeHintRow(
        MaterialTheme.colorScheme.surfaceContainerLow,
        Modifier.fillMaxWidth(),
        Modifier.padding(horizontal = 12.dp),
        Arrangement.spacedBy(8.dp),
        content,
    )
}

/**
 * A row that scrolls sideways. An edge with more beyond it fades out under a chevron, which
 * scrolls most of a screen that way when tapped; an edge with nothing beyond shows nothing.
 */
@Composable
private fun SwipeHintRow(
    background: Color,
    modifier: Modifier = Modifier,
    rowModifier: Modifier = Modifier,
    arrangement: Arrangement.Horizontal = Arrangement.Start,
    content: @Composable () -> Unit,
) {
    val state = rememberScrollState()
    val scope = rememberCoroutineScope()
    fun page(sign: Float) {
        scope.launch { state.animateScrollBy(sign * state.viewportSize * PAGE_FRACTION) }
    }
    Box(modifier) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(state).then(rowModifier),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = arrangement,
        ) { content() }
        Box(Modifier.matchParentSize()) {
            if (state.canScrollBackward) {
                EdgeHint(background, forward = false, { page(-1f) }, Modifier.align(Alignment.CenterStart))
            }
            if (state.canScrollForward) {
                EdgeHint(background, forward = true, { page(1f) }, Modifier.align(Alignment.CenterEnd))
            }
        }
    }
}

@Composable
private fun EdgeHint(background: Color, forward: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val fade = listOf(background.copy(alpha = 0f), background.copy(alpha = HINT_ALPHA), background)
    Box(
        modifier
            .fillMaxHeight()
            .width(40.dp)
            .background(Brush.horizontalGradient(if (forward) fade else fade.asReversed()))
            .clickable(onClick = onClick)
            .testTag(if (forward) "more-right" else "more-left"),
        contentAlignment = if (forward) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Icon(
            if (forward) Icons.AutoMirrored.Filled.KeyboardArrowRight else Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = if (forward) "More to the right" else "More to the left",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ShapeChoice(shape: ShapeKind, filled: Boolean, onShape: (ShapeKind) -> Unit, onFill: (Boolean) -> Unit) {
    ShapeKind.entries.forEach { k ->
        FilterChip(
            selected = shape == k,
            onClick = { onShape(k) },
            label = { Text(k.label) },
            modifier = Modifier.height(44.dp),
        )
    }
    FilterChip(
        selected = filled,
        onClick = { onFill(!filled) },
        label = { Text("Filled") },
        modifier = Modifier.height(44.dp),
    )
}

@Composable
private fun BackgroundChip(on: Boolean, onChange: (Boolean) -> Unit) {
    FilterChip(
        selected = on,
        onClick = { onChange(!on) },
        label = { Text("Background") },
        modifier = Modifier.height(44.dp),
    )
}

/** What the Find text panel shows. */
private class FindTextUi(val scan: ScanState, val kinds: Set<PiiKind>, val foundCount: Int, val pickedCount: Int)

/** [scanKey] changes when the text has to be read again (another image). */
@Composable
private fun FindTextOptions(ui: FindTextUi, scanKey: Any, actions: FoundTextActions) {
    LaunchedEffect(scanKey) { actions.scan() }
    when (val scan = ui.scan) {
        ScanState.Idle, ScanState.Running -> OptionRow {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
            Text("Reading text…", style = MaterialTheme.typography.bodyLarge)
        }
        is ScanState.Failed -> OptionRow { Text("Could not read text: ${scan.message}") }
        is ScanState.Done -> if (scan.lines.isEmpty()) {
            OptionRow { Text("No text found", style = MaterialTheme.typography.bodyLarge) }
        } else {
            FoundTextPanel(scan, ui, actions)
        }
    }
}

/** Brush sizes, or a spinner while the last stroke is being filled in. */
@Composable
private fun EraseOptions(erasing: Boolean, brush: BrushSize, onPick: (BrushSize) -> Unit) {
    OptionRow {
        if (erasing) {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
            Text("Erasing…", style = MaterialTheme.typography.bodyLarge)
        } else {
            BrushSize.entries.forEach { b ->
                FilterChip(
                    selected = brush == b,
                    onClick = { onPick(b) },
                    label = { Text(b.label) },
                    modifier = Modifier.height(44.dp),
                )
            }
            Text("Paint over what to remove.", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** What the Faces panel shows. */
private class FacesUi(val state: FaceState, val toHide: Int, val skipped: Int, val mode: RegionMode)

private class FacesActions(val scan: () -> Unit, val hide: () -> Unit, val setMode: (RegionMode) -> Unit)

/** [scanKey] changes when faces must be looked for again (another image or angle). */
@Composable
private fun FacesOptions(ui: FacesUi, scanKey: Any, actions: FacesActions) {
    LaunchedEffect(scanKey) { actions.scan() }
    when (val state = ui.state) {
        FaceState.Idle, FaceState.Running -> OptionRow {
            CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 3.dp)
            Text("Looking for faces…", style = MaterialTheme.typography.bodyLarge)
        }
        is FaceState.Failed -> OptionRow { Text("Could not look for faces: ${state.message}") }
        is FaceState.Done -> if (state.faces.isEmpty()) {
            OptionRow { Text("No faces found. Use Blur to cover any by hand.") }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OptionRow {
                    Button(
                        onClick = actions.hide,
                        enabled = ui.toHide > 0,
                        modifier = Modifier.height(52.dp).testTag("hide-faces"),
                    ) {
                        Icon(Icons.Filled.Face, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Hide faces (${ui.toHide})")
                    }
                    Text(
                        if (ui.skipped > 0) {
                            "${ui.skipped} left alone. Tap a face to change."
                        } else {
                            "Tap a face to leave it alone."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                OptionRow { RegionModeChoice(ui.mode, actions.setMode) }
            }
        }
    }
}

/** The buttons of the Find text panel, hoisted out of the ViewModel. */
private class FoundTextActions(
    val scan: () -> Unit,
    val toggleKind: (PiiKind) -> Unit,
    val hideFound: () -> Unit,
    val hidePicked: () -> Unit,
    val copy: () -> Unit,
    val clear: () -> Unit,
)

private fun foundTextActions(vm: EditorViewModel) = FoundTextActions(
    scan = vm::startScan,
    toggleKind = { k -> vm.piiKinds = if (k in vm.piiKinds) vm.piiKinds - k else vm.piiKinds + k },
    hideFound = vm::hideFound,
    hidePicked = vm::hidePicked,
    copy = vm::copyText,
    clear = vm::clearPicked,
)

@Composable
private fun FoundTextPanel(scan: ScanState.Done, ui: FindTextUi, actions: FoundTextActions) {
    val kinds = ui.kinds
    val foundCount = ui.foundCount
    val pickedCount = ui.pickedCount
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val counts = scan.hits.groupingBy { it.kind }.eachCount()
        OptionRow {
            if (counts.isEmpty()) {
                Text("No personal data found. Tap or drag over words to pick them.")
            }
            PiiKind.entries.filter { it in counts }.forEach { k ->
                FilterChip(
                    selected = k in kinds,
                    onClick = { actions.toggleKind(k) },
                    label = { Text("${k.label} ${counts[k]}") },
                    modifier = Modifier.height(44.dp),
                )
            }
        }
        OptionRow {
            Button(
                onClick = actions.hideFound,
                enabled = foundCount > 0,
                modifier = Modifier.height(52.dp).testTag("hide-found"),
            ) {
                Icon(Icons.Filled.Shield, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Hide found ($foundCount)")
            }
            FilledTonalButton(
                onClick = actions.hidePicked,
                enabled = pickedCount > 0,
                modifier = Modifier.height(52.dp).testTag("hide-picked"),
            ) {
                Icon(Icons.Filled.BlurOn, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Hide picked ($pickedCount)")
            }
            FilledTonalButton(onClick = actions.copy, modifier = Modifier.height(52.dp).testTag("copy-text")) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(if (pickedCount > 0) "Copy picked" else "Copy all text")
            }
            OutlinedButton(onClick = actions.clear, enabled = pickedCount > 0, modifier = Modifier.height(52.dp)) {
                Text("Clear picks")
            }
        }
    }
}

@Composable
private fun CropOptions(vm: EditorViewModel, bars: SystemBarSizes) {
    val rendered = vm.rendered ?: return
    val g = rendered.geometry
    val shortSide = min(g.width, g.height)
    FilledTonalButton(
        onClick = {
            val cur = g.orientedCrop(vm.ops)
            val status = bars.scaled(bars.statusBar, shortSide)
            vm.cropRatio = CropRatio.FREE
            vm.setCrop(g.toSource(cur.copy(t = max(cur.t, min(status, cur.b - 1f)))))
        },
        modifier = Modifier.height(52.dp).testTag("crop-status"),
    ) { Text("Remove status bar") }
    FilledTonalButton(
        onClick = {
            val cur = g.orientedCrop(vm.ops)
            val nav = bars.scaled(bars.navBar, shortSide)
            vm.cropRatio = CropRatio.FREE
            vm.setCrop(g.toSource(cur.copy(b = min(cur.b, max(g.height - nav, cur.t + 1f)))))
        },
        modifier = Modifier.height(52.dp).testTag("crop-nav"),
    ) { Text("Remove nav bar") }
    OutlinedButton(
        onClick = {
            vm.cropRatio = CropRatio.FREE
            vm.setCrop(null)
        },
        modifier = Modifier.height(52.dp),
    ) { Text("Reset") }
}

/** Turns the photo up to 45 degrees either way; the grid in the crop frame helps line it up. */
@Composable
private fun StraightenSlider(degrees: Float, onChange: (Float) -> Unit, onDone: () -> Unit, onReset: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "Straighten ${String.format(Locale.ROOT, "%.1f", degrees)}\u00B0",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.width(132.dp),
        )
        TwoWaySlider(
            value = degrees,
            onChange = onChange,
            onDone = onDone,
            range = -MAX_STRAIGHTEN..MAX_STRAIGHTEN,
            modifier = Modifier.weight(1f).testTag("straighten"),
        )
        IconButton(onClick = onReset, enabled = degrees != 0f) {
            Icon(Icons.Filled.RestartAlt, contentDescription = "Reset straighten")
        }
    }
}

/** Crop shape chips, then a button that turns the shape between portrait and landscape. */
@Composable
private fun CropRatioChoice(ratio: CropRatio, onPick: (CropRatio, Boolean) -> Unit) {
    CropRatio.entries.forEach { r ->
        FilterChip(
            selected = ratio == r,
            onClick = { onPick(r, false) },
            label = { Text(r.label) },
            modifier = Modifier.height(44.dp).testTag("ratio-${r.name.lowercase()}"),
        )
    }
    FilledTonalIconButton(
        onClick = { onPick(ratio, true) },
        enabled = ratio != CropRatio.FREE && ratio != CropRatio.SQUARE,
        modifier = Modifier.size(48.dp).testTag("ratio-turn"),
    ) { Icon(Icons.Filled.ScreenRotation, contentDescription = "Turn the crop shape") }
}

@Composable
private fun RotateOptions(vm: EditorViewModel) {
    BigIconButton(Icons.AutoMirrored.Filled.RotateLeft, "Left") { vm.rotate(clockwise = false) }
    BigIconButton(Icons.AutoMirrored.Filled.RotateRight, "Right") { vm.rotate(clockwise = true) }
    BigIconButton(Icons.Filled.Flip, "Flip H") { vm.flip(horizontal = true) }
    BigIconButton(Icons.Filled.Flip, "Flip V", rotation = 90f) { vm.flip(horizontal = false) }
    OutlinedButton(
        onClick = vm::resetOrientation,
        enabled = vm.ops.any { it is GeometryOp },
        modifier = Modifier.height(52.dp),
    ) { Text("Reset") }
}

@Composable
private fun SelectOptions(vm: EditorViewModel) {
    val op = vm.ops.firstOrNull { it.id == vm.selectedId } as? DrawOp
    if (op == null) {
        Text(
            "Tap an annotation or blur to move, resize, recolour or delete it",
            style = MaterialTheme.typography.bodyMedium,
        )
        return
    }
    BigIconButton(Icons.Filled.Delete, "Delete") { vm.delete(op.id) }
    when (op) {
        is RegionOp -> RegionModeChoice(op.mode) { vm.replace(op.copy(mode = it)) }
        else -> {
            if (op is TextOp) {
                FilledTonalButton(
                    onClick = { vm.textDraft = com.levinium.photoeditor.TextDraft(op.at, op.lin, op.text, op.id) },
                    modifier = Modifier.height(52.dp),
                ) { Text("Edit text") }
                BackgroundChip(op.background) { vm.replace(op.copy(background = it)) }
            }
            if (op is StepOp) StepNumber(op) { vm.replace(op.copy(number = it)) }
            ColorChips(colorOf(op)) { vm.replace(op.recolored(it)) }
            if (op is RectOp) {
                ShapeChoice(
                    op.shape, op.filled,
                    { vm.replace(op.copy(shape = it)) },
                    { vm.replace(op.copy(filled = it)) },
                )
            }
        }
    }
}

@Composable
private fun StepNumber(op: StepOp, onChange: (Int) -> Unit) {
    FilledTonalIconButton(onClick = { onChange(op.number - 1) }, enabled = op.number > 1) {
        Icon(Icons.Filled.Remove, contentDescription = "Lower number")
    }
    Text("${op.number}", style = MaterialTheme.typography.titleMedium)
    FilledTonalIconButton(onClick = { onChange(op.number + 1) }) {
        Icon(Icons.Filled.Add, contentDescription = "Higher number")
    }
}

private fun colorOf(op: DrawOp): Int = when (op) {
    is com.levinium.photoeditor.model.StrokeOp -> op.color
    is com.levinium.photoeditor.model.RectOp -> op.color
    is com.levinium.photoeditor.model.ArrowOp -> op.color
    is TextOp -> op.color
    is StepOp -> op.color
    is RegionOp -> 0
}

@Composable
private fun BigIconButton(icon: ImageVector, label: String, rotation: Float = 0f, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, modifier = Modifier.height(52.dp)) {
        Icon(icon, contentDescription = null, modifier = Modifier.rotate(rotation))
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
}

@Composable
private fun ColorChips(selected: Int, onPick: (Int) -> Unit) {
    PALETTE.forEach { c ->
        val isSel = c == selected
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .border(
                    if (isSel) 4.dp else 1.dp,
                    if (isSel) MaterialTheme.colorScheme.primary else Color.Gray,
                    CircleShape,
                )
                .padding(if (isSel) 6.dp else 3.dp)
                .clip(CircleShape)
                .background(Color(c))
                .clickable { onPick(c) },
        )
    }
}

@Composable
private fun WidthChoice(level: Int, label: String, onPick: (Int) -> Unit) {
    Text(label, style = MaterialTheme.typography.labelLarge)
    SingleChoiceSegmentedButtonRow {
        listOf("S", "M", "L").forEachIndexed { i, name ->
            SegmentedButton(
                selected = level == i,
                onClick = { onPick(i) },
                shape = SegmentedButtonDefaults.itemShape(i, 3),
                modifier = Modifier.height(48.dp),
            ) { Text(name) }
        }
    }
}

@Composable
private fun RegionModeChoice(mode: RegionMode, onPick: (RegionMode) -> Unit) {
    SingleChoiceSegmentedButtonRow {
        RegionMode.entries.forEachIndexed { i, m ->
            SegmentedButton(
                selected = mode == m,
                onClick = { onPick(m) },
                shape = SegmentedButtonDefaults.itemShape(i, RegionMode.entries.size),
                modifier = Modifier.height(48.dp),
            ) { Text(m.label) }
        }
    }
}

/** What the Adjust and Filters panels show and do, hoisted out of the ViewModel. */
private class ColorPanel(
    val op: AdjustOp,
    val param: AdjustParam,
    val compare: Boolean,
    val onParam: (AdjustParam) -> Unit,
    /** Shows an edit; with `commit` true it also becomes an undo step. */
    val onEdit: (op: AdjustOp, commit: Boolean) -> Unit,
    /** Turns the edit shown while a slider moved into an undo step. */
    val onCommit: () -> Unit,
    val onCompare: (Boolean) -> Unit,
)

/** The extra choices the shape, text and step tools show after their size. */
private class MarkupExtras(
    val tool: Tool,
    val shape: ShapeKind,
    val filled: Boolean,
    val textBackground: Boolean,
    val nextStep: Int,
    val set: MarkupSetters,
)

private class MarkupSetters(
    val shape: (ShapeKind) -> Unit,
    val filled: (Boolean) -> Unit,
    val textBackground: (Boolean) -> Unit,
)

private fun markupExtras(vm: EditorViewModel) = MarkupExtras(
    vm.tool, vm.shapeKind, vm.shapeFilled, vm.textBackground, vm.nextStep,
    MarkupSetters(
        shape = { vm.shapeKind = it },
        filled = { vm.shapeFilled = it },
        textBackground = { vm.textBackground = it },
    ),
)

@Composable
private fun MarkupExtraChoices(p: MarkupExtras) {
    when (p.tool) {
        Tool.RECT -> ShapeChoice(p.shape, p.filled, p.set.shape, p.set.filled)
        Tool.TEXT -> BackgroundChip(p.textBackground, p.set.textBackground)
        Tool.STEP -> Text("Tap to place ${p.nextStep}", style = MaterialTheme.typography.bodyMedium)
        else -> Unit
    }
}

private fun colorPanel(vm: EditorViewModel) = ColorPanel(
    op = vm.adjustOp,
    param = vm.adjustParam,
    compare = vm.compare,
    onParam = { vm.adjustParam = it },
    onEdit = { op, commit -> if (commit) vm.setColor(op) else vm.previewColor(op) },
    onCommit = vm::commitColor,
    onCompare = { vm.compare = it },
)

@Composable
private fun AdjustOptions(panel: ColorPanel) {
    val op = panel.op
    val effective = op.effective()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OptionRow {
            AdjustParam.entries.forEach { p ->
                FilterChip(
                    selected = panel.param == p,
                    onClick = { panel.onParam(p) },
                    label = { Text(p.label) },
                    // A dot marks the sliders that are not at zero.
                    leadingIcon = if (effective[p] != 0f) {
                        { Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary)) }
                    } else {
                        null
                    },
                    modifier = Modifier.height(44.dp),
                )
            }
        }
        val param = panel.param
        ValueSlider(
            label = param.label,
            value = op.adjust[param],
            range = -1f..1f,
            onChange = { panel.onEdit(op.copy(adjust = op.adjust.with(param, it)), false) },
            onDone = panel.onCommit,
            onReset = { panel.onEdit(op.copy(adjust = op.adjust.with(param, 0f)), true) },
            compare = panel.compare,
            onCompare = panel.onCompare,
        )
    }
}

@Composable
private fun FilterOptions(panel: ColorPanel, thumbs: Map<Filter, Bitmap>) {
    val op = panel.op
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OptionRow {
            Filter.entries.forEach { f ->
                FilterTile(f, thumbs[f], op.filter == f) {
                    panel.onEdit(op.copy(filter = f, strength = 1f), true)
                }
            }
        }
        if (op.filter != Filter.NONE) {
            ValueSlider(
                label = "Strength",
                value = op.strength,
                range = 0f..1f,
                onChange = { panel.onEdit(op.copy(strength = it), false) },
                onDone = panel.onCommit,
                onReset = { panel.onEdit(op.copy(strength = 1f), true) },
                compare = panel.compare,
                onCompare = panel.onCompare,
            )
        }
    }
}

@Composable
private fun FilterTile(filter: Filter, thumb: Bitmap?, selected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .width(76.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(4.dp)
            .testTag("filter-${filter.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (thumb != null) {
                Image(
                    thumb.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Text(filter.label, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

/** A labelled slider shown as -100..100 (or 0..100), with Reset and a hold-to-compare button. */
@Composable
private fun ValueSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
    onReset: () -> Unit,
    compare: Boolean,
    onCompare: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            "$label ${(value * 100).roundToInt()}",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.width(112.dp),
        )
        TwoWaySlider(
            value = value,
            onChange = onChange,
            onDone = onDone,
            range = range,
            modifier = Modifier.weight(1f).testTag("value-slider"),
        )
        IconButton(onClick = onReset, enabled = value != if (range.start < 0f) 0f else 1f) {
            Icon(Icons.Filled.RestartAlt, contentDescription = "Reset $label")
        }
        BeforeButton(compare, onCompare)
    }
}

/**
 * A slider whose filled part runs from zero to the thumb, so a range that goes both ways
 * (-100 to 100, -45 to 45 degrees) shows which way it is set. A range from zero fills as usual.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TwoWaySlider(
    value: Float,
    onChange: (Float) -> Unit,
    onDone: () -> Unit,
    range: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
) {
    Slider(
        value = value,
        onValueChange = onChange,
        onValueChangeFinished = onDone,
        valueRange = range,
        modifier = modifier,
        track = { state -> if (range.start < 0f) CentredTrack(state) else SliderDefaults.Track(state) },
    )
}

/**
 * Material's track, filled from zero instead of from the start. Material 3 has one, but not
 * public in the pinned version. Same colours, height and gap at the thumb as its own track.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CentredTrack(state: SliderState) {
    val colors = SliderDefaults.colors()
    val active = colors.activeTrackColor
    val inactive = colors.inactiveTrackColor
    Canvas(Modifier.fillMaxWidth().height(TRACK_HEIGHT)) {
        val span = state.valueRange.endInclusive - state.valueRange.start
        fun x(v: Float) = (v - state.valueRange.start) / span * size.width
        val thumb = x(state.value)
        val zero = x(0f)
        val gap = THUMB_GAP.toPx()
        val round = CornerRadius(size.height / 2)
        val inner = CornerRadius(INNER_CORNER.toPx())
        val parts = listOf(
            RoundRect(0f, 0f, thumb - gap, size.height, round, inner, inner, round),
            RoundRect(thumb + gap, 0f, size.width, size.height, inner, round, round, inner),
        )
        for (part in parts) {
            if (part.width <= 0f) continue
            val path = Path().apply { addRoundRect(part) }
            drawPath(path, inactive)
            clipPath(path) { drawRect(active, Offset(min(zero, thumb), 0f), Size(abs(thumb - zero), size.height)) }
        }
    }
}

private val TRACK_HEIGHT = 16.dp
private val THUMB_GAP = 6.dp
private val INNER_CORNER = 2.dp

/** Shows the photo without colour changes while held. */
@Composable
private fun BeforeButton(compare: Boolean, onCompare: (Boolean) -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(
                if (compare) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
            )
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    onCompare(true)
                    tryAwaitRelease()
                    onCompare(false)
                })
            }
            .testTag("compare"),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Compare,
            contentDescription = "Hold to see the original",
            tint = if (compare) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
        )
    }
}
