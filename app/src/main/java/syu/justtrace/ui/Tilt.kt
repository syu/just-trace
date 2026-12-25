package syu.justtrace.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Path
import kotlin.math.abs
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

/** The steepest tilt drawn, in degrees, and so the furthest the tilt slider goes either way. */
const val MAX_TILT = 40f

// The horizon, where the far paper ends up, stays at least this many times further from the middle
// than the view reaches towards it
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
 * How the camera is tilted away from looking straight down at the paper: by [degrees], towards
 * [towards], the direction on the screen in which the paper is further away, in degrees clockwise
 * from the top of the screen. A tilt in any direction is the forward tilt of [tiltMatrix] turned
 * that way. [degrees] is never below 0: the opposite direction says that instead.
 */
data class Slant(val degrees: Float = 0f, val towards: Float = 0f) {

    /** The tilt as an arrow on the screen towards the far side, as long as its degrees. */
    fun vector(): Offset {
        val radians = Math.toRadians(towards.toDouble())
        return Offset(sin(radians).toFloat(), -cos(radians).toFloat()) * degrees
    }

    /**
     * The part of the tilt that brings the top further away, as in [tiltMatrix], where the top is
     * what is up for someone who looks at the phone in this [hold].
     */
    fun forwardTilt(hold: Hold = Hold.UPRIGHT) = -vector().rotatedBy(-hold.degrees).y

    companion object {
        /** A tilt by [degrees] as in [tiltMatrix]: the top further away, or below 0 the bottom. */
        fun forward(degrees: Float) = if (degrees < 0f) Slant(-degrees, 180f) else Slant(degrees)
    }
}

/** Turns the flat view into the view of a camera with [slant], whose focal length is [focal]. */
internal fun slantMatrix(slant: Slant, focal: Float): Matrix {
    val forward = tiltMatrix(slant.degrees, focal)
    if (slant.towards == 0f) return forward
    // Turn the far side to the top, tilt forward, and turn back. A turn about the centre doesn't
    // change the focal length, so this is what a camera tilted that way sees.
    return forward.apply {
        rotateZ(-slant.towards) // Done to a point before what the matrix already does
        timesAssign(Matrix().apply { rotateZ(slant.towards) }) // And this after it
    }
}

/**
 * [slant], limited so that the horizon stays well beyond the edge of a view of [size] whose focal
 * length is [focal]. A wide lens at a steep tilt would otherwise show the horizon, and the flat
 * view behind it would have no place on the screen.
 */
internal fun usableSlant(slant: Slant, focal: Float, size: Size): Slant {
    // How far the view reaches from its centre towards the far side
    val radians = Math.toRadians(slant.towards.toDouble())
    val reach = size.width / 2 * abs(sin(radians)) + size.height / 2 * abs(cos(radians))
    val steepest = Math.toDegrees(atan(focal / (reach * HORIZON_MARGIN)))
    return slant.copy(degrees = minOf(slant.degrees, MAX_TILT, steepest.toFloat()))
}

/**
 * What the camera's [slant] does to a view of [size], or null without a tilt: [slantMatrix] with
 * the focal length of a camera whose [focalShare] is as in [focalInView], at [zoom]. The tilt is
 * limited by [usableSlant].
 */
internal fun viewWarp(slant: Slant, focalShare: Float, size: Size, zoom: Float): Matrix? {
    if (slant.degrees == 0f) return null
    val focal = focalInView(focalShare, size, zoom)
    return slantMatrix(usableSlant(slant, focal, size), focal)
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
 * tilt must keep the horizon off the view, as [usableSlant] makes sure, or the corners are wrong.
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

internal fun Matrix.inverse() = Matrix().also {
    it.setFrom(this)
    it.invert()
}

/** The cross product of [a] and [b]: positive if [b] turns clockwise from [a] on a screen. */
internal fun cross(a: Offset, b: Offset) = a.x * b.y - a.y * b.x

/** A closed outline through [points], in order. */
internal fun polygonPath(points: List<Offset>) = Path().apply {
    moveTo(points[0].x, points[0].y)
    points.drop(1).forEach { lineTo(it.x, it.y) }
    close()
}
