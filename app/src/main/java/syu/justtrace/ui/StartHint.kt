package syu.justtrace.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import syu.justtrace.R

/** Shown instead of the camera view when there is no camera or it can't be opened. */
@Composable
fun CameraProblem(modifier: Modifier = Modifier) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .widthIn(max = 340.dp)
            .hintCard()
    ) {
        HintTitle(stringResource(R.string.camera_failed_title))
        Spacer(modifier = Modifier.height(6.dp))
        HintSubtitle(stringResource(R.string.camera_failed_text))
    }
}

/**
 * Shown over the camera before an image is opened: three short steps and a drawing of a
 * phone on a stand, its camera looking down at a sheet of paper. The drawing goes next to the
 * text where there is more width than height. Scrolls if it still doesn't fit.
 */
@Composable
fun StartHint(modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val wide = maxWidth > maxHeight
        val card = Modifier
            .widthIn(max = if (wide) 620.dp else 340.dp)
            .hintCard()
        if (wide) {
            Row(modifier = card, verticalAlignment = Alignment.CenterVertically) {
                HintText(Modifier.weight(1.6f))
                Spacer(modifier = Modifier.width(20.dp))
                HintDrawing(Modifier.weight(1f))
            }
        } else {
            Column(modifier = card) {
                HintText()
                Spacer(modifier = Modifier.height(14.dp))
                HintDrawing(Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun HintText(modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        HintTitle(stringResource(R.string.hint_title))
        Spacer(modifier = Modifier.height(6.dp))
        HintSubtitle(stringResource(R.string.hint_text))
        Spacer(modifier = Modifier.height(12.dp))
        listOf(
            R.string.hint_step_stand,
            R.string.hint_step_open,
            R.string.hint_step_draw
        ).forEach { step ->
            Text(
                text = stringResource(step),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.9f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
            )
        }
        PrivacyPolicyLink()
    }
}

@Composable
private fun HintTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun HintSubtitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = Color.White.copy(alpha = 0.75f),
        textAlign = TextAlign.Center
    )
}

/** Dark, rounded and see-through; scrolls when the text doesn't fit. */
@Composable
private fun Modifier.hintCard() = this
    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
    .verticalScroll(rememberScrollState())
    .padding(horizontal = 20.dp, vertical = 18.dp)

@Composable
private fun HintDrawing(modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val description = stringResource(R.string.hint_drawing)
    Canvas(
        modifier = modifier
            .aspectRatio(200f / 170f)
            .semantics { contentDescription = description }
    ) {
        drawPhoneOnStand(accent)
    }
}

// Line drawing on a 200 x 170 grid, scaled to the canvas
private fun DrawScope.drawPhoneOnStand(accent: Color) {
    val k = size.width / 200f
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
