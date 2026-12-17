package syu.justtrace.ui

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import syu.justtrace.R

/** Behind white text, so it can be read over any camera view. */
internal val TextBackdrop = Color.Black.copy(alpha = 0.6f)

/** Shown instead of the camera view when there is no camera or it can't be opened. */
@Composable
fun CameraProblem(modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .widthIn(max = 340.dp)
            .background(TextBackdrop, RoundedCornerShape(20.dp))
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Text(
            text = stringResource(R.string.camera_failed_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = stringResource(R.string.camera_failed_text),
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.75f),
            textAlign = TextAlign.Center
        )
    }
}

private val hintSteps = listOf(R.string.hint_step_stand, R.string.hint_step_open, R.string.hint_step_draw)

/** The words on the picture that [drawStartHint] draws, for screen readers. */
@Composable
fun startHintText(): String =
    (listOf(R.string.hint_title, R.string.hint_text) + hintSteps + R.string.hint_try)
        .map { stringResource(it) }
        .joinToString("\n")

/**
 * Draws the instructions for the first start as a picture: what the app does, three short steps
 * and a drawing. It is opened like any other picture, so every control can be tried on it.
 */
suspend fun drawStartHint(context: Context, accent: Color): Bitmap = withContext(Dispatchers.Default) {
    // The page is laid out in dp and drawn at three pixels per dp on every phone
    val density = Density(3f, fontScale = context.resources.configuration.fontScale)
    val width = with(density) { 330.dp.toPx() }
    val margin = with(density) { 22.dp.toPx() }
    val measurer = TextMeasurer(createFontFamilyResolver(context), density, LayoutDirection.Ltr)

    fun text(id: Int, style: TextStyle): TextLayoutResult = measurer.measure(
        text = context.getString(id),
        style = style,
        constraints = Constraints.fixedWidth((width - 2 * margin).toInt())
    )

    val centred = TextStyle(color = Color.White, fontSize = 17.sp, textAlign = TextAlign.Center)
    val title = text(R.string.hint_title, centred.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold))
    val intro = text(R.string.hint_text, centred.copy(color = Color(0xFFC9D3D9)))
    val steps = hintSteps.map { text(it, TextStyle(color = Color.White, fontSize = 17.sp)) }
    val tryIt = text(R.string.hint_try, centred.copy(color = Color(0xFF8CCBEA)))

    val gap = margin * 0.6f
    // Every text with the space below it, from top to bottom. The drawing is last: when the phone
    // lies on its side, the buttons cover the lower end.
    val texts = listOf(title to gap, intro to gap) +
        steps.map { it to if (it === steps.last()) gap else 0f } +
        (tryIt to gap)
    val step = width * 0.72f / 200f
    val height = 2 * margin + texts.sumOf { (text, below) -> text.size.height + below.toDouble() }.toFloat() +
        170f * step

    val image = ImageBitmap(width.toInt(), height.toInt())
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), Size(width, height)) {
        drawRoundRect(Color(0xFF18222A), cornerRadius = CornerRadius(margin))
        var y = margin
        texts.forEach { (text, below) ->
            drawText(text, topLeft = Offset(margin, y))
            y += text.size.height + below
        }
        translate(left = (width - 200f * step) / 2, top = y) { drawPhoneOnStand(accent, step) }
    }
    image.asAndroidBitmap()
}

// A phone on a stand, its camera looking down at a sheet of paper. Line drawing on a 200 x 170
// grid, where one step is [k] pixels.
private fun DrawScope.drawPhoneOnStand(accent: Color, k: Float) {
    fun p(x: Float, y: Float) = Offset(x * k, y * k)
    fun polygon(points: List<Offset>) = Path().apply {
        moveTo(points[0].x, points[0].y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
        close()
    }
    val line = Stroke(width = 2.2f * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val white = Color.White

    // Table
    drawLine(white.copy(alpha = 0.5f), p(8f, 160f), p(192f, 160f), 1.6f * k, StrokeCap.Round)

    // What the camera sees: a cone from the phone down to the paper
    val camera = p(115f, 44f)
    drawPath(polygon(listOf(camera, p(60f, 150f), p(162f, 150f))), accent.copy(alpha = 0.18f))
    val dash = PathEffect.dashPathEffect(floatArrayOf(5f * k, 4f * k))
    drawLine(accent, camera, p(60f, 150f), 1.6f * k, StrokeCap.Round, dash)
    drawLine(accent, camera, p(162f, 150f), 1.6f * k, StrokeCap.Round, dash)

    // Paper, in perspective, with the picture being traced on it
    val paper = polygon(listOf(p(50f, 160f), p(170f, 160f), p(155f, 138f), p(65f, 138f)))
    drawPath(paper, white.copy(alpha = 0.92f))
    drawPath(paper, white, style = line)
    val sketch = Path().apply {
        moveTo(78f * k, 155f * k)
        lineTo(92f * k, 146f * k)
        lineTo(102f * k, 152f * k)
        lineTo(116f * k, 143f * k)
        lineTo(132f * k, 154f * k)
    }
    drawPath(sketch, accent, style = Stroke(1.8f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))

    // Pencil drawing on the paper
    drawLine(white, p(152f, 116f), p(136f, 146f), 4.5f * k, StrokeCap.Round)
    drawLine(accent, p(137.5f, 143f), p(136f, 146f), 2f * k, StrokeCap.Round)

    // Stand: foot, pole, joint and arm holding the phone
    drawRoundRect(
        white, topLeft = p(14f, 156f), size = Size(32f * k, 6f * k),
        cornerRadius = CornerRadius(3f * k), style = line
    )
    drawLine(white, p(30f, 156f), p(30f, 36f), 2.6f * k, StrokeCap.Round)
    drawCircle(white, radius = 3f * k, center = p(30f, 36f))
    drawLine(white, p(30f, 36f), p(87f, 42f), 2.6f * k, StrokeCap.Round)

    // Phone lying flat, screen up, showing the same picture
    val body = polygon(listOf(p(85f, 40f), p(145f, 40f), p(145f, 44f), p(85f, 44f)))
    drawPath(body, white.copy(alpha = 0.35f))
    drawPath(body, white, style = line)
    val face = polygon(listOf(p(85f, 40f), p(145f, 40f), p(138f, 28f), p(92f, 28f)))
    drawPath(face, Color(0xFF1B1F24))
    drawPath(face, white, style = line)
    val screenPicture = Path().apply {
        moveTo(100f * k, 37f * k)
        lineTo(108f * k, 32f * k)
        lineTo(114f * k, 35.5f * k)
        lineTo(122f * k, 31f * k)
        lineTo(131f * k, 37f * k)
    }
    drawPath(screenPicture, accent, style = Stroke(1.6f * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
