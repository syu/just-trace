package syu.justtrace.ui

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private const val DESK = 70
private const val PAPER = 215

class SheetFinderTest {

    private val sheet = listOf(Offset(60f, 80f), Offset(180f, 80f), Offset(180f, 240f), Offset(60f, 240f))

    /**
     * A [width] x [height] picture of a desk with grain and noise, and light paper with noise
     * where a pixel's middle lies inside one of the [sheets], darker by [shade] there.
     */
    private fun photo(
        vararg sheets: List<Offset>,
        paper: Int = PAPER,
        shade: (Offset) -> Int = { 0 },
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
                sheets.any { inside(middle, it) } -> paper - shade(middle)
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

    /** The outline of [corners], clockwise on a screen, with each corner rounded off from [cut] pixels away. */
    private fun rounded(corners: List<Offset>, cut: Float): List<Offset> = corners.indices.flatMap { i ->
        val corner = corners[i]
        val before = corners[(i + 3) % 4] - corner
        val after = corners[(i + 1) % 4] - corner
        val start = corner + before * (cut / before.getDistance())
        val end = corner + after * (cut / after.getDistance())
        // Seen squarely this is a quarter of a circle, and at a slant a part of an ellipse
        val centre = start + end - corner
        (0..12).map {
            val angle = it / 12.0 * Math.PI / 2
            centre + (start - centre) * cos(angle).toFloat() + (end - centre) * sin(angle).toFloat()
        }
    }

    /**
     * What looking for the sheet in the camera frame saved as [name] in the test resources gives,
     * with the frame shrunk as the app does.
     */
    private fun searchCameraFrame(name: String): SheetSearch {
        val frame = javaClass.getResourceAsStream("/$name").use { ImageIO.read(it) }
        val (width, height) = searchSize(frame.width, frame.height)
        val small = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        small.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
            drawImage(frame, 0, 0, width, height, null)
            dispose()
        }
        val argb = small.getRGB(0, 0, width, height, null, 0, width)
        return findSheetIn(width, height, argb)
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
    fun aSheetFadingWhereTheEdgeCutsItIsReported() {
        // Lenses darken the frame's edges. Counting less as light then parts the sheet from the
        // edge along a soft line, which is not one of its sides.
        val cut = listOf(Offset(60f, 80f), Offset(180f, 80f), Offset(180f, 340f), Offset(60f, 340f))
        val fading = { p: Offset -> ((p.y - 200f) * 0.4f).coerceAtLeast(0f).toInt() }
        assertEquals(SheetSearch.CutOff, findSheet(photo(cut, shade = fading)))
    }

    @Test
    fun findsWarmlyLitPaperOnABlueDesk() {
        // Under a warm lamp the paper looks redder than the blue desk, so only its brightness
        // sets it apart
        val random = Random(1)
        val argb = IntArray(240 * 320) { i ->
            val middle = Offset(i % 240 + 0.5f, i / 240 + 0.5f)
            val (red, green, blue) = if (inside(middle, sheet)) Triple(230, 210, 180) else Triple(30, 70, 140)
            val noise = random.nextInt(-8, 9)
            (0xFF shl 24) or ((red + noise) shl 16) or ((green + noise) shl 8) or (blue + noise)
        }
        assertCorners(sheet, findSheetIn(240, 320, argb), 0.7f)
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
    fun findsASheetWithSlightlyRoundedCorners() {
        // The corners are where the sides would meet, so the paper's slant comes out right
        assertCorners(sheet, findSheet(photo(rounded(sheet, 6f))), 0.7f)
    }

    @Test
    fun findsASheetWithWidelyRoundedCorners() {
        assertCorners(sheet, findSheet(photo(rounded(sheet, 25f))), 1f)
    }

    @Test
    fun findsARoundedSheetSeenFromItsSide() {
        // Like a rounded sheet under an S24 that leans on its long side
        val slanted = listOf(Offset(32f, 78f), Offset(200f, 50f), Offset(196f, 290f), Offset(28f, 270f))
        assertCorners(slanted, findSheet(photo(rounded(slanted, 20f))), 1f)
    }

    @Test
    fun findsASheetRoundedByAQuarterOfItsShortSide() {
        assertCorners(sheet, findSheet(photo(rounded(sheet, 30f))), 1f)
        val slanted = listOf(Offset(82f, 60f), Offset(170f, 56f), Offset(196f, 262f), Offset(44f, 266f))
        assertCorners(slanted, findSheet(photo(rounded(slanted, 28f))), 1.5f)
    }

    @Test
    fun somethingLightAcrossASideDoesntMoveIt() {
        // Such as a white pencil lying over the sheet's edge
        val pencil = { p: Offset -> p.x in 116f..122f && p.y in 66f..100f }
        assertCorners(sheet, findSheet(photo(sheet, light = pencil)), 0.7f)
    }

    @Test
    fun aSmallRoundShapeIsNotASheet() {
        val circle = (0 until 40).map {
            val angle = it * 2 * Math.PI / 40
            Offset(120f + 35f * cos(angle).toFloat(), 160f + 35f * sin(angle).toFloat())
        }
        assertEquals(SheetSearch.NotFourSided, findSheet(photo(circle)))
    }

    @Test
    fun anOvalIsNotASheet() {
        val oval = (0 until 40).map {
            val angle = it * 2 * Math.PI / 40
            Offset(120f + 70f * cos(angle).toFloat(), 160f + 110f * sin(angle).toFloat())
        }
        assertEquals(SheetSearch.NotFourSided, findSheet(photo(oval)))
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

    @Test
    fun findsASheetOnALightWoodenDesk() {
        // An S24's camera frame: a sheet on a wooden desk lit from the front, under a light wall
        val corners = listOf(Offset(18.5f, 98.9f), Offset(107f, 93.3f), Offset(129.3f, 211.8f), Offset(14f, 220.5f))
        assertCorners(corners, searchCameraFrame("sheet-on-light-wood.png"), 1.5f)
    }

    @Test
    fun findsASheetUnderGreenLight() {
        // An S24's camera frame: a sheet on a darker wooden desk under a green lamp, seen more squarely
        val corners = listOf(Offset(12.4f, 39.2f), Offset(122.3f, 39.3f), Offset(134.5f, 185.2f), Offset(6.1f, 187.1f))
        assertCorners(corners, searchCameraFrame("sheet-under-green-light.png"), 1.5f)
    }

    @Test
    fun findsASheetSeenWithTheWideCamera() {
        // An S24's camera frame at 0.77x zoom: a sheet on an evenly lit wooden desk
        val corners = listOf(Offset(21.3f, 93.5f), Offset(117.8f, 93.9f), Offset(132.9f, 232.4f), Offset(5.5f, 233f))
        assertCorners(corners, searchCameraFrame("sheet-seen-wide.png"), 1.5f)
    }

    @Test
    fun findsASheetWhoseFarEndIsDarkerThanTheDeskNearIt() {
        // An S24's camera frame: a sheet on a wooden desk lit from the front, so no brightness
        // alone parts the sheet's far end from the light wood near the phone
        val corners = listOf(Offset(23.1f, 49.4f), Offset(129.4f, 49.7f), Offset(141.1f, 191.9f), Offset(14.6f, 191.5f))
        assertCorners(corners, searchCameraFrame("sheet-shaded-on-light-wood.png"), 1.5f)
    }

    @Test
    fun findsASheetWithRoundedCornersUnderAPhoneOnItsSide() {
        // An S24's camera frame, the phone leaning on its long side: a rounded sheet on a wooden
        // desk. The corners are where lines along the full-size frame's paper edges meet.
        val corners = listOf(Offset(12.8f, 46.7f), Offset(140.1f, 28.2f), Offset(136.5f, 232.5f), Offset(9.5f, 218.8f))
        assertCorners(corners, searchCameraFrame("sheet-with-rounded-corners.png"), 1.5f)
    }

    @Test
    fun findsASheetNearTheEdgesLitFromTheSide() {
        // A Galaxy Tab S6 Lite's camera frame: a sheet that leaves little of the desk in view, lit from
        // the left, so that the desk is as bright there as the paper on the right
        val corners = listOf(Offset(5.8f, 65.8f), Offset(186.3f, 66.7f), Offset(187.4f, 246.2f), Offset(5.2f, 248.2f))
        assertCorners(corners, searchCameraFrame("sheet-near-the-edges-lit-from-the-side.png"), 1.5f)
    }

    @Test
    fun findsASheetInTheCamerasWholePicture() {
        // All of an S24's camera picture at 0.6x zoom: its sides are out of view on a full screen
        val corners = listOf(Offset(41.7f, 46f), Offset(199.4f, 47.1f), Offset(202f, 206.7f), Offset(37.4f, 205.4f))
        assertCorners(corners, searchCameraFrame("sheet-in-the-whole-picture.png"), 1.5f)
    }

    @Test
    fun aHardShadowAcrossTheSheetDoesntSplitIt() {
        // White paper on a wooden desk, both a third as bright on the right: paper is as dark there
        // as the desk is on the left
        val random = Random(1)
        val argb = IntArray(240 * 320) { i ->
            val middle = Offset(i % 240 + 0.5f, i / 240 + 0.5f)
            val light = if (middle.x + middle.y / 10 > 150) 0.33f else 1f
            val rgb = if (inside(middle, sheet)) Triple(145, 154, 161) else Triple(73, 56, 40)
            val noise = random.nextInt(-3, 4)
            val (red, green, blue) = rgb.toList().map { (it * light).toInt() + noise }
            (0xFF shl 24) or (red shl 16) or (green shl 8) or blue
        }
        assertCorners(sheet, findSheetIn(240, 320, argb), 0.7f)
    }

    @Test
    fun aSheetOnABlueMatIsTakenOverTheMat() {
        val mat = listOf(Offset(20f, 40f), Offset(220f, 40f), Offset(220f, 280f), Offset(20f, 280f))
        val random = Random(1)
        val argb = IntArray(240 * 320) { i ->
            val middle = Offset(i % 240 + 0.5f, i / 240 + 0.5f)
            val (red, green, blue) = when {
                inside(middle, sheet) -> Triple(205, 210, 215)
                inside(middle, mat) -> Triple(40, 60, 90)
                else -> Triple(73, 56, 40)
            }
            val noise = random.nextInt(-3, 4)
            (0xFF shl 24) or ((red + noise) shl 16) or ((green + noise) shl 8) or (blue + noise)
        }
        assertCorners(sheet, findSheetIn(240, 320, argb), 0.7f)
    }

    /** What looking gives on a wooden desk in the light, where [colourAt] tells the colour of what lies on it. */
    private fun searchOnWood(colourAt: (Offset) -> Triple<Int, Int, Int>?): SheetSearch {
        val random = Random(1)
        fun noisy(value: Int) = (value + random.nextInt(-3, 4)).coerceIn(0, 255)
        val argb = IntArray(240 * 320) { i ->
            val (red, green, blue) = colourAt(Offset(i % 240 + 0.5f, i / 240 + 0.5f)) ?: Triple(73, 56, 40)
            (0xFF shl 24) or (noisy(red) shl 16) or (noisy(green) shl 8) or noisy(blue)
        }
        return findSheetIn(240, 320, argb)
    }

    private val paperColour = Triple(145, 154, 161)
    private val blackColour = Triple(26, 26, 28)

    @Test
    fun aBlackBoardUnderTheSheetIsNotTakenForPaper() {
        val board = listOf(Offset(56f, 60f), Offset(184f, 60f), Offset(184f, 244f), Offset(56f, 244f))
        val found = searchOnWood { if (inside(it, sheet)) paperColour else if (inside(it, board)) blackColour else null }
        assertCorners(sheet, found, 0.7f)
    }

    @Test
    fun aBlackNotebookRightAboveTheSheetIsNotTakenForPaper() {
        val notebook = listOf(Offset(60f, 30f), Offset(180f, 30f), Offset(180f, 80f), Offset(60f, 80f))
        val found = searchOnWood { if (inside(it, sheet)) paperColour else if (inside(it, notebook)) blackColour else null }
        assertCorners(sheet, found, 0.7f)
    }

    @Test
    fun aBlackNotebookAloneIsNotASheet() {
        assertEquals(SheetSearch.NoSheet, searchOnWood { if (inside(it, sheet)) blackColour else null })
    }

    @Test
    fun aHardShadowAcrossATurnedSheetDoesntSplitIt() {
        val turned = listOf(Offset(100f, 40f), Offset(210f, 120f), Offset(140f, 210f), Offset(30f, 130f))
        val start = Offset(155f, 80f)
        val along = Offset(52f, 146f) - start
        fun shaded(point: Offset) = cross(along, point - start) * cross(along, turned[0] - start) > 0
        fun dim(colour: Triple<Int, Int, Int>) = Triple(colour.first / 3, colour.second / 3, colour.third / 3)
        val found = searchOnWood {
            val colour = if (inside(it, turned)) paperColour else Triple(73, 56, 40)
            if (shaded(it)) dim(colour) else colour
        }
        assertCorners(turned, found, 1f)
    }
}
