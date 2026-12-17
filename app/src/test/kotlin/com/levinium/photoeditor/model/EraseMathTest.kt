package com.levinium.photoeditor.model

import org.junit.Assert.assertEquals
import org.junit.Test

class EraseMathTest {

    @Test
    fun smallHoleGetsAMinimumSquareAroundIt() {
        val c = EraseMath.context(R(1000f, 800f, 1040f, 830f), 4000, 3000)
        assertEquals(R(764f, 559f, 1276f, 1071f), c)
    }

    @Test
    fun areaNearACornerMovesInsideThePhoto() {
        val c = EraseMath.context(R(10f, 20f, 60f, 70f), 4000, 3000)
        assertEquals(R(0f, 0f, 512f, 512f), c)
    }

    @Test
    fun largeHoleGetsItsOwnSizeAroundIt() {
        val c = EraseMath.context(R(1000f, 1000f, 1600f, 1300f), 4000, 3000)
        assertEquals(R(400f, 400f, 2200f, 1900f), c)
    }

    @Test
    fun smallPhotoIsSeenWhole() {
        val c = EraseMath.context(R(100f, 100f, 150f, 150f), 300, 200)
        assertEquals(R(0f, 0f, 300f, 200f), c)
    }

    @Test
    fun largeAreasAreScaledDown() {
        val small = R(0f, 0f, 100f, 100f)
        assertEquals(1f, EraseMath.inputScale(R(0f, 0f, 1000f, 800f), small), 0f)
        assertEquals(0.5f, EraseMath.inputScale(R(0f, 0f, 3072f, 2000f), small), 0f)
    }

    @Test
    fun largeHolesAreScaledDown() {
        val area = R(0f, 0f, 1200f, 1200f)
        assertEquals(0.5f, EraseMath.inputScale(area, R(0f, 0f, 512f, 300f)), 0f)
        assertEquals(1f, EraseMath.inputScale(area, R(0f, 0f, 256f, 256f)), 0f)
    }
}
