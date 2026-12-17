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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import kotlin.math.roundToInt

private val PanelColor = Color(0xFF08364c).copy(alpha = 0.5f)

/** Space taken by the system's navigation bar and, in landscape, by a camera cutout. */
private val panelInsets
    @Composable get() = WindowInsets.navigationBars.union(WindowInsets.displayCutout)
        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)

/**
 * The buttons at the bottom of the screen, with the sliders they open above them. While hidden,
 * only a thin line is left; swiping up from it brings the panel back.
 */
@Composable
fun ControlPanel(model: TraceViewModel, onOpenImage: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
        if (!model.controlsShown) {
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
            visible = model.controlsShown,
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
                OpacitySection(model, visible = model.openPanel == Panel.OPACITY)
                ZoomSection(model, visible = model.openPanel == Panel.ZOOM)
                OutlineSection(model, visible = model.openPanel == Panel.OUTLINE)
                TurnSection(model, visible = model.openPanel == Panel.TURN)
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
        if (model.hasImage) PanelButton(Panel.OPACITY, OpacityIcon, R.string.opacity)
        PanelButton(Panel.ZOOM, ZoomInIcon, R.string.zoom)
        if (model.hasImage) {
            PanelButton(Panel.TURN, TransformIcon, R.string.flip_and_rotate)
            PanelButton(Panel.OUTLINE, OutlineIcon, R.string.outline)
            ToggleControl(
                icon = if (model.locked) LockedIcon else UnlockedIcon,
                description = stringResource(R.string.lock_picture),
                on = model.locked,
                onToggle = { model.locked = it }
            )
        }
    }
}

@Composable
private fun ColumnScope.OpacitySection(model: TraceViewModel, visible: Boolean) {
    Section(visible, stringResource(R.string.opacity_value, (model.opacity * 100).toInt())) {
        Slider(value = model.opacity, onValueChange = { model.opacity = it })
    }
}

/** The zoom slider, with the flashlight and focus lock if the camera has them. */
@Composable
private fun ColumnScope.ZoomSection(model: TraceViewModel, visible: Boolean) {
    Section(visible, stringResource(R.string.zoom_value, model.zoomRatio)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Slider(
                value = model.zoomRatio,
                onValueChange = { model.zoomRatio = it },
                valueRange = model.zoomRange,
                modifier = Modifier.weight(1f)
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
            OffButton(off = level == null, onClick = { model.outlineLevel = null })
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
private fun ColumnScope.TurnSection(model: TraceViewModel, visible: Boolean) {
    // Only what is shown here, so moving the picture doesn't update this section all the time
    val degrees by remember(model) {
        derivedStateOf { model.placement.rotationDegrees.roundToInt().mod(360) }
    }
    val flipHorizontal by remember(model) { derivedStateOf { model.placement.flipHorizontal } }
    val flipVertical by remember(model) { derivedStateOf { model.placement.flipVertical } }
    val turned by remember(model) { derivedStateOf { model.placement.isTurned } }
    val moved by remember(model) { derivedStateOf { model.placement.isMoved } }
    val label = when {
        flipHorizontal && flipVertical -> R.string.rotation_value_mirrored_both
        flipHorizontal -> R.string.rotation_value_mirrored_horizontally
        flipVertical -> R.string.rotation_value_mirrored_vertically
        else -> R.string.rotation_value
    }
    Section(visible, stringResource(label, degrees)) {
        ControlRow {
            ToggleControl(
                icon = FlipIcon,
                description = stringResource(R.string.flip_horizontally),
                on = flipHorizontal,
                onToggle = { model.placement = model.placement.copy(flipHorizontal = it) }
            )
            ToggleControl(
                icon = FlipIcon,
                description = stringResource(R.string.flip_vertically),
                on = flipVertical,
                onToggle = { model.placement = model.placement.copy(flipVertical = it) },
                iconRotation = 90f
            )
            IconControl(
                icon = RotateLeftIcon,
                description = stringResource(R.string.rotate_left),
                onClick = { model.placement = model.placement.turnedBy(-1) }
            )
            IconControl(
                icon = RotateRightIcon,
                description = stringResource(R.string.rotate_right),
                onClick = { model.placement = model.placement.turnedBy(1) }
            )
            IconControl(
                icon = CenterIcon,
                description = stringResource(R.string.reset_position_and_size),
                enabled = moved,
                onClick = { model.placement = model.placement.centred() }
            )
            IconControl(
                icon = RefreshIcon,
                description = stringResource(R.string.reset_flip_and_rotation),
                enabled = turned,
                onClick = { model.placement = model.placement.unturned() }
            )
        }
    }
}

/** A part of the panel that opens above the buttons, under a line showing its current value. */
@Composable
private fun ColumnScope.Section(visible: Boolean, label: String, content: @Composable () -> Unit) {
    AnimatedVisibility(visible = visible) {
        Column {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            content()
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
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

/** Small "Off" button at the left of the outline slider; highlighted while the outline is off. */
@Composable
private fun OffButton(off: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        text = stringResource(R.string.outline_off),
        style = MaterialTheme.typography.labelLarge,
        color = Color.White,
        modifier = Modifier
            .clip(shape)
            .border(1.dp, Color.White.copy(alpha = 0.6f), shape)
            .background(if (off) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable(onClickLabel = stringResource(R.string.turn_outline_off), onClick = onClick)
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

// Outline slider: its leftmost stretch (below the lowest level) means outline off
internal const val OUTLINE_SLIDER_OFF = 0f
internal const val OUTLINE_LEVEL_MIN = 10f
internal const val OUTLINE_LEVEL_MAX = 150f

/** The outline level for a slider position, or null when the position means "off". */
internal fun outlineLevelForSlider(value: Float): Float? =
    if (value < OUTLINE_LEVEL_MIN) null else value.coerceAtMost(OUTLINE_LEVEL_MAX)
