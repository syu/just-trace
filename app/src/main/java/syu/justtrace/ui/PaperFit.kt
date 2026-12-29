package syu.justtrace.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.sign
import kotlin.math.sqrt

/*
 * "Fit to paper": the camera's slant and the sheet's place, from the sheet's four corners on the
 * screen. The corners give the paper's perspective, and with the camera's focal length its slant.
 * In the flat view of that slant (see Tilt.kt), the sheet is then a rectangle of its true shape,
 * so no paper size is needed. Points are in pixels from the middle of the view.
 */

// A sheet whose sides come out more different than this is taken to be a mistake
private const val MAX_ASPECT = 4f

/**
 * How far from the middle of the screen to its edge a sheet that fills it may reach. The desk left
 * around the sheet is what it is found by the next time.
 */
internal const val SCREEN_SHARE = 0.95f

/**
 * A sheet of paper seen with a camera [slant] on a [view] of that size, as a rectangle in the flat
 * view of [slantMatrix]: its [centre], its [size], and the [angle] by which it is turned
 * clockwise, in degrees.
 */
internal data class SheetFit(val slant: Slant, val centre: Offset, val size: Size, val angle: Float, val view: Size) {

    /** The same sheet after the camera zoomed in [change] times. */
    fun zoomedBy(change: Float) = copy(centre = centre * change, size = size * change)
}

/**
 * The sheet whose [corners], clockwise from its top left as seen, are where a camera with a
 * [focal] length of that many pixels shows them on a view of [size]; or null if they can't be a
 * sheet, or the slant is steeper than [usableSlant] lets the view show.
 */
internal fun fitSheet(corners: List<Offset>, focal: Float, size: Size): SheetFit? {
    val slant = slantOf(corners, focal) ?: return null
    if (usableSlant(slant, focal, size).degrees < slant.degrees) return null

    val (topLeft, topRight, bottomRight, bottomLeft) = corners.map(slantMatrix(slant, focal).inverse()::map)
    val top = topRight - topLeft
    val width = (top.getDistance() + (bottomRight - bottomLeft).getDistance()) / 2
    val height = ((bottomLeft - topLeft).getDistance() + (bottomRight - topRight).getDistance()) / 2
    if (width / height !in 1 / MAX_ASPECT..MAX_ASPECT) return null
    val centre = (topLeft + topRight + bottomRight + bottomLeft) / 4f
    val angle = Math.toDegrees(atan2(top.y, top.x).toDouble()).toFloat()
    return SheetFit(slant, centre, Size(width, height), angle, size)
}

/**
 * How much further the camera must zoom to show the sheet with these [corners] as large as a view
 * of [size] has room for. The camera zooms about the middle of its view, so a sheet to one side
 * stays smaller.
 */
internal fun zoomToFill(corners: List<Offset>, size: Size): Float {
    val across = size.width / 2 / corners.maxOf { abs(it.x) }
    val down = size.height / 2 / corners.maxOf { abs(it.y) }
    return SCREEN_SHARE * minOf(across, down)
}

/**
 * The slant of a camera with a [focal] length of that many pixels that sees a rectangle's
 * [corners], in order around it, where they are; or null if they can't be a rectangle's.
 */
private fun slantOf(corners: List<Offset>, focal: Float): Slant? {
    val square = squareToQuadrilateral(corners) ?: return null
    // The rectangle's sides from its first corner, in the camera's own axes (x right, y down,
    // z ahead), at the same unknown scale
    val v = square.values
    val across = Vector(v[Matrix.ScaleX] / focal, v[Matrix.SkewY] / focal, v[Matrix.Perspective0])
    val down = Vector(v[Matrix.SkewX] / focal, v[Matrix.ScaleY] / focal, v[Matrix.Perspective1])
    val normal = across.cross(down)

    // How far the normal is from the line of sight. Rounding can take the share just above 1 when
    // the paper is seen squarely.
    val share = (abs(normal.z) / normal.length).coerceAtMost(1f)
    val degrees = Math.toDegrees(acos(share).toDouble()).toFloat()
    // Moving across the view towards (x, y), the paper's distance grows as -sign(z) (x, y) . normal
    val side = -sign(normal.z)
    val towards = Math.toDegrees(atan2(side * normal.x, -side * normal.y).toDouble()).toFloat()
    return Slant(degrees, towards)
}

/**
 * The matrix that takes the unit square's corners (0, 0), (1, 0), (1, 1) and (0, 1) to
 * [corners], or null if no such matrix can.
 */
private fun squareToQuadrilateral(corners: List<Offset>): Matrix? {
    val (p0, p1, p2, p3) = corners
    val side1 = p1 - p2
    val side2 = p3 - p2
    val twist = p0 - p1 + p2 - p3
    val det = cross(side1, side2)
    if (abs(det) < 1e-6f) return null
    val g = cross(twist, side2) / det
    val h = cross(side1, twist) / det
    return Matrix().apply {
        values[Matrix.ScaleX] = p1.x - p0.x + g * p1.x
        values[Matrix.SkewX] = p3.x - p0.x + h * p3.x
        values[Matrix.TranslateX] = p0.x
        values[Matrix.SkewY] = p1.y - p0.y + g * p1.y
        values[Matrix.ScaleY] = p3.y - p0.y + h * p3.y
        values[Matrix.TranslateY] = p0.y
        values[Matrix.Perspective0] = g
        values[Matrix.Perspective1] = h
    }
}

private class Vector(val x: Float, val y: Float, val z: Float) {
    val length get() = sqrt(x * x + y * y + z * z)
    fun cross(o: Vector) = Vector(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
}
