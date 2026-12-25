package syu.justtrace.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Matrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

private const val TILT = 20f
private const val FOCAL = 1000f
// The Galaxy S24's focal length at 1x, in pixels of its 1080 x 2340 screen
private const val S24_FOCAL = 1549f

class TiltTest {

    private val tilted = tiltMatrix(TILT, FOCAL)
    private val s24Screen = Size(1080f, 2340f)
    private val smallScreen = Size(200f, 400f)
    private val radians = Math.toRadians(TILT.toDouble())

    private fun assertMaps(expected: Offset, matrix: Matrix, point: Offset) {
        val mapped = matrix.map(point)
        assertEquals("x of $point", expected.x, mapped.x, 0.001f)
        assertEquals("y of $point", expected.y, mapped.y, 0.001f)
    }

    @Test
    fun noTiltChangesNothing() {
        assertMaps(Offset(30f, -70f), tiltMatrix(0f, FOCAL), Offset(30f, -70f))
    }

    @Test
    fun theCentreStaysAtItsWidthAndOnlyGetsShorter() {
        assertMaps(Offset.Zero, tilted, Offset.Zero)
        assertMaps(Offset(1f, 0f), tilted, Offset(1f, 0f))
        assertMaps(Offset(0f, cos(radians).toFloat()), tilted, Offset(0f, 1f))
    }

    @Test
    fun aPositiveTiltNarrowsAndShortensTheTop() {
        val topLeft = tilted.map(Offset(-100f, -100f))
        val bottomLeft = tilted.map(Offset(-100f, 100f))
        // The top edge is narrower than the bottom edge
        assertTrue(topLeft.x > bottomLeft.x)
        // And the far half of the square is shorter than the near half
        assertTrue(-topLeft.y < bottomLeft.y)
    }

    @Test
    fun aNegativeTiltIsThePositiveOneUpsideDown() {
        val point = Offset(60f, -80f)
        val mirrored = tilted.map(Offset(point.x, -point.y))
        assertMaps(Offset(mirrored.x, -mirrored.y), tiltMatrix(-TILT, FOCAL), point)
    }

    @Test
    fun farAwayPaperApproachesTheHorizon() {
        val horizon = (-FOCAL * cos(radians) / sin(radians)).toFloat()
        assertEquals(horizon, tilted.map(Offset(0f, -1e7f)).y, 1f)
    }

    @Test
    fun undoesTheSlantOfASheetSeenFromTheS24OnItsStand() {
        // An 8 x 6 inch sheet, measured on the screen of a Galaxy S24 (1080 x 2340, camera at 1x)
        // from its centre: 815 px wide at the top, 990 px at the bottom, 1123 px tall. The camera
        // reports a 5.4 mm lens on an 8.16 mm wide sensor, so 1549 px on this screen. A 14.7
        // degree tilt turns the sheet back into a rectangle of its shape.
        val flat = tiltMatrix(14.7f, S24_FOCAL).apply { invert() }
        val topLeft = flat.map(Offset(-407.5f, -665f))
        val bottomLeft = flat.map(Offset(-495f, 458f))
        assertEquals(topLeft.x, bottomLeft.x, 2f)
        val aspect = (bottomLeft.y - topLeft.y) / (-2 * bottomLeft.x)
        assertEquals(8f / 6f, aspect, 0.02f)
    }


    @Test
    fun aModestTiltIsUsedAsItIs() {
        assertEquals(Slant(15f), usableSlant(Slant(15f), S24_FOCAL, s24Screen))
        assertEquals(Slant(15f, 180f), usableSlant(Slant(15f, 180f), S24_FOCAL, s24Screen))
    }

    @Test
    fun theTiltStaysWithinTheSlidersRange() {
        assertEquals(Slant(MAX_TILT, 30f), usableSlant(Slant(70f, 30f), S24_FOCAL, s24Screen))
    }

    @Test
    fun aWideLensKeepsTheHorizonOffTheScreen() {
        // The S24 at 0.6x: at 40 degrees the horizon would be 1107 px above the middle, inside
        // the screen's 1170
        val focal = S24_FOCAL * 0.6f
        val tilt = usableSlant(Slant(40f), focal, s24Screen).degrees
        val horizon = focal / tan(Math.toRadians(tilt.toDouble()))
        assertEquals(1.25 * 1170, horizon, 1.0)
    }

    @Test
    fun aSidewaysTiltOnlyNeedsTheHorizonBeyondTheSideOfTheScreen() {
        // To the side the S24's screen reaches only 540 px, so 40 degrees is fine even at 0.6x
        val focal = S24_FOCAL * 0.6f
        assertEquals(40f, usableSlant(Slant(40f, 90f), focal, s24Screen).degrees, 0f)
    }

    @Test
    fun aForwardSlantIsTheForwardTilt() {
        val point = Offset(-300f, -500f)
        assertMaps(tiltMatrix(TILT, FOCAL).map(point), slantMatrix(Slant.forward(TILT), FOCAL), point)
        assertMaps(tiltMatrix(-TILT, FOCAL).map(point), slantMatrix(Slant.forward(-TILT), FOCAL), point)
    }

    @Test
    fun aSlantToTheRightIsTheForwardTiltTurnedAQuarterClockwise() {
        // What the forward tilt does to a point above the centre, a slant to the right does to
        // the point as far to the right
        val above = tilted.map(Offset(40f, -200f))
        assertMaps(Offset(-above.y, above.x), slantMatrix(Slant(TILT, 90f), FOCAL), Offset(200f, 40f))
    }

    @Test
    fun theForwardPartOfASlant() {
        assertEquals(-TILT, Slant.forward(-TILT).forwardTilt(), 0.001f)
        assertEquals(0f, Slant(TILT, 90f).forwardTilt(), 0.001f)
        assertEquals(10f, Slant(TILT, 60f).forwardTilt(), 0.001f)
        assertEquals(TILT, Slant(TILT, 90f).forwardTilt(Hold.TOP_LEFT), 0.001f)
    }

    @Test
    fun withoutTiltTheWholeScreenIsShown() {
        val shown = shownPartOfFlatView(tiltMatrix(0f, FOCAL), smallScreen)
        assertEquals(listOf(Offset(-100f, -200f), Offset(100f, -200f), Offset(100f, 200f), Offset(-100f, 200f)), shown)
    }

    @Test
    fun aTiltedScreenShowsMoreOfTheFarPaper() {
        val shown = shownPartOfFlatView(tilted, smallScreen)
        val (topLeft, topRight, bottomRight, bottomLeft) = shown
        assertTrue(topRight.x - topLeft.x > bottomRight.x - bottomLeft.x)
        // And the warp takes those corners back to the screen's
        assertMaps(Offset(-100f, -200f), tilted, topLeft)
        assertMaps(Offset(100f, 200f), tilted, bottomRight)
    }

    private val square = listOf(Offset(0f, 0f), Offset(10f, 0f), Offset(10f, 10f), Offset(0f, 10f))
    private val across = listOf(Offset(5f, 2f), Offset(15f, 2f), Offset(15f, 8f), Offset(5f, 8f))

    @Test
    fun aPolygonInsideTheClipStaysAsItIs() {
        val inner = listOf(Offset(2f, 2f), Offset(8f, 2f), Offset(8f, 8f), Offset(2f, 8f))
        assertEquals(inner, inner.clippedTo(square))
    }

    @Test
    fun aPolygonAcrossTheClipIsCutAtItsEdge() {
        val cut = across.clippedTo(square)
        assertEquals(listOf(Offset(5f, 2f), Offset(10f, 2f), Offset(10f, 8f), Offset(5f, 8f)), cut)
    }

    @Test
    fun aPolygonOutsideTheClipLeavesNothing() {
        val outside = listOf(Offset(20f, 20f), Offset(30f, 20f), Offset(30f, 30f))
        assertTrue(outside.clippedTo(square).isEmpty())
    }

    @Test
    fun noTiltLeavesTheViewAlone() {
        assertNull(viewWarp(Slant(), TYPICAL_FOCAL_SHARE, s24Screen, zoom = 1f))
    }

    @Test
    fun theViewIsWarpedByTheTiltAtTheCamerasFocalLength() {
        val share = S24_FOCAL / s24Screen.height
        val warp = viewWarp(Slant(15f), share, s24Screen, zoom = 1f)!!
        val point = Offset(-300f, -500f)
        assertMaps(tiltMatrix(15f, S24_FOCAL).map(point), warp, point)
    }

    @Test
    fun fingersAreFollowedInTheFlatView() {
        val flat = flatViewOf(tilted, s24Screen)
        val centre = s24Screen.center
        // The middle of the screen is the middle of the flat view
        assertEquals(centre, flat(centre))
        // Higher up, the far paper looks smaller, so a finger covers more of the flat view
        val above = flat(centre - Offset(100f, 400f)) - centre
        assertTrue(above.x < -100f)
        assertTrue(above.y < -400f)
        assertMaps(Offset(-100f, -400f), tilted, above)
    }

    @Test
    fun theTiltSliderSnapsToNoneNearTheMiddle() {
        assertEquals(0f, tiltForSlider(0.5f), 0f)
        assertEquals(0f, tiltForSlider(-0.5f), 0f)
        assertEquals(12f, tiltForSlider(12f), 0f)
    }
}
