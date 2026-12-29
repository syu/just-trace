package syu.justtrace.ui

import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TraceViewModelTest {

    private lateinit var model: TraceViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        model = TraceViewModel()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun tappingAutoAgainKeepsTheMeasuredTilt() {
        model.tiltMeasured(Slant.forward(23f))
        model.measureTilt()
        assertEquals(Slant.forward(23f), model.slant)
        assertTrue(model.measuresTilt)
    }

    @Test
    fun tappingAutoAgainKeepsTheTiltThePictureIsLockedWith() {
        model.tiltMeasured(Slant.forward(23f))
        model.locked = true
        model.measureTilt()
        assertEquals(Slant.forward(23f), model.slant)
        assertFalse(model.measuresTilt)
    }

    @Test
    fun turningAutoBackOnWaitsForAFreshMeasurement() {
        model.tiltMeasured(Slant.forward(23f))
        model.tiltByHand(10f)
        model.measureTilt()
        assertTrue(model.autoTilt)
        assertEquals(Slant(), model.slant)
        assertTrue(model.measuresTilt)
    }

    @Test
    fun aPinchZoomsTheCameraAsFarAsItGoes() {
        model.cameraReady(CameraAbilities(minZoom = 0.5f, maxZoom = 8f))
        model.zoomBy(2f)
        assertEquals(2f, model.zoomRatio, 0.0001f)
        model.zoomBy(10f)
        assertEquals(8f, model.zoomRatio, 0.0001f)
        model.zoomBy(0.01f)
        assertEquals(0.5f, model.zoomRatio, 0.0001f)
    }

    @Test
    fun undoBringsBackEachPlaceInTurn() {
        model.changePlacement { it.turnedBy(1) }
        model.changePlacement { it.copy(offset = Offset(0.1f, 0f)) }
        model.undo()
        assertEquals(Placement(quarterTurns = 1), model.placement)
        model.undo()
        assertEquals(Placement(), model.placement)
        assertFalse(model.canUndo)
    }

    @Test
    fun aWholeDragIsUndoneAtOnce() {
        model.changePlacement { it.copy(offset = Offset(0.1f, 0f)) }
        model.changePlacement(undoable = false) { it.copy(offset = Offset(0.2f, 0f)) }
        model.changePlacement(undoable = false) { it.copy(offset = Offset(0.3f, 0f)) }
        model.undo()
        assertEquals(Placement(), model.placement)
    }

    @Test
    fun resetPutsEverythingBackAndIsUndoneAtOnce() {
        val moved = Placement(offset = Offset(0.1f, 0f), zoom = 2f, quarterTurns = 1, flipVertical = true)
        model.changePlacement { moved }
        model.tiltByHand(10f)
        model.reset()
        assertEquals(Placement(), model.placement)
        assertTrue(model.autoTilt)
        model.undo()
        assertEquals(moved, model.placement)
        assertEquals(Slant.forward(10f), model.slant)
    }

    @Test
    fun aLockedPictureIsNotUndone() {
        model.changePlacement { it.turnedBy(1) }
        model.locked = true
        assertFalse(model.canUndo)
        model.undo()
        assertEquals(Placement(quarterTurns = 1), model.placement)
    }

    @Test
    fun lockingThePictureHoldsTheFocusUntilItIsUnlocked() {
        model.cameraReady(CameraAbilities(canHoldFocus = true, canLockFocus = true))
        assertFalse(model.holdsFocus)
        model.locked = true
        assertTrue(model.holdsFocus)
        assertFalse(model.focusLocked)
        model.locked = false
        assertFalse(model.holdsFocus)
    }

    @Test
    fun unlockingThePictureKeepsTheFocusLockThatWasOn() {
        model.cameraReady(CameraAbilities(canHoldFocus = true, canLockFocus = true))
        model.focusLocked = true
        model.locked = true
        model.locked = false
        assertTrue(model.holdsFocus)
    }

    @Test
    fun lockingThePictureDoesNotMakeTheCameraFocusAgain() {
        // This lens can't be held where it is: it can only focus once more and stay there
        model.cameraReady(CameraAbilities(canLockFocus = true))
        model.locked = true
        assertFalse(model.holdsFocus)
        model.focusLocked = true
        assertTrue(model.holdsFocus)
    }

    @Test
    fun unlockingShowsThePanelThatWasHidden() {
        model.showControls(false)
        model.locked = true
        model.showControls(true)
        assertFalse(model.controlsShown)
        model.locked = false
        assertTrue(model.controlsShown)
    }

    @Test
    fun aLockedPictureKeepsTheHold() {
        model.holdSensed(Hold.TOP_RIGHT)
        model.locked = true
        model.holdSensed(Hold.UPRIGHT)
        assertEquals(Hold.TOP_RIGHT, model.hold)
    }

    @Test
    fun theTiltSetByHandGoesAwayFromTheOneWhoLooks() {
        model.holdSensed(Hold.TOP_RIGHT)
        model.tiltByHand(10f)
        // Their far side is the left of the screen
        assertEquals(-10f, model.slant.vector().x, 0.001f)
        assertEquals(10f, model.slant.forwardTilt(model.hold), 0.001f)
        model.tiltByHand(-10f)
        assertEquals(-10f, model.slant.forwardTilt(model.hold), 0.001f)
    }

    @Test
    fun theTiltSetByHandTurnsWithThePhone() {
        model.tiltByHand(10f)
        model.holdSensed(Hold.TOP_LEFT)
        assertEquals(10f, model.slant.forwardTilt(model.hold), 0.001f)
        model.reset()
        model.holdSensed(Hold.TOP_RIGHT)
        model.undo()
        assertEquals("brought back", 10f, model.slant.forwardTilt(model.hold), 0.001f)
        model.holdSensed(Hold.UPRIGHT)
        assertEquals(Slant.forward(10f), model.slant)
    }

    @Test
    fun theTiltTakenFromTheScreenDoesNotTurnWithThePhone() {
        model.tiltMeasured(Slant.forward(23f))
        model.holdSensed(Hold.TOP_LEFT)
        assertEquals(Slant.forward(23f), model.slant)
    }

    @Test
    fun aPictureAtItsStartTurnsWithThePhone() {
        for (hold in Hold.entries) {
            model.holdSensed(hold)
            assertEquals(0, model.placement.seenFrom(hold).shownRotation)
        }
        model.locked = true
        val kept = model.placement
        model.holdSensed(Hold.UPRIGHT)
        assertEquals(kept, model.placement)
    }

    @Test
    fun aMovedPictureStaysWhenThePhoneTurnsUntilItIsReset() {
        val moved = Placement(offset = Offset(0.1f, 0f))
        model.changePlacement { moved }
        model.holdSensed(Hold.TOP_LEFT)
        assertEquals(moved, model.placement)
        model.reset()
        assertEquals(0, model.placement.seenFrom(Hold.TOP_LEFT).shownRotation)
        model.undo()
        assertEquals(moved, model.placement)
    }

    @Test
    fun thePictureStaysOnThePaperWhenTheCameraZoomsToIt() {
        model.changePlacement { Placement(offset = Offset(0.1f, -0.2f), zoom = 1.5f, twist = 10f) }
        model.zoomToPaper(2f)
        assertEquals(2f, model.zoomRatio, 0f)
        assertEquals(Placement(offset = Offset(0.2f, -0.4f), zoom = 3f, twist = 10f), model.placement)
        // While the camera view still glides from 1x, the picture is drawn as far as that has come
        assertEquals(1.5f, model.placementAt(1f).zoom, 0.0001f)
        assertEquals(model.placement, model.placementAt(2f))
    }

    @Test
    fun thePictureDoesNotFollowAZoomByHand() {
        model.changePlacement { Placement(zoom = 1.5f) }
        model.zoomToPaper(2f)
        model.zoomByHand(3f)
        assertEquals(3f, model.placement.zoom, 0f)
        assertEquals("while it glides", 3f, model.placementAt(2.5f).zoom, 0f)
    }

    @Test
    fun aPictureNotPutAnywhereYetStaysAtItsStart() {
        model.zoomToPaper(2f)
        assertEquals(Placement(), model.placement)
        assertEquals(Placement(), model.placementAt(1f))
        model.holdSensed(Hold.TOP_LEFT)
        assertEquals(0, model.placement.seenFrom(Hold.TOP_LEFT).shownRotation)
    }

    @Test
    fun undoBringsBackTheZoomAndThePlaceTogether() {
        val moved = Placement(offset = Offset(0.1f, 0f), zoom = 1.5f)
        model.changePlacement { moved }
        model.zoomToPaper(0.5f)
        model.zoomToPaper(2f)
        model.zoomToPaperDone(true)
        model.undo()
        assertEquals("both steps at once", 1f, model.zoomRatio, 0f)
        assertEquals(moved, model.placement)
        assertEquals("while it glides back", 3f, model.placementAt(2f).zoom, 0.0001f)
    }

    @Test
    fun undoOfAnEarlierMoveLeavesTheZoom() {
        model.changePlacement { Placement(zoom = 1.5f) }
        model.zoomByHand(2f)
        model.undo()
        assertEquals(2f, model.zoomRatio, 0f)
    }

    @Test
    fun aZoomThatFoundNoPaperLeavesNoTrace() {
        val moved = Placement(offset = Offset(0.1f, 0f), zoom = 1.5f)
        model.changePlacement { moved }
        model.zoomByHand(1.5f)
        model.zoomToPaper(0.5f)
        model.zoomToPaperDone(false)
        assertEquals(1.5f, model.zoomRatio, 0f)
        assertEquals(moved.zoom, model.placement.zoom, 0.0001f)
        model.undo()
        assertFalse(model.canUndo)
        assertEquals(Placement(), model.placement)
    }

    @Test
    fun aMoveWhileThePaperIsLookedForIsUndoneToItsPlaceOnThePaper() {
        for (found in listOf(true, false)) {
            val model = TraceViewModel()
            model.changePlacement { Placement(offset = Offset(0.1f, 0f), zoom = 1.5f) }
            model.zoomToPaper(0.5f)
            model.changePlacement { it.copy(offset = Offset(0.3f, 0.3f)) }
            if (found) model.zoomToPaper(2f)
            model.zoomToPaperDone(found)
            model.undo()
            val zoom = if (found) 2f else 1f
            assertEquals(zoom, model.zoomRatio, 0f)
            assertEquals(0.1f * zoom, model.placement.offset.x, 0.0001f)
            assertEquals(1.5f * zoom, model.placement.zoom, 0.0001f)
        }
    }

    @Test
    fun aLockedPictureHoldsTheZoom() {
        model.locked = true
        model.zoomToPaper(2f)
        assertEquals(1f, model.zoomRatio, 0f)
    }

    @Test
    fun aPictureLockedWhileThePaperIsLookedForGetsItsZoomBack() {
        model.changePlacement { Placement(zoom = 1.5f) }
        model.zoomToPaper(0.5f)
        model.locked = true
        model.zoomToPaperDone(false)
        assertEquals(1f, model.zoomRatio, 0f)
        assertEquals(1.5f, model.placement.zoom, 0.0001f)
    }

    @Test
    fun theZoomIsChosenOnceSetByHandOrFromThePaper() {
        assertFalse(model.zoomChosen)
        model.cameraReady(CameraAbilities(minZoom = 0.5f, maxZoom = 8f))
        assertFalse(model.zoomChosen)
        model.zoomToPaper(0.5f)
        model.zoomToPaperDone(false)
        assertFalse("no paper found", model.zoomChosen)
        model.zoomToPaper(2f)
        model.zoomToPaperDone(true)
        assertTrue("from the paper", model.zoomChosen)
        for (byHand in listOf<TraceViewModel.() -> Unit>({ zoomBy(1.2f) }, { zoomByHand(2f) })) {
            assertTrue(TraceViewModel().apply(byHand).zoomChosen)
        }
    }
}
