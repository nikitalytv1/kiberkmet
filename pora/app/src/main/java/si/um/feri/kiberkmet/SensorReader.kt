package si.um.feri.kiberkmet

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.sqrt
import kotlin.time.Duration.Companion.milliseconds

private val LIGHT_TIMEOUT = 3_000.milliseconds
private val VIBRATION_DURATION = 2_000.milliseconds

sealed interface SensorResult {
    data class Value(val value: Float) : SensorResult

    /** Naprava nima tega senzorja. */
    data object Missing : SensorResult

    /** Senzor obstaja, a ni vrnil meritve. */
    data object NoData : SensorResult
}

/** Trenutna svetloba v luksih. */
suspend fun Context.readLight(): SensorResult {
    val first = CompletableDeferred<Float>()
    return withSensor(Sensor.TYPE_LIGHT, { first.complete(it[0]) }) {
        withTimeoutOrNull(LIGHT_TIMEOUT) { first.await() }
    }
}

/** Tresenje v m/s²: 0 pri mirovanju, večje ob delovanju traktorja. Meritev traja 2 sekundi. */
suspend fun Context.readVibration(): SensorResult {
    val samples = mutableListOf<FloatArray>()
    return withSensor(Sensor.TYPE_ACCELEROMETER, { samples += it.copyOf() }) {
        delay(VIBRATION_DURATION)
        vibration(samples)
    }
}

/**
 * Standardni odklon velikosti pospeška. Težnost je v vseh vzorcih enaka, zato ne vpliva na
 * rezultat, prav tako ne lega telefona. Vrne null, če je vzorcev premalo.
 */
internal fun vibration(samples: List<FloatArray>): Float? {
    if (samples.size < 2) return null
    val sizes = samples.map { (x, y, z) -> sqrt(x * x + y * y + z * z) }
    val mean = sizes.average()
    return sqrt(sizes.sumOf { (it - mean) * (it - mean) } / sizes.size).toFloat()
}

/** Posluša senzor, dokler teče [measure]; odjavi ga tudi ob preklicu. Kliči na glavni niti. */
private suspend fun Context.withSensor(
    type: Int,
    onValues: (FloatArray) -> Unit,
    measure: suspend () -> Float?
): SensorResult {
    val manager = getSystemService(SensorManager::class.java) ?: return SensorResult.Missing
    val sensor = manager.getDefaultSensor(type) ?: return SensorResult.Missing
    val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) = onValues(event.values)
        override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
    }
    return try {
        if (!manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)) {
            SensorResult.NoData
        } else {
            measure()?.let { SensorResult.Value(it) } ?: SensorResult.NoData
        }
    } finally {
        manager.unregisterListener(listener)
    }
}
