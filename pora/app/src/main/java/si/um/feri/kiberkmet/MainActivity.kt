package si.um.feri.kiberkmet

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.BatteryManager
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import si.um.feri.kiberkmet.databinding.ActivityMainBinding
import java.text.DateFormat
import java.util.Date

/** Pozdravni zaslon: rastlina enkrat zraste in nato miruje. Pod njo je zajem podatkov. */
class MainActivity : AppCompatActivity() {

    private enum class Source { BATTERY, LIGHT, VIBRATION }

    private lateinit var binding: ActivityMainBinding
    private var captureJob: Job? = null
    private var pendingSource: Source? = null // kaj zajeti, ko uporabnik dovoli lokacijo
    private val requestLocation = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val source = pendingSource
        pendingSource = null
        if (permissions.values.none { it }) binding.captureResult.setText(R.string.capture_permission)
        else if (source != null) capture(source)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        pendingSource = savedInstanceState?.getString(PENDING_SOURCE)?.let(Source::valueOf)

        binding.batteryButton.setOnClickListener { onCaptureClick(Source.BATTERY) }
        binding.lightButton.setOnClickListener { onCaptureClick(Source.LIGHT) }
        binding.vibrationButton.setOnClickListener { onCaptureClick(Source.VIBRATION) }

        // Ob vrtenju zaslona LottieAnimationView sam obnovi napredek
        if (savedInstanceState == null) {
            binding.plantAnimation.playAnimation()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(PENDING_SOURCE, pendingSource?.name)
    }

    private fun onCaptureClick(source: Source) {
        if (checkSelfPermission(ACCESS_COARSE_LOCATION) == PERMISSION_GRANTED) {
            capture(source)
        } else {
            pendingSource = source
            requestLocation.launch(arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION))
        }
    }

    private fun capture(source: Source) {
        captureJob = lifecycleScope.launch {
            setButtonsEnabled(false)
            try {
                binding.captureResult.setText(R.string.capture_measure)
                val value = measure(source) ?: return@launch
                binding.captureResult.setText(R.string.capture_wait)
                showResult(captureData(value))
            } finally {
                setButtonsEnabled(true)
            }
        }
    }

    /** Vrne besedilo z izmerjeno vrednostjo; če meritve ni, izpiše razlog in vrne null. */
    private suspend fun measure(source: Source): String? {
        val (result, format) = when (source) {
            Source.BATTERY -> return measureBattery()
            Source.LIGHT -> readLight() to R.string.light_value
            Source.VIBRATION -> readVibration() to R.string.vibration_value
        }
        when (result) {
            is SensorResult.Value -> return getString(format, result.value)
            SensorResult.Missing -> binding.captureResult.setText(R.string.sensor_missing)
            SensorResult.NoData -> binding.captureResult.setText(R.string.sensor_failed)
        }
        return null
    }

    private fun measureBattery(): String? {
        val level = getSystemService(BatteryManager::class.java)
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        if (level == null || level !in 0..100) {
            binding.captureResult.setText(R.string.battery_failed)
            return null
        }
        return getString(R.string.battery_value, level)
    }

    private fun showResult(data: CapturedData<String>?) {
        if (data == null) {
            binding.captureResult.setText(R.string.capture_failed)
            return
        }
        val format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM)
        binding.captureResult.text = getString(
            R.string.capture_result, data.value, format.format(Date(data.timestampMillis)),
            data.latitude, data.longitude
        )
    }

    private fun setButtonsEnabled(enabled: Boolean) {
        binding.batteryButton.isEnabled = enabled
        binding.lightButton.isEnabled = enabled
        binding.vibrationButton.isEnabled = enabled
    }

    override fun onStop() {
        if (captureJob?.isActive == true) {
            captureJob?.cancel()
            binding.captureResult.setText(R.string.capture_hint)
        }
        super.onStop()
    }

    private companion object {
        const val PENDING_SOURCE = "pendingSource"
    }
}
