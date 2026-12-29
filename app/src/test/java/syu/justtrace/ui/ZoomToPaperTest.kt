package syu.justtrace.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import syu.justtrace.R

@OptIn(ExperimentalCoroutinesApi::class)
class ZoomToPaperTest {

    private lateinit var model: TraceViewModel

    private val cutOff = PaperLook.Unseen(R.string.paper_cut_off)
    private val notFound = PaperLook.Unseen(R.string.paper_not_found)
    private val noCamera = PaperLook.Unseen(R.string.paper_no_camera)

    private fun seen(fillZoom: Float) =
        PaperLook.Seen(fillZoom, SheetFit(Slant(), Offset.Zero, Size(400f, 300f), 0f, Size(1080f, 2340f)))

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        model = TraceViewModel()
        model.cameraReady(CameraAbilities(minZoom = 0.6f, maxZoom = 8f))
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Zooms to what each look in turn gives, and checks the zoom at which each was taken. */
    private suspend fun zoom(vararg looks: Pair<Float, PaperLook>, forNewPicture: Boolean = false): PaperLook {
        val left = ArrayDeque(looks.toList())
        return zoomToPaper(model, forNewPicture) {
            val (at, look) = left.removeFirst()
            assertEquals("zoom when looking", at, model.zoomRatio, 0f)
            look
        }.also { assertTrue("looks left", left.isEmpty()) }
    }

    @Test
    fun zoomsToTheSheetInView() = runTest {
        zoom(1f to seen(1.7f))
        assertEquals(1.7f, model.zoomRatio, 0f)
        assertTrue(model.zoomChosen)
        model.undo()
        assertEquals(1f, model.zoomRatio, 0f)
    }

    @Test
    fun aCutOffSheetIsLookedForInTheWidestView() = runTest {
        zoom(1f to cutOff, 0.6f to seen(0.8f))
        assertEquals(0.8f, model.zoomRatio, 0f)
        model.undo()
        assertEquals("undone at once", 1f, model.zoomRatio, 0f)
        assertFalse(model.canUndo)
    }

    @Test
    fun theZoomComesBackWhenThereIsNoSheetInTheWidestViewEither() = runTest {
        assertSame(notFound, zoom(1f to cutOff, 0.6f to notFound))
        assertEquals(1f, model.zoomRatio, 0f)
        assertFalse(model.canUndo)
        assertFalse(model.zoomChosen)
    }

    @Test
    fun aSheetThatFillsTheViewCanLookLikeNoneSoATapLooksWiderThen() = runTest {
        zoom(1f to notFound, 0.6f to seen(0.8f))
        assertEquals(0.8f, model.zoomRatio, 0f)
    }

    @Test
    fun aNewPictureLooksWiderOnlyForACutOffSheet() = runTest {
        assertSame(notFound, zoom(1f to notFound, forNewPicture = true))
        zoom(1f to cutOff, 0.6f to seen(0.8f), forNewPicture = true)
        assertEquals(0.8f, model.zoomRatio, 0f)
    }

    @Test
    fun theWidestViewIsNotLookedAtTwice() = runTest {
        model.zoomByHand(0.6f)
        assertSame(cutOff, zoom(0.6f to cutOff))
        assertEquals(0.6f, model.zoomRatio, 0f)
    }

    @Test
    fun withoutACameraThereIsNothingToLookAtWider() = runTest {
        assertSame(noCamera, zoom(1f to noCamera))
        assertEquals(1f, model.zoomRatio, 0f)
    }

    @Test
    fun theCameraZoomsNoFurtherThanItCan() = runTest {
        zoom(1f to seen(30f))
        assertEquals(8f, model.zoomRatio, 0f)
        zoom(8f to seen(0.3f))
        assertEquals(0.6f, model.zoomRatio, 0f)
    }

    @Test
    fun aZoomByHandMeanwhileStays() = runTest {
        zoomToPaper(model) {
            model.zoomByHand(3f)
            seen(1.7f)
        }
        assertEquals(3f, model.zoomRatio, 0f)
    }

    @Test
    fun aPictureLockedMeanwhileKeepsItsZoom() = runTest {
        zoomToPaper(model) {
            if (model.zoomRatio == 0.6f) model.locked = true
            if (model.zoomRatio == 0.6f) seen(0.8f) else cutOff
        }
        assertEquals(1f, model.zoomRatio, 0f)
    }

    @Test
    fun theZoomComesBackWhenTheLookIsCancelled() = runTest(UnconfinedTestDispatcher()) {
        val never = CompletableDeferred<PaperLook>()
        val job = launch { zoomToPaper(model) { if (model.zoomRatio == 1f) cutOff else never.await() } }
        assertEquals(0.6f, model.zoomRatio, 0f)
        job.cancel()
        assertEquals(1f, model.zoomRatio, 0f)
    }

    private suspend fun fitNew(vararg looks: PaperLook) {
        val left = ArrayDeque(looks.toList())
        fitNewPicture(model) { left.removeFirst() }
        assertTrue("looks left", left.isEmpty())
    }

    @Test
    fun theFirstPictureZoomsToThePaperAndLooksAgain() = runTest {
        fitNew(seen(1.7f), seen(1.7f))
        assertEquals(1.7f, model.zoomRatio, 0f)
        assertTrue(model.undoesZoom)
        model.undo()
        assertEquals(1f, model.zoomRatio, 0f)
    }

    @Test
    fun laterPicturesKeepTheZoom() = runTest {
        fitNew(seen(1.7f), seen(1.7f))
        fitNew(seen(1.2f))
        assertEquals(1.7f, model.zoomRatio, 0f)
    }

    @Test
    fun aPictureKeepsAZoomSetByHand() = runTest {
        model.zoomByHand(2f)
        fitNew(seen(1.7f))
        assertEquals(2f, model.zoomRatio, 0f)
    }

    @Test
    fun withoutPaperTheNextPictureTriesAgain() = runTest {
        fitNew(notFound)
        assertEquals(1f, model.zoomRatio, 0f)
        fitNew(seen(1.7f), notFound)
        assertEquals(1.7f, model.zoomRatio, 0f)
    }

    @Test
    fun theWidestViewIsTheCamerasWholePicture() = runTest {
        model.wholePictureScale = 1440f / 2340f
        val widest = 0.6f * 1440f / 2340f
        assertEquals(widest, model.zoomRange.start, 0.0001f)
        zoom(1f to cutOff, model.zoomRange.start to seen(0.51f))
        assertEquals(0.51f, model.zoomRatio, 0f)
        model.zoomBy(0.1f)
        assertEquals(widest, model.zoomRatio, 0.0001f)
    }

    @Test
    fun theZoomStaysInRangeWhileTheWindowIsAnother() {
        model.wholePictureScale = 0.6f
        model.zoomBy(0.1f)
        assertEquals(0.36f, model.zoomRatio, 0.0001f)
        // As when a phone unfolds, or shows two apps
        model.wholePictureScale = 1f
        assertEquals(0.6f, model.zoomRatio, 0.0001f)
        model.wholePictureScale = 0.6f
        assertEquals("back as it was", 0.36f, model.zoomRatio, 0.0001f)
    }
}
