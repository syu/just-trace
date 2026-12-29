package syu.justtrace.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.abs

/** Which part of a frame the sheet is looked for in, and where on the screen that part is. */
class SearchedPartTest {

    // The camera's whole picture takes 1080 x 1440 in the middle of the frame, with black above and below
    private val phone = IntSize(1080, 2340)
    private val upright = Size(3f, 4f)
    private val whole = 1440f / 2340f

    @Test
    fun onAFullScreenOnlyWhatItShowsIsSearched() {
        assertEquals(IntRect(208, 450, 872, 1890), searchedPart(phone, upright, previewScale = 1f))
    }

    @Test
    fun zoomedOutAllOfThePictureIsSearchedButNotTheBlackAroundIt() {
        assertEquals(IntRect(0, 450, 1080, 1890), searchedPart(phone, upright, previewScale = whole))
        // 1080 px of the screen are 830.8 px of the frame
        assertEquals(IntRect(125, 450, 955, 1890), searchedPart(phone, upright, previewScale = 0.8f))
    }

    @Test
    fun anEnlargedPreviewIsSearchedAsBeforeItIsEnlarged() {
        assertEquals(searchedPart(phone, upright, 1f), searchedPart(phone, upright, previewScale = 3f))
    }

    @Test
    fun onItsSideAndOnASquareScreen() {
        assertEquals(IntRect(450, 208, 1890, 872), searchedPart(IntSize(2340, 1080), Size(4f, 3f), previewScale = 1f))
        assertEquals(IntRect(450, 0, 1890, 1080), searchedPart(IntSize(2340, 1080), Size(4f, 3f), previewScale = whole))
        assertEquals(IntRect(125, 0, 875, 1000), searchedPart(IntSize(1000, 1000), upright, previewScale = 0.75f))
        assertEquals(IntRect(125, 125, 875, 875), searchedPart(IntSize(1000, 1000), upright, previewScale = 1f))
    }

    @Test
    fun anUprightPictureInAWindowWiderThanTall() {
        // As with two apps on the screen: all of the picture is 675 x 900
        val window = IntSize(1080, 900)
        assertEquals(IntRect(203, 0, 877, 900), searchedPart(window, upright, previewScale = 0.625f))
        assertEquals(IntRect(203, 169, 877, 731), searchedPart(window, upright, previewScale = 1f))
    }

    @Test
    fun aPartOfAPixelAtTheEdgeIsLeftOut() {
        // The picture is 1600 x 2133.3, from 213.3 to 2346.7
        assertEquals(IntRect(0, 214, 1600, 2346), searchedPart(IntSize(1600, 2560), upright, previewScale = 0.8333f))
    }

    /** Where the corners of a small copy of the whole searched part are on the screen. */
    private fun assertCornersOnScreen(expected: Offset, view: IntSize, picture: Size, previewScale: Float) {
        val part = searchedPart(view, picture, previewScale)
        val small = searchSize(part.width, part.height)
        for ((point, corner) in listOf(Offset.Zero to -expected, Offset(small.width + 0f, small.height + 0f) to expected)) {
            val onScreen = fromMiddleOfScreen(point, small, part, view, picture, previewScale)
            assertEquals("$corner but was $onScreen", 0f, (corner - onScreen).getDistance(), 2f)
        }
    }

    @Test
    fun aFullScreensCornersAreTheScreensCorners() {
        assertCornersOnScreen(Offset(540f, 1170f), phone, upright, previewScale = 1f)
        assertCornersOnScreen(Offset(1080f, 2340f), phone, upright, previewScale = 2f)
        assertCornersOnScreen(Offset(1170f, 540f), IntSize(2340, 1080), Size(4f, 3f), previewScale = 1f)
        assertCornersOnScreen(Offset(540f, 450f), IntSize(1080, 900), upright, previewScale = 1f)
    }

    @Test
    fun theWholePictureLiesInTheMiddleOfTheScreen() {
        assertCornersOnScreen(Offset(540f, 720f), phone, upright, previewScale = whole)
        assertCornersOnScreen(Offset(720f, 540f), IntSize(2340, 1080), Size(4f, 3f), previewScale = whole)
        assertCornersOnScreen(Offset(337.5f, 450f), IntSize(1080, 900), upright, previewScale = 0.625f)
    }

    @Test
    fun aSheetOnlyTheWholePictureShowsFillsTheScreenAtAZoomInBetween() {
        // The sheet of sheet-in-the-whole-picture.png, seen at 0.37x
        val part = searchedPart(phone, upright, whole)
        val corners = listOf(Offset(41.7f, 46f), Offset(199.4f, 47.1f), Offset(202f, 206.7f), Offset(37.4f, 205.4f))
            .map { fromMiddleOfScreen(it, IntSize(240, 320), part, phone, upright, whole) }
        val change = zoomToFill(corners, phone.toSize())
        assertEquals(0.51f, 0.6f * whole * change, 0.01f)
        assertEquals(SCREEN_SHARE * 540f, corners.maxOf { abs(it.x) } * change, 0.5f)
    }
}
