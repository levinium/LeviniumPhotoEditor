package com.levinium.photoeditor.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Everything needed to bring an edit back after Android ends the process in the background:
 * the image, the whole undo history, and what had been saved. The bitmap itself is not kept;
 * it is decoded again from [uri].
 *
 * Each distinct op is stored once in [ops]; history states and the saved state refer to it
 * by index, because consecutive states share almost all of their ops.
 */
@Serializable
data class Session(
    val version: Int = VERSION,
    val uri: String,
    val nextId: Long,
    val tool: String? = null,
    val cropRatio: String? = null,
    val ops: List<Op>,
    val states: List<List<Int>>,
    val index: Int,
    val saved: List<Int>,
) {
    val history: History get() = History.restore(states.map { s -> s.map(ops::get) }, index)
    val savedOps: List<Op> get() = saved.map(ops::get)

    fun encode(): String = JSON.encodeToString(serializer(), this)

    companion object {
        const val VERSION = 1

        private val JSON = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }

        fun of(
            uri: String,
            nextId: Long,
            tool: String?,
            history: History,
            savedOps: List<Op>,
            cropRatio: String? = null,
        ): Session {
            val table = LinkedHashMap<Op, Int>()
            fun ref(list: List<Op>) = list.map { op -> table.getOrPut(op) { table.size } }
            val states = history.states.map(::ref)
            val saved = ref(savedOps)
            return Session(
                uri = uri,
                nextId = nextId,
                tool = tool,
                cropRatio = cropRatio,
                ops = table.keys.toList(),
                states = states,
                index = history.index,
                saved = saved,
            )
        }

        /** Null when [text] is not a session this version can read. */
        fun decode(text: String): Session? = runCatching { JSON.decodeFromString(serializer(), text) }
            .getOrNull()
            ?.takeIf { it.isConsistent() }

        private fun Session.isConsistent(): Boolean {
            val refs = ops.indices
            return version == VERSION && index in states.indices &&
                states.all { s -> s.all { it in refs } } && saved.all { it in refs }
        }
    }
}

/**
 * Serial names of the op types. They are written to disk, so they stay fixed even if a class
 * is renamed.
 */
internal object OpNames {
    const val ROTATE = "rotate"
    const val FLIP = "flip"
    const val CROP = "crop"
    const val STROKE = "stroke"
    const val RECT = "rect"
    const val ARROW = "arrow"
    const val TEXT = "text"
    const val REGION = "region"
    const val STEP = "step"
    const val STRAIGHTEN = "straighten"
    const val ADJUST = "adjust"
    const val ERASE = "erase"
}
