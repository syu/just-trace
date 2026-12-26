package syu.justtrace.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FrameCounterTest {

    @Test
    fun onlyFramesFromNowOnCount() = runTest(UnconfinedTestDispatcher()) {
        val frames = FrameCounter()
        // From before the camera was closed
        repeat(5) { frames.add() }
        val waiting = launch { frames.await(2) }
        frames.add()
        assertFalse(waiting.isCompleted)
        frames.add()
        assertTrue(waiting.isCompleted)
    }

    @Test
    fun aCameraWithoutFramesIsNotWaitedForLong() = runTest(UnconfinedTestDispatcher()) {
        val waiting = launch { FrameCounter().await(1) }
        advanceTimeBy(FRAMES_MILLIS - 1)
        assertFalse(waiting.isCompleted)
        advanceTimeBy(2)
        assertTrue(waiting.isCompleted)
    }
}
