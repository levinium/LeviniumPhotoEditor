package com.levinium.photoeditor.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.ln

class FaceDecodeTest {

    /** Raw outputs for stride [stride] with one confident cell at ([col], [row]). */
    private fun oneFace(stride: Int, col: Int, row: Int, cells: Float): Triple<FloatArray, FloatArray, FloatArray> {
        val n = (FaceDecode.INPUT / stride) * (FaceDecode.INPUT / stride)
        val cls = FloatArray(n)
        val obj = FloatArray(n)
        val bbox = FloatArray(n * 4)
        val i = row * (FaceDecode.INPUT / stride) + col
        cls[i] = 0.95f
        obj[i] = 0.9f
        bbox[i * 4] = 0.5f
        bbox[i * 4 + 1] = 0.5f
        bbox[i * 4 + 2] = ln(cells)
        bbox[i * 4 + 3] = ln(cells * 1.25f)
        return Triple(cls, obj, bbox)
    }

    @Test
    fun decodesCentreAndSize() {
        val (cls, obj, bbox) = oneFace(16, col = 10, row = 4, cells = 4f)
        val faces = FaceDecode.decode(16, cls, obj, bbox, minScore = 0.5f)
        assertEquals(1, faces.size)
        val r = faces[0].rect
        // Centre (10.5, 4.5) cells of 16 px; 4 x 5 cells.
        assertEquals(168f - 32f, r.l, 0.01f)
        assertEquals(72f - 40f, r.t, 0.01f)
        assertEquals(64f, r.width, 0.01f)
        assertEquals(80f, r.height, 0.01f)
        assertEquals(kotlin.math.sqrt(0.95f * 0.9f), faces[0].score, 0.0001f)
    }

    @Test
    fun dropsWeakScores() {
        val (cls, obj, bbox) = oneFace(8, col = 3, row = 3, cells = 2f)
        obj[3 * 80 + 3] = 0.2f // sqrt(0.95 * 0.2) = 0.44
        assertTrue(FaceDecode.decode(8, cls, obj, bbox, minScore = 0.5f).isEmpty())
    }

    @Test
    fun mergeKeepsTheBestOfOverlappingBoxes() {
        val a = FaceBox(R(100f, 100f, 200f, 220f), 0.9f)
        val b = FaceBox(R(105f, 98f, 204f, 225f), 0.8f) // same face, seen again in a tile
        val c = FaceBox(R(400f, 100f, 480f, 200f), 0.7f) // another face
        assertEquals(listOf(a, c), FaceDecode.merge(listOf(b, c, a)))
    }

    @Test
    fun mergeDropsAPartialBoxInsideAFullOne() {
        val full = FaceBox(R(100f, 100f, 200f, 220f), 0.92f)
        val cut = FaceBox(R(150f, 100f, 200f, 220f), 0.75f) // the half a tile edge left
        assertEquals(listOf(full), FaceDecode.merge(listOf(cut, full)))
    }
}
