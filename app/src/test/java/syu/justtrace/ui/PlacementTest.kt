package syu.justtrace.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.atan2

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
    fun theFlatViewTurnsThenMirrorsThenMovesThePicture() {
        val placement = Placement(offset = Offset(0.1f, 0f), quarterTurns = 1, flipHorizontal = true)
        // A point right of the picture's centre: a quarter turn takes it below the centre, the
        // mirror leaves it there, and the offset moves it 100 px right on a 1000 px wide screen
        val moved = placement.toFlatView(screen).map(Offset(50f, 0f))
        assertEquals(100f, moved.x, 0.001f)
        assertEquals(50f, moved.y, 0.001f)
    }

    @Test
    fun aPictureFittedToASheetFillsItAndLiesLikeIt() {
        val picture = Size(400f, 200f)
        val fit = 0.9f
        val placement = Placement(Offset(0.2f, 0.1f), zoom = 2f, quarterTurns = 1, twist = 30f, flipVertical = true)
        val fitted = placement.fittedTo(Size(800f, 600f), Offset(100f, -200f), 10f, screen, picture, fit)
        // Turned upright, the 200 x 400 picture is limited by the sheet's 600 height: 1.5 times
        assertEquals(1.5f, fitted.scaleOn(screen, picture, fit), 0.0001f)
        assertOffset(0.1f, -0.1f, fitted)
        // Mirrored once, the picture turns the other way than its twist
        assertEquals(-10f, fitted.twist, 0.0001f)
        assertEquals(1, fitted.quarterTurns)
        assertTrue(fitted.flipVertical)
        // The picture's top edge runs along the sheet, turned 10 degrees from where it was
        val toFlat = fitted.toFlatView(screen)
        val edge = toFlat.map(Offset(1f, 0f)) - toFlat.map(Offset.Zero)
        assertEquals(10f - 90f, Math.toDegrees(atan2(edge.y, edge.x).toDouble()).toFloat(), 0.01f)
    }

    @Test
    fun aPictureStartsInTheMiddleOfTheSpaceBetweenTheBars() {
        // 500 x 500 pixels, in the 1400 pixels from 200 to 1600: 100 above the screen's middle
        val start = ClearSpace(screen, top = 200f, bottom = 1600f).startFor(Size(100f, 100f), 0.5f)
        assertOffset(0f, -0.05f, start)
        assertEquals(1f, start.zoom, 0f)
    }

    @Test
    fun aPictureTooTallForTheSpaceStartsAtItsTop() {
        // 1000 pixels tall, from 300 to 1300
        val tall = Size(100f, 200f)
        assertOffset(0f, -0.1f, ClearSpace(screen, top = 300f, bottom = 900f).startFor(tall, 0.5f))
        // Nothing is left between these bars, and the picture still ends at the screen's edge
        assertOffset(0f, 0.25f, ClearSpace(screen, top = 1200f, bottom = 1100f).startFor(tall, 0.5f))
    }

    @Test
    fun aPictureCoversOnlyThePointsItIsDrawnOver() {
        // Turned upright, the 200 x 400 picture is drawn 2.5 times as large: 500 x 1000 pixels,
        // around a centre 100 pixels right of the screen's
        val picture = Size(400f, 200f)
        val placement = Placement(offset = Offset(0.1f, 0f), quarterTurns = 1)
        fun covers(x: Float, y: Float) = placement.covers(Offset(x, y), screen, picture, 0.5f)
        assertTrue(covers(600f, 1000f))
        assertTrue(covers(840f, 1490f))
        assertTrue(covers(360f, 510f))
        assertFalse(covers(860f, 1000f))
        assertFalse(covers(340f, 1000f))
        assertFalse(covers(600f, 1510f))
    }

    @Test
    fun aPictureStartsUprightForTheOneWhoLooksAtThePhone() {
        val space = ClearSpace(Size(1000f, 2000f), 100f, 1500f)
        val picture = Size(400f, 300f)
        for (hold in Hold.entries) {
            val start = space.startFor(picture, 0.6f, hold)
            assertEquals(0f, start.seenFrom(hold).rotationDegrees, 0f)
            assertEquals("in the middle of the space", 800f, 1000f + start.offset.y * 2000f, 0.01f)
        }
    }

    @Test
    fun aPictureOnItsSideStillFitsTheScreen() {
        // Turned, this one is as tall as it was wide
        val picture = Size(800f, 200f)
        val start = ClearSpace(screen, 0f, screen.height).startFor(picture, 0.6f, Hold.TOP_LEFT)
        assertEquals(0.6f * screen.height, start.scaleOn(screen, picture, 0.6f) * picture.width, 0.01f)
    }

    @Test
    fun theFlipsAndTheRotationAreTheOnesSeen() {
        // What is seen from a hold is the screen turned back by it
        for (hold in Hold.entries) for (quarter in 0..3) for (flips in 0..3) {
            val placement = Placement(
                quarterTurns = quarter, twist = 20f, flipHorizontal = flips % 2 == 1, flipVertical = flips > 1
            )
            val corner = Offset(30f, 10f)
            val seen = placement.toFlatView(Size(1f, 1f)).map(corner).rotatedBy(-hold.degrees)
            val expected = placement.seenFrom(hold).toFlatView(Size(1f, 1f)).map(corner)
            assertEquals("$hold $placement", 0f, (seen - expected).getDistance(), 0.01f)
        }
    }

    @Test
    fun theRotationShownFollowsTheButtonsAlsoWhenMirrored() {
        for (flips in 0..3) {
            val mirrored = Placement(flipHorizontal = flips % 2 == 1, flipVertical = flips > 1)
            val start = mirrored.shownRotation
            assertEquals(if (flips == 3) 180 else 0, start)
            assertEquals((start + 90) % 360, mirrored.turnedBy(1).shownRotation)
        }
    }

    @Test
    fun aFlipIsMadeAcrossWhatIsSeen() {
        for (hold in Hold.entries) {
            val across = Placement(twist = 10f).flippedHorizontally(true, hold).seenFrom(hold)
            assertEquals(true to false, across.flipHorizontal to across.flipVertical)
            val upsideDown = Placement(twist = 10f).flippedVertically(true, hold).seenFrom(hold)
            assertEquals(false to true, upsideDown.flipHorizontal to upsideDown.flipVertical)
        }
    }

    private val picture = Size(400f, 300f)
    private val space = ClearSpace(Size(1000f, 2000f), top = 100f, bottom = 1700f)
    private val lessSpace = ClearSpace(Size(1000f, 2000f), top = 300f, bottom = 1300f)

    private fun PicturePlace.on(bars: ClearSpace, hold: Hold = Hold.UPRIGHT) = placement(bars, picture, 0.6f, hold)

    @Test
    fun aNewPictureFollowsTheBarsAndTheHold() {
        for (hold in Hold.entries) {
            assertEquals(space.startFor(picture, 0.6f, hold), PicturePlace().on(space, hold))
            assertEquals(lessSpace.startFor(picture, 0.6f, hold), PicturePlace().on(lessSpace, hold))
        }
    }

    @Test
    fun aPictureThatStaysWhenTheBarsChangeStillFollowsTheHold() {
        val kept = PicturePlace().whateverTheBars(space)
        for (hold in Hold.entries) assertEquals(space.startFor(picture, 0.6f, hold), kept.on(lessSpace, hold))
        assertEquals("the first bars count", kept, kept.whateverTheBars(lessSpace))
    }

    @Test
    fun aPictureThatWasPutSomewhereFollowsNothing() {
        val put = PicturePlace(Placement(offset = Offset(0.1f, 0f)))
        assertEquals(put.moved, put.on(space, Hold.TOP_LEFT))
        assertEquals(put, put.whateverTheBars(space))
    }

    // A sheet as it lies on the screen, a little turned
    private val sheet = SheetFit(Slant(), Offset(50f, -100f), Size(600f, 800f), 5f, space.screen)

    private fun PicturePlace.fitted(hold: Hold) = fittedTo(sheet, on(this@PlacementTest.space, hold), hold, picture, 0.6f)

    /** Where a point of the picture is, for someone who looks at the phone in this [hold]. */
    private fun Placement.cornerSeen(hold: Hold) =
        copy(offset = Offset.Zero, twist = 0f).toFlatView(Size(1f, 1f)).map(Offset(30f, 10f)).rotatedBy(-hold.degrees)

    @Test
    fun fittingAgainAfterThePhoneTurnedTurnsThePictureUpright() {
        for (before in Hold.entries) for (after in Hold.entries) {
            // Moved and turned a little by the fingers, which doesn't say which side is up
            val put = PicturePlace().fitted(before).let {
                it.changedTo(it.moved!!.copy(offset = Offset(0.1f, 0f), twist = 8f), after)
            }
            val again = put.fitted(after)
            val message = "$before $after"
            assertEquals(message, 0, again.moved!!.copy(twist = 0f).seenFrom(after).shownRotation)
            // Just like a new picture fitted in this hold, also in its size
            assertEquals(message, PicturePlace().fitted(after), again)
        }
    }

    @Test
    fun fittingKeepsTheTurnAndTheFlipsChosenInThisHold() {
        for (before in Hold.entries) for (hold in Hold.entries) {
            val put = PicturePlace().fitted(before)
            for (chosen in listOf(put.moved!!.turnedBy(1), put.moved.flippedHorizontally(true, hold))) {
                val again = put.changedTo(chosen, hold).fitted(hold)
                assertEquals("$before $hold", 0f, (again.moved!!.cornerSeen(hold) - chosen.cornerSeen(hold)).getDistance(), 0.01f)
            }
        }
    }

    @Test
    fun aTurnOrFlipChosenBeforeThePhoneTurnedLooksTheSameAfterFitting() {
        for (flips in 0..3) for (quarter in 0..3) for (before in Hold.entries) for (after in Hold.entries) {
            val chosen = Placement(quarterTurns = quarter, flipHorizontal = flips % 2 == 1, flipVertical = flips > 1)
            val fitted = PicturePlace().changedTo(chosen, before).fitted(after)
            val difference = fitted.moved!!.cornerSeen(after) - chosen.cornerSeen(before)
            assertEquals("$before $after $chosen", 0f, difference.getDistance(), 0.01f)
        }
    }

    @Test
    fun withoutBarsOrAPictureThePlaceIsStillUpright() {
        assertEquals(Hold.TOP_LEFT.quarterTurns, PicturePlace().placement(null, picture, 0.6f, Hold.TOP_LEFT).quarterTurns)
        assertEquals(Hold.TOP_LEFT.quarterTurns, PicturePlace().placement(space, null, 0.6f, Hold.TOP_LEFT).quarterTurns)
    }

    @Test
    fun movingAPictureThatTheCameraMadeVeryLargeOrSmallKeepsItsSize() {
        for (zoom in listOf(8f, 0.05f)) {
            val placement = Placement(zoom = zoom)
            val moved = placement.followingFingers(Offset(10f, 10f), Offset(5f, 5f), 1f, 0f, Size(1080f, 2340f))
            assertEquals(zoom, moved.zoom, 0f)
        }
    }
}
