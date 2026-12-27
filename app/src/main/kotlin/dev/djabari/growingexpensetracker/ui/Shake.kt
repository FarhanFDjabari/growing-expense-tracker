package dev.djabari.growingexpensetracker.ui

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.getSystemService
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.sqrt

/**
 * Notices when the phone is shaken: several strong moves within a second. One alone is a bump or the phone being put down,
 * and walking is weaker than that.
 */
internal class ShakeDetector {
    private val moves = ArrayDeque<Long>()
    private var strong = false
    private var quietUntil = 0L

    /** The acceleration in m/s², with gravity. True once for each shake. */
    fun moved(x: Float, y: Float, z: Float, millis: Long): Boolean {
        val force = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH
        // Counted once until it gets weaker again.
        val starts = force > STRONG && !strong
        strong = if (strong) force > WEAK else force > STRONG
        if (!starts || millis < quietUntil) return false
        moves.addLast(millis)
        while (millis - moves.first() > WITHIN) moves.removeFirst()
        if (moves.size < MOVES) return false
        moves.clear()
        quietUntil = millis + PAUSE
        return true
    }

    private companion object {
        const val STRONG = 2.3f
        const val WEAK = 1.6f
        const val MOVES = 3
        const val WITHIN = 1_000L
        const val PAUSE = 1_500L
    }
}

/** Only while the app is in front with the screen on. In the background, nothing listens. */
@Composable
internal fun OnShake(enabled: Boolean, onShake: () -> Unit) {
    val context = LocalContext.current
    val shaken by rememberUpdatedState(onShake)
    LifecycleResumeEffect(enabled) {
        val sensors = context.getSystemService<SensorManager>()
        val detector = ShakeDetector()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (detector.moved(event.values[0], event.values[1], event.values[2], event.timestamp / 1_000_000)) shaken()
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (enabled) sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let { sensors.registerListener(listener, it, SensorManager.SENSOR_DELAY_GAME) }
        onPauseOrDispose { sensors?.unregisterListener(listener) }
    }
}
