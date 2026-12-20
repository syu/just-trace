package syu.justtrace.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin

/*
 * A phone on a stand often looks at the paper at a slant. The picture is then placed in a "flat"
 * view: the paper seen squarely, from as far away as the camera is from the point in the middle of
 * its view. This tilt turns that view into what the slanted camera really sees. Both views have
 * their centre at the origin, in pixels. (Looking straight down from the camera's own spot would
 * only move and enlarge the flat view, which the picture's own position and size take care of.)
 */

/** The furthest the tilt slider goes, in degrees either way. */
const val MAX_TILT = 40f

// The horizon, where the far paper ends up, stays at least this many half view heights away from
// the middle
private const val HORIZON_MARGIN = 1.25f

/**
 * Turns the flat view into the view of a camera tilted by [degrees], whose focal length is
 * [focal] pixels. A positive tilt means the camera looks further away at the top of the view, so
 * the top of the paper looks narrower and shorter; below 0 the bottom is further away.
 *
 * The centre of the view stays where it is, at the same width, so a picture in the middle stays
 * there. It only gets shorter, as paper does when seen at a slant.
 */
internal fun tiltMatrix(degrees: Float, focal: Float): Matrix {
    val radians = Math.toRadians(degrees.toDouble())
    // A camera turned by the tilt sees the flat point (u, v) at
    // (u, v * cos) / (1 - v * sin / focal), once moved so that the centre stays put
    return Matrix().apply {
        values[Matrix.ScaleY] = cos(radians).toFloat()
        values[Matrix.Perspective1] = (-sin(radians) / focal).toFloat()
    }
}

/**
 * [degrees] of tilt, limited so that the horizon stays well beyond the edge of a view of [size]
 * whose focal length is [focal]. A wide lens at a steep tilt would otherwise show the horizon, and
 * the flat view behind it would have no place on the screen.
 */
internal fun usableTilt(degrees: Float, focal: Float, size: Size): Float {
    val steepest = Math.toDegrees(atan(focal / (size.height / 2 * HORIZON_MARGIN).toDouble()))
    val limit = minOf(MAX_TILT, steepest.toFloat())
    return degrees.coerceIn(-limit, limit)
}

/**
 * What the camera tilt does to a view of [size], or null without a tilt: [tiltMatrix] for a camera
 * tilted by [degrees], with the focal length of a camera whose [focalShare] is as in
 * [focalInView], at [zoom]. The tilt is limited by [usableTilt].
 */
internal fun viewWarp(degrees: Float, focalShare: Float, size: Size, zoom: Float): Matrix? {
    if (degrees == 0f) return null
    val focal = focalInView(focalShare, size, zoom)
    return tiltMatrix(usableTilt(degrees, focal, size), focal)
}

/**
 * Takes a point of a view of [size] to where it lies in the flat view that [warp] shows, both from
 * the view's top left.
 */
internal fun flatViewOf(warp: Matrix, size: Size): (Offset) -> Offset {
    val flat = warp.inverse()
    return { point -> flat.map(point - size.center) + size.center }
}

/**
 * The part of the flat view that [warp] shows on a view of [size], as its corners clockwise from
 * the top left. Anything drawn outside it is off the screen, or even behind the camera. The warp's
 * tilt must keep the horizon off the view, as [usableTilt] makes sure, or the corners are wrong.
 */
internal fun shownPartOfFlatView(warp: Matrix, size: Size): List<Offset> {
    val flat = warp.inverse()
    val x = size.width / 2
    val y = size.height / 2
    return listOf(Offset(-x, -y), Offset(x, -y), Offset(x, y), Offset(-x, y)).map(flat::map)
}

/**
 * The part of this convex polygon inside the convex polygon [clip], which goes clockwise on the
 * screen, or an empty list if there is none.
 */
internal fun List<Offset>.clippedTo(clip: List<Offset>): List<Offset> =
    clip.indices.fold(this) { polygon, i ->
        val from = clip[i]
        val edge = clip[(i + 1) % clip.size] - from
        val inside = polygon.map { cross(edge, it - from) >= 0 }
        buildList {
            for (j in polygon.indices) {
                val next = (j + 1) % polygon.size
                if (inside[j]) add(polygon[j])
                if (inside[j] != inside[next]) {
                    val along = polygon[next] - polygon[j]
                    add(polygon[j] + along * (cross(edge, from - polygon[j]) / cross(edge, along)))
                }
            }
        }
    }

private fun Matrix.inverse() = Matrix().also {
    it.setFrom(this)
    it.invert()
}

private fun cross(a: Offset, b: Offset) = a.x * b.y - a.y * b.x

/** A closed outline through [points], in order. */
internal fun polygonPath(points: List<Offset>) = Path().apply {
    moveTo(points[0].x, points[0].y)
    points.drop(1).forEach { lineTo(it.x, it.y) }
    close()
}
