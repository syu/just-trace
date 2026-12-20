package syu.justtrace.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Matrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

private const val TILT = 20f
private const val FOCAL = 1000f

class TiltTest {

    private val tilted = tiltMatrix(TILT, FOCAL)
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
        val flat = tiltMatrix(14.7f, focal = 1549f).apply { invert() }
        val topLeft = flat.map(Offset(-407.5f, -665f))
        val bottomLeft = flat.map(Offset(-495f, 458f))
        assertEquals(topLeft.x, bottomLeft.x, 2f)
        val aspect = (bottomLeft.y - topLeft.y) / (-2 * bottomLeft.x)
        assertEquals(8f / 6f, aspect, 0.02f)
    }
}
