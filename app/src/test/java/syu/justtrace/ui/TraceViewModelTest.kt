package syu.justtrace.ui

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
}
