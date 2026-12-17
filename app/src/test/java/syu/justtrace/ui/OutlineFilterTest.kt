package syu.justtrace.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class OutlineFilterTest {

    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()
    private val clear = 0

    // The previous per-pixel implementation, kept here to check the new one gives the same result
    private fun referenceOutline(argb: IntArray, width: Int, height: Int, threshold: Int): IntArray {
        val gray = Array(height) { y ->
            IntArray(width) { x ->
                val p = argb[y * width + x]
                (0.299 * ((p shr 16) and 0xFF) + 0.587 * ((p shr 8) and 0xFF) + 0.114 * (p and 0xFF)).toInt()
            }
        }
        val sx = arrayOf(intArrayOf(-1, 0, 1), intArrayOf(-2, 0, 2), intArrayOf(-1, 0, 1))
        val sy = arrayOf(intArrayOf(-1, -2, -1), intArrayOf(0, 0, 0), intArrayOf(1, 2, 1))
        val out = IntArray(width * height) { clear }
        for (y in 1 until height - 1) for (x in 1 until width - 1) {
            var gx = 0
            var gy = 0
            for (ky in -1..1) for (kx in -1..1) {
                gx += gray[y + ky][x + kx] * sx[ky + 1][kx + 1]
                gy += gray[y + ky][x + kx] * sy[ky + 1][kx + 1]
            }
            val magnitude = kotlin.math.sqrt((gx * gx + gy * gy).toDouble()).toInt()
            out[y * width + x] = if (magnitude > threshold) black else clear
        }
        return out
    }

    private fun render(argb: IntArray, width: Int, height: Int, threshold: Int): IntArray {
        val out = IntArray(width * height)
        outlinePixels(edgeStrengths(argb, width, height), threshold, out)
        return out
    }

    @Test
    fun matchesPreviousImplementationAtEveryLevel() {
        val width = 37
        val height = 23
        val random = Random(42)
        val argb = IntArray(width * height) { 0xFF000000.toInt() or random.nextInt(0x1000000) }
        for (threshold in listOf(10, 50, 100, 150)) {
            val expected = referenceOutline(argb, width, height, threshold)
            val actual = render(argb, width, height, threshold)
            assertEquals("level $threshold", expected.toList(), actual.toList())
        }
    }

    @Test
    fun flatImageHasNoLines() {
        val argb = IntArray(10 * 10) { 0xFF808080.toInt() }
        assertTrue(render(argb, 10, 10, 10).all { it == clear })
    }

    @Test
    fun sharpEdgeBecomesLineAndHigherLevelKeepsOnlyStrongEdges() {
        // Left half black, right half white: a strong vertical edge in the middle
        val width = 10
        val height = 6
        val argb = IntArray(width * height) { i -> if (i % width < 5) black else white }
        val out = render(argb, width, height, 150)
        for (y in 1 until height - 1) {
            assertEquals(black, out[y * width + 4])
            assertEquals(black, out[y * width + 5])
            assertEquals(clear, out[y * width + 1])
            assertEquals(clear, out[y * width + 8])
        }
    }

    @Test
    fun shapeOnTransparentBackgroundHasLines() {
        // Left half a shape, right half transparent (which is stored as black)
        val width = 10
        val height = 6
        for (shape in listOf(black, white)) {
            val argb = IntArray(width * height) { i -> if (i % width < 5) shape else 0 }
            val out = render(argb, width, height, 150)
            for (y in 1 until height - 1) {
                assertEquals(black, out[y * width + 4])
                assertEquals(black, out[y * width + 5])
                assertEquals(clear, out[y * width + 1])
                assertEquals(clear, out[y * width + 8])
            }
        }
    }

    @Test
    fun checkCancelledIsCalledForEachInnerRow() {
        var calls = 0
        edgeStrengths(IntArray(8 * 5) { black }, 8, 5, checkCancelled = { calls++ })
        assertEquals(3, calls)
    }
}
