package com.levinium.photoeditor.model

/**
 * Unlimited undo/redo over immutable op lists. Each entry is a whole document state, which
 * is cheap because ops are small immutable values shared between states.
 */
class History(initial: List<Op> = emptyList()) {
    private val states = mutableListOf(initial)
    private var index = 0

    val current: List<Op> get() = states[index]
    val canUndo get() = index > 0
    val canRedo get() = index < states.lastIndex
    val isEdited get() = current.isNotEmpty()

    fun push(next: List<Op>) {
        if (next == current) return
        while (states.lastIndex > index) states.removeAt(states.lastIndex)
        states.add(next)
        index++
    }

    fun undo(): List<Op> {
        if (canUndo) index--
        return current
    }

    fun redo(): List<Op> {
        if (canRedo) index++
        return current
    }
}
