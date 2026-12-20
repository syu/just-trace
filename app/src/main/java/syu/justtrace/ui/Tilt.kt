package syu.justtrace.ui

import androidx.compose.ui.graphics.Matrix
import kotlin.math.cos
import kotlin.math.sin

/*
 * A phone on a stand often looks at the paper at a slant. The picture is then placed in a "flat"
 * view: the paper seen squarely, from as far away as the camera is from the point in the middle of
 * its view. This tilt turns that view into what the slanted camera really sees. Both views have
 * their centre at the origin, in pixels. (Looking straight down from the camera's own spot would
 * only move and enlarge the flat view, which the picture's own position and size take care of.)
 */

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
