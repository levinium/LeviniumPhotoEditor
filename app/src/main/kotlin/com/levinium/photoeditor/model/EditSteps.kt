package com.levinium.photoeditor.model

/**
 * Short names for undo steps ("Arrow", "Delete Text", "Box (5)"), worked out by comparing the
 * document before and after. No Android types, so tests can cover it.
 */
object EditSteps {

    /** What the step from [before] to [after] did. */
    fun describe(before: List<Op>, after: List<Op>): String {
        val old = before.associateBy { it.id }
        val new = after.associateBy { it.id }
        val added = after.filter { it.id !in old }
        val removed = before.filter { it.id !in new }
        val changed = after.filter { op -> old[op.id]?.let { it != op } == true }
        val touched = added + removed + changed
        // Straightening moves every annotation, and a crop is one op edited in place: name the
        // cause, not everything it moved.
        return when {
            touched.isEmpty() -> "No change"
            touched.any { it is StraightenOp } -> "Straighten"
            touched.any { it is CropOp } -> if (removed.any { it is CropOp }) "Remove crop" else "Crop"
            else -> oneKind(added, removed, changed) ?: "Edit (${touched.size})"
        }
    }

    /** The name of a step that only added, only removed or only changed one op; else null. */
    private fun oneKind(added: List<Op>, removed: List<Op>, changed: List<Op>): String? = when {
        changed.isEmpty() && added.isEmpty() ->
            if (removed.all { it is GeometryOp }) "Reset rotation" else "Delete " + counted(removed)
        changed.isEmpty() && removed.isEmpty() -> counted(added)
        changed.size == 1 && added.isEmpty() && removed.isEmpty() -> changedName(changed[0])
        else -> null
    }

    /** Every step of [states] after the first, oldest first, as [describe] names it. */
    fun describeAll(states: List<List<Op>>): List<String> =
        states.zipWithNext { a, b -> describe(a, b) }

    private fun counted(ops: List<Op>): String {
        val names = ops.map(::name).distinct()
        return when {
            ops.size == 1 -> names[0]
            names.size == 1 -> "${names[0]} (${ops.size})"
            else -> "${ops.size} changes"
        }
    }

    private fun changedName(op: Op): String = when (op) {
        is AdjustOp -> name(op)
        else -> "Edit " + name(op)
    }

    /** The tool name a user would recognise for [op]. */
    fun name(op: Op): String = when (op) {
        is RotateOp -> "Rotate"
        is FlipOp -> "Flip"
        is StraightenOp -> "Straighten"
        is CropOp -> "Crop"
        is EraseOp -> "Erase"
        is AdjustOp -> if (op.filter != Filter.NONE) "Filter" else "Adjust"
        is DrawOp -> drawName(op)
    }

    private fun drawName(op: DrawOp): String = when (op) {
        is StrokeOp -> if (op.kind == StrokeKind.HIGHLIGHTER) "Highlight" else "Pen"
        is RectOp -> "Shape"
        is ArrowOp -> "Arrow"
        is TextOp -> "Text"
        is StepOp -> "Step ${op.number}"
        is RegionOp -> op.mode.label
    }
}
