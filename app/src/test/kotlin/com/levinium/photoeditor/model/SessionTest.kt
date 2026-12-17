package com.levinium.photoeditor.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionTest {

    private val stroke = StrokeOp(1, StrokeKind.PEN, listOf(P(1f, 2f), P(3f, 4f)), 0xFFFF0000.toInt(), 5f)
    private val rect = RectOp(2, R(10f, 10f, 50f, 40f), 0xFF00FF00.toInt(), 4f)
    private val arrow = ArrowOp(3, P(0f, 0f), P(100f, 80f), -1, 6f)
    private val text = TextOp(4, P(5f, 5f), "Hi \"there\"\nline 2", -16_777_216, 30f, listOf(0f, -1f, 1f, 0f))
    private val region = RegionOp(5, R(0f, 0f, 20f, 20f), RegionMode.BLUR)
    private val crop = CropOp(6, R(0f, 161f, 1080f, 2287f))
    private val adjust = AdjustOp(7, Filter.VINTAGE, 0.6f, Adjustments.of(AdjustParam.BRIGHTNESS to 0.3f))

    private fun history(): History = History().apply {
        push(listOf(stroke))
        push(listOf(stroke, rect))
        push(listOf(stroke, rect, arrow, RotateOp(8, true), FlipOp(9, false)))
        push(listOf(stroke, rect.recolored(-1), arrow, text, region, crop, adjust))
        undo()
    }

    @Test
    fun roundTripKeepsHistoryPositionAndSavedState() {
        val h = history()
        val saved = h.states[2]
        val text = Session.of("content://media/1", 42, "CROP", h, saved).encode()
        val back = Session.decode(text)!!
        val restored = back.history
        assertEquals(h.states, restored.states)
        assertEquals(h.index, restored.index)
        assertEquals(saved, back.savedOps)
        assertEquals("content://media/1", back.uri)
        assertEquals(42L, back.nextId)
        assertEquals("CROP", back.tool)
        assertTrue(restored.canRedo)
        assertEquals(h.states.last(), restored.redo())
    }

    @Test
    fun eachDistinctOpIsStoredOnce() {
        val session = Session.of("u", 1, null, history(), emptyList())
        // stroke, rect, arrow, rotate, flip, recoloured rect, text, region, crop, adjust
        assertEquals(10, session.ops.size)
    }

    @Test
    fun opTypesUseStableNames() {
        val json = Session.of("u", 1, null, History(listOf(crop, adjust)), emptyList()).encode()
        assertTrue(json, json.contains("\"type\":\"crop\""))
        assertTrue(json, json.contains("\"type\":\"adjust\""))
    }

    @Test
    fun markupExtrasRoundTrip() {
        val ops = listOf(
            RectOp(10, R(1f, 2f, 30f, 40f), -1, 3f, ShapeKind.ELLIPSE, filled = true),
            TextOp(11, P(5f, 5f), "Note", -1, 20f, background = true),
            StepOp(12, P(50f, 60f), 3, -65_536, 22f, listOf(0f, 1f, -1f, 0f)),
        )
        val json = Session.of("u", 13, "STEP", History(ops), emptyList()).encode()
        assertTrue(json, json.contains("\"type\":\"step\""))
        assertEquals(ops, Session.decode(json)!!.history.current)
    }

    @Test
    fun straightenRoundTrips() {
        val ops = listOf(StraightenOp(20, -3.4f), arrow)
        val json = Session.of("u", 21, "CROP", History(ops), emptyList()).encode()
        assertTrue(json, json.contains("\"type\":\"straighten\""))
        assertEquals(ops, Session.decode(json)!!.history.current)
        assertEquals(-3.4f, ops.straightenDegrees(), 0f)
    }

    @Test
    fun cropRatioRoundTripsAndOldSessionsHaveNone() {
        val json = Session.of("u", 1, "CROP", History(emptyList()), emptyList(), "R16_9").encode()
        assertEquals("R16_9", Session.decode(json)!!.cropRatio)
        assertEquals(null, Session.decode(json.replace(",\"cropRatio\":\"R16_9\"", ""))!!.cropRatio)
    }

    @Test
    fun sessionsFromBeforeMarkupExtrasStillLoad() {
        val old = Session.of("u", 3, null, History(listOf(rect, text)), emptyList()).encode()
            .replace(",\"shape\":\"RECT\",\"filled\":false", "")
            .replace(",\"background\":false", "")
        assertTrue(old, !old.contains("shape") && !old.contains("background"))
        assertEquals(listOf(rect, text), Session.decode(old)!!.history.current)
    }

    @Test
    fun unreadableSessionsAreIgnored() {
        assertNull(Session.decode("not json"))
        assertNull(Session.decode(""))
        val good = Session.of("u", 1, null, history(), emptyList())
        assertNull(Session.decode(good.copy(index = 99).encode()))
        assertNull(Session.decode(good.copy(saved = listOf(99)).encode()))
        assertNull(Session.decode(good.copy(version = Session.VERSION + 1).encode()))
    }
}
