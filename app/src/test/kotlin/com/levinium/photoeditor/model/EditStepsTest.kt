package com.levinium.photoeditor.model

import org.junit.Assert.assertEquals
import org.junit.Test

class EditStepsTest {
    private val arrow = ArrowOp(1, P(0f, 0f), P(10f, 10f), 0, 2f)
    private val text = TextOp(2, P(5f, 5f), "Hi", 0, 12f)
    private val box = RegionOp(3, R(0f, 0f, 5f, 5f), RegionMode.BOX)

    @Test
    fun addingOneOpNamesItsTool() {
        assertEquals("Arrow", EditSteps.describe(emptyList(), listOf(arrow)))
    }

    @Test
    fun addingSeveralOfOneKindCountsThem() {
        val boxes = (10L..14L).map { box.copy(id = it) }
        assertEquals("Box (5)", EditSteps.describe(listOf(arrow), listOf(arrow) + boxes))
    }

    @Test
    fun deletingAndEditingSayWhich() {
        assertEquals("Delete Text", EditSteps.describe(listOf(arrow, text), listOf(arrow)))
        assertEquals("Edit Text", EditSteps.describe(listOf(text), listOf(text.copy(text = "Hello"))))
    }

    @Test
    fun cropAndStraightenNameTheCauseNotWhatMoved() {
        val crop = CropOp(4, R(0f, 0f, 50f, 50f))
        assertEquals("Crop", EditSteps.describe(listOf(arrow), listOf(arrow, crop)))
        assertEquals("Crop", EditSteps.describe(listOf(crop), listOf(crop.copy(rect = R(1f, 1f, 50f, 50f)))))
        assertEquals("Remove crop", EditSteps.describe(listOf(crop), emptyList()))
        val turned = listOf(arrow.copy(to = P(12f, 8f)), StraightenOp(5, 3f))
        assertEquals("Straighten", EditSteps.describe(listOf(arrow), turned))
    }

    @Test
    fun resettingOrientationIsOneStep() {
        val ops = listOf(RotateOp(6, true), FlipOp(7, false))
        assertEquals("Reset rotation", EditSteps.describe(ops + arrow, listOf(arrow)))
    }

    @Test
    fun colourChangesAreAdjustOrFilter() {
        val plain = AdjustOp(8)
        assertEquals("Adjust", EditSteps.describe(emptyList(), listOf(plain)))
        assertEquals("Filter", EditSteps.describe(listOf(plain), listOf(plain.copy(filter = Filter.WARM))))
    }

    @Test
    fun describeAllNamesEveryStepAfterTheFirst() {
        val states = listOf(emptyList(), listOf(arrow), listOf(arrow, text))
        assertEquals(listOf("Arrow", "Text"), EditSteps.describeAll(states))
    }
}
