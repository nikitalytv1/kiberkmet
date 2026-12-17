package si.um.feri.kiberkmet

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.location.Location
import android.location.LocationManager
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.milliseconds

data class CapturedData<T>(
    val value: T,
    val timestampMillis: Long,
    val latitude: Double,
    val longitude: Double
)

/** Čas meritve v milisekundah od Unix epohe zabeležimo pred čakanjem na lokacijo. */
suspend fun <T> Context.captureData(value: T): CapturedData<T>? {
    val timestamp = System.currentTimeMillis()
    val precise = checkSelfPermission(ACCESS_FINE_LOCATION) == PERMISSION_GRANTED
    if (!precise && checkSelfPermission(ACCESS_COARSE_LOCATION) != PERMISSION_GRANTED) return null

    val manager = getSystemService(LocationManager::class.java) ?: return null
    val providers = manager.getProviders(true)
    val provider = when {
        "fused" in providers -> "fused"
        precise && LocationManager.GPS_PROVIDER in providers -> LocationManager.GPS_PROVIDER
        LocationManager.NETWORK_PROVIDER in providers -> LocationManager.NETWORK_PROVIDER
        else -> return null
    }

    val location = withTimeoutOrNull(15_000.milliseconds) {
        suspendCancellableCoroutine<Location?> { result ->
            val signal = CancellationSignal()
            result.invokeOnCancellation { signal.cancel() }
            LocationManagerCompat.getCurrentLocation(
                manager, provider, signal, ContextCompat.getMainExecutor(this@captureData)
            ) { result.resume(it) }
        }
    } ?: return null
    return CapturedData(value, timestamp, location.latitude, location.longitude)
}
