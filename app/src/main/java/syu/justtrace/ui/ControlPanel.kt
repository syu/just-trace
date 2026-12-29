package syu.justtrace.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import syu.justtrace.R
import kotlin.math.abs
import kotlin.math.log
import kotlin.math.pow
import kotlin.math.roundToInt

private val PanelColor = Color(0xFF08364c).copy(alpha = 0.5f)

/**
 * How far the icons are turned, in degrees clockwise, to look upright on a phone that lies on its
 * side. The bars themselves and the small text in the sliders stay as they are.
 */
internal val LocalIconTurn = staticCompositionLocalOf<State<Float>> { mutableFloatStateOf(0f) }

/** Turned by [degrees], and further with the phone as [LocalIconTurn] tells. */
@Composable
private fun Modifier.turnedWithPhone(degrees: Float = 0f): Modifier {
    val turn = LocalIconTurn.current
    return graphicsLayer { rotationZ = turn.value + degrees }
}

/** Space taken by the system's navigation bar and, in landscape, by a camera cutout. */
private val panelInsets
    @Composable get() = WindowInsets.navigationBars.union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)

/**
 * The buttons at the bottom of the screen, with the sliders they open above them. While hidden,
 * only a thin line is left; swiping up from it brings the panel back. While the picture is locked,
 * only the button that unlocks it is left.
 */
@Composable
fun ControlPanel(
    model: TraceViewModel,
    onOpenImage: () -> Unit,
    onFitToPaper: (() -> Unit)?,
    onReset: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        if (model.locked) {
            UnlockButton(model, Modifier.align(Alignment.BottomEnd))
        } else if (!model.controlsShown) {
            // Much taller than the line it shows, so it is easy to hit
            Box(
                contentAlignment = Alignment.BottomCenter,
                modifier = Modifier
                    .fillMaxWidth()
                    .onVerticalSwipe { up -> if (up) model.showControls(true) }
                    .windowInsetsPadding(panelInsets)
                    .height(56.dp)
            ) {
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(PanelColor)
                )
            }
        }

        AnimatedVisibility(
            visible = model.controlsVisible,
            enter = slideInVertically(initialOffsetY = { it }),
            exit = slideOutVertically(targetOffsetY = { it })
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PanelColor)
                    .onVerticalSwipe { up -> if (!up) model.showControls(false) }
                    .windowInsetsPadding(panelInsets)
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)
            ) {
                OutlineSection(model, visible = model.openPanel == Panel.OUTLINE)
                TurnSection(model, visible = model.openPanel == Panel.TURN, onFitToPaper, onReset)
                ButtonRow(model, onOpenImage)
            }
        }
    }
}

@Composable
private fun ButtonRow(model: TraceViewModel, onOpenImage: () -> Unit) {
    @Composable
    fun PanelButton(panel: Panel, icon: ImageVector, description: Int) = ToggleControl(
        icon = icon,
        description = stringResource(description),
        on = model.openPanel == panel,
        onToggle = { model.toggle(panel) }
    )

    ControlRow {
        IconControl(
            icon = FolderIcon,
            description = stringResource(R.string.select_image),
            onClick = onOpenImage
        )
        PanelButton(Panel.TURN, TransformIcon, R.string.flip_and_rotate)
        PanelButton(Panel.OUTLINE, OutlineIcon, R.string.outline)
        IconControl(
            icon = UndoIcon,
            description = stringResource(R.string.undo),
            enabled = model.canUndo,
            onClick = model::undo
        )
        ToggleControl(
            icon = if (model.locked) LockedIcon else UnlockedIcon,
            description = stringResource(R.string.lock_picture),
            on = model.locked,
            onToggle = { model.locked = it }
        )
    }
}

/** The lock button on its own, in a dark circle so it shows over white paper. */
@Composable
private fun UnlockButton(model: TraceViewModel, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .windowInsetsPadding(panelInsets)
            .padding(16.dp)
            .background(PanelColor, CircleShape)
    ) {
        ToggleControl(
            icon = LockedIcon,
            description = stringResource(R.string.lock_picture),
            on = true,
            onToggle = { model.locked = it }
        )
    }
}

/**
 * The bar along the top of the screen, so a slider can be used while the panel below is open: the
 * camera's zoom, flashlight and focus lock with the Turn panel, and the picture's opacity with the
 * Outline panel. With no panel open it only holds the privacy policy link, while the instructions
 * are shown, and otherwise there is no bar. Swiping it up hides both bars.
 */
@Composable
fun TopBar(model: TraceViewModel, onZoomToPaper: (() -> Unit)?, modifier: Modifier = Modifier) {
    // One bar for each use, so a bar keeps what it shows while it slides away
    val shown = model.controlsVisible
    Box(modifier = modifier) {
        TopBarPart(model, shown && model.openPanel == Panel.TURN) { ZoomControl(model, onZoomToPaper) }
        TopBarPart(model, shown && model.openPanel == Panel.OUTLINE) { OpacityControl(model) }
        TopBarPart(model, shown && model.openPanel == null && model.showsHint) {
            PrivacyPolicyLink(Modifier.align(Alignment.End))
        }
    }
}

@Composable
private fun TopBarPart(
    model: TraceViewModel,
    visible: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { -it }),
        exit = slideOutVertically(targetOffsetY = { -it })
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(PanelColor)
                .onVerticalSwipe { up -> if (up) model.showControls(false) }
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                )
                .padding(start = 16.dp, end = 16.dp, top = 8.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun OpacityControl(model: TraceViewModel) {
    NamedSlider(
        name = stringResource(R.string.opacity),
        shownValue = stringResource(R.string.opacity_value, (model.opacity * 100).toInt()),
        value = model.opacity,
        onValueChange = { model.opacity = it }
    )
}

/**
 * The zoom slider, with the button that zooms to the paper, and the flashlight and focus lock if the
 * camera has them.
 */
@Composable
private fun ZoomControl(model: TraceViewModel, onZoomToPaper: (() -> Unit)?) {
    val range = model.zoomRange
    Row(verticalAlignment = Alignment.CenterVertically) {
        NamedSlider(
            name = stringResource(R.string.zoom),
            shownValue = stringResource(R.string.zoom_value, model.zoomRatio),
            value = sliderForZoom(model.zoomRatio, range),
            onValueChange = { model.zoomByHand(zoomForSlider(it, range)) },
            valueRange = zoomSliderPositions(range),
            modifier = Modifier.weight(1f)
        )
        IconControl(
            icon = ZoomToPaperIcon,
            description = stringResource(R.string.zoom_to_paper),
            enabled = onZoomToPaper != null,
            onClick = { onZoomToPaper?.invoke() }
        )
        if (model.camera.hasFlashlight) {
            ToggleControl(
                icon = FlashlightIcon,
                description = stringResource(R.string.flashlight),
                on = model.flashlight,
                onToggle = { model.flashlight = it }
            )
        }
        if (model.camera.canLockFocus) {
            ToggleControl(
                icon = FocusLockIcon,
                description = stringResource(R.string.lock_focus),
                on = model.focusLocked,
                onToggle = { model.focusLocked = it }
            )
        }
    }
}

/** The slider's leftmost position shows the original picture; anything further right the outline. */
@Composable
private fun ColumnScope.OutlineSection(model: TraceViewModel, visible: Boolean) {
    val level = model.outlineLevel
    Section(visible) {
        NamedSlider(
            name = stringResource(R.string.outline),
            shownValue = if (level != null) {
                stringResource(R.string.outline_value, level.toInt())
            } else {
                stringResource(R.string.outline_value_off)
            },
            value = level ?: OUTLINE_SLIDER_OFF,
            onValueChange = { model.outlineLevel = outlineLevelForSlider(it) },
            valueRange = OUTLINE_SLIDER_OFF..OUTLINE_LEVEL_MAX
        )
    }
}

@Composable
private fun ColumnScope.TurnSection(
    model: TraceViewModel,
    visible: Boolean,
    onFitToPaper: (() -> Unit)?,
    onReset: (() -> Unit)?
) {
    // Only what is shown here, so moving the picture doesn't update this section all the time. It is
    // what the person sees, who may have the phone on its side.
    val seen = { model.placement.seenFrom(model.hold) }
    val degrees by remember(model) { derivedStateOf { seen().shownRotation } }
    val flipHorizontal by remember(model) { derivedStateOf { seen().flipHorizontal } }
    val flipVertical by remember(model) { derivedStateOf { seen().flipVertical } }
    Section(visible) {
        ControlRow {
            ToggleControl(
                icon = FlipIcon,
                description = stringResource(R.string.flip_horizontally),
                on = flipHorizontal,
                onToggle = { model.changePlacement { p -> p.flippedHorizontally(it, model.hold) } }
            )
            ToggleControl(
                icon = FlipIcon,
                description = stringResource(R.string.flip_vertically),
                on = flipVertical,
                onToggle = { model.changePlacement { p -> p.flippedVertically(it, model.hold) } },
                iconRotation = 90f
            )
            IconControl(
                icon = RotateLeftIcon,
                description = stringResource(R.string.rotate_left),
                onClick = { model.changePlacement { it.turnedBy(-1) } }
            )
            RotationValue(degrees)
            IconControl(
                icon = RotateRightIcon,
                description = stringResource(R.string.rotate_right),
                onClick = { model.changePlacement { it.turnedBy(1) } }
            )
            IconControl(
                icon = CenterIcon,
                description = stringResource(R.string.reset_picture),
                enabled = onReset != null,
                onClick = { onReset?.invoke() }
            )
        }
        TiltSlider(model, onFitToPaper)
    }
}

/** The picture's rotation, between the two buttons that change it. */
@Composable
private fun RotationValue(degrees: Int) {
    val description = stringResource(R.string.rotation_value, degrees)
    Text(
        text = stringResource(R.string.degrees, degrees),
        style = MaterialTheme.typography.labelLarge,
        color = Color.White,
        textAlign = TextAlign.Center,
        maxLines = 1,
        // As wide with one digit as with three, so the buttons keep still
        modifier = Modifier
            .widthIn(min = 40.dp)
            .turnedWithPhone()
            .semantics { contentDescription = description }
    )
}

/**
 * The camera's tilt. The first button has the phone measure it, and the second takes it from the
 * paper. The slider sets it by hand: right of the middle the paper's far side is further away, left
 * of it the near side, and the middle itself turns the slant off. While the tilt is measured or taken
 * from the paper, which may lean it to a side, the slider shows its forward part.
 */
@Composable
private fun TiltSlider(model: TraceViewModel, onFitToPaper: (() -> Unit)?) {
    val slant = model.slant
    val forward = slant.forwardTilt(model.hold)
    val degrees = slant.degrees.roundToInt()
    // Set by hand, the tilt goes one way or the other, so the other one gets a minus
    val byHand = !model.autoTilt && !model.fittedToPaper
    Row(verticalAlignment = Alignment.CenterVertically) {
        RoundButton(
            icon = AutoTiltIcon,
            description = stringResource(R.string.measure_tilt),
            selected = model.autoTilt,
            onClick = model::measureTilt
        )
        RoundButton(
            icon = PaperIcon,
            description = stringResource(R.string.fit_to_paper),
            selected = model.fittedToPaper,
            enabled = onFitToPaper != null && !model.locked,
            onClick = { onFitToPaper?.invoke() }
        )
        Spacer(modifier = Modifier.width(4.dp))
        NamedSlider(
            name = stringResource(R.string.tilt),
            shownValue = stringResource(R.string.degrees, if (byHand && forward < 0) -degrees else degrees),
            value = forward.coerceIn(-MAX_TILT, MAX_TILT),
            onValueChange = { model.tiltByHand(tiltForSlider(it)) },
            valueRange = -MAX_TILT..MAX_TILT,
            modifier = Modifier.weight(1f)
        )
    }
}

/** A part of the panel that opens above the buttons. */
@Composable
private fun ColumnScope.Section(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(visible = visible) {
        Column {
            content()
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

private val SliderEmptyColor = Color(0xFF4A4458)

/**
 * A slider with its [name] inside it at the start and its [shownValue] at the end, so that neither
 * needs a line of its own.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NamedSlider(
    name: String,
    shownValue: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f
) {
    val filledColor = MaterialTheme.colorScheme.primary
    val filled = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        modifier = modifier
            // Dragging from the left end must not count as the "back" gesture
            .systemGestureExclusion()
            .semantics {
                contentDescription = name
                stateDescription = shownValue
            },
        thumb = {
            // The dark edge parts the thumb from the text it may lie over, and from white paper
            Box(
                modifier = Modifier
                    .size(width = 8.dp, height = 44.dp)
                    .background(PanelColor.copy(alpha = 1f), CircleShape)
                    .padding(2.dp)
                    .background(Color.White, CircleShape)
            )
        },
        track = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 30.dp)
                    .clip(CircleShape)
                    .drawBehind {
                        drawRect(SliderEmptyColor)
                        val width = size.width * filled
                        val left = if (layoutDirection == LayoutDirection.Rtl) size.width - width else 0f
                        drawRect(filledColor, Offset(left, 0f), size.copy(width = width))
                    }
                    .padding(horizontal = 12.dp)
                    // The slider itself says both
                    .clearAndSetSemantics {}
            ) {
                val style = MaterialTheme.typography.labelMedium.copy(color = Color.White)
                // The value always keeps its room
                Text(
                    text = name,
                    style = style,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Text(shownValue, style = style, maxLines = 1)
            }
        }
    )
}

@Composable
private fun ControlRow(content: @Composable () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) { content() }
}

/** A button that does something at once. */
@Composable
private fun IconControl(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = Color.White,
            disabledContentColor = Color.White.copy(alpha = 0.4f)
        )
    ) {
        Icon(icon, description, Modifier.size(32.dp).turnedWithPhone())
    }
}

/** A button that is on or off; blue while it is on. */
@Composable
private fun ToggleControl(
    icon: ImageVector,
    description: String,
    on: Boolean,
    onToggle: (Boolean) -> Unit,
    iconRotation: Float = 0f
) {
    IconToggleButton(
        checked = on,
        onCheckedChange = onToggle,
        colors = IconButtonDefaults.iconToggleButtonColors(
            contentColor = Color.White,
            checkedContentColor = MaterialTheme.colorScheme.primary
        )
    ) {
        Icon(icon, description, Modifier.size(32.dp).turnedWithPhone(iconRotation))
    }
}

/** A round button at the left of a slider, filled while it is [selected]. */
@Composable
private fun RoundButton(
    icon: ImageVector,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = Color.White,
            disabledContentColor = Color.White.copy(alpha = 0.4f)
        ),
        modifier = Modifier.semantics { this.selected = selected }
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            modifier = Modifier
                .size(40.dp)
                .turnedWithPhone()
                .clip(CircleShape)
                .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                .padding(7.dp)
        )
    }
}

/** Calls [onSwipe] when a vertical drag has gone far enough, however slowly. */
private fun Modifier.onVerticalSwipe(onSwipe: (up: Boolean) -> Unit) = pointerInput(Unit) {
    val distance = 40.dp.toPx()
    var dragged = 0f
    detectVerticalDragGestures(onDragStart = { dragged = 0f }) { _, amount ->
        val before = dragged
        dragged += amount
        if (abs(before) < distance && abs(dragged) >= distance) onSwipe(dragged < 0)
    }
}

// The zoom slider has 1x in the middle, at position 0. A phone on a stand is close to the paper, so
// the whole left half is for zooming out with the wide lens, down to the camera's least zoom at -1.
// The right half goes up to the most zoom at 1, with more room for the low values. Cameras that
// can't zoom out only have the right half.
private const val ZOOM_IN_CURVE = 1.5f

// This close to the middle the slider stops at exactly 1x
private const val ONE_X_SNAP = 0.03f

internal fun zoomSliderPositions(range: ClosedFloatingPointRange<Float>): ClosedFloatingPointRange<Float> =
    (if (range.start < 1f) -1f else 0f)..1f

internal fun sliderForZoom(zoom: Float, range: ClosedFloatingPointRange<Float>): Float =
    if (zoom < 1f) {
        -log(zoom, range.start)
    } else {
        log(zoom, range.endInclusive).pow(1 / ZOOM_IN_CURVE)
    }

/** The zoom at a slider position, in steps of 0.01, as its label shows it. */
internal fun zoomForSlider(position: Float, range: ClosedFloatingPointRange<Float>): Float {
    val zoom = when {
        abs(position) < ONE_X_SNAP -> 1f
        position < 0 -> range.start.pow(-position)
        else -> range.endInclusive.pow(position.pow(ZOOM_IN_CURVE))
    }
    return ((zoom * 100).roundToInt() / 100f).coerceIn(range)
}

// Outline slider: its leftmost stretch (below the lowest level) means outline off. It is shorter
// than the twentieth of the slider that a screen reader moves at once, or it would never get past it.
internal const val OUTLINE_SLIDER_OFF = 3f
internal const val OUTLINE_LEVEL_MIN = 10f
internal const val OUTLINE_LEVEL_MAX = 150f

/** The outline level for a slider position, or null when the position means "off". */
internal fun outlineLevelForSlider(value: Float): Float? =
    if (value < OUTLINE_LEVEL_MIN) null else value.coerceAtMost(OUTLINE_LEVEL_MAX)

/** A tilt slider position within a degree of the middle counts as no tilt, so it is easy to undo. */
internal fun tiltForSlider(degrees: Float): Float = if (abs(degrees) < 1f) 0f else degrees
