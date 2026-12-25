package syu.justtrace.ui

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.IEEErem
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/*
 * The camera's slant, measured: paper on a desk lies flat, so the camera's tilt from looking
 * straight down at it is the phone's tilt, which the gravity sensor tells. The same tilt shows how
 * the phone is held. The sensor needs no permission, and the readings are used at once and kept
 * nowhere.
 */

// Steeper than this, the paper is taken not to lie flat: the phone looks at a wall or an easel.
// It is taken to be flat again only below the angle less the margin, so that a phone held near
// the angle doesn't switch back and forth.
private const val STEEPEST_FLAT_PAPER = 50f
private const val FLAT_AGAIN_MARGIN = 5f

// How quickly the smoothed reading follows the sensor, in seconds
private const val SMOOTHING_TIME = 0.3f

/** The slant is held until it has changed by this many degrees, so the picture keeps still. */
internal const val HOLD_DEGREES = 0.3f

// Flatter than this, the phone doesn't tell how it is held
private const val LEAST_LEAN = 10f

// How far the raised edge may be off a hold's own, either way. Less than half of the quarter turn
// between two holds, so that a phone with a corner raised doesn't switch back and forth.
private const val HOLD_REACH = 35f

// The sensor that tells which way is down: gravity alone if the phone has it
private fun SensorManager.downSensor(): Sensor? =
    getDefaultSensor(Sensor.TYPE_GRAVITY) ?: getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

/**
 * The back camera's slant over flat paper, from a reading of the gravity sensor, x, y and z in
 * the phone's own axes as Android gives them, with the screen turned by [rotation]
 * (Surface.ROTATION_0 and so on). Over 90 degrees when the camera doesn't look down at all.
 */
internal fun slantFromGravity(gravity: FloatArray, rotation: Int): Slant {
    val (x, y, z) = gravity
    // The sensor points up. Its part along the screen, to the right and to the top, shows which
    // edge of the phone is raised, and the camera looks further away beyond that edge.
    val (right, top) = when (rotation) {
        Surface.ROTATION_90 -> -y to x
        Surface.ROTATION_180 -> -x to -y
        Surface.ROTATION_270 -> y to -x
        else -> x to y
    }
    val degrees = Math.toDegrees(atan2(hypot(right, top), z).toDouble()).toFloat()
    return Slant(degrees, Math.toDegrees(atan2(right, top).toDouble()).toFloat())
}

/**
 * How the phone lies in front of the person who looks at it. [degrees] is where their up is on
 * the screen, clockwise from its top, and so how far something must be turned to look upright.
 */
enum class Hold(val degrees: Float) {
    UPRIGHT(0f),

    /** On its long side, its top at the person's left. */
    TOP_LEFT(90f),

    /** On its long side, its top at the person's right. */
    TOP_RIGHT(-90f);

    /** [degrees] as clockwise quarter turns, 0 to 3. */
    val quarterTurns get() = (degrees / 90).toInt().mod(4)
}

/** Smooths the sensor's readings, which tremble. */
private class SmoothGravity {
    private val gravity = FloatArray(3)
    private var lastTime: Long? = null

    /** Takes a reading, [values] at [time] in nanoseconds, and gives the smoothed one. */
    fun add(values: FloatArray, time: Long): FloatArray {
        val share = lastTime?.let { (time - it) / 1e9f }?.let { it / (SMOOTHING_TIME + it) } ?: 1f
        for (i in 0..2) gravity[i] += (values[i] - gravity[i]) * share
        lastTime = time
        return gravity
    }
}

/**
 * Tells from the sensor's readings how the phone is held. It leans back from the person who looks
 * at it, even on a stand above the paper, so its raised edge is up for them. Android turns the
 * screen the same way, but not for a phone as flat as that.
 */
internal class SteadyHold {
    private val smooth = SmoothGravity()
    private var last: Hold? = null

    /**
     * Takes a reading as [SteadySlant.add] does. Gives the hold when it changed, and otherwise
     * null, also while the phone is too flat to tell or a corner of it is raised.
     */
    fun add(values: FloatArray, time: Long, rotation: Int): Hold? {
        val lean = slantFromGravity(smooth.add(values, time), rotation)
        if (lean.degrees < LEAST_LEAN) return null
        val hold = Hold.entries.find {
            abs((lean.towards - it.degrees).IEEErem(360f)) <= HOLD_REACH
        }
        if (hold == null || hold == last) return null
        last = hold
        return hold
    }
}

/**
 * Steadies the sensor's readings into the slant to draw with: smooths them, and holds the slant
 * until it has really changed, so the picture doesn't tremble on a stand. While the camera looks
 * more steeply than flat paper allows, there is no tilt.
 */
internal class SteadySlant {
    private val smooth = SmoothGravity()
    private var steep = false
    private var held: Slant? = null

    /**
     * Takes a reading of the sensor, [values] at [time] in nanoseconds, with the screen turned by
     * [rotation]. Gives the new slant when it changed, otherwise null.
     */
    fun add(values: FloatArray, time: Long, rotation: Int): Slant? {
        val reading = slantFromGravity(smooth.add(values, time), rotation)
        steep = reading.degrees > if (steep) STEEPEST_FLAT_PAPER - FLAT_AGAIN_MARGIN else STEEPEST_FLAT_PAPER
        val measured = if (steep) Slant() else reading
        val last = held
        if (last != null && (last.vector() - measured.vector()).getDistance() < HOLD_DEGREES) return null
        held = measured
        return measured
    }
}

/**
 * Measures the camera's slant with the gravity sensor and gives each new one to [onSlant], while
 * [enabled] and the app is in front. Does nothing on phones without the sensor.
 */
@Composable
internal fun SlantSensor(enabled: Boolean, onSlant: (Slant) -> Unit) = GravitySensor(enabled, onSlant) {
    SteadySlant()::add
}

/** Tells how the phone is held each time that changes, on the same terms as [SlantSensor]. */
@Composable
internal fun HoldSensor(enabled: Boolean, onHold: (Hold) -> Unit) = GravitySensor(enabled, onHold) {
    SteadyHold()::add
}

/**
 * Listens to the gravity sensor. Each time it starts, [start] gives what takes its readings (the
 * values, the time and the screen's rotation) and tells the news they bring for [onNews], or null.
 */
@Composable
private fun <T : Any> GravitySensor(
    enabled: Boolean,
    onNews: (T) -> Unit,
    start: () -> (FloatArray, Long, Int) -> T?
) {
    val context = LocalContext.current
    val view = LocalView.current
    val currentOnNews by rememberUpdatedState(onNews)
    LifecycleResumeEffect(enabled, context) {
        val sensors = context.getSystemService(SensorManager::class.java)
        val sensor = sensors?.downSensor()
        if (!enabled || sensor == null) return@LifecycleResumeEffect onPauseOrDispose {}

        val read = start()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                // Read each time: turning the phone half way round doesn't start this again
                val rotation = view.display?.rotation ?: Surface.ROTATION_0
                read(event.values, event.timestamp, rotation)?.let(currentOnNews)
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }
        sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onPauseOrDispose { sensors.unregisterListener(listener) }
    }
}
