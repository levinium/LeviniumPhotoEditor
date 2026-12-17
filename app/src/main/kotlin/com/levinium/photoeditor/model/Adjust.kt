package com.levinium.photoeditor.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.pow
import kotlin.math.roundToInt

/** A slider of the Adjust tool. Every value runs from -1 to 1, with 0 meaning unchanged. */
enum class AdjustParam(val label: String) {
    BRIGHTNESS("Brightness"),
    CONTRAST("Contrast"),
    HIGHLIGHTS("Highlights"),
    SHADOWS("Shadows"),
    SATURATION("Saturation"),
    WARMTH("Warmth"),
    TINT("Tint"),
    VIGNETTE("Vignette"),
}

@Serializable
data class Adjustments(val values: Map<AdjustParam, Float> = emptyMap()) {
    operator fun get(p: AdjustParam): Float = values[p] ?: 0f

    fun with(p: AdjustParam, v: Float): Adjustments {
        val clamped = v.coerceIn(-1f, 1f)
        return Adjustments(if (clamped == 0f) values - p else values + (p to clamped))
    }

    val isIdentity get() = values.values.all { it == 0f }

    companion object {
        fun of(vararg pairs: Pair<AdjustParam, Float>) = Adjustments(pairs.toMap())
    }
}

/** One-tap looks: a set of slider values, plus an optional sepia tone. */
enum class Filter(val label: String, val base: Adjustments, val sepia: Float = 0f) {
    NONE("Original", Adjustments()),
    WARM("Warm", Adjustments.of(AdjustParam.WARMTH to 0.5f, AdjustParam.SATURATION to 0.1f)),
    COOL("Cool", Adjustments.of(AdjustParam.WARMTH to -0.5f, AdjustParam.TINT to -0.1f)),
    VIVID("Vivid", Adjustments.of(AdjustParam.SATURATION to 0.45f, AdjustParam.CONTRAST to 0.15f)),
    BLACK_WHITE("B&W", Adjustments.of(AdjustParam.SATURATION to -1f, AdjustParam.CONTRAST to 0.1f)),
    NOIR(
        "Noir",
        Adjustments.of(
            AdjustParam.SATURATION to -1f, AdjustParam.CONTRAST to 0.5f, AdjustParam.SHADOWS to -0.3f,
            AdjustParam.VIGNETTE to 0.3f,
        ),
    ),
    SEPIA("Sepia", Adjustments(), sepia = 1f),
    FADE(
        "Fade",
        Adjustments.of(AdjustParam.CONTRAST to -0.3f, AdjustParam.SHADOWS to 0.5f, AdjustParam.SATURATION to -0.25f),
    ),
    VINTAGE(
        "Vintage",
        Adjustments.of(
            AdjustParam.CONTRAST to -0.15f, AdjustParam.SHADOWS to 0.3f, AdjustParam.WARMTH to 0.25f,
            AdjustParam.VIGNETTE to 0.4f,
        ),
        sepia = 0.35f,
    ),
    VIGNETTE("Vignette", Adjustments.of(AdjustParam.VIGNETTE to 0.6f)),
}

/**
 * The colour step of the edit. At most one is in effect; the editor replaces it in place.
 * It applies to the photo itself, before any annotation is drawn.
 */
@Serializable
@SerialName(OpNames.ADJUST)
data class AdjustOp(
    override val id: Long,
    val filter: Filter = Filter.NONE,
    val strength: Float = 1f,
    val adjust: Adjustments = Adjustments(),
) : Op {
    /** Filter values scaled by strength, plus the user's own slider values. */
    fun effective(): Adjustments {
        var out = Adjustments()
        for (p in AdjustParam.entries) out = out.with(p, filter.base[p] * strength + adjust[p])
        return out
    }

    val sepia get() = filter.sepia * strength
    val isIdentity get() = sepia == 0f && effective().isIdentity
}

private const val CHANNELS = 256
private const val MAX_CHANNEL = 255f
private const val BRIGHTNESS_GAIN = 1.5f
private const val CONTRAST_GAIN_UP = 1f
private const val CONTRAST_GAIN_DOWN = 0.7f
private const val TONE_GAIN = 0.3f
private const val WARMTH_GAIN = 0.12f
private const val TINT_GREEN_GAIN = 0.1f
private const val TINT_RB_GAIN = 0.06f
private const val LUMA_R = 0.2126f
private const val LUMA_G = 0.7152f
private const val LUMA_B = 0.0722f
private const val HALF = 0.5f

@Suppress("MagicNumber") // the standard sepia matrix
private val SEPIA = floatArrayOf(
    0.393f, 0.769f, 0.189f,
    0.349f, 0.686f, 0.168f,
    0.272f, 0.534f, 0.131f,
)

/** Pure colour maths, kept free of Android types so it can be unit tested. */
@Suppress("MagicNumber") // 3x3 matrix indices and sizes
object ColorMath {

    fun smoothstep(e0: Float, e1: Float, x: Float): Float {
        val t = ((x - e0) / (e1 - e0)).coerceIn(0f, 1f)
        return t * t * (3 - 2 * t)
    }

    /** Tone curve for one channel value in 0..1. */
    fun tone(v0: Float, a: Adjustments): Float {
        var v = v0
        val b = a[AdjustParam.BRIGHTNESS]
        // A power curve keeps black and white fixed and moves the midtones.
        if (b != 0f) v = if (b > 0) 1 - (1 - v).pow(1 + b * BRIGHTNESS_GAIN) else v.pow(1 - b * BRIGHTNESS_GAIN)
        val c = a[AdjustParam.CONTRAST]
        if (c != 0f) v = (v - HALF) * (1 + c * if (c > 0) CONTRAST_GAIN_UP else CONTRAST_GAIN_DOWN) + HALF
        val h = a[AdjustParam.HIGHLIGHTS]
        if (h != 0f) v += h * TONE_GAIN * smoothstep(HALF, 1f, v)
        val s = a[AdjustParam.SHADOWS]
        if (s != 0f) v += s * TONE_GAIN * (1 - smoothstep(0f, HALF, v))
        return v.coerceIn(0f, 1f)
    }

    /** 256-entry lookup table of [tone] in 0..255. */
    fun toneLut(a: Adjustments): IntArray = IntArray(CHANNELS) { i ->
        (tone(i / MAX_CHANNEL, a) * MAX_CHANNEL).roundToInt().coerceIn(0, CHANNELS - 1)
    }

    /** Row-major 3x3 colour matrix: tint and warmth, after saturation, after sepia. */
    fun colorMatrix(a: Adjustments, sepia: Float): FloatArray {
        var m = identity()
        if (sepia != 0f) m = FloatArray(9) { i -> (1 - sepia) * m[i] + sepia * SEPIA[i] }
        val s = 1 + a[AdjustParam.SATURATION]
        val sat = floatArrayOf(
            LUMA_R * (1 - s) + s, LUMA_G * (1 - s), LUMA_B * (1 - s),
            LUMA_R * (1 - s), LUMA_G * (1 - s) + s, LUMA_B * (1 - s),
            LUMA_R * (1 - s), LUMA_G * (1 - s), LUMA_B * (1 - s) + s,
        )
        m = multiply(sat, m)
        val w = a[AdjustParam.WARMTH]
        val t = a[AdjustParam.TINT]
        val diag = floatArrayOf(
            (1 + w * WARMTH_GAIN) * (1 + t * TINT_RB_GAIN),
            1 - t * TINT_GREEN_GAIN,
            (1 - w * WARMTH_GAIN) * (1 + t * TINT_RB_GAIN),
        )
        return FloatArray(9) { i -> m[i] * diag[i / 3] }
    }

    fun identity() = floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)

    private fun multiply(a: FloatArray, b: FloatArray) = FloatArray(9) { i ->
        val r = i / 3
        val c = i % 3
        a[r * 3] * b[c] + a[r * 3 + 1] * b[3 + c] + a[r * 3 + 2] * b[6 + c]
    }
}
