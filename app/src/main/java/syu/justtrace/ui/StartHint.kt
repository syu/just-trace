package syu.justtrace.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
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

/** The start page's background. The table in `start_picture.webp` has the same colour. */
private val PageColour = Color(0xFF18222A)

private val hintSteps = listOf(R.string.hint_step_stand, R.string.hint_step_open, R.string.hint_step_draw)

/** The words on the picture that [drawStartHint] draws, for screen readers. */
@Composable
fun startHintText(): String =
    (listOf(R.string.hint_title, R.string.hint_text) + hintSteps + R.string.hint_try)
        .map { stringResource(it) }
        .joinToString("\n")

/**
 * Draws the instructions for the first start as a picture: what the app does, three short steps
 * and a picture of a phone on a stand above the paper. It is opened like any other picture, so
 * every control can be tried on it.
 */
suspend fun drawStartHint(context: Context): Bitmap = withContext(Dispatchers.Default) {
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
    // Every text with the space below it, from top to bottom. The picture is last: when the phone
    // lies on its side, the buttons cover the lower end.
    val texts = listOf(title to gap, intro to gap) +
        steps.map { it to if (it === steps.last()) gap else 0f } +
        (tryIt to gap)
    // The picture's table has [PageColour], so it needs no frame. It is stored at the size it is
    // drawn at, which fits between the margins.
    val picture = BitmapFactory.decodeResource(context.resources, R.drawable.start_picture).asImageBitmap()
    val height = 2 * margin + texts.sumOf { (text, below) -> text.size.height + below.toDouble() }.toFloat() +
        picture.height

    val image = ImageBitmap(width.toInt(), height.toInt())
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image), Size(width, height)) {
        drawRoundRect(PageColour, cornerRadius = CornerRadius(margin))
        var y = margin
        texts.forEach { (text, below) ->
            drawText(text, topLeft = Offset(margin, y))
            y += text.size.height + below
        }
        // At whole pixels, so that it stays as sharp as it is stored
        drawImage(picture, dstOffset = IntOffset(((width - picture.width) / 2).roundToInt(), y.roundToInt()))
    }
    image.asAndroidBitmap()
}
