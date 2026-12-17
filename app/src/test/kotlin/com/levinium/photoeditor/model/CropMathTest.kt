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
}
