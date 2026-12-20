package syu.justtrace.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

// Builds a 24x24 icon from Material Design SVG path data
private fun pathIcon(name: String, pathData: String): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(
        pathData = addPathNodes(pathData),
        fill = SolidColor(Color.Black)
    ).build()

// Mirror icon (vertical axis); rotated 90° it stands for a vertical flip
internal val FlipIcon: ImageVector by lazy {
    pathIcon(
        "Flip",
        "M15 21h2v-2h-2v2zm4-12h2V7h-2v2zM3 5v14c0 1.1.9 2 2 2h4v-2H5V5h4V3H5c-1.1 0-2 .9-2 2z" +
            "m16-2v2h2c0-1.1-.9-2-2-2zm-8 20h2V1h-2v22zm8-6h2v-2h-2v2zM15 5h2V3h-2v2zm4 8h2v-2h-2v2z" +
            "m0 8c1.1 0 2-.9 2-2h-2v2z"
    )
}

internal val RotateRightIcon: ImageVector by lazy {
    pathIcon(
        "RotateRight",
        "M15.55 5.55L11 1v3.07C7.06 4.56 4 7.92 4 12s3.05 7.44 7 7.93v-2.02c-2.84-.48-5-2.94-5-5.91" +
            "s2.16-5.43 5-5.91V10l4.55-4.45zM19.93 11c-.17-1.39-.72-2.73-1.62-3.89l-1.42 1.42" +
            "c.54.75.88 1.6 1.02 2.47h2.02zM13 17.9v2.02c1.39-.17 2.74-.71 3.9-1.61l-1.44-1.44" +
            "c-.75.54-1.59.89-2.46 1.03zm3.89-2.42l1.42 1.41c.9-1.16 1.45-2.5 1.62-3.89h-2.02" +
            "c-.14.87-.48 1.72-1.02 2.48z"
    )
}

internal val RotateLeftIcon: ImageVector by lazy {
    pathIcon(
        "RotateLeft",
        "M7.11 8.53L5.7 7.11C4.8 8.27 4.24 9.61 4.07 11h2.02c.14-.87.49-1.72 1.02-2.47z" +
            "M6.09 13H4.07c.17 1.39.72 2.73 1.62 3.89l1.41-1.42c-.52-.75-.87-1.59-1.01-2.47z" +
            "m1.01 5.32c1.16.9 2.51 1.44 3.9 1.61V17.9c-.87-.15-1.71-.49-2.46-1.03L7.1 18.32z" +
            "M13 4.07V1L8.45 5.55 13 10V6.09c2.84.48 5 2.94 5 5.91s-2.16 5.43-5 5.91v2.02" +
            "c3.95-.49 7-3.85 7-7.93s-3.05-7.44-7-7.93z"
    )
}

// Outline icon: the picture icon drawn as thin lines (frame, mountains, sun), to show the
// image turned into a line drawing
internal val OutlineIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "Outline",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(
        pathData = addPathNodes(
            "M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1 -2 2H5a2 2 0 0 1 -2 -2V6a2 2 0 0 1 2 -2z" +
                "M3.5 17.5l4.5 -5.5l4 4.5l2.5 -2.5l5.5 5.5" +
                "M17.5 8.5m-1.5 0a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0"
        ),
        fill = null,
        stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round
    ).build()
}

// Crop-rotate icon for the flip & rotate panel
internal val TransformIcon: ImageVector by lazy {
    pathIcon(
        "Transform",
        "M7.47 21.49C4.2 19.93 1.86 16.76 1.5 13H0c.51 6.16 5.66 11 11.95 11l.66-.03-3.81-3.81-1.33 1.33z" +
            "M12.05 0l-.66.03 3.81 3.81 1.33-1.33c3.27 1.55 5.61 4.72 5.97 8.48h1.5C23.49 4.84 18.34 0 12.05 0z" +
            "M16 14h2V8c0-1.11-.9-2-2-2h-6v2h6v6zm-8 2V4H6v2H4v2h2v8c0 1.1.89 2 2 2h8v2h2v-2h2v-2H8z"
    )
}

// Classic folder icon for opening an image (Material "folder")
internal val FolderIcon: ImageVector by lazy {
    pathIcon(
        "Folder",
        "M10 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V8c0-1.1-.9-2-2-2h-8l-2-2z"
    )
}

// Water drop, for how see-through the picture is
internal val OpacityIcon: ImageVector by lazy {
    pathIcon(
        "Opacity",
        "M12 2c-5.33 4.55-8 8.48-8 11.8 0 4.98 3.8 8.2 8 8.2s8-3.22 8-8.2c0-3.32-2.67-7.25-8-11.8z" +
            "M12 20c-3.35 0-6-2.57-6-6.2 0-2.34 1.95-5.44 6-9.14 4.05 3.7 6 6.79 6 9.14" +
            " 0 3.63-2.65 6.2-6 6.2z"
    )
}

// Magnifying glass with a plus (Material "zoom in")
internal val ZoomInIcon: ImageVector by lazy {
    pathIcon(
        "ZoomIn",
        "M15.5 14h-.79l-.28-.27c.98-1.14 1.57-2.62 1.57-4.23 0-3.59-2.91-6.5-6.5-6.5S3 5.91 3 9.5" +
            " 5.91 16 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5z" +
            "M9.5 14C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z" +
            "M12 10h-2v2H9v-2H7V9h2V7h1v2h2v1z"
    )
}

// Closed and open padlock (Material "lock" and "lock open")
internal val LockedIcon: ImageVector by lazy {
    pathIcon(
        "Locked",
        "M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12" +
            "c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zM12 17c-1.1 0-2-.9-2-2s.9-2 2-2 2 .9 2 2-.9 2-2 2z" +
            "M15.1 8H8.9V6c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1v2z"
    )
}

internal val UnlockedIcon: ImageVector by lazy {
    pathIcon(
        "Unlocked",
        "M12 17c1.1 0 2-.9 2-2s-.9-2-2-2-2 .9-2 2 .9 2 2 2z" +
            "M18 8h-1V6c0-2.76-2.24-5-5-5S7 3.24 7 6h1.9c0-1.71 1.39-3.1 3.1-3.1 1.71 0 3.1 1.39 3.1 3.1" +
            "v2H6c-1.1 0-2 .9-2 2v10c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V10c0-1.1-.9-2-2-2zM18 20H6V10h12v10z"
    )
}

// Flashlight (Material "highlight")
internal val FlashlightIcon: ImageVector by lazy {
    pathIcon(
        "Flashlight",
        "M6 14l3 3v5h6v-5l3-3V9H6v5zM11 2h2v3h-2V2zM3.5 5.88l1.41-1.41 2.12 2.12L5.62 8 3.5 5.88z" +
            "M16.96 6.59l2.12-2.12 1.41 1.41L18.38 8l-1.42-1.41z"
    )
}

private const val FRAME_CORNERS =
    "M5 15H3v4c0 1.1.9 2 2 2h4v-2H5v-4z" +
        "M5 5h4V3H5c-1.1 0-2 .9-2 2v4h2V5z" +
        "M19 3h-4v2h4v4h2V5c0-1.1-.9-2-2-2z" +
        "M19 19h-4v2h4c1.1 0 2-.9 2-2v-4h-2v4z"

// Camera frame corners around a small padlock
internal val FocusLockIcon: ImageVector by lazy {
    pathIcon(
        "FocusLock",
        FRAME_CORNERS +
            "M15 11h-.5V9.9C14.5 8.5 13.4 7.4 12 7.4S9.5 8.5 9.5 9.9V11H9c-.55 0-1 .45-1 1v3.5" +
            "c0 .55.45 1 1 1h6c.55 0 1-.45 1-1V12c0-.55-.45-1-1-1z" +
            "M13.4 11h-2.8V9.9c0-.77.63-1.4 1.4-1.4s1.4.63 1.4 1.4V11z"
    )
}

// Frame corners around a dot (Material "center focus strong"): back to the middle
internal val CenterIcon: ImageVector by lazy {
    pathIcon(
        "Center",
        "M12 8c-2.21 0-4 1.79-4 4s1.79 4 4 4 4-1.79 4-4-1.79-4-4-4z" +
            FRAME_CORNERS
    )
}

// Circular arrow (Material "refresh")
internal val RefreshIcon: ImageVector by lazy {
    pathIcon(
        "Refresh",
        "M17.65 6.35C16.2 4.9 14.21 4 12 4c-4.42 0-7.99 3.58-7.99 8s3.57 8 7.99 8" +
            "c3.73 0 6.84-2.55 7.73-6h-2.08c-.82 2.33-3.04 4-5.65 4-3.31 0-6-2.69-6-6s2.69-6 6-6" +
            "c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z"
    )
}

// Arrow turning back to the left (Material "undo")
internal val UndoIcon: ImageVector by lazy {
    pathIcon(
        "Undo",
        "M12.5 8c-2.65 0-5.05.99-6.9 2.6L2 7v9h9l-3.62-3.62c1.39-1.16 3.16-1.88 5.12-1.88" +
            "3.54 0 6.55 2.31 7.6 5.5l2.37-.78C21.08 11.03 17.15 8 12.5 8z"
    )
}
