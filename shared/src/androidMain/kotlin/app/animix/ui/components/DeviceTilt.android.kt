package app.animix.ui.components

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext

/**
 * Tilt from the gravity sensor (the accelerometer where there is none). A baseline follows the hand
 * over a couple of seconds, so the light answers to turning the phone, not to how it is held.
 */
@Composable
internal actual fun rememberDeviceTilt(enabled: Boolean): State<Offset>? {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager }
    val sensor = remember(manager) { manager?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }
    if (!enabled || manager == null || sensor == null) return null
    val tilt = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(manager, sensor) {
        var baseX = Float.NaN; var baseY = Float.NaN
        var smoothX = 0f; var smoothY = 0f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val gx = event.values[0] / SensorManager.GRAVITY_EARTH
                val gy = event.values[1] / SensorManager.GRAVITY_EARTH
                if (baseX.isNaN()) { baseX = gx; baseY = gy; smoothX = gx; smoothY = gy }
                // Raw accelerometer shakes with every step; a short low-pass leaves the turn of the hand.
                smoothX += (gx - smoothX) * 0.25f; smoothY += (gy - smoothY) * 0.25f
                baseX += (smoothX - baseX) * 0.012f; baseY += (smoothY - baseY) * 0.012f
                val x = ((baseX - smoothX) * 2.6f).coerceIn(-1f, 1f)
                val y = ((smoothY - baseY) * 2.6f).coerceIn(-1f, 1f)
                val next = Offset((x * 50).toInt() / 50f, (y * 50).toInt() / 50f)
                if (next != tilt.value) tilt.value = next
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { manager.unregisterListener(listener) }
    }
    return tilt
}
