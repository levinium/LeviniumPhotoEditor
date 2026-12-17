package com.levinium.photoeditor.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/** A point in source-bitmap pixels. */
@Serializable
data class P(val x: Float, val y: Float) {
    operator fun plus(o: P) = P(x + o.x, y + o.y)
    operator fun minus(o: P) = P(x - o.x, y - o.y)
}

/** An axis-aligned rectangle in source-bitmap pixels, always normalised (l <= r, t <= b). */
@Serializable
data class R(val l: Float, val t: Float, val r: Float, val b: Float) {
    val width get() = r - l
    val height get() = b - t
    fun contains(p: P) = p.x in l..r && p.y in t..b
    fun inflate(d: Float) = R(l - d, t - d, r + d, b + d)
    fun offset(d: P) = R(l + d.x, t + d.y, r + d.x, b + d.y)
    fun divided(s: Float) = R(l / s, t / s, r / s, b / s)

    companion object {
        fun of(a: P, b: P) = R(min(a.x, b.x), min(a.y, b.y), max(a.x, b.x), max(a.y, b.y))
    }
}

enum class StrokeKind { PEN, HIGHLIGHTER }

/** The outline of a shape op. The names are stored in saved sessions: add, never rename. */
enum class ShapeKind(val label: String) { RECT("Box"), ROUNDED("Rounded"), ELLIPSE("Ellipse") }
/**
 * How a redaction area hides what is under it. [BOX] is the only one that cannot be partly
 * undone by software that guesses text from pixelated or blurred screenshots.
 * The names are stored in saved sessions: add, never rename.
 */
enum class RegionMode(val label: String) { BLUR("Blur"), PIXELATE("Pixelate"), BOX("Box") }

/**
 * One step of the edit. The document is the original bitmap plus an ordered list of these.
 * Every coordinate is in source-bitmap pixels, so a later rotate or flip carries earlier
 * annotations and the crop with it. Ops are immutable: an edit replaces an op by id.
 */
@Serializable
sealed interface Op {
    val id: Long
}

/** Geometry ops change the orientation; they are applied in list order. */
@Serializable
sealed interface GeometryOp : Op

@Serializable
@SerialName(OpNames.ROTATE)
data class RotateOp(override val id: Long, val clockwise: Boolean) : GeometryOp
@Serializable
@SerialName(OpNames.FLIP)
data class FlipOp(override val id: Long, val horizontal: Boolean) : GeometryOp

/**
 * Turns the photo by [degrees] (clockwise on screen, in source orientation) and zooms it to
 * cover its frame (see [Affine.straighten]). Draw ops are kept in these straightened
 * coordinates, so the editor maps them along when the angle changes. At most one is in effect.
 */
@Serializable
@SerialName(OpNames.STRAIGHTEN)
data class StraightenOp(override val id: Long, val degrees: Float) : Op

/** The straighten angle in effect, in degrees; zero when there is none. */
fun List<Op>.straightenDegrees(): Float = filterIsInstance<StraightenOp>().firstOrNull()?.degrees ?: 0f

/**
 * Part of the photo filled in by the object eraser: [png] (a base64 PNG, transparent outside the
 * erased area) drawn into [rect], in source pixels before straightening. It is part of the photo,
 * not an annotation: drawn under the colour step and every annotation, and never mapped by
 * straighten. Erases are drawn in list order, each over the ones before.
 */
@Serializable
@SerialName(OpNames.ERASE)
data class EraseOp(override val id: Long, val rect: R, val png: String) : Op {
    // The patch can be large; logs and debuggers need only where it is.
    override fun toString() = "EraseOp(id=$id, rect=$rect, png=${png.length} chars)"
}

/** At most one crop is in effect: the editor replaces it rather than adding another. */
@Serializable
@SerialName(OpNames.CROP)
data class CropOp(override val id: Long, val rect: R) : Op

/** Ops that draw onto the image, in list order. */
@Serializable
sealed interface DrawOp : Op {
    fun moved(d: P): DrawOp
    fun recolored(color: Int): DrawOp

    /** The op carried through [t]. Rectangles become the bounds of their turned corners. */
    fun mapped(t: Affine): DrawOp
}

@Serializable
@SerialName(OpNames.STROKE)
data class StrokeOp(
    override val id: Long,
    val kind: StrokeKind,
    val points: List<P>,
    val color: Int,
    val width: Float,
) : DrawOp {
    override fun moved(d: P) = copy(points = points.map { it + d })
    override fun recolored(color: Int) = copy(color = color)
    override fun mapped(t: Affine) = copy(points = points.map(t::map), width = width * t.scale)
}

@Serializable
@SerialName(OpNames.RECT)
data class RectOp(
    override val id: Long,
    val rect: R,
    val color: Int,
    val width: Float,
    val shape: ShapeKind = ShapeKind.RECT,
    val filled: Boolean = false,
) : DrawOp {
    override fun moved(d: P) = copy(rect = rect.offset(d))
    override fun recolored(color: Int) = copy(color = color)
    override fun mapped(t: Affine) = copy(rect = t.mapRect(rect), width = width * t.scale)
}

@Serializable
@SerialName(OpNames.ARROW)
data class ArrowOp(override val id: Long, val from: P, val to: P, val color: Int, val width: Float) : DrawOp {
    override fun moved(d: P) = copy(from = from + d, to = to + d)
    override fun recolored(color: Int) = copy(color = color)
    override fun mapped(t: Affine) = copy(from = t.map(from), to = t.map(to), width = width * t.scale)
}

/**
 * Text drawn at [at] (top-left of the first line). [lin] is the 2x2 linear transform
 * (a, b, c, d as in Matrix MSCALE_X, MSKEW_X, MSKEW_Y, MSCALE_Y) from text space to source
 * space, captured when the text was placed so it reads upright on the view it was typed on.
 */
@Serializable
@SerialName(OpNames.TEXT)
data class TextOp(
    override val id: Long,
    val at: P,
    val text: String,
    val color: Int,
    val size: Float,
    val lin: List<Float> = listOf(1f, 0f, 0f, 1f),
    /** Draws a filled box of [color] behind the text, and the text in black or white on it. */
    val background: Boolean = false,
) : DrawOp {
    override fun moved(d: P) = copy(at = at + d)
    override fun recolored(color: Int) = copy(color = color)
    override fun mapped(t: Affine) = copy(at = t.map(at), lin = t.timesLinear(lin))
}

/**
 * A numbered step marker: a filled circle of [radius] centred on [at] with [number] in it.
 * [lin] is as in [TextOp], so the number reads upright on the view it was placed on.
 */
@Serializable
@SerialName(OpNames.STEP)
data class StepOp(
    override val id: Long,
    val at: P,
    val number: Int,
    val color: Int,
    val radius: Float,
    val lin: List<Float> = listOf(1f, 0f, 0f, 1f),
) : DrawOp {
    override fun moved(d: P) = copy(at = at + d)
    override fun recolored(color: Int) = copy(color = color)
    override fun mapped(t: Affine) = copy(at = t.map(at), lin = t.timesLinear(lin))
}

@Serializable
@SerialName(OpNames.REGION)
data class RegionOp(override val id: Long, val rect: R, val mode: RegionMode) : DrawOp {
    override fun moved(d: P) = copy(rect = rect.offset(d))
    override fun recolored(color: Int) = this

    // The bounds of the turned area: a redaction may grow, never shrink.
    override fun mapped(t: Affine) = copy(rect = t.mapRect(rect))
}

/** Distance from [p] to the segment [a]-[b]. */
fun distToSegment(p: P, a: P, b: P): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val len2 = dx * dx + dy * dy
    if (len2 == 0f) return hypot(p.x - a.x, p.y - a.y)
    val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / len2).coerceIn(0f, 1f)
    return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
}

/** Distance from [p] to the outline of [r]; zero when inside it. */
fun distToRect(p: P, r: R): Float {
    if (r.contains(p)) return 0f
    val dx = max(max(r.l - p.x, 0f), p.x - r.r)
    val dy = max(max(r.t - p.y, 0f), p.y - r.b)
    return hypot(dx, dy)
}
