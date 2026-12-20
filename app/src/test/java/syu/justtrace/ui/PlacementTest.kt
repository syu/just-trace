package syu.justtrace.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Matrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlacementTest {

    private val screen = Size(1000f, 2000f)
    private val middle = Offset(500f, 1000f)

    private fun Placement.fingers(
        centroid: Offset = middle,
        pan: Offset = Offset.Zero,
        zoom: Float = 1f,
        rotation: Float = 0f
    ) = followingFingers(centroid, pan, zoom, rotation, screen)

    private fun assertOffset(x: Float, y: Float, placement: Placement) {
        assertEquals("x", x, placement.offset.x, 0.0001f)
        assertEquals("y", y, placement.offset.y, 0.0001f)
    }

    @Test
    fun turningStaysWithinOneFullTurn() {
        assertEquals(1, Placement().turnedBy(1).quarterTurns)
        assertEquals(3, Placement().turnedBy(-1).quarterTurns)
        assertEquals(0, Placement(quarterTurns = 3).turnedBy(1).quarterTurns)
    }

    @Test
    fun oneMirrorReversesTheRotationOfThePictureItself() {
        assertEquals(3, Placement(flipHorizontal = true).turnedBy(1).quarterTurns)
        assertEquals(3, Placement(flipVertical = true).turnedBy(1).quarterTurns)
        assertEquals(1, Placement(flipHorizontal = true, flipVertical = true).turnedBy(1).quarterTurns)

        assertEquals(-30f, Placement(flipHorizontal = true).fingers(rotation = 30f).twist, 0.0001f)
        assertEquals(30f, Placement().fingers(rotation = 30f).twist, 0.0001f)
    }

    @Test
    fun quarterTurnKeepsTheTwist() {
        assertEquals(100f, Placement(twist = 10f).turnedBy(1).rotationDegrees, 0.0001f)
    }

    @Test
    fun draggingMovesByAPartOfTheScreen() {
        assertOffset(0.1f, -0.3f, Placement().fingers(pan = Offset(100f, -600f)))
    }

    @Test
    fun pinchingAwayFromTheCentreKeepsThePointUnderTheFingers() {
        // The fingers are 200 px right of the picture's centre; at twice the size that point is
        // 400 px from the centre, so the centre moves 200 px left
        val pinched = Placement().fingers(centroid = Offset(700f, 1000f), zoom = 2f)
        assertEquals(2f, pinched.zoom, 0.0001f)
        assertOffset(-0.2f, 0f, pinched)
    }

    @Test
    fun turningAwayFromTheCentreKeepsThePointUnderTheFingers() {
        // A quarter turn clockwise moves the centre from left of the fingers to above them
        val turned = Placement().fingers(centroid = Offset(700f, 1000f), rotation = 90f)
        assertOffset(0.2f, -0.1f, turned)
    }

    @Test
    fun pictureStaysPutOnceTheSizeLimitIsReached() {
        val largest = Placement(zoom = 5f)
        assertEquals(largest, largest.fingers(centroid = Offset(700f, 300f), zoom = 2f))
        assertEquals(0.1f, Placement().fingers(zoom = 0.001f).zoom, 0.0001f)
    }

    @Test
    fun centredKeepsRotationAndMirroring() {
        val moved = Placement(offset = Offset(0.2f, 0f), zoom = 2f, twist = 5f, flipVertical = true)
        assertTrue(moved.isMoved)
        assertEquals(Placement(twist = 5f, flipVertical = true), moved.centred())
        assertFalse(moved.centred().isMoved)
    }

    @Test
    fun unturnedKeepsPositionAndSize() {
        val turned =
            Placement(zoom = 2f, quarterTurns = 1, twist = 5f, flipVertical = true, keystone = 0.2f)
        assertTrue(turned.isTurned)
        assertEquals(Placement(zoom = 2f, keystone = 0.2f), turned.unturned())
        assertFalse(turned.unturned().isTurned)
    }

    private fun assertMaps(expected: Offset, matrix: Matrix, point: Offset) {
        val mapped = matrix.map(point)
        assertEquals("x of $point", expected.x, mapped.x, 0.001f)
        assertEquals("y of $point", expected.y, mapped.y, 0.001f)
    }

    @Test
    fun keystoneNarrowsTheTopAndKeepsBothEdgesInPlace() {
        val matrix = keystoneMatrix(0.2f, height = 200f)
        assertMaps(Offset(-80f, -100f), matrix, Offset(-100f, -100f))
        assertMaps(Offset(80f, -100f), matrix, Offset(100f, -100f))
        assertMaps(Offset(-100f, 100f), matrix, Offset(-100f, 100f))
        assertMaps(Offset(100f, 100f), matrix, Offset(100f, 100f))
    }

    @Test
    fun keystoneMovesTheMiddleTowardsTheNarrowEdge() {
        // As on slanted paper: the far half looks shorter than the near one
        val middle = keystoneMatrix(0.2f, height = 200f).map(Offset.Zero)
        assertEquals(0f, middle.x, 0.001f)
        assertTrue(middle.y < 0f)
    }

    @Test
    fun negativeKeystoneNarrowsTheBottom() {
        val matrix = keystoneMatrix(-0.5f, height = 200f)
        assertMaps(Offset(-100f, -100f), matrix, Offset(-100f, -100f))
        assertMaps(Offset(50f, 100f), matrix, Offset(100f, 100f))
    }

    @Test
    fun noKeystoneChangesNothing() {
        assertMaps(Offset(30f, -70f), keystoneMatrix(0f, height = 200f), Offset(30f, -70f))
    }

    @Test
    fun keystoneSliderSnapsToNoneNearTheMiddle() {
        assertEquals(0f, keystoneForSlider(0.01f), 0f)
        assertEquals(0f, keystoneForSlider(-0.01f), 0f)
        assertEquals(0.3f, keystoneForSlider(0.3f), 0f)
    }

    @Test
    fun perspectiveFitsTheTurnedPictureAndItsZoom() {
        val box = Size(300f, 100f)
        assertEquals(null, Placement().perspective(box))
        // Turned a quarter by hand, the picture is 300 px tall; at twice the size, 600 px
        val turned = Placement(twist = 90f, zoom = 2f, keystone = 0.2f).perspective(box)!!
        assertMaps(Offset(-240f, -300f), turned, Offset(-300f, -300f))
        assertMaps(Offset(-300f, 300f), turned, Offset(-300f, 300f))
    }
}
