package syu.justtrace.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

private const val FOCAL = 1500f

class PaperFitTest {

    private val screen = Size(1080f, 2340f)

    // A 4:3 sheet lying across, in the middle of the flat view, clockwise from its top left
    private val sheet = listOf(Offset(-200f, -150f), Offset(200f, -150f), Offset(200f, 150f), Offset(-200f, 150f))

    private fun seen(corners: List<Offset>, slant: Slant) = corners.map(slantMatrix(slant, FOCAL)::map)

    private fun fit(corners: List<Offset>) = fitSheet(corners, FOCAL, screen)

    private fun assertNear(expected: Offset, actual: Offset, tolerance: Float) =
        assertEquals("$expected as $actual", 0f, (expected - actual).getDistance(), tolerance)

    // Compares angles in degrees, whichever way round they are given
    private fun assertAngle(expected: Float, actual: Float, tolerance: Float) =
        assertEquals(0.0, Math.IEEEremainder((expected - actual).toDouble(), 360.0), tolerance.toDouble())

    private fun assertSheet(expected: SheetFit, actual: SheetFit?) {
        actual!!
        assertEquals(expected.slant.degrees, actual.slant.degrees, 0.05f)
        if (expected.slant.degrees > 0f) assertAngle(expected.slant.towards, actual.slant.towards, 0.1f)
        assertNear(expected.centre, actual.centre, 0.2f)
        assertEquals(expected.size.width, actual.size.width, 0.2f)
        assertEquals(expected.size.height, actual.size.height, 0.2f)
        assertAngle(expected.angle, actual.angle, 0.05f)
        assertEquals(expected.view, actual.view)
    }

    @Test
    fun aSheetSeenSquarely() {
        assertSheet(SheetFit(Slant(), Offset.Zero, Size(400f, 300f), 0f, screen), fit(sheet))
    }

    @Test
    fun aSlantedSheetIsFoundInTheFlatViewOfItsSlant() {
        val slant = Slant(25f, -6f)
        assertSheet(SheetFit(slant, Offset.Zero, Size(400f, 300f), 0f, screen), fit(seen(sheet, slant)))
    }

    @Test
    fun aSheetOffTheMiddleAndTurned() {
        val turned = sheet.map { it.rotatedBy(20f) + Offset(50f, -30f) }
        val slant = Slant(30f, 140f)
        assertSheet(SheetFit(slant, Offset(50f, -30f), Size(400f, 300f), 20f, screen), fit(seen(turned, slant)))
    }

    @Test
    fun aSheetStandingUpright() {
        val upright = listOf(Offset(-150f, -200f), Offset(150f, -200f), Offset(150f, 200f), Offset(-150f, 200f))
        val slant = Slant(20f)
        assertSheet(SheetFit(slant, Offset.Zero, Size(300f, 400f), 0f, screen), fit(seen(upright, slant)))
    }

    @Test
    fun sheetsSeenAlmostSquarelyHaveATilt() {
        for (degrees in listOf(0.0001f, 0.001f, 0.01f)) for (towards in 0 until 360 step 15) {
            val found = fit(seen(sheet, Slant(degrees, towards.toFloat())))!!
            assertFalse("$degrees towards $towards", found.slant.degrees.isNaN() || found.slant.towards.isNaN())
        }
    }

    @Test
    fun aSlantTooSteepToShowIsNoFit() {
        assertNull(fit(seen(sheet, Slant(45f))))
    }

    @Test
    fun cornersInALineAreNoSheet() {
        assertNull(fit(listOf(Offset(0f, 0f), Offset(100f, 0f), Offset(200f, 0f), Offset(300f, 0f))))
    }

    // The sheet reaches SCREEN_SHARE of the way from the middle to the nearest edge of the screen
    private fun assertFills(corners: List<Offset>, across: Boolean) {
        val zoomed = corners.map { it * zoomToFill(corners, screen) }
        val x = zoomed.maxOf { abs(it.x) } / (screen.width / 2)
        val y = zoomed.maxOf { abs(it.y) } / (screen.height / 2)
        assertEquals("across", SCREEN_SHARE, if (across) x else y, 0.001f)
        assertTrue("the other way", (if (across) y else x) < SCREEN_SHARE)
    }

    @Test
    fun aWideSheetFillsTheScreenAcross() {
        assertFills(sheet, across = true)
    }

    @Test
    fun aTallSheetFillsTheScreenFromTopToBottom() {
        assertFills(sheet.map { Offset(it.x / 2, it.y * 3) }, across = false)
    }

    @Test
    fun aSheetOffTheMiddleStaysWhollyInView() {
        assertFills(sheet.map { it + Offset(60f, 0f) }, across = true)
        assertFills(sheet.map { it / 2f + Offset(0f, -900f) }, across = false)
    }

    @Test
    fun aSheetLargerThanTheScreenIsMadeSmaller() {
        assertFills(sheet.map { it * 4f }, across = true)
    }

    @Test
    fun aSheetIsWhereTheSameSheetIsFoundAfterZooming() {
        val corners = seen(sheet.map { it.rotatedBy(20f) + Offset(50f, -30f) }, Slant(20f, 140f))
        val zoomed = fitSheet(corners.map { it * 1.4f }, FOCAL * 1.4f, screen)
        assertSheet(fit(corners)!!.zoomedBy(1.4f), zoomed)
    }
}
