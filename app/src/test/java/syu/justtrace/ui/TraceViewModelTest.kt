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
}
