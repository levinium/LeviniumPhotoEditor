package com.levinium.photoeditor.model

import org.junit.Assert.assertEquals
import org.junit.Test

class TextCoverTest {
    private val number = R(100f, 50f, 400f, 70f)

    private fun word(l: Float, t: Float, r: Float, b: Float) = OcrWord("x", R(l, t, r, b))

    private fun check(l: Float, t: Float, r: Float, b: Float, actual: R) {
        assertEquals(l, actual.l, 0.01f)
        assertEquals(t, actual.t, 0.01f)
        assertEquals(r, actual.r, 0.01f)
        assertEquals(b, actual.b, 0.01f)
    }

    @Test
    fun `reaches well past the first and last letter`() =
        check(86f, 46f, 414f, 74f, TextCover.area(number, emptyList()))

    @Test
    fun `stops at the neighbouring words`() =
        check(90f, 46f, 408f, 74f, TextCover.area(number, listOf(word(40f, 50f, 90f, 70f), word(408f, 50f, 450f, 70f))))

    @Test
    fun `keeps the smallest padding when a neighbour touches`() =
        check(96f, 46f, 404f, 74f, TextCover.area(number, listOf(word(40f, 50f, 99f, 70f), word(401f, 50f, 450f, 70f))))

    @Test
    fun `ignores its own words and other lines`() {
        val own = listOf(word(100f, 50f, 240f, 70f), word(250f, 50f, 400f, 70f))
        check(86f, 46f, 414f, 74f, TextCover.area(number, own + word(40f, 90f, 95f, 110f)))
    }

    @Test
    fun `sideways text reaches along its own direction`() =
        check(46f, 90f, 74f, 414f, TextCover.area(R(50f, 100f, 70f, 400f), listOf(word(50f, 40f, 70f, 90f))))
}
