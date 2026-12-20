package syu.justtrace.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Matrix
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private const val MIN_ZOOM = 0.1f
private const val MAX_ZOOM = 5f

/**
 * Where and how the picture is drawn over the camera. Only used while drawing, so changing it
 * never touches the picture itself.
 *
 * @property offset distance of the picture's centre from the middle of the screen, as a part of
 * the screen's width and height, so the picture stays in view when the phone is turned
 * @property quarterTurns clockwise quarter turns of the picture itself (0 to 3), before it is
 * mirrored. Kept apart from [twist] because the picture is fitted to the screen again after each
 * @property twist further clockwise turn by any angle, in degrees
 * @property flipHorizontal mirrored left to right, as seen on the screen
 * @property flipVertical mirrored top to bottom, as seen on the screen
 * @property keystone how much narrower the top of the picture is than its bottom on the screen,
 * from -[MAX_KEYSTONE] to [MAX_KEYSTONE]; below 0 the bottom is the narrower one. Makes up for a
 * phone that looks at the paper at a slant, so it belongs to the stand rather than the picture.
 */
data class Placement(
    val offset: Offset = Offset.Zero,
    val zoom: Float = 1f,
    val quarterTurns: Int = 0,
    val twist: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val keystone: Float = 0f
) {
    val rotationDegrees get() = quarterTurns * 90 + twist

    val isTurned get() = this != unturned()
    val isMoved get() = this != centred()

    // With a single mirror applied, the picture's own rotation runs the other way than it looks
    // on the screen
    private val direction get() = if (flipHorizontal != flipVertical) -1 else 1

    /** Turned by [turns] quarter turns clockwise, as seen on the screen. */
    fun turnedBy(turns: Int) = copy(quarterTurns = (quarterTurns + turns * direction).mod(4))

    /**
     * Follows one or two fingers on a screen of [screen] size: the point of the picture that was
     * under [centroid] stays under the fingers.
     *
     * @param centroid middle of the fingers before this movement, in pixels
     * @param pan how far they moved, in pixels
     * @param zoomChange how much further apart they are now
     * @param rotation how far they turned clockwise, in degrees
     */
    fun followingFingers(
        centroid: Offset,
        pan: Offset,
        zoomChange: Float,
        rotation: Float,
        screen: Size
    ): Placement {
        val newZoom = (zoom * zoomChange).coerceIn(MIN_ZOOM, MAX_ZOOM)
        val fingers = centroid - screen.center
        val centre = Offset(offset.x * screen.width, offset.y * screen.height)
        val moved = fingers + pan + ((centre - fingers) * (newZoom / zoom)).rotatedBy(rotation)
        return copy(
            offset = Offset(moved.x / screen.width, moved.y / screen.height),
            zoom = newZoom,
            twist = (twist + rotation * direction) % 360
        )
    }

    /** In the middle of the screen at the normal size. */
    fun centred() = copy(offset = Offset.Zero, zoom = 1f)

    /** Without rotation and mirroring. */
    fun unturned() = copy(quarterTurns = 0, twist = 0f, flipHorizontal = false, flipVertical = false)

    /**
     * The [keystone] perspective for a picture fitted into [box] on the screen (before zoom and
     * the free [twist]), or null when there is none. It is sized to the height the turned picture
     * takes up, so the picture never reaches the perspective's horizon.
     */
    fun perspective(box: Size): Matrix? {
        if (keystone == 0f) return null
        val twist = Math.toRadians(twist.toDouble())
        val height = box.width * abs(sin(twist)) + box.height * abs(cos(twist))
        return keystoneMatrix(keystone, height.toFloat() * zoom)
    }
}

/** The furthest the keystone slider goes: the narrow edge is then 40% of the wide one. */
const val MAX_KEYSTONE = 0.6f

/**
 * The perspective that makes a picture [height] pixels tall, centred on the origin, narrower at
 * the top by [keystone] (or at the bottom, below 0), as if seen at a slant. The wide edge keeps its
 * width and both edges stay where they were; lines in between move towards the narrow edge, as
 * they do on a slanted sheet of paper.
 */
internal fun keystoneMatrix(keystone: Float, height: Float): Matrix {
    val top = 1 - keystone.coerceAtLeast(0f)
    val bottom = 1 + keystone.coerceAtMost(0f)
    // x' = scale * x / (1 + slant * y) and y' = (y + shift) / (1 + slant * y): the only
    // perspective that gives these edge widths and keeps both edges in place
    val slant = 2 * (top - bottom) / ((top + bottom) * height)
    return Matrix().apply {
        values[Matrix.ScaleX] = 2 * top * bottom / (top + bottom)
        values[Matrix.Perspective1] = slant
        values[Matrix.TranslateY] = slant * height * height / 4
    }
}

private fun Offset.rotatedBy(degrees: Float): Offset {
    val radians = Math.toRadians(degrees.toDouble())
    val cos = cos(radians).toFloat()
    val sin = sin(radians).toFloat()
    return Offset(x * cos - y * sin, x * sin + y * cos)
}
