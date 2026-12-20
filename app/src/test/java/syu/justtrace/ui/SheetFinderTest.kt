package syu.justtrace.ui

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val DESK = 70
private const val PAPER = 215

class SheetFinderTest {

    private val sheet = listOf(Offset(60f, 80f), Offset(180f, 80f), Offset(180f, 240f), Offset(60f, 240f))

    /**
     * A [width] x [height] picture of a desk with grain and noise, and light paper with noise
     * where a pixel's middle lies inside one of the [sheets].
     */
    private fun photo(
        vararg sheets: List<Offset>,
        paper: Int = PAPER,
        pencil: (Offset) -> Boolean = { false },
        light: (Offset) -> Boolean = { false }
    ): GreyImage {
        val width = 240
        val height = 320
        val random = Random(1)
        val pixels = IntArray(width * height) { i ->
            val middle = Offset(i % width + 0.5f, i / width + 0.5f)
            val base = when {
                pencil(middle) -> DESK - 20
                light(middle) -> 250
                sheets.any { inside(middle, it) } -> paper
                else -> DESK + (i / width % 7) * 3
            }
            (base + random.nextInt(-12, 13)).coerceIn(0, 255)
        }
        return GreyImage(width, height, pixels)
    }

    // Whether [point] is inside the convex polygon [corners], given clockwise on a screen
    private fun inside(point: Offset, corners: List<Offset>) = corners.indices.all { i ->
        cross(corners[(i + 1) % corners.size] - corners[i], point - corners[i]) >= 0
    }

    private fun assertCorners(expected: List<Offset>, found: SheetSearch, tolerance: Float) {
        assertTrue("$found", found is SheetSearch.Found)
        expected.zip((found as SheetSearch.Found).corners).forEach { (e, f) ->
            assertEquals("$e found as $f", 0f, (e - f).getDistance(), tolerance)
        }
    }

    @Test
    fun findsASheetSeenSquarely() {
        assertCorners(sheet, findSheet(photo(sheet)), 0.7f)
    }

    @Test
    fun findsASheetSeenAtASlantAndTurned() {
        // Like the S24 on its stand: the far edge shorter, and the sheet a little turned
        val slanted = listOf(Offset(92f, 58f), Offset(165f, 55f), Offset(190f, 262f), Offset(48f, 266f))
        assertCorners(slanted, findSheet(photo(slanted)), 1f)
    }

    @Test
    fun findsASheetLyingAcross() {
        val lying = listOf(Offset(40f, 120f), Offset(200f, 100f), Offset(206f, 210f), Offset(34f, 222f))
        assertCorners(lying, findSheet(photo(lying)), 1f)
    }

    @Test
    fun thereIsNoSheetOnABareDesk() {
        assertEquals(SheetSearch.NoSheet, findSheet(photo()))
    }

    @Test
    fun aSheetCutByTheEdgeIsReported() {
        val cut = listOf(Offset(60f, -20f), Offset(180f, -20f), Offset(180f, 240f), Offset(60f, 240f))
        assertEquals(SheetSearch.CutOff, findSheet(photo(cut)))
    }

    @Test
    fun paperLikeTheDeskIsNotTaken() {
        assertEquals(SheetSearch.NoSheet, findSheet(photo(sheet, paper = DESK + 25)))
    }

    @Test
    fun aRoundShapeIsNotASheet() {
        val circle = (0 until 40).map {
            val angle = it * 2 * Math.PI / 40
            Offset(120f + 70f * cos(angle).toFloat(), 160f + 70f * sin(angle).toFloat())
        }
        assertEquals(SheetSearch.NotFourSided, findSheet(photo(circle)))
    }

    @Test
    fun aSheetWithACircleDrawnAroundTheMiddleIsFound() {
        val circle = { p: Offset -> ((p - Offset(120f, 160f)).getDistance() - 45f).let { it in 0f..2f } }
        assertCorners(sheet, findSheet(photo(sheet, pencil = circle)), 0.7f)
    }

    @Test
    fun aLineDrawnAcrossTheSheetDoesntSplitIt() {
        val line = { p: Offset -> p.y in 150f..152f }
        assertCorners(sheet, findSheet(photo(sheet, pencil = line)), 0.7f)
    }

    @Test
    fun aMarkInTheMiddleAndLightAtTheEdgeDontHideTheSheet() {
        val mark = { p: Offset -> (p - Offset(120f, 160f)).getDistance() < 6f }
        val window = { p: Offset -> p.y < 25f && p.x > 100f }
        assertCorners(sheet, findSheet(photo(sheet, pencil = mark, light = window)), 0.7f)
    }

    @Test
    fun theSheetInTheMiddleIsTakenOverABiggerOne() {
        val middle = listOf(Offset(90f, 120f), Offset(150f, 120f), Offset(150f, 200f), Offset(90f, 200f))
        val bigger = listOf(Offset(160f, 20f), Offset(230f, 20f), Offset(230f, 300f), Offset(160f, 300f))
        assertCorners(middle, findSheet(photo(middle, bigger)), 0.7f)
    }
}
