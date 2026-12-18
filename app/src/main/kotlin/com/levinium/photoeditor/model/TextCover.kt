package com.levinium.photoeditor.model

import kotlin.math.max
import kotlin.math.min

/** How far the area hiding a piece of text reaches past the box the text reader gave for it. */
object TextCover {
    /** On every side, as a fraction of the text's height. */
    const val PAD = 0.2f

    /**
     * Before the first and after the last letter, as a fraction of the text's height. The reader's
     * box can start inside the first letter (the 4 of a card number, by a third of its height),
     * and a letter that peeks out can be read.
     */
    const val END_PAD = 0.7f

    /**
     * The area to hide for text at [text]. It stops at the nearest of the other [words] on the
     * line, but never closer than [PAD]: covering a neighbour's edge beats showing a letter.
     */
    fun area(text: R, words: List<OcrWord>): R {
        // Sideways text runs down the image, as the photo is not turned for reading.
        val sideways = text.height > text.width
        val box = if (sideways) text.flipped() else text
        val pad = box.height * PAD
        val end = box.height * END_PAD
        val others = words.map { if (sideways) it.rect.flipped() else it.rect }
            .filter { min(it.b, box.b) > max(it.t, box.t) }
        val before = others.filter { it.middle < box.l }.maxOfOrNull { it.r } ?: Float.NEGATIVE_INFINITY
        val after = others.filter { it.middle > box.r }.minOfOrNull { it.l } ?: Float.POSITIVE_INFINITY
        val area = R(
            min(max(box.l - end, before), box.l - pad), box.t - pad,
            max(min(box.r + end, after), box.r + pad), box.b + pad,
        )
        return if (sideways) area.flipped() else area
    }

    private val R.middle get() = (l + r) / 2

    private fun R.flipped() = R(t, l, b, r)
}
