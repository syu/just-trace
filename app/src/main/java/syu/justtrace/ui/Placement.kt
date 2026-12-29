package syu.justtrace.ui

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.util.lerp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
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
 *
 * All of these are in the flat view of the paper (see Tilt.kt), before any camera tilt.
 */
data class Placement(
    val offset: Offset = Offset.Zero,
    val zoom: Float = 1f,
    val quarterTurns: Int = 0,
    val twist: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false
) {
    val rotationDegrees get() = quarterTurns * 90 + twist

    // With a single mirror applied, the picture's own rotation runs the other way than it looks
    // on the screen
    private val direction get() = if (flipHorizontal != flipVertical) -1 else 1

    /**
     * How far the picture looks turned clockwise, in whole degrees from 0 to 359. Mirrored both
     * ways is the same as turned half way round, so it counts as that.
     */
    val shownRotation: Int
        get() = (rotationDegrees * direction + if (flipHorizontal && flipVertical) 180 else 0).roundToInt().mod(360)

    /**
     * This placement as someone sees it who looks at the phone in this [hold]: a quarter turn of
     * the view changes the picture's turn, and which of its flips goes across.
     */
    fun seenFrom(hold: Hold) = if (hold == Hold.UPRIGHT) {
        this
    } else {
        copy(
            quarterTurns = (quarterTurns - hold.quarterTurns).mod(4),
            flipHorizontal = flipVertical,
            flipVertical = flipHorizontal
        )
    }

    /** Mirrored left to right, or no longer, as seen in this [hold]. */
    fun flippedHorizontally(on: Boolean, hold: Hold) =
        if (hold == Hold.UPRIGHT) copy(flipHorizontal = on) else copy(flipVertical = on)

    /** Mirrored top to bottom, or no longer, as seen in this [hold]. */
    fun flippedVertically(on: Boolean, hold: Hold) =
        if (hold == Hold.UPRIGHT) copy(flipVertical = on) else copy(flipHorizontal = on)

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
        // The camera's zoom may have taken the picture past the limits, see [zoomedBy]
        val newZoom = (zoom * zoomChange).coerceIn(minOf(MIN_ZOOM, zoom), maxOf(MAX_ZOOM, zoom))
        val fingers = centroid - screen.center
        val centre = centreOn(screen)
        val moved = fingers + pan + ((centre - fingers) * (newZoom / zoom)).rotatedBy(rotation)
        return copy(
            offset = Offset(moved.x / screen.width, moved.y / screen.height),
            zoom = newZoom,
            twist = (twist + rotation * direction) % 360
        )
    }

    /** The size of a [picture] of that size as shown, which a quarter turn swaps. */
    fun shownSize(picture: Size) =
        if (quarterTurns % 2 != 0) Size(picture.height, picture.width) else picture

    /**
     * How much a [picture] of that size is enlarged on a [screen]: at the normal [zoom] it fills
     * [fit] of the screen's width or height, keeping its shape.
     */
    fun scaleOn(screen: Size, picture: Size, fit: Float): Float =
        fit * zoom * fitScale(screen, shownSize(picture))

    /**
     * Filling a sheet of [sheet] size, edge to edge across its width or its height, whose middle is
     * at [centre] in the flat view of a [screen], turned like the sheet's [angle] in degrees
     * clockwise. The picture keeps its shape, quarter turns and mirroring, so a picture lying
     * across lies across the sheet.
     */
    fun fittedTo(sheet: Size, centre: Offset, angle: Float, screen: Size, picture: Size, fit: Float): Placement {
        val shown = shownSize(picture)
        val newZoom = fitScale(sheet, shown) / (fit * fitScale(screen, shown))
        return copy(
            offset = Offset(centre.x / screen.width, centre.y / screen.height),
            zoom = newZoom.coerceIn(MIN_ZOOM, MAX_ZOOM),
            twist = angle * direction
        )
    }

    /**
     * Whether a [picture] of that size, as drawn on a [screen] for [fit], covers [point] of the
     * flat view, in pixels from the top left.
     */
    fun covers(point: Offset, screen: Size, picture: Size, fit: Float): Boolean {
        val local = toFlatView(screen).inverse().map(point - screen.center) / scaleOn(screen, picture, fit)
        return abs(local.x) <= picture.width / 2 && abs(local.y) <= picture.height / 2
    }

    /**
     * The same place on the paper after the camera zoomed in [change] times: in the flat view the
     * paper only grows about the middle. Even a size that fingers can't give is kept, or the
     * picture would leave its place.
     */
    fun zoomedBy(change: Float) = copy(offset = offset * change, zoom = zoom * change)

    private fun centreOn(screen: Size) = Offset(offset.x * screen.width, offset.y * screen.height)

    /**
     * Takes a point of the picture, from its centre at the size it is drawn, to the flat view of a
     * screen of [screen] size, from the screen's centre.
     */
    fun toFlatView(screen: Size) = Matrix().apply {
        val centre = centreOn(screen)
        translate(centre.x, centre.y)
        scale(if (flipHorizontal) -1f else 1f, if (flipVertical) -1f else 1f)
        rotateZ(rotationDegrees)
    }
}

/**
 * The part of a [screen] that the bars leave free, from [top] down to [bottom], in pixels. With
 * tall bars on a low screen nothing may be left, and [bottom] is then above [top].
 */
data class ClearSpace(val screen: Size, val top: Float, val bottom: Float) {

    /**
     * Where a [picture] of that size starts: at its normal size for [fit], upright as seen in this
     * [hold], in the middle of this space. One that is too tall for it starts at the top and
     * reaches behind the bottom bar, but not off the screen.
     */
    fun startFor(picture: Size, fit: Float, hold: Hold = Hold.UPRIGHT): Placement {
        val upright = Placement(quarterTurns = hold.quarterTurns)
        val height = upright.scaleOn(screen, picture, fit) * upright.shownSize(picture).height
        val y = (top + maxOf(0f, bottom - top - height) / 2).coerceAtMost(screen.height - height)
        return upright.copy(offset = Offset(0f, (y + height / 2) / screen.height - 0.5f))
    }

    /** The space [part] of the way (0 to 1) from this one to [other], on the same screen. */
    fun towards(other: ClearSpace, part: Float) =
        other.copy(top = lerp(top, other.top, part), bottom = lerp(bottom, other.bottom, part))
}

/**
 * Where the picture is: where it was put, [moved], or while that is null where it starts, upright
 * for the person however they turn the phone. It then starts between the bars, or in the [space]
 * that is kept for it.
 *
 * @property chosenIn how the phone was held when the picture's quarter turns and flips were last
 * chosen, or null while it is where it starts
 */
internal data class PicturePlace(
    val moved: Placement? = null,
    val space: ClearSpace? = null,
    val chosenIn: Hold? = null
) {

    /** The place on the screen of a [picture] of that size, between the [bars] of now. */
    fun placement(bars: ClearSpace?, picture: Size?, fit: Float, hold: Hold): Placement {
        val start = picture?.let { (space ?: bars)?.startFor(it, fit, hold) }
        return moved ?: start ?: Placement(quarterTurns = hold.quarterTurns)
    }

    /**
     * The picture put at [placement] by someone who holds the phone in this [hold]. Moving it says
     * nothing about which of its sides is up, but a quarter turn or a flip does.
     */
    fun changedTo(placement: Placement, hold: Hold): PicturePlace {
        val sameWayUp = moved != null && moved.quarterTurns == placement.quarterTurns &&
            moved.flipHorizontal == placement.flipHorizontal && moved.flipVertical == placement.flipVertical
        return PicturePlace(placement, chosenIn = if (sameWayUp) chosenIn else hold)
    }

    /**
     * A [picture] of that size, which is at [placement] in this place, fitted to the [sheet] as
     * [Placement.fittedTo] does. It is first turned as far as the phone was since the picture's
     * side that is up was chosen, so that in this [hold] the same side is up.
     */
    fun fittedTo(sheet: SheetFit, placement: Placement, hold: Hold, picture: Size, fit: Float): PicturePlace {
        val turned = placement.turnedBy(hold.quarterTurns - (chosenIn ?: hold).quarterTurns)
        val fitted = turned.fittedTo(sheet.size, sheet.centre, sheet.angle, sheet.view, picture, fit)
        return PicturePlace(fitted, chosenIn = hold)
    }

    /**
     * This place on the paper after the camera zoomed in [change] times. A picture that is still
     * where it starts isn't on the paper yet, and stays there.
     */
    fun zoomedBy(change: Float) = copy(moved = moved?.zoomedBy(change))

    /** This place, but one that no longer changes with the [bars]. */
    fun whateverTheBars(bars: ClearSpace?) = if (moved == null && space == null) copy(space = bars) else this
}

/** The size of this picture in pixels. */
internal val Bitmap.size get() = Size(width.toFloat(), height.toFloat())

/** This point turned clockwise on the screen by [degrees] about the origin. */
internal fun Offset.rotatedBy(degrees: Float): Offset {
    val radians = Math.toRadians(degrees.toDouble())
    val cos = cos(radians).toFloat()
    val sin = sin(radians).toFloat()
    return Offset(x * cos - y * sin, x * sin + y * cos)
}

// How much [shown] must be enlarged to just fit into [space], keeping its shape
private fun fitScale(space: Size, shown: Size) = minOf(space.width / shown.width, space.height / shown.height)
