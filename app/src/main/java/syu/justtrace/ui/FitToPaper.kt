package syu.justtrace.ui

import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import syu.justtrace.R
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

// The sheet is looked for in a copy of the frame this many pixels on its long side
private const val SEARCH_SIZE = 320

// How often the camera is asked again for a frame, while waiting for one
private const val FRAME_POLL_MILLIS = 100L

/** What looking for the sheet of paper in the camera's view gave. */
internal sealed interface PaperLook {
    /** Why a picture can't be fitted to what was seen, or null if it can. */
    val problem: Int?

    /**
     * The sheet is in view, and fills the screen at the camera zoom [fillZoom]. [sheet] is null if
     * a picture can't be fitted to it, as it is seen at too steep an angle.
     */
    class Seen(val fillZoom: Float, val sheet: SheetFit?) : PaperLook {
        override val problem get() = if (sheet == null) R.string.paper_too_steep else null
    }

    class Unseen(@StringRes val message: Int) : PaperLook {
        override val problem get() = message
    }
}

/**
 * Looks for the sheet of paper in the frame [frames] gives now, seen by a camera whose focal
 * length is [focalShare] as in [focalInView]. If the camera shows no frame yet, as just after it
 * opens, it is given up to [waitMillis] to show one.
 */
internal suspend fun lookForPaper(frames: PreviewFrames, focalShare: Float, waitMillis: Long = 0): PaperLook {
    var frame = frames.grab()
    var waited = 0L
    while (frame == null && waited < waitMillis) {
        delay(FRAME_POLL_MILLIS)
        waited += FRAME_POLL_MILLIS
        frame = frames.grab()
    }
    if (frame == null) return PaperLook.Unseen(R.string.paper_no_camera)
    return withContext(Dispatchers.Default) { lookForSheet(frame, focalShare) }
}

/**
 * Zooms the camera so that the sheet of paper fills the screen, and returns the last [look] taken
 * for it. If the sheet isn't wholly in view, it is looked for in the widest view the camera has.
 * When there is no sheet there either, the zoom comes back. It stays as it is if the user zooms
 * meanwhile.
 *
 * @param forNewPicture the user didn't ask for it: without any sign of a sheet, the zoom doesn't
 * change. Otherwise it is looked for in the widest view then too, as paper that covers the whole
 * view looks like no paper at all. Undoing the zoom also undoes a paper fit that follows, see
 * [TraceViewModel.zoomToPaper].
 * @param look looks for the sheet once the camera shows the model's zoom
 */
internal suspend fun zoomToPaper(
    model: TraceViewModel,
    forNewPicture: Boolean = false,
    look: suspend () -> PaperLook
): PaperLook {
    var done = false
    try {
        while (true) {
            val zoom = model.zoomRatio
            val seen = look()
            if (model.zoomRatio != zoom) {
                done = true
                return seen
            }
            if (seen is PaperLook.Seen) {
                done = model.zoomToPaper(seen.fillZoom, withTilt = forNewPicture)
                return seen
            }
            val mayBeWider = when ((seen as PaperLook.Unseen).message) {
                R.string.paper_cut_off -> true
                R.string.paper_no_camera -> false
                else -> !forNewPicture
            }
            val widest = model.zoomRange.start
            if (!mayBeWider || zoom <= widest || !model.zoomToPaper(widest, withTilt = forNewPicture)) return seen
        }
    } finally {
        model.zoomToPaperDone(found = done)
    }
}

/**
 * Fits a picture that was just opened to the sheet of paper, if there is one. The first time, the
 * camera zooms to the sheet before, and [TraceViewModel.undo] then brings back both.
 */
internal suspend fun fitNewPicture(model: TraceViewModel, look: suspend () -> PaperLook) {
    if (model.zoomChosen) {
        (look() as? PaperLook.Seen)?.sheet?.let(model::fitToPaper)
        return
    }
    var zoomSeenAt = model.zoomRatio
    val seen = zoomToPaper(model, forNewPicture = true) {
        zoomSeenAt = model.zoomRatio
        look()
    }
    if (seen !is PaperLook.Seen) return
    // The zoom may have changed to a lens that sees from another place, so look again. If the sheet
    // isn't found this time, it is about where the zoom should have taken it.
    val sheet = (look() as? PaperLook.Seen)?.sheet
        ?: seen.sheet?.zoomedBy(model.zoomRatio / zoomSeenAt)
        ?: return
    model.fitToPaper(sheet, undoable = !model.undoesZoom)
}

/** The size of the copy of a [width] x [height] frame that the sheet is looked for in. */
internal fun searchSize(width: Int, height: Int): IntSize {
    val shrink = SEARCH_SIZE.toFloat() / maxOf(width, height)
    return IntSize((width * shrink).roundToInt().coerceAtLeast(1), (height * shrink).roundToInt().coerceAtLeast(1))
}

/**
 * The part of a frame as large as the [view] that the sheet is looked for in: what the screen shows
 * of the camera's [picture], as in [PreviewFrame], at [previewScale], or before the preview is enlarged
 * beyond filling the screen. The black beside a picture that doesn't fill it is left out, or a sheet
 * cut off there would seem to end there.
 */
internal fun searchedPart(view: IntSize, picture: Size, previewScale: Float): IntRect {
    val whole = wholePictureIn(view.toSize(), picture)
    val enlarged = minOf(previewScale, 1f) / wholePictureScale(view.toSize(), picture)
    val width = minOf(view.width / enlarged, whole.width)
    val height = minOf(view.height / enlarged, whole.height)
    // Only whole pixels, or the edge would be partly black
    return IntRect(
        left = ceil((view.width - width) / 2 - ROUNDING).toInt(),
        top = ceil((view.height - height) / 2 - ROUNDING).toInt(),
        right = floor((view.width + width) / 2 + ROUNDING).toInt(),
        bottom = floor((view.height + height) / 2 + ROUNDING).toInt()
    )
}

// A pixel that is short of whole by less than this is whole, and only calculated less exactly
private const val ROUNDING = 0.01f

/**
 * Where the screen shows [point], in pixels of the [small] copy of the [part] that is searched, from
 * the middle of the [view].
 */
internal fun fromMiddleOfScreen(
    point: Offset,
    small: IntSize,
    part: IntRect,
    view: IntSize,
    picture: Size,
    previewScale: Float
): Offset {
    val inPart = Offset(point.x * part.width / small.width, point.y * part.height / small.height)
    val fromMiddle = part.topLeft.toOffset() + inPart - view.toSize().center
    return fromMiddle * (previewScale / wholePictureScale(view.toSize(), picture))
}

private fun lookForSheet(frame: PreviewFrame, focalShare: Float): PaperLook {
    val view = IntSize(frame.bitmap.width, frame.bitmap.height)
    val part = searchedPart(view, frame.picture, frame.previewScale)
    val picture = Bitmap.createBitmap(frame.bitmap, part.left, part.top, part.width, part.height)
    val size = searchSize(part.width, part.height)
    val small = picture.scale(size.width, size.height)
    val width = small.width
    val height = small.height
    val argb = IntArray(width * height)
    small.getPixels(argb, 0, width, 0, 0, width, height)
    // All are copies made for this alone, and the frame is large. Some may be the same one.
    listOf(small, picture, frame.bitmap).forEach { it.recycle() }
    val search = when (val result = findSheetIn(width, height, argb)) {
        is SheetSearch.Found -> result
        SheetSearch.NoSheet -> return PaperLook.Unseen(R.string.paper_not_found)
        SheetSearch.CutOff -> return PaperLook.Unseen(R.string.paper_cut_off)
        SheetSearch.NotFourSided -> return PaperLook.Unseen(R.string.paper_not_four_sided)
    }
    val corners = search.corners.map {
        fromMiddleOfScreen(it, IntSize(width, height), part, view, frame.picture, frame.previewScale)
    }
    val viewSize = view.toSize()
    return PaperLook.Seen(
        fillZoom = frame.zoom * zoomToFill(corners, viewSize),
        sheet = fitSheet(corners, focalInView(focalShare, viewSize, frame.zoom), viewSize)
    )
}
