package com.levinium.photoeditor.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AffineTest {

    private val w = 6000f
    private val h = 4500f

    private fun close(a: P, b: P) {
        assertEquals(a.x, b.x, 0.05f)
        assertEquals(a.y, b.y, 0.05f)
    }

    @Test
    fun zeroDegreesIsIdentity() = assertEquals(Affine.IDENTITY, Affine.straighten(w, h, 0f))

    @Test
    fun centreStaysPut() = close(P(w / 2, h / 2), Affine.straighten(w, h, 7f).map(P(w / 2, h / 2)))

    @Test
    fun turnedImageCoversTheWholeFrame() {
        for (deg in listOf(-45f, -12.5f, -1f, 0.3f, 4f, 30f, 45f)) {
            val back = Affine.straighten(w, h, deg).inverse()
            // Every corner of the frame must come from inside the source image.
            for (corner in listOf(P(0f, 0f), P(w, 0f), P(w, h), P(0f, h))) {
                val src = back.map(corner)
                assertTrue("$deg $src", src.x >= -0.5f && src.x <= w + 0.5f && src.y >= -0.5f && src.y <= h + 0.5f)
            }
        }
    }

    @Test
    fun coverIsTight() {
        // Some frame corner lands on the source edge: no more zoom than needed.
        for (deg in listOf(-20f, 10f)) {
            val back = Affine.straighten(w, h, deg).inverse()
            val gap = listOf(P(0f, 0f), P(w, 0f), P(w, h), P(0f, h)).map(back::map).minOf { src ->
                listOf(src.x, w - src.x, src.y, h - src.y).minOf { kotlin.math.abs(it) }
            }
            assertTrue("$deg $gap", gap < 0.5f)
        }
    }

    @Test
    fun positiveTurnsClockwiseOnScreen() {
        // y points down, so a point right of centre moves down for a clockwise turn.
        val t = Affine.straighten(w, h, 10f)
        assertTrue(t.map(P(w / 2 + 1000f, h / 2)).y > h / 2)
    }

    @Test
    fun thenAndInverseRoundTrip() {
        val t = Affine.straighten(w, h, 5f).then(Affine.straighten(w, h, -3f).inverse())
        val p = P(1234f, 567f)
        close(p, t.inverse().map(t.map(p)))
    }

    @Test
    fun mapRectBoundsTheTurnedCorners() {
        val t = Affine.straighten(w, h, 30f)
        val r = R(1000f, 1000f, 2000f, 1500f)
        val m = t.mapRect(r)
        listOf(P(r.l, r.t), P(r.r, r.t), P(r.r, r.b), P(r.l, r.b)).map(t::map).forEach {
            assertTrue(m.contains(it) || m.inflate(0.01f).contains(it))
        }
    }
}
