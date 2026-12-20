package syu.justtrace.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
        val turned = Placement(zoom = 2f, quarterTurns = 1, twist = 5f, flipVertical = true)
        assertTrue(turned.isTurned)
        assertEquals(Placement(zoom = 2f), turned.unturned())
        assertFalse(turned.unturned().isTurned)
    }

    @Test
    fun theFlatViewTurnsThenMirrorsThenMovesThePicture() {
        val placement = Placement(offset = Offset(0.1f, 0f), quarterTurns = 1, flipHorizontal = true)
        // A point right of the picture's centre: a quarter turn takes it below the centre, the
        // mirror leaves it there, and the offset moves it 100 px right on a 1000 px wide screen
        val moved = placement.toFlatView(screen).map(Offset(50f, 0f))
        assertEquals(100f, moved.x, 0.001f)
        assertEquals(50f, moved.y, 0.001f)
    }
}
