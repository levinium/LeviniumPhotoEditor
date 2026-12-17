package com.levinium.photoeditor.model

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorMathTest {

    @Test
    fun identityChangesNothing() {
        val lut = ColorMath.toneLut(Adjustments())
        for (i in 0..255) assertEquals(i, lut[i])
        assertArrayEquals(ColorMath.identity(), ColorMath.colorMatrix(Adjustments(), 0f), 1e-6f)
    }

    @Test
    fun brightnessKeepsEndsAndLiftsMidtones() {
        val lut = ColorMath.toneLut(Adjustments.of(AdjustParam.BRIGHTNESS to 0.5f))
        assertEquals(0, lut[0])
        assertEquals(255, lut[255])
        assertTrue(lut[128] > 150)
        val darker = ColorMath.toneLut(Adjustments.of(AdjustParam.BRIGHTNESS to -0.5f))
        assertTrue(darker[128] < 100)
    }

    @Test
    fun contrastSpreadsAroundMiddle() {
        val lut = ColorMath.toneLut(Adjustments.of(AdjustParam.CONTRAST to 0.5f))
        assertTrue(lut[64] < 64)
        assertTrue(lut[192] > 192)
    }

    @Test
    fun shadowsLiftOnlyDarkTones() {
        val lut = ColorMath.toneLut(Adjustments.of(AdjustParam.SHADOWS to 1f))
        assertTrue(lut[30] > 50)
        assertEquals(230, lut[230])
    }

    @Test
    fun fullDesaturationGivesGrey() {
        val m = ColorMath.colorMatrix(Adjustments.of(AdjustParam.SATURATION to -1f), 0f)
        // Pure red becomes the same value on every channel.
        val r = m[0] * 255
        val g = m[3] * 255
        val b = m[6] * 255
        assertEquals(r, g, 1e-3f)
        assertEquals(r, b, 1e-3f)
    }

    @Test
    fun warmthRaisesRedAndLowersBlue() {
        val m = ColorMath.colorMatrix(Adjustments.of(AdjustParam.WARMTH to 1f), 0f)
        assertTrue(m[0] > 1f)
        assertTrue(m[8] < 1f)
    }

    @Test
    fun filterStrengthScalesAndSlidersAdd() {
        val op = AdjustOp(1, Filter.WARM, 0.5f, Adjustments.of(AdjustParam.WARMTH to 0.1f))
        assertEquals(0.35f, op.effective()[AdjustParam.WARMTH], 1e-6f)
        assertTrue(AdjustOp(1).isIdentity)
        assertTrue(AdjustOp(1, Filter.SEPIA, 0f).isIdentity)
    }

    @Test
    fun valuesClampToRange() {
        val a = Adjustments().with(AdjustParam.CONTRAST, 3f)
        assertEquals(1f, a[AdjustParam.CONTRAST], 0f)
        assertTrue(Adjustments().with(AdjustParam.CONTRAST, 0f).values.isEmpty())
    }
}
