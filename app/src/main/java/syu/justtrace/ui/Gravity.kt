package syu.justtrace.ui

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/*
 * The camera's slant, measured: paper on a desk lies flat, so the camera's tilt from looking
 * straight down at it is the phone's tilt, which the gravity sensor tells. It needs no permission,
 * and the readings are used at once and kept nowhere.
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
 * Steadies the sensor's readings into the slant to draw with: smooths them, and holds the slant
 * until it has really changed, so the picture doesn't tremble on a stand. While the camera looks
 * more steeply than flat paper allows, there is no tilt.
 */
internal class SteadySlant {
    private val gravity = FloatArray(3)
    private var lastTime: Long? = null
    private var steep = false
    private var held: Slant? = null

    /**
     * Takes a reading of the sensor, [values] at [time] in nanoseconds, with the screen turned by
     * [rotation]. Gives the new slant when it changed, otherwise null.
     */
    fun add(values: FloatArray, time: Long, rotation: Int): Slant? {
        val share = lastTime?.let { (time - it) / 1e9f }?.let { it / (SMOOTHING_TIME + it) } ?: 1f
        for (i in 0..2) gravity[i] += (values[i] - gravity[i]) * share
        lastTime = time

        val reading = slantFromGravity(gravity, rotation)
        steep = reading.degrees > if (steep) STEEPEST_FLAT_PAPER - FLAT_AGAIN_MARGIN else STEEPEST_FLAT_PAPER
        val measured = if (steep) Slant() else reading
        val last = held
        if (last != null && (last.vector() - measured.vector()).getDistance() < HOLD_DEGREES) return null
        held = measured
        return measured
    }
}

// The tilt as an arrow on the screen, as long as its degrees
private fun Slant.vector(): Offset {
    val radians = Math.toRadians(towards.toDouble())
    return Offset(sin(radians).toFloat(), cos(radians).toFloat()) * degrees
}

/**
 * Measures the camera's slant with the gravity sensor and gives each new one to [onSlant], while
 * [enabled] and the app is in front. Does nothing on phones without the sensor.
 */
@Composable
internal fun SlantSensor(enabled: Boolean, onSlant: (Slant) -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val currentOnSlant by rememberUpdatedState(onSlant)
    LifecycleResumeEffect(enabled, context) {
        val sensors = context.getSystemService(SensorManager::class.java)
        val sensor = sensors?.downSensor()
        if (!enabled || sensor == null) return@LifecycleResumeEffect onPauseOrDispose {}

        val steady = SteadySlant()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                // Read each time: turning the phone half way round doesn't start this again
                val rotation = view.display?.rotation ?: Surface.ROTATION_0
                steady.add(event.values, event.timestamp, rotation)?.let(currentOnSlant)
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }
        sensors.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        onPauseOrDispose { sensors.unregisterListener(listener) }
    }
}
