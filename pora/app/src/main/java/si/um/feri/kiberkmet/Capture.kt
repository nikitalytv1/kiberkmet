package si.um.feri.kiberkmet

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.BatteryManager
import androidx.annotation.StringRes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Podatki, ki jih aplikacija zna zajeti; [format] je besedilo za prikaz vrednosti. */
enum class DataSource(@param:StringRes val title: Int, @param:StringRes val format: Int) {
    BATTERY(R.string.battery_title, R.string.battery_value),
    LIGHT(R.string.light_title, R.string.light_value),
    VIBRATION(R.string.vibration_title, R.string.vibration_value)
}

sealed interface CaptureResult {
    data class Success(val data: CapturedData<Float>) : CaptureResult
    data class Failure(@param:StringRes val reason: Int) : CaptureResult
}

/** Zadnji rezultat vsakega vira. Vanj pišeta ročni in ponavljajoči zajem, zaslon ga samo prikaže. */
object CaptureStore {
    private val results = MutableStateFlow<Map<DataSource, CaptureResult>>(emptyMap())
    val latest: StateFlow<Map<DataSource, CaptureResult>> = results.asStateFlow()

    fun publish(source: DataSource, result: CaptureResult) = results.update { it + (source to result) }
}

fun Context.hasLocation() = checkSelfPermission(ACCESS_COARSE_LOCATION) == PERMISSION_GRANTED

/** En zajem: meritev, čas in lokacija. Kliči na glavni niti. */
suspend fun Context.capture(source: DataSource): CaptureResult {
    val measured = when (source) {
        DataSource.BATTERY -> readBattery()
        DataSource.LIGHT -> readLight()
        DataSource.VIBRATION -> readVibration()
    }
    return when (measured) {
        is SensorResult.Value -> captureData(measured.value)
            ?.let { CaptureResult.Success(it) }
            ?: CaptureResult.Failure(R.string.capture_failed)
        SensorResult.Missing -> CaptureResult.Failure(R.string.sensor_missing)
        SensorResult.NoData -> CaptureResult.Failure(R.string.sensor_failed)
    }
}

private fun Context.readBattery(): SensorResult {
    val level = getSystemService(BatteryManager::class.java)
        ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    return if (level != null && level in 0..100) SensorResult.Value(level.toFloat()) else SensorResult.NoData
}
