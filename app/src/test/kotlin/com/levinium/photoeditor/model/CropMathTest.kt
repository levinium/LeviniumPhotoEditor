package com.levinium.photoeditor.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CropMathTest {
    // A full-screen screenshot framed with its bottom edge at y = 1848, as on the test phone.
    private val frame = R(213f, 394f, 867f, 1848f)
    private val slop = 88f

    private fun onlyBottom(h: CropHandle) = h.bottom && !h.top && !h.left && !h.right

    @Test
    fun touchOnBottomEdgeTakesBottom() = assertTrue(onlyBottom(CropMath.hit(frame, 700f, 1848f, slop)))

    @Test
    fun touchJustAboveBottomEdgeTakesBottom() = assertTrue(onlyBottom(CropMath.hit(frame, 700f, 1815f, slop)))

    @Test
    fun touchJustBelowBottomEdgeTakesBottom() = assertTrue(onlyBottom(CropMath.hit(frame, 700f, 1885f, slop)))

    @Test
    fun touchFarBelowImageStillTakesBottom() = assertTrue(onlyBottom(CropMath.hit(frame, 700f, 2100f, slop)))

    @Test
    fun touchNearCornerTakesBothEdges() {
        val h = CropMath.hit(frame, 860f, 1860f, slop)
        assertTrue(h.right && h.bottom)
        assertFalse(h.left || h.top)
    }

    @Test
    fun touchInsideMoves() = assertTrue(CropMath.hit(frame, 540f, 1100f, slop).isMove)

    @Test
    fun dragClampsToBoundsAndMinimumSize() {
        val bounds = R(0f, 0f, 1080f, 2404f)
        val down = CropMath.drag(bounds, CropHandle(false, false, false, true), 0f, 500f, bounds, 40f)
        assertEquals(2404f, down.b, 0.01f)
        val up = CropMath.drag(bounds, CropHandle(false, false, false, true), 0f, -5000f, bounds, 40f)
        assertEquals(40f, up.b, 0.01f)
    }

    @Test
    fun moveStaysInsideBounds() {
        val bounds = R(0f, 0f, 1080f, 2404f)
        val moved = CropMath.drag(R(100f, 100f, 500f, 500f), CropHandle.MOVE, -400f, 9000f, bounds, 40f)
        assertEquals(R(0f, 2004f, 400f, 2404f), moved)
    }

    private val screen = R(0f, 0f, 1080f, 2404f)
    private fun ratioOf(r: R) = r.width / r.height
    private fun inside(r: R, b: R) =
        r.l >= b.l - 0.01f && r.t >= b.t - 0.01f && r.r <= b.r + 0.01f && r.b <= b.b + 0.01f

    @Test
    fun fitRatioIsLargestCentredAndInside() {
        val square = CropMath.fitRatio(screen, screen, 1f)
        assertEquals(R(0f, 662f, 1080f, 1742f), square)
        // Centred near the top, it is pushed down to stay inside.
        val top = CropMath.fitRatio(R(0f, 0f, 1080f, 200f), screen, 1f)
        assertEquals(R(0f, 0f, 1080f, 1080f), top)
        val wide = CropMath.fitRatio(screen, screen, 16f / 9f)
        assertEquals(1080f, wide.width, 0.01f)
        assertEquals(16f / 9f, ratioOf(wide), 0.001f)
    }

    @Test
    fun cornerDragKeepsRatioAndOppositeCorner() {
        val start = R(100f, 500f, 500f, 800f) // 4:3
        val br = CropHandle(left = false, top = false, right = true, bottom = true)
        val out = CropMath.dragLocked(start, br, 200f, 10f, screen, 50f, 4f / 3f)
        assertEquals(4f / 3f, ratioOf(out), 0.001f)
        assertEquals(100f, out.l, 0.01f)
        assertEquals(500f, out.t, 0.01f)
        assertEquals(700f, out.r, 0.01f) // the larger pull (width) wins
    }

    @Test
    fun cornerDragStopsAtTheImageEdge() {
        val start = R(100f, 500f, 500f, 800f)
        val br = CropHandle(left = false, top = false, right = true, bottom = true)
        val out = CropMath.dragLocked(start, br, 5000f, 5000f, screen, 50f, 4f / 3f)
        assertTrue(inside(out, screen))
        assertEquals(1080f, out.r, 0.01f)
        assertEquals(4f / 3f, ratioOf(out), 0.001f)
    }

    @Test
    fun edgeDragKeepsRatioAndCentre() {
        val start = R(300f, 500f, 700f, 900f) // square
        val bottom = CropHandle(left = false, top = false, right = false, bottom = true)
        val out = CropMath.dragLocked(start, bottom, 0f, 200f, screen, 50f, 1f)
        assertEquals(R(200f, 500f, 800f, 1100f), out)
        // Far past the image width: limited so the width fits, and still inside.
        val big = CropMath.dragLocked(start, bottom, 0f, 3000f, screen, 50f, 1f)
        assertTrue(inside(big, screen))
        assertEquals(1f, ratioOf(big), 0.001f)
        assertEquals(1080f, big.width, 0.01f)
    }

    @Test
    fun lockedDragKeepsMinimumSize() {
        val start = R(300f, 500f, 700f, 800f)
        val tl = CropHandle(left = true, top = true, right = false, bottom = false)
        val out = CropMath.dragLocked(start, tl, 2000f, 2000f, screen, 60f, 16f / 9f)
        assertTrue(out.width >= 60f - 0.01f && out.height >= 60f - 0.01f)
        assertEquals(700f, out.r, 0.01f)
        assertEquals(800f, out.b, 0.01f)
    }

    @Test
    fun ratioFollowsTheFrameShape() {
        assertEquals(3f / 4f, CropRatio.R4_3.value(portrait = true, imageWidth = 1080f, imageHeight = 2404f)!!, 0.001f)
        assertEquals(4f / 3f, CropRatio.R4_3.value(portrait = false, imageWidth = 1080f, imageHeight = 2404f)!!, 0.001f)
        assertEquals(1080f / 2404f, CropRatio.ORIGINAL.value(true, 1080f, 2404f)!!, 0.001f)
        assertEquals(null, CropRatio.FREE.value(true, 1080f, 2404f))
    }
}
