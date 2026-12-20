package syu.justtrace.ui

import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import syu.justtrace.R
import kotlin.math.roundToInt

// The sheet is looked for in a copy of the frame this many pixels on its long side
private const val SEARCH_SIZE = 320

// How often the camera is asked again for a frame, while waiting for one
private const val FRAME_POLL_MILLIS = 100L

/** What looking for the sheet of paper in the camera's view gave. */
internal sealed interface PaperLook {
    class Seen(val sheet: SheetFit) : PaperLook
    class Unseen(@StringRes val message: Int) : PaperLook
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

/** The size of the copy of a [width] x [height] frame that the sheet is looked for in. */
internal fun searchSize(width: Int, height: Int): IntSize {
    val shrink = SEARCH_SIZE.toFloat() / maxOf(width, height)
    return IntSize((width * shrink).roundToInt().coerceAtLeast(1), (height * shrink).roundToInt().coerceAtLeast(1))
}

private fun lookForSheet(frame: PreviewFrame, focalShare: Float): PaperLook {
    val view = Size(frame.bitmap.width.toFloat(), frame.bitmap.height.toFloat())
    val size = searchSize(frame.bitmap.width, frame.bitmap.height)
    val small = frame.bitmap.scale(size.width, size.height)
    val width = small.width
    val height = small.height
    val argb = IntArray(width * height)
    small.getPixels(argb, 0, width, 0, 0, width, height)
    // Both are copies made for this alone, and the frame is large
    small.recycle()
    if (small !== frame.bitmap) frame.bitmap.recycle()
    val search = when (val result = findSheetIn(width, height, argb)) {
        is SheetSearch.Found -> result
        SheetSearch.NoSheet -> return PaperLook.Unseen(R.string.paper_not_found)
        SheetSearch.CutOff -> return PaperLook.Unseen(R.string.paper_cut_off)
        SheetSearch.NotFourSided -> return PaperLook.Unseen(R.string.paper_not_four_sided)
    }
    // From the small copy's pixels to the view's, from its middle, as the enlarged preview shows
    val toView = Offset(view.width / width, view.height / height)
    val corners = search.corners.map {
        (Offset(it.x * toView.x, it.y * toView.y) - view.center) * frame.previewScale
    }
    val sheet = fitSheet(corners, focalInView(focalShare, view, frame.zoom), view)
    return if (sheet != null) PaperLook.Seen(sheet) else PaperLook.Unseen(R.string.paper_too_steep)
}
