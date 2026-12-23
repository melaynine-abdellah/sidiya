package app.sidiya.ui.three

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlin.math.abs
import kotlin.math.sqrt

/** How far the phone leans from the way it is usually held, from -1 to 1. Read it only while drawing. */
@Stable
class Tilt {
    var x by mutableFloatStateOf(0f)
        internal set
    var y by mutableFloatStateOf(0f)
        internal set
}

/**
 * Light and depth follow the hand. There is one phone, so everything on the screen shares one leaning. Listens only while
 * something that leans is in front, and not at all when animations are off.
 */
@Composable
fun rememberTilt(): Tilt {
    val context = LocalContext.current
    LifecycleResumeEffect(context) {
        if (users++ == 0 && context.motionAllowed()) {
            sensors = context.applicationContext.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
            val sensor = sensors?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            if (sensor != null) sensors?.registerListener(leaning, sensor, SensorManager.SENSOR_DELAY_GAME)
        }
        onPauseOrDispose { if (--users == 0) sensors?.unregisterListener(leaning) }
    }
    return shared
}

private val shared = Tilt()
private val leaning = Leaning(shared)
private var sensors: SensorManager? = null
private var users = 0

/** False when the user turned animations off in the phone's accessibility settings. */
fun Context.motionAllowed(): Boolean = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f

private class Leaning(private val tilt: Tilt) : SensorEventListener {
    private var restX = Float.NaN
    private var restY = 0f
    private var x = 0f
    private var y = 0f

    override fun onSensorChanged(e: SensorEvent) {
        val g = sqrt(e.values[0] * e.values[0] + e.values[1] * e.values[1] + e.values[2] * e.values[2])
        if (g < 1f) return
        val gx = e.values[0] / g
        val gy = e.values[1] / g
        if (restX.isNaN()) { restX = gx; restY = gy }
        // The resting position drifts after the hand, so any way of holding the phone becomes the middle.
        restX += (gx - restX) * 0.01f
        restY += (gy - restY) * 0.01f
        x += (((restX - gx) * 2.2f).coerceIn(-1f, 1f) - x) * 0.18f
        y += (((gy - restY) * 2.2f).coerceIn(-1f, 1f) - y) * 0.18f
        // A phone on the table draws nothing new.
        if (abs(x - tilt.x) > 0.01f) tilt.x = x
        if (abs(y - tilt.y) > 0.01f) tilt.y = y
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
