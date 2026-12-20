package syu.justtrace.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize

/**
 * Draws the overlay image over the camera preview.
 *
 * Rotation, flips and keystone are applied while drawing, around the image centre, so changing
 * them never touches the bitmap itself (no outline recomputation). At its normal size the image
 * fills the [fit] part of the screen's width or height. [opacity] and [placement] are only
 * read while drawing, so dragging redraws the canvas and nothing else. While [locked], touches
 * don't change anything.
 */
@Composable
fun OverlayCanvas(
    bitmap: Bitmap?,
    fit: Float,
    opacity: () -> Float,
    placement: () -> Placement,
    locked: Boolean,
    onPlacementChange: (change: (Placement) -> Placement) -> Unit,
    modifier: Modifier = Modifier
) {
    val imageBitmap = remember(bitmap) { bitmap?.asImageBitmap() }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(locked) {
                if (locked) return@pointerInput
                // One finger drags; two also resize and turn. The lock keeps a plain pinch from
                // turning the picture a little.
                detectTransformGestures(panZoomLock = true) { centroid, pan, zoom, rotation ->
                    onPlacementChange {
                        it.followingFingers(centroid, pan, zoom, rotation, size.toSize())
                    }
                }
            }
    ) {
        imageBitmap?.let { image ->
            val placement = placement()
            // A quarter turn swaps the image's on-screen width and height
            val quarterTurn = placement.quarterTurns % 2 != 0
            val shownWidth = if (quarterTurn) image.height else image.width
            val shownHeight = if (quarterTurn) image.width else image.height

            // Calculate the size to maintain aspect ratio and fit on screen
            val imageAspectRatio = shownWidth.toFloat() / shownHeight.toFloat()
            val canvasAspectRatio = size.width / size.height

            val boxWidth: Float
            val boxHeight: Float

            if (imageAspectRatio > canvasAspectRatio) {
                // Image is wider than canvas
                boxWidth = size.width * fit
                boxHeight = boxWidth / imageAspectRatio
            } else {
                // Image is taller than canvas
                boxHeight = size.height * fit
                boxWidth = boxHeight * imageAspectRatio
            }

            // Size of the unrotated image that fills the on-screen box
            val drawWidth = (if (quarterTurn) boxHeight else boxWidth) * placement.zoom
            val drawHeight = (if (quarterTurn) boxWidth else boxHeight) * placement.zoom

            // Apply transformations around the image centre
            withTransform({
                translate(
                    left = size.width / 2 + placement.offset.x * size.width,
                    top = size.height / 2 + placement.offset.y * size.height
                )
                // Before turning, so the narrow edge stays at the top or bottom of the screen
                placement.perspective(Size(boxWidth, boxHeight))?.let { transform(it) }
                scale(
                    scaleX = if (placement.flipHorizontal) -1f else 1f,
                    scaleY = if (placement.flipVertical) -1f else 1f,
                    pivot = Offset.Zero
                )
                rotate(degrees = placement.rotationDegrees, pivot = Offset.Zero)
            }) {
                drawImage(
                    image = image,
                    dstOffset = IntOffset(-(drawWidth / 2).toInt(), -(drawHeight / 2).toInt()),
                    dstSize = IntSize(drawWidth.toInt(), drawHeight.toInt()),
                    alpha = opacity()
                )
            }
        }
    }
}
