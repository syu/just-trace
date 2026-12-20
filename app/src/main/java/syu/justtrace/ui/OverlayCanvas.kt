package syu.justtrace.ui

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.setFrom
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.toSize
import android.graphics.Matrix as AndroidMatrix

/**
 * Draws the overlay image over the camera preview.
 *
 * The picture is placed in the flat view of the paper by its [placement] (see Tilt.kt), and the
 * whole view is then turned by [warp], the camera's tilt for a view of the given size (null for
 * none). Both are applied while drawing, so changing them never touches the bitmap itself (no
 * outline recomputation). Only the part of the picture on the screen is drawn, so nothing reaches
 * behind a tilted camera. At its normal size the image fills the [fit] part of the screen's width
 * or height. [opacity], [placement] and [warp] are only read while drawing, so dragging redraws
 * the canvas and nothing else.
 *
 * Fingers on the screen move the picture, except that two or more fingers that start moving
 * outside it zoom the camera through [onCameraZoom] instead. While [locked], touches don't change
 * anything. A gesture's first change of the placement is undoable, and the rest of that gesture is
 * not, so it is undone whole.
 */
@Composable
fun OverlayCanvas(
    bitmap: Bitmap?,
    fit: Float,
    opacity: () -> Float,
    placement: () -> Placement,
    warp: (Size) -> Matrix?,
    locked: Boolean,
    onPlacementChange: (undoable: Boolean, change: (Placement) -> Placement) -> Unit,
    onCameraZoom: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val shader = remember(bitmap) {
        bitmap?.let { BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
    }
    val brush = remember(shader) { shader?.let(::ShaderBrush) }
    val pictureMatrix = remember { AndroidMatrix() }
    val gesture = remember { Gesture() }
    // The gesture detector below lives on through new pictures, so it reads the latest one
    val pictureSize by rememberUpdatedState(bitmap?.let { Size(it.width.toFloat(), it.height.toFloat()) })
    val pictureFit by rememberUpdatedState(fit)

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                // Counts the fingers before the detector below sees them move
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    gesture.fingers = 1
                    gesture.zoomsCamera = null
                    do {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val down = event.changes.count { it.pressed }
                        gesture.fingers = maxOf(gesture.fingers, down)
                    } while (down > 0)
                }
            }
            .pointerInput(locked) {
                if (locked) return@pointerInput
                // One finger drags; two also resize and turn. The lock keeps a plain pinch from
                // turning the picture a little.
                detectTransformGestures(panZoomLock = true) { centroid, pan, zoom, rotation ->
                    // The picture lies in the flat view, so the fingers move it there
                    val screen = size.toSize()
                    val flat = warp(screen)?.let { flatViewOf(it, screen) } ?: { point: Offset -> point }
                    val from = flat(centroid)
                    val decided = gesture.zoomsCamera
                    val zoomsCamera = decided ?: (gesture.fingers > 1 &&
                        pictureSize?.let { placement().covers(from, screen, it, pictureFit) } != true)
                    gesture.zoomsCamera = zoomsCamera
                    if (zoomsCamera) {
                        onCameraZoom(zoom)
                    } else {
                        val to = flat(centroid + pan)
                        onPlacementChange(decided == null) {
                            it.followingFingers(from, to - from, zoom, rotation, screen)
                        }
                    }
                }
            }
    ) {
        if (bitmap == null || shader == null || brush == null) return@Canvas
        val placement = placement()
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        val scale = placement.scaleOn(size, Size(w, h), fit)

        // The bitmap's pixels, to where the picture lies in the flat view, from the screen's centre
        val toFlat = placement.toFlatView(size).apply {
            scale(scale, scale)
            translate(-w / 2, -h / 2)
        }
        val corners = listOf(Offset(0f, 0f), Offset(w, 0f), Offset(w, h), Offset(0f, h))
            .map(toFlat::map)
        // Cut to what the screen shows, so nothing reaches behind a tilted camera
        val view = warp(size)
        val shown = view?.let { corners.clippedTo(shownPartOfFlatView(it, size)) } ?: corners
        if (shown.size < 3) return@Canvas

        pictureMatrix.setFrom(toFlat)
        shader.setLocalMatrix(pictureMatrix)
        withTransform({
            translate(center.x, center.y)
            view?.let(::transform)
        }) {
            drawPath(polygonPath(shown), brush, alpha = opacity())
        }
    }
}

/** What the fingers now on the screen do. */
private class Gesture {
    /** The most fingers down at once so far. */
    var fingers = 0

    /** Whether they zoom the camera or move the picture, decided once they start moving. */
    var zoomsCamera: Boolean? = null
}
