package syu.justtrace.ui

import android.graphics.Bitmap
import kotlin.math.sqrt

/*
 * Outline (edge) filter, split in two so the slider stays responsive:
 *
 * 1. edgeStrengths() runs Sobel edge detection once per image. It is the slow part and does
 *    not depend on the outline level.
 * 2. outlinePixels() turns those strengths into black lines for one outline level.
 *    It is a single quick pass, so it can run on every slider move.
 */

// floor(sqrt(n)) for every n below 256², so most pixels need no square root. Strengths of
// 256 and more are capped at 255 anyway.
private val SQRT_TABLE = IntArray(256 * 256) { sqrt(it.toDouble()).toInt() }

private const val CLEAR = 0
private const val BLACK = 0xFF000000.toInt()

/** Edge strengths of one image, worked out once and reused for every outline level. */
class EdgeMap(val width: Int, val height: Int, val strengths: ByteArray) {
    companion object {
        /** Slow: reads the whole image. [checkCancelled] is called once per row. */
        fun of(source: Bitmap, checkCancelled: () -> Unit = {}): EdgeMap {
            val width = source.width
            val height = source.height
            val argb = IntArray(width * height)
            source.getPixels(argb, 0, width, 0, 0, width, height)
            return EdgeMap(width, height, edgeStrengths(argb, width, height, checkCancelled))
        }
    }

    /** Fast: the outline for [threshold], as a new bitmap. [buffer] is reused between calls. */
    fun render(threshold: Int, buffer: IntArray = IntArray(width * height)): Bitmap {
        outlinePixels(strengths, threshold, buffer)
        return Bitmap.createBitmap(buffer, width, height, Bitmap.Config.ARGB_8888)
    }
}

/**
 * Sobel edge strength for every pixel of an ARGB image, capped at 255 and stored as an
 * unsigned byte. Border pixels get 0. The cap doesn't change any outline, because outline
 * levels are always below 255.
 *
 * An image with transparency is measured on white and on black, keeping the stronger edge, so
 * both a black and a white shape on a transparent background get an outline.
 */
internal fun edgeStrengths(
    argb: IntArray,
    width: Int,
    height: Int,
    checkCancelled: () -> Unit = {}
): ByteArray {
    val strengths = ByteArray(width * height)
    addEdges(grayOn(255, argb), width, height, strengths, checkCancelled)
    if (argb.any { it ushr 24 != 255 }) {
        addEdges(grayOn(0, argb), width, height, strengths, checkCancelled)
    }
    return strengths
}

/** Brightness of every pixel as it looks on a [background] of that brightness. */
internal fun grayOn(background: Int, argb: IntArray) = IntArray(argb.size) { i ->
    val pixel = argb[i]
    val alpha = pixel ushr 24
    val r = (pixel shr 16) and 0xFF
    val g = (pixel shr 8) and 0xFF
    val b = pixel and 0xFF
    val gray = (0.299 * r + 0.587 * g + 0.114 * b).toInt()
    (gray * alpha + background * (255 - alpha)) / 255
}

/** Writes the edges of [gray] to [strengths] wherever they are stronger than what is there. */
private fun addEdges(
    gray: IntArray,
    width: Int,
    height: Int,
    strengths: ByteArray,
    checkCancelled: () -> Unit
) {
    for (y in 1 until height - 1) {
        checkCancelled()
        val row = y * width
        for (x in 1 until width - 1) {
            val i = row + x
            val topLeft = gray[i - width - 1]
            val top = gray[i - width]
            val topRight = gray[i - width + 1]
            val left = gray[i - 1]
            val right = gray[i + 1]
            val bottomLeft = gray[i + width - 1]
            val bottom = gray[i + width]
            val bottomRight = gray[i + width + 1]

            val gx = (topRight + 2 * right + bottomRight) - (topLeft + 2 * left + bottomLeft)
            val gy = (bottomLeft + 2 * bottom + bottomRight) - (topLeft + 2 * top + topRight)
            val squared = gx * gx + gy * gy
            val strength = if (squared < SQRT_TABLE.size) SQRT_TABLE[squared] else 255
            if (strength > (strengths[i].toInt() and 0xFF)) strengths[i] = strength.toByte()
        }
    }
}

/**
 * Writes black where the edge strength is above [threshold]. The rest is transparent, so the paper
 * stays fully visible between the lines.
 */
internal fun outlinePixels(strengths: ByteArray, threshold: Int, out: IntArray) {
    for (i in strengths.indices) {
        out[i] = if ((strengths[i].toInt() and 0xFF) > threshold) BLACK else CLEAR
    }
}
