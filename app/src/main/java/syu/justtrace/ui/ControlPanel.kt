package syu.justtrace.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import syu.justtrace.R
import kotlin.math.abs
import kotlin.math.log
import kotlin.math.pow
import kotlin.math.roundToInt

private val PanelColor = Color(0xFF08364c).copy(alpha = 0.5f)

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
fun TopBar(model: TraceViewModel, modifier: Modifier = Modifier) {
    // One bar for each use, so a bar keeps what it shows while it slides away
    val shown = model.controlsVisible
    Box(modifier = modifier) {
        TopBarPart(model, shown && model.openPanel == Panel.TURN) { ZoomControl(model) }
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
    SectionLabel(stringResource(R.string.opacity_value, (model.opacity * 100).toInt()))
    Slider(
        value = model.opacity,
        onValueChange = { model.opacity = it },
        modifier = Modifier.systemGestureExclusion()
    )
}

/** The zoom slider, with the flashlight and focus lock if the camera has them. */
@Composable
private fun ZoomControl(model: TraceViewModel) {
    val range = model.zoomRange
    val label = if (model.focusLocked) R.string.zoom_value_focus_locked else R.string.zoom_value
    SectionLabel(stringResource(label, model.zoomRatio))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Slider(
            value = sliderForZoom(model.zoomRatio, range),
            onValueChange = { model.zoomRatio = zoomForSlider(it, range) },
            valueRange = zoomSliderPositions(range),
            // Dragging from the left end must not count as the "back" gesture
            modifier = Modifier
                .weight(1f)
                .systemGestureExclusion()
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

/**
 * The slider's leftmost position, or the Off button, shows the original picture; anything
 * further right shows the outline.
 */
@Composable
private fun ColumnScope.OutlineSection(model: TraceViewModel, visible: Boolean) {
    val level = model.outlineLevel
    val label = if (level != null) {
        stringResource(R.string.outline_value, level.toInt())
    } else {
        stringResource(R.string.outline_value_off)
    }
    Section(visible, label) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PillButton(
                text = stringResource(R.string.outline_off),
                selected = level == null,
                clickLabel = stringResource(R.string.turn_outline_off),
                onClick = { model.outlineLevel = null }
            )
            Spacer(modifier = Modifier.width(12.dp))
            Slider(
                value = level ?: OUTLINE_SLIDER_OFF,
                onValueChange = { model.outlineLevel = outlineLevelForSlider(it) },
                valueRange = OUTLINE_SLIDER_OFF..OUTLINE_LEVEL_MAX,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun ColumnScope.TurnSection(
    model: TraceViewModel,
    visible: Boolean,
    onFitToPaper: (() -> Unit)?,
    onReset: (() -> Unit)?
) {
    // Only what is shown here, so moving the picture doesn't update this section all the time
    val degrees by remember(model) {
        derivedStateOf { model.placement.rotationDegrees.roundToInt().mod(360) }
    }
    val flipHorizontal by remember(model) { derivedStateOf { model.placement.flipHorizontal } }
    val flipVertical by remember(model) { derivedStateOf { model.placement.flipVertical } }
    // Mirrored both ways is the same as turned half way round, so it is shown that way
    val mirrored = flipHorizontal != flipVertical
    val shownDegrees = if (flipHorizontal && flipVertical) (degrees + 180).mod(360) else degrees
    val rotation = if (mirrored) R.string.rotation_value_mirrored else R.string.rotation_value
    // The rotation shares the tilt's line, under the buttons, to leave more of the screen free
    Section(visible) {
        ControlRow {
            ToggleControl(
                icon = FlipIcon,
                description = stringResource(R.string.flip_horizontally),
                on = flipHorizontal,
                onToggle = { model.changePlacement { p -> p.copy(flipHorizontal = it) } }
            )
            ToggleControl(
                icon = FlipIcon,
                description = stringResource(R.string.flip_vertically),
                on = flipVertical,
                onToggle = { model.changePlacement { p -> p.copy(flipVertical = it) } },
                iconRotation = 90f
            )
            IconControl(
                icon = RotateLeftIcon,
                description = stringResource(R.string.rotate_left),
                onClick = { model.changePlacement { it.turnedBy(-1) } }
            )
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
        TiltSlider(model, onFitToPaper, rotation = stringResource(rotation, shownDegrees))
    }
}

/**
 * The camera's tilt. The Auto button has the phone measure it; the slider sets it by hand: right
 * of the middle the top of the paper is further away, left of it the bottom, and the middle itself
 * turns the slant off. While the tilt is measured or taken from the paper, which may lean it to a
 * side, the slider shows its forward part. The line above it starts with the picture's [rotation].
 */
@Composable
private fun TiltSlider(model: TraceViewModel, onFitToPaper: (() -> Unit)?, rotation: String) {
    val auto = model.autoTilt
    val slant = model.slant
    val tilt = slant.forwardTilt
    val degrees = slant.degrees.roundToInt()
    val label = when {
        model.fittedToPaper -> stringResource(R.string.tilt_value_paper, degrees)
        degrees == 0 -> stringResource(if (auto) R.string.tilt_value_auto_none else R.string.tilt_value_none)
        auto -> stringResource(R.string.tilt_value_auto, degrees)
        else -> stringResource(R.string.tilt_value_hand, degrees)
    }
    SectionLabel(
        stringResource(R.string.rotation_and_tilt, rotation, label),
        Modifier.padding(top = 8.dp, bottom = 8.dp)
    )
    Row(verticalAlignment = Alignment.CenterVertically) {
        PillButton(
            text = stringResource(R.string.tilt_auto),
            selected = auto,
            clickLabel = stringResource(R.string.measure_tilt),
            onClick = model::measureTilt
        )
        Spacer(modifier = Modifier.width(8.dp))
        PillButton(
            text = stringResource(R.string.tilt_paper),
            selected = model.fittedToPaper,
            clickLabel = stringResource(R.string.fit_to_paper),
            enabled = onFitToPaper != null && !model.locked,
            onClick = { onFitToPaper?.invoke() }
        )
        Spacer(modifier = Modifier.width(12.dp))
        Slider(
            value = tilt.coerceIn(-MAX_TILT, MAX_TILT),
            onValueChange = { model.tiltByHand(tiltForSlider(it)) },
            valueRange = -MAX_TILT..MAX_TILT,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * A part of the panel that opens above the buttons, under a line showing its current value if it
 * has a [label].
 */
@Composable
private fun ColumnScope.Section(visible: Boolean, label: String? = null, content: @Composable () -> Unit) {
    AnimatedVisibility(visible = visible) {
        Column {
            if (label != null) SectionLabel(label, Modifier.padding(bottom = 8.dp))
            content()
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

/** The line above a slider or a row of buttons that shows its current value. */
@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text = text, style = MaterialTheme.typography.labelMedium, modifier = modifier)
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
        Icon(icon, description, Modifier.size(32.dp))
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
        Icon(icon, description, Modifier.size(32.dp).rotate(iconRotation))
    }
}

/**
 * Small button at the left of a slider, such as the outline's "Off"; highlighted while it is
 * [selected], which moving the slider undoes.
 */
@Composable
private fun PillButton(
    text: String,
    selected: Boolean,
    clickLabel: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50)
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = Color.White.copy(alpha = if (enabled) 1f else 0.4f),
        modifier = Modifier
            .clip(shape)
            .border(1.dp, Color.White.copy(alpha = 0.6f), shape)
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(enabled = enabled, onClickLabel = clickLabel, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp)
    )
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

// Outline slider: its leftmost stretch (below the lowest level) means outline off
internal const val OUTLINE_SLIDER_OFF = 0f
internal const val OUTLINE_LEVEL_MIN = 10f
internal const val OUTLINE_LEVEL_MAX = 150f

/** The outline level for a slider position, or null when the position means "off". */
internal fun outlineLevelForSlider(value: Float): Float? =
    if (value < OUTLINE_LEVEL_MIN) null else value.coerceAtMost(OUTLINE_LEVEL_MAX)

/** A tilt slider position within a degree of the middle counts as no tilt, so it is easy to undo. */
internal fun tiltForSlider(degrees: Float): Float = if (abs(degrees) < 1f) 0f else degrees
