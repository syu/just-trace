package syu.justtrace.ui

import androidx.compose.ui.geometry.Offset
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/*
 * Finds a sheet of paper in a camera frame: a light four-sided shape on a darker desk. The frame
 * is small and grey (about 320 pixels on its long side), so this is quick enough for one tap.
 *
 * The desk is what darkness reaches from the frame's edges; everything it can't reach is paper,
 * with any lines drawn on it. Thin lines don't let the desk through, so a sheet that is partly
 * traced is still found whole. The sheet must be lighter than the desk, or less warm in colour, and
 * wholly in view.
 */

// The sheet and the desk must differ by this much brightness on average, of 255
private const val MIN_CONTRAST = 40

// When the shape found doesn't look like a sheet, the brightness that counts as light is raised
// in steps of this much, of 255
private const val THRESHOLD_STEP = 3

// A sheet has real sides, not soft shading: on average at this many points along each side, the
// pixels this far inside must be this much brighter than those this far outside
private const val SIDE_STEP_POINTS = 9
private const val SIDE_STEP_REACH = 2f
private const val MIN_SIDE_STEP = 20

// The sheet must cover at least this share of the frame
private const val MIN_AREA_SHARE = 0.03f

// How closely the region must fill its four corners, and its outline match them. Paper with rounded
// corners still does while a corner's curve starts within about a quarter of the short side.
private const val MIN_FILL = 0.9f
private const val MIN_HULL_MATCH = 0.93f

// Each corner's angle must lie within 55 degrees of a right angle: its cosine at most sin(55)
private const val MAX_CORNER_COSINE = 0.82f

// Along each side, points closer than this to a corner, as a share of the side, are left out of
// the line fitted to it, and so are points further than this share of the frame from the side
private const val SIDE_END = 0.12f
private const val SIDE_DISTANCE = 0.008f

// How far from its corners, as a share of the side, a side is first looked for: well clear of
// rounded corners
private const val SIDE_MIDDLE = 0.25f

// Two ways of looking find the same corner if it is no further apart than this share of the frame
private const val SAME_CORNER = 0.02f

/** A grey picture of [width] x [height] brightness values from 0 to 255, row by row. */
internal class GreyImage(val width: Int, val height: Int, val pixels: IntArray) {
    init {
        require(pixels.size == width * height)
    }

    /** The brightness of the pixel that [point] lies in, or of the nearest one if it lies outside. */
    fun at(point: Offset): Int {
        val x = point.x.toInt().coerceIn(0, width - 1)
        val y = point.y.toInt().coerceIn(0, height - 1)
        return pixels[y * width + x]
    }
}

/** What looking for a sheet gave. */
internal sealed interface SheetSearch {
    /** The sheet's corners, clockwise from the top left, in the image's pixels. */
    class Found(val corners: List<Offset>) : SheetSearch

    /** Nothing stands out from the desk. */
    data object NoSheet : SheetSearch

    /** The sheet reaches the image's edge, so part of it may be out of view. */
    data object CutOff : SheetSearch

    /** Something stands out, but it doesn't look like a sheet. */
    data object NotFourSided : SheetSearch
}

/**
 * Looks for the sheet in a [width] x [height] frame of [argb] pixels, as [findSheet] does, first by
 * how much the pixels look like paper, then by brightness alone, which does better for paper under
 * a warm lamp on a cool desk. Paper that is lit much more on one side, or lies partly in shadow, is
 * found by colour, if each of its sides is still brighter than the desk beside it: black things are
 * no warmer than paper either.
 */
internal fun findSheetIn(width: Int, height: Int, argb: IntArray): SheetSearch {
    val brightness = grayOn(0, argb)
    val grey = GreyImage(width, height, brightness)
    val byLikeness = findSheet(GreyImage(width, height, paperLikeness(argb, brightness)))
    val lit = byLikeness as? SheetSearch.Found ?: findSheet(grey) as? SheetSearch.Found
    val byColour = (findSheet(GreyImage(width, height, blueness(argb))) as? SheetSearch.Found)
        ?.takeIf { weakestSideStep(it.corners, grey) >= MIN_SIDE_STEP }
    return when {
        lit == null -> byColour ?: byLikeness
        byColour != null && isLitPart(lit.corners, byColour.corners, maxOf(width, height)) -> byColour
        else -> lit
    }
}

/**
 * Whether [part] is only the part of the [whole] sheet that a hard shadow leaves lit: smaller, but
 * with two of the same corners. Something else that is larger, as a mat under the sheet, has none of
 * them. The image is [scale] pixels long.
 */
private fun isLitPart(part: List<Offset>, whole: List<Offset>, scale: Int): Boolean {
    // A shadow can change which corner comes first
    val same = part.count { a -> whole.any { b -> (a - b).getDistance() < scale * SAME_CORNER } }
    return same >= 2 && polygonArea(part) < polygonArea(whole)
}

/**
 * How much each of the [argb] pixels looks like paper, from 0 to 255: its [brightness], raised by
 * as much as it is bluer than red, or lowered by as much as it is redder. Cameras show paper white
 * or a little blue, so a warm desk such as wood stays well below it even where it is lit almost as
 * brightly. On a grey desk this is just brightness.
 */
private fun paperLikeness(argb: IntArray, brightness: IntArray) = IntArray(argb.size) { i ->
    val blue = argb[i] and 0xFF
    val red = (argb[i] shr 16) and 0xFF
    (brightness[i] + blue - red).coerceIn(0, 255)
}

/**
 * How blue each of the [argb] pixels is beside its red, from 0 to 255 and about 128 for grey. Shade
 * changes this little, so paper stays well above a warm desk such as wood, however unevenly both
 * are lit.
 */
private fun blueness(argb: IntArray) = IntArray(argb.size) { i ->
    val blue = argb[i] and 0xFF
    val red = (argb[i] shr 16) and 0xFF
    // The darkest pixels have no colour to go by, and count as desk
    (128 * blue / (red + 4)).coerceAtMost(255)
}

/**
 * Looks for the sheet of paper in [image], which is upright as seen on the screen. Corners are
 * in its pixels, with a pixel's top left corner at whole numbers. The sheet is the shape at the
 * middle of the image, or the largest one if nothing is at the middle.
 */
internal fun findSheet(image: GreyImage): SheetSearch {
    val threshold = brightnessThreshold(image) ?: return SheetSearch.NoSheet
    val region = sheetRegion(image, threshold) ?: return SheetSearch.NoSheet
    sheetShape(region, image)?.let { return SheetSearch.Found(it.corners) }

    // Uneven light can make part of the desk nearly as bright as the sheet, so that it joins the
    // sheet, and maybe the frame's edge too. Counting less as light parts them, until the sheet's
    // own shading starts to split it. Of the shapes on the way that look like a sheet, the one
    // whose weakest side is sharpest is taken.
    var best: SheetShape? = null
    for (stricter in threshold + THRESHOLD_STEP..255 step THRESHOLD_STEP) {
        val part = sheetRegion(image, stricter) ?: break
        val shape = sheetShape(part, image)
        when {
            shape != null -> if (best == null || shape.sideStep > best.sideStep) best = shape
            best != null -> break
        }
    }
    return best?.let { SheetSearch.Found(it.corners) }
        ?: if (region.touchesEdge) SheetSearch.CutOff else SheetSearch.NotFourSided
}

/** A sheet's corners, and how much brighter it is than the desk across its weakest side. */
private class SheetShape(val corners: List<Offset>, val sideStep: Int)

/**
 * The sheet that [region] of [image] shows, or null if it reaches the frame's edge, isn't
 * four-sided, or any of its sides is soft, as shading is rather than an edge of paper.
 */
private fun sheetShape(region: Region, image: GreyImage): SheetShape? {
    if (region.touchesEdge) return null
    val outline = region.outline()
    val hull = convexHull(outline)
    if (hull.size < 4) return null
    val scale = maxOf(image.width, image.height).toFloat()
    val corners = sharpCorners(largestQuadrilateral(hull), hull, outline, scale) ?: return null
    if (!hasSquarishCorners(corners)) return null
    val area = polygonArea(corners)
    val hullShare = polygonArea(hull) / area
    if (hullShare !in MIN_HULL_MATCH..1 / MIN_HULL_MATCH || region.size < area * MIN_FILL) return null

    // The hull goes clockwise on the screen, and the corners keep its order
    val first = corners.indices.minBy { corners[it].x + corners[it].y }
    val sheet = List(4) { corners[(first + it) % 4] }
    val sideStep = weakestSideStep(sheet, image)
    return if (sideStep >= MIN_SIDE_STEP) SheetShape(sheet, sideStep) else null
}

/** The [sideStep] of the weakest side of the sheet with these [corners], clockwise on the screen. */
private fun weakestSideStep(corners: List<Offset>, image: GreyImage) =
    corners.indices.minOf { sideStep(corners[it], corners[(it + 1) % 4], image) }

/**
 * How much brighter [image] is on average just inside the side from [start] to [end], going
 * clockwise round a shape on the screen, than just outside it.
 */
private fun sideStep(start: Offset, end: Offset, image: GreyImage): Int {
    val along = end - start
    val outward = Offset(along.y, -along.x) * (SIDE_STEP_REACH / along.getDistance())
    val points = 1..SIDE_STEP_POINTS
    return points.sumOf {
        val point = start + along * (it / (SIDE_STEP_POINTS + 1f))
        image.at(point - outward) - image.at(point + outward)
    } / SIDE_STEP_POINTS
}

/**
 * The brightness that best splits [image] into light and dark (Otsu's method), or null if the two
 * parts differ too little for a sheet to stand out.
 */
private fun brightnessThreshold(image: GreyImage): Int? {
    val histogram = IntArray(256)
    for (value in image.pixels) histogram[value]++
    val total = image.pixels.size.toDouble()
    val sum = histogram.indices.sumOf { it.toDouble() * histogram[it] }

    var darkCount = 0.0
    var darkSum = 0.0
    var best = -1.0
    var threshold = 0
    var contrast = 0.0
    for (t in 0 until 255) {
        darkCount += histogram[t]
        darkSum += t.toDouble() * histogram[t]
        val lightCount = total - darkCount
        if (darkCount == 0.0 || lightCount == 0.0) continue
        val darkMean = darkSum / darkCount
        val lightMean = (sum - darkSum) / lightCount
        val between = darkCount * lightCount * (lightMean - darkMean) * (lightMean - darkMean)
        if (between > best) {
            best = between
            threshold = t
            contrast = lightMean - darkMean
        }
    }
    return threshold.takeIf { contrast >= MIN_CONTRAST }
}

/** The pixels of a [width] x [height] image that carry [label] in [labels]. */
private class Region(
    val width: Int,
    val height: Int,
    val labels: IntArray,
    val label: Int,
    val size: Int,
    val touchesEdge: Boolean
) {
    /**
     * Points on the region's edge: the outer side of the first and last pixel of each row and
     * column. The sides of the sheet are well covered by them, whichever way it lies.
     */
    fun outline(): List<Offset> {
        val points = ArrayList<Offset>()
        val firstInColumn = IntArray(width) { -1 }
        val lastInColumn = IntArray(width) { -1 }
        for (y in 0 until height) {
            var first = -1
            var last = -1
            for (x in 0 until width) {
                if (labels[y * width + x] != label) continue
                if (first < 0) first = x
                last = x
                if (firstInColumn[x] < 0) firstInColumn[x] = y
                lastInColumn[x] = y
            }
            if (first < 0) continue
            points.add(Offset(first.toFloat(), y + 0.5f))
            points.add(Offset(last + 1f, y + 0.5f))
        }
        for (x in 0 until width) {
            if (firstInColumn[x] < 0) continue
            points.add(Offset(x + 0.5f, firstInColumn[x].toFloat()))
            points.add(Offset(x + 0.5f, lastInColumn[x] + 1f))
        }
        return points
    }
}

/**
 * The part of [image] that isn't desk most likely to be the sheet: the one at the middle of the
 * image, or else the largest. Pixels no brighter than [threshold] are dark. Null if there is none
 * big enough.
 */
private fun sheetRegion(image: GreyImage, threshold: Int): Region? {
    val w = image.width
    val h = image.height
    val dark = BooleanArray(w * h) { image.pixels[it] <= threshold }
    val queue = IntArray(w * h)
    fun atEdge(i: Int) = i % w == 0 || i / w == 0 || i % w == w - 1 || i / w == h - 1

    // The desk: dark pixels whose neighbours are all dark too, reached from the frame's edges,
    // so that thin pencil lines don't let it in; then the dark pixels next to those
    fun widelyDark(i: Int): Boolean {
        if (!dark[i]) return false
        var all = true
        forNeighbours(i, w, h) { if (!dark[it]) all = false }
        return all
    }
    val desk = BooleanArray(w * h)
    var tail = 0
    fun seed(i: Int) {
        if (!desk[i] && widelyDark(i)) {
            desk[i] = true
            queue[tail++] = i
        }
    }
    for (x in 0 until w) {
        seed(x)
        seed((h - 1) * w + x)
    }
    for (y in 0 until h) {
        seed(y * w)
        seed(y * w + w - 1)
    }
    var head = 0
    while (head < tail) {
        forNeighbours(queue[head++], w, h) { next ->
            if (!desk[next] && widelyDark(next)) {
                desk[next] = true
                queue[tail++] = next
            }
        }
    }
    val wideDesk = desk.copyOf()
    for (i in 0 until w * h) {
        if (dark[i] && !desk[i]) forNeighbours(i, w, h) { if (wideDesk[it]) desk[i] = true }
    }

    // Everything else, in connected parts
    val labels = IntArray(w * h)
    val sizes = mutableListOf(0)
    val touchesEdge = mutableListOf(false)
    for (start in 0 until w * h) {
        if (desk[start] || labels[start] != 0) continue
        val label = sizes.size
        var touches = false
        head = 0
        tail = 0
        queue[tail++] = start
        labels[start] = label
        while (head < tail) {
            val at = queue[head++]
            if (atEdge(at)) touches = true
            forNeighbours(at, w, h) { next ->
                if (!desk[next] && labels[next] == 0) {
                    labels[next] = label
                    queue[tail++] = next
                }
            }
        }
        sizes.add(tail)
        touchesEdge.add(touches)
    }

    val minSize = w * h * MIN_AREA_SHARE
    val atMiddle = labels[h / 2 * w + w / 2]
    val chosen = atMiddle.takeIf { it > 0 && sizes[it] >= minSize }
        ?: sizes.indices.drop(1).maxByOrNull { sizes[it] }?.takeIf { sizes[it] >= minSize }
        ?: return null
    return Region(w, h, labels, chosen, sizes[chosen], touchesEdge[chosen])
}

// Calls [action] with each of the four pixels next to pixel [i] of a [w] x [h] image
private inline fun forNeighbours(i: Int, w: Int, h: Int, action: (Int) -> Unit) {
    val x = i % w
    val y = i / w
    if (x > 0) action(i - 1)
    if (x < w - 1) action(i + 1)
    if (y > 0) action(i - w)
    if (y < h - 1) action(i + w)
}

/** The convex hull of [points], counter-clockwise as the numbers go (clockwise on a screen). */
private fun convexHull(points: List<Offset>): List<Offset> {
    val sorted = points.distinct().sortedWith(compareBy({ it.x }, { it.y }))
    if (sorted.size < 3) return sorted
    val hull = ArrayList<Offset>()
    for (pass in 0..1) {
        val start = hull.size
        for (p in if (pass == 0) sorted else sorted.asReversed()) {
            while (hull.size >= start + 2 && turn(hull[hull.size - 2], hull.last(), p) <= 0f) {
                hull.removeAt(hull.size - 1)
            }
            hull.add(p)
        }
        hull.removeAt(hull.size - 1)
    }
    return hull
}

/** Which four of the [hull]'s points, in its order, enclose as much of it as they can. */
private fun largestQuadrilateral(hull: List<Offset>): List<Int> {
    // Start from the two points furthest apart
    var a = 0
    var c = 1
    for (i in hull.indices) for (j in i + 1 until hull.size) {
        if ((hull[i] - hull[j]).getDistanceSquared() > (hull[a] - hull[c]).getDistanceSquared()) {
            a = i
            c = j
        }
    }
    // Then put each corner wherever, between its neighbours, it encloses the most: first the two
    // between those points, then again all four
    val picked = intArrayOf(a, a, c, c)
    repeat(3) {
        for (k in intArrayOf(1, 3, 0, 2)) {
            val before = picked[(k + 3) % 4]
            val after = picked[(k + 1) % 4]
            var i = (before + 1) % hull.size
            var best = picked[k]
            var bestArea = -1f
            while (i != after) {
                val enclosed = abs(turn(hull[before], hull[after], hull[i]))
                if (enclosed > bestArea) {
                    bestArea = enclosed
                    best = i
                }
                i = (i + 1) % hull.size
            }
            picked[k] = best
        }
    }
    return picked.toList()
}

/**
 * Where the sides of a sheet meet, given the [picked] points of its [hull] nearest to its corners.
 * Each side is the line that best fits the [outline] points close to a rough one. That is either
 * the line through the hull well away from both corners, as on paper with rounded corners the picked
 * points lie on the curves, or the line between the picked points, as something light that sticks
 * out over a side lifts the hull there: whichever more of the outline follows. Null if two sides
 * next to each other don't meet. Distances are shares of [scale], the image's long side.
 */
private fun sharpCorners(picked: List<Int>, hull: List<Offset>, outline: List<Offset>, scale: Float): List<Offset>? {
    val sides = picked.indices.map { i ->
        val from = hull[picked[i]]
        val along = hull[picked[(i + 1) % 4]] - from
        val length = along.getDistance()
        if (length == 0f) return null
        val direction = along / length
        fun share(point: Offset) = dot(direction, point - from) / length

        val stretch = (0..(picked[(i + 1) % 4] - picked[i]).mod(hull.size)).map { hull[(picked[i] + it) % hull.size] }
        fun hullAt(share: Float): Offset {
            val next = stretch.indexOfFirst { share(it) >= share }
            val before = stretch[next - 1]
            val after = stretch[next]
            return before + (after - before) * ((share - share(before)) / (share(after) - share(before)))
        }
        val start = hullAt(SIDE_MIDDLE)
        val middle = hullAt(1 - SIDE_MIDDLE) - start
        val between = outline.filter { share(it) in SIDE_END..(1 - SIDE_END) }
        fun near(line: Line) =
            between.filter { abs(cross(line.direction, it - line.point)) <= SIDE_DISTANCE * scale }
        val rough = listOf(Line(start, middle / middle.getDistance()), Line(from, direction)).maxBy { near(it).size }
        fitLine(near(rough)) ?: rough
    }
    return sides.indices.map { i -> sides[(i + 3) % 4].meet(sides[i]) ?: return null }
}

/** A straight line through [point] along the unit vector [direction]. */
private class Line(val point: Offset, val direction: Offset) {
    fun meet(other: Line): Offset? {
        val denominator = cross(direction, other.direction)
        if (abs(denominator) < 1e-6f) return null
        return point + direction * (cross(other.point - point, other.direction) / denominator)
    }
}

/** The line closest to all of [points], or null for too few. */
private fun fitLine(points: List<Offset>): Line? {
    if (points.size < 5) return null
    val mean = points.reduce { sum, p -> sum + p } / points.size.toFloat()
    var xx = 0.0
    var xy = 0.0
    var yy = 0.0
    for (p in points) {
        val d = p - mean
        xx += d.x * d.x
        xy += d.x * d.y
        yy += d.y * d.y
    }
    // The direction in which the points spread most
    val angle = 0.5 * atan2(2 * xy, xx - yy)
    return Line(mean, Offset(cos(angle).toFloat(), sin(angle).toFloat()))
}

private fun hasSquarishCorners(corners: List<Offset>): Boolean = corners.indices.all { i ->
    val a = corners[(i + 3) % 4] - corners[i]
    val b = corners[(i + 1) % 4] - corners[i]
    abs(dot(a, b)) <= MAX_CORNER_COSINE * a.getDistance() * b.getDistance()
}

private fun dot(a: Offset, b: Offset) = a.x * b.x + a.y * b.y

// Which side of the line from [a] to [b] the point [c] is on, times twice the triangle's area
private fun turn(a: Offset, b: Offset, c: Offset) = cross(b - a, c - a)

/** The area of the polygon with these [corners], in either order. */
internal fun polygonArea(corners: List<Offset>): Float =
    abs(corners.indices.sumOf { cross(corners[it], corners[(it + 1) % corners.size]).toDouble() }).toFloat() / 2
