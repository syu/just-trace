package syu.justtrace.ui

import android.content.ContentResolver
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The parts of the bottom panel that open above its buttons, one at a time. */
enum class Panel { TURN, OUTLINE }

/**
 * The picture, its outline and every setting. Kept here so they survive turning the phone; they
 * are only in memory and are gone once the app closes.
 */
class TraceViewModel : ViewModel() {

    private var picture: Picture? by mutableStateOf(null)

    /** Whether the instructions are shown, or nothing yet, instead of the user's own picture. */
    val showsHint get() = picture?.isHint ?: true

    /** The picture to draw: the outline once it is ready, otherwise the original. */
    val shownImage: Bitmap?
        get() = picture?.let { if (outlineLevel != null) it.outline ?: it.original else it.original }

    /** True when a picture couldn't be opened, until [openFailedShown] is called. */
    var openFailed by mutableStateOf(false)
        private set

    /** How much of the screen the picture fills at its normal size. */
    val fit get() = picture?.fit ?: PICTURE_FIT

    var opacity by mutableStateOf(HINT_OPACITY)

    /** The part of the screen between the bars, or null until it is known. */
    var clearSpace: ClearSpace? by mutableStateOf(null)

    /** Where the picture was put, or null while it is where it starts and follows [clearSpace]. */
    private var moved: Placement? by mutableStateOf(null)

    /** Where the picture is; [changePlacement] changes it. */
    val placement get() = moved ?: startPlacement()

    /** Where the picture starts, and where [reset] puts it back. */
    private fun startPlacement(): Placement {
        val start = picture?.let { clearSpace?.startFor(it.original.size, fit, hold) }
        return start ?: Placement(quarterTurns = hold.quarterTurns)
    }

    /**
     * Where the picture is now, to be kept: the user's own picture stays there when the bars
     * change, as the paper may lie under it, while the instructions still follow them.
     */
    private fun keptPlacement() = if (showsHint) moved else placement

    /** What [undo] brings back, the latest last. */
    private val undoSteps = mutableStateListOf<UndoStep>()

    /** Whether [undo] has anything to bring back. */
    val canUndo get() = undoSteps.isNotEmpty() && !locked

    /**
     * Changes where the picture is. Unless [undoable] is false, as for the later movements of a
     * drag that is undone as a whole, [undo] can bring back where it was.
     */
    fun changePlacement(undoable: Boolean = true, change: (Placement) -> Placement) {
        if (undoable) rememberForUndo()
        moved = change(placement)
    }

    /** Brings back the picture's place, and the tilt Paper changed, before the latest change. */
    fun undo() {
        if (locked) return
        val step = undoSteps.removeLastOrNull() ?: return
        moved = step.moved
        step.tilt?.let { (source, slant) ->
            tiltSource = source
            manualSlant = slant
        }
    }

    private fun rememberForUndo(withTilt: Boolean = false) {
        if (undoSteps.size == MAX_UNDO_STEPS) undoSteps.removeAt(0)
        undoSteps += UndoStep(keptPlacement(), if (withTilt) tiltSource to manualSlant else null)
    }

    /**
     * What sets the camera's tilt. Like the tilt itself, this comes from how the phone stands, so
     * it stays for the next picture.
     */
    private var tiltSource by mutableStateOf(TiltSource.SENSOR)

    /** Whether the gravity sensor measures the camera's tilt. */
    val autoTilt get() = tiltSource == TiltSource.SENSOR

    /** Whether the tilt was last taken from the paper, when the picture was fitted to it. */
    val fittedToPaper get() = tiltSource == TiltSource.PAPER

    /**
     * The tilt set by the slider, as seen by the person whatever the [hold], or by the paper, as
     * seen on the screen.
     */
    private var manualSlant by mutableStateOf(Slant())

    /** The tilt last measured, or null while nothing is measured since Auto was turned on. */
    private var measuredSlant: Slant? by mutableStateOf(null)

    /** How the camera is tilted over the paper. */
    val slant get() = when (tiltSource) {
        TiltSource.SENSOR -> measuredSlant ?: Slant()
        TiltSource.HAND -> manualSlant.copy(towards = manualSlant.towards + hold.degrees)
        TiltSource.PAPER -> manualSlant
    }

    /**
     * Whether the tilt is measured now. The lock holds the measured tilt, so the picture stays
     * where it was traced, unless nothing is measured yet.
     */
    val measuresTilt get() = autoTilt && (!locked || measuredSlant == null)

    /**
     * Has the gravity sensor measure the tilt from now on. While it already does, this keeps the
     * tilt: the sensor only reports a change, so a cleared tilt would stay empty.
     */
    fun measureTilt() {
        if (autoTilt) return
        tiltSource = TiltSource.SENSOR
        measuredSlant = null
    }

    /** A new tilt from the sensor, used while [measuresTilt]. */
    fun tiltMeasured(slant: Slant) {
        if (measuresTilt) measuredSlant = slant
    }

    /**
     * How the phone is held. The buttons turn with it, and so does a picture that is still where
     * it starts. It stays as it is while the picture is [locked].
     */
    var hold by mutableStateOf(Hold.UPRIGHT)
        private set

    /** The sensor's news of how the phone is held. */
    fun holdSensed(hold: Hold) {
        if (!locked) this.hold = hold
    }

    /**
     * Sets the tilt by hand, in degrees as in [tiltMatrix], which stops measuring it. It leans
     * away from the person, also after they turn the phone.
     */
    fun tiltByHand(degrees: Float) {
        tiltSource = TiltSource.HAND
        manualSlant = Slant.forward(degrees)
    }

    /**
     * Puts the picture back as a new one starts: between the bars at its normal size, not turned or
     * mirrored, with the measured tilt. [undo] brings all of it back at once, including a paper
     * fit that follows with [fitToPaper] and `undoable = false`. Nothing changes while [locked].
     */
    fun reset() {
        if (locked) return
        rememberForUndo(withTilt = true)
        moved = if (showsHint) null else startPlacement()
        measureTilt()
    }

    /**
     * Takes the tilt from the [sheet] found on the screen, and fits the picture to the sheet.
     * Nothing changes while [locked].
     */
    internal fun fitToPaper(sheet: SheetFit, undoable: Boolean = true) {
        if (locked) return
        val image = shownImage ?: return
        if (undoable) rememberForUndo(withTilt = true)
        tiltSource = TiltSource.PAPER
        manualSlant = sheet.slant
        moved = placement.fittedTo(sheet.size, sheet.centre, sheet.angle, sheet.view, image.size, fit)
    }

    /**
     * True from when a picture opens until [paperFitStarted]: the picture is fitted to the sheet
     * of paper in view, if there is one.
     */
    var paperFitPending by mutableStateOf(false)
        private set

    fun paperFitStarted() {
        paperFitPending = false
    }

    /**
     * While true, touching the picture doesn't move, resize or turn it, [measuresTilt] stops, the
     * camera [holdsFocus], and only the button that unlocks it is shown. Unlocking shows the
     * bottom panel again.
     */
    var locked: Boolean
        get() = lockState
        set(value) {
            lockState = value
            if (value) moved = keptPlacement() else controlsShown = true
        }
    private var lockState by mutableStateOf(false)

    /** The outline level, or null while the original picture is shown. */
    var outlineLevel: Float? by mutableStateOf(null)

    var zoomRatio by mutableStateOf(1f)

    /** Zooms the camera [change] times further, as far as it goes, as a pinch does. */
    fun zoomBy(change: Float) {
        zoomRatio = (zoomRatio * change).coerceIn(zoomRange)
    }

    var flashlight by mutableStateOf(false)
    var focusLocked by mutableStateOf(false)

    /**
     * Whether the camera keeps its focus now: with the focus lock, and while the picture is
     * [locked], so that the hand that draws doesn't change the focus. The picture's lock only
     * holds a lens that can stay where it is: any other would focus again first, which can leave
     * plain paper blurred.
     */
    val holdsFocus get() = focusLocked || locked && camera.canHoldFocus

    /** What the camera can do; known once it is open. */
    var camera by mutableStateOf(CameraAbilities())
        private set
    val zoomRange get() = zoomSliderRange(camera.minZoom, camera.maxZoom)

    /** False when there is no camera or it can't be opened. */
    var cameraWorks by mutableStateOf(true)

    /** Whether the bottom panel is shown at all, and which part of it is open. */
    var controlsShown by mutableStateOf(true)
        private set
    var openPanel: Panel? by mutableStateOf(null)
        private set

    /** Whether the bottom panel is on the screen: shown, and the picture unlocked. */
    val controlsVisible get() = controlsShown && !locked

    /**
     * Whether the bar at the top is on the screen: it shows with the open panel, or with the
     * instructions for the privacy policy link.
     */
    val topBarVisible get() = controlsVisible && (openPanel != null || showsHint)

    private var loading: Job? = null

    init {
        viewModelScope.launch { keepOutlineDrawn() }
    }

    /** Opens the instructions, drawn as a picture, unless there is a picture already. */
    fun openHint(hint: Bitmap) {
        if (picture == null) picture = Picture(hint, fit = HINT_FIT, isHint = true)
    }

    /** Opens a picture in the background. Opening another one cancels it. */
    fun open(resolver: ContentResolver, uri: Uri) {
        loading?.cancel()
        loading = viewModelScope.launch {
            val loaded = loadImage(resolver, uri)
            if (loaded == null) {
                openFailed = true
                return@launch
            }
            // The instructions were less see-through, to be easy to read
            if (showsHint) opacity = PICTURE_OPACITY
            picture = Picture(loaded)
            outlineLevel = null
            moved = null
            undoSteps.clear()
            locked = false
            paperFitPending = true
        }
    }

    fun openFailedShown() {
        openFailed = false
    }

    fun cameraReady(abilities: CameraAbilities) {
        camera = abilities
        zoomRatio = zoomRatio.coerceIn(zoomRange)
    }

    /** Opens [panel], or closes it if it is the open one. */
    fun toggle(panel: Panel) = changeOpenPanel(if (openPanel == panel) null else panel)

    private fun changeOpenPanel(panel: Panel?) {
        if (panel == openPanel) return
        moved = keptPlacement()
        openPanel = panel
    }

    /** Shows or hides the bottom panel, unless the picture is [locked]. */
    fun showControls(shown: Boolean) {
        if (locked) return
        controlsShown = shown
        if (!shown) changeOpenPanel(null)
    }

    /**
     * Redraws the outline whenever the picture or the level changes.
     *
     * Edge detection is the slow part, so it runs once per picture, the first time the outline
     * is turned on. Each level is then one quick pass; levels that arrive while one is drawn
     * are skipped, except the latest.
     */
    private suspend fun keepOutlineDrawn() {
        snapshotFlow { picture.takeIf { outlineLevel != null } }.filterNotNull().collectLatest { picture ->
            val edges = picture.edges ?: withContext(Dispatchers.Default) {
                EdgeMap.of(picture.original, checkCancelled = { ensureActive() })
            }
            picture.edges = edges

            val buffer = IntArray(edges.width * edges.height)
            snapshotFlow { outlineLevel?.toInt() }.filterNotNull().conflate().collect { level ->
                picture.outline = withContext(Dispatchers.Default) { edges.render(level, buffer) }
            }
        }
    }
}

private enum class TiltSource { SENSOR, HAND, PAPER }

/**
 * The picture's place before a change, null for where it starts, and the camera's tilt if the
 * change set it.
 */
private class UndoStep(val moved: Placement?, val tilt: Pair<TiltSource, Slant>?)

// Older changes than this many can't be undone
private const val MAX_UNDO_STEPS = 100

/** An opened picture with what is worked out from it: its edges, and the outline last drawn. */
private class Picture(
    val original: Bitmap,
    val fit: Float = PICTURE_FIT,
    val isHint: Boolean = false
) {
    var edges: EdgeMap? = null
    var outline: Bitmap? by mutableStateOf(null)
}

private const val PICTURE_OPACITY = 0.5f
private const val PICTURE_FIT = 0.6f
private const val HINT_OPACITY = 0.85f
private const val HINT_FIT = 0.85f

// The slider always goes to at least 4x; beyond the camera's own zoom the preview is
// enlarged. Very long camera ranges are capped so the slider stays usable.
private const val MIN_ZOOM_SLIDER_MAX = 4f
private const val MAX_ZOOM_SLIDER_MAX = 10f

internal fun zoomSliderRange(cameraMin: Float, cameraMax: Float): ClosedFloatingPointRange<Float> =
    cameraMin..maxOf(MIN_ZOOM_SLIDER_MAX, minOf(cameraMax, MAX_ZOOM_SLIDER_MAX))
