package com.levinium.photos.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ZoomTest {
    private val view = P(1000f, 2000f)
    private val photo = Zoom.fitted(4000, 3000, view)
    private val still = P(0f, 0f)

    @Test
    fun `fits the photo inside the view`() {
        assertEquals(P(1000f, 750f), photo)
        assertEquals(P(500f, 2000f), Zoom.fitted(500, 2000, view))
        assertEquals(P(0f, 0f), Zoom.fitted(0, 0, view))
    }

    @Test
    fun `keeps the point under the fingers still`() =
        // 100 px right of the centre is 300 px away at three times the size, so it moves back 200.
        assertEquals(-200f, Zoom().by(3f, P(100f, 0f), still, photo, view).x, 0.01f)

    @Test
    fun `stops at the photo's edges`() {
        val z = Zoom(2f).by(1f, still, P(9000f, 9000f), photo, view)
        assertEquals(500f, z.x, 0.01f)
        // 750 x 2 is shorter than the view: nothing to scroll to.
        assertEquals(0f, z.y, 0.01f)
    }

    @Test
    fun `stays between fitted and the largest zoom`() {
        assertEquals(Zoom(), Zoom(2f, 300f, 0f).by(0.1f, still, still, photo, view))
        assertEquals(Zoom.MAX, Zoom(4f).by(9f, still, still, photo, view).scale, 0.01f)
    }

    @Test
    fun `moves part of the way`() =
        assertEquals(Zoom(2f, 50f, -10f), Zoom().towards(Zoom(3f, 100f, -20f), 0.5f))
}
