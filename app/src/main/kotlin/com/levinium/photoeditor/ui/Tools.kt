package com.levinium.photoeditor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Rotate90DegreesCw
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.levinium.photoeditor.EditorViewModel
import com.levinium.photoeditor.PALETTE
import com.levinium.photoeditor.SystemBarSizes
import com.levinium.photoeditor.Tool
import com.levinium.photoeditor.model.DrawOp
import com.levinium.photoeditor.model.GeometryOp
import com.levinium.photoeditor.model.RegionMode
import com.levinium.photoeditor.model.RegionOp
import com.levinium.photoeditor.model.TextOp
import kotlin.math.max
import kotlin.math.min

private data class ToolDef(val tool: Tool, val label: String, val icon: ImageVector)

private val TOOLS = listOf(
    ToolDef(Tool.CROP, "Crop", Icons.Filled.Crop),
    ToolDef(Tool.ROTATE, "Rotate", Icons.Filled.Rotate90DegreesCw),
    ToolDef(Tool.SELECT, "Select", Icons.Filled.TouchApp),
    ToolDef(Tool.PEN, "Pen", Icons.Filled.Draw),
    ToolDef(Tool.HIGHLIGHTER, "Highlight", Icons.Filled.BorderColor),
    ToolDef(Tool.RECT, "Box", Icons.Filled.CropSquare),
    ToolDef(Tool.ARROW, "Arrow", Icons.Filled.ArrowOutward),
    ToolDef(Tool.TEXT, "Text", Icons.Filled.TextFields),
    ToolDef(Tool.BLUR, "Blur", Icons.Filled.BlurOn),
)

private val PANEL_HEIGHT = 76.dp

/** One tool at a time; each target is 72 x 64 dp. */
@Composable
fun ToolBar(vm: EditorViewModel, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .navigationBarsPadding()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 4.dp, vertical = 4.dp),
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
                        vm.tool = def.tool
                        if (def.tool != Tool.SELECT) vm.selectedId = null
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
            Tool.CROP -> OptionRow { CropOptions(vm, bars) }
            Tool.ROTATE -> OptionRow { RotateOptions(vm) }
            Tool.SELECT -> OptionRow { SelectOptions(vm) }
            Tool.BLUR -> OptionRow { RegionModeChoice(vm.regionMode) { vm.regionMode = it } }
            else -> {
                // Colours and width on separate rows, so neither scrolls out of sight on a phone.
                OptionRow { ColorChips(vm.color) { vm.color = it } }
                OptionRow {
                    WidthChoice(vm.widthLevel, if (vm.tool == Tool.TEXT) "Size" else "Width") { vm.widthLevel = it }
                }
            }
        }
    }
}

@Composable
private fun OptionRow(content: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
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
            vm.setCrop(g.toSource(cur.copy(t = max(cur.t, min(status, cur.b - 1f)))))
        },
        modifier = Modifier.height(52.dp).testTag("crop-status"),
    ) { Text("Remove status bar") }
    FilledTonalButton(
        onClick = {
            val cur = g.orientedCrop(vm.ops)
            val nav = bars.scaled(bars.navBar, shortSide)
            vm.setCrop(g.toSource(cur.copy(b = min(cur.b, max(g.height - nav, cur.t + 1f)))))
        },
        modifier = Modifier.height(52.dp).testTag("crop-nav"),
    ) { Text("Remove nav bar") }
    OutlinedButton(onClick = { vm.setCrop(null) }, modifier = Modifier.height(52.dp)) { Text("Reset") }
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
            }
            ColorChips(colorOf(op)) { vm.replace(op.recolored(it)) }
        }
    }
}

private fun colorOf(op: DrawOp): Int = when (op) {
    is com.levinium.photoeditor.model.StrokeOp -> op.color
    is com.levinium.photoeditor.model.RectOp -> op.color
    is com.levinium.photoeditor.model.ArrowOp -> op.color
    is TextOp -> op.color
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
            ) { Text(if (m == RegionMode.BLUR) "Blur" else "Pixelate") }
        }
    }
}
