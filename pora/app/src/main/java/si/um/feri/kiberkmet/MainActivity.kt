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

/** Pozdravni zaslon: rastlina enkrat zraste in nato miruje. */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var captureJob: Job? = null
    private val requestLocation = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions.values.any { it }) captureBattery()
        else binding.captureResult.setText(R.string.capture_permission)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.captureButton.setOnClickListener {
            if (checkSelfPermission(ACCESS_COARSE_LOCATION) == PERMISSION_GRANTED) {
                captureBattery()
            } else {
                requestLocation.launch(arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION))
            }
        }

        // Ob vrtenju zaslona LottieAnimationView sam obnovi napredek
        if (savedInstanceState == null) {
            binding.plantAnimation.playAnimation()
        }
    }

    private fun captureBattery() {
        val level = getSystemService(BatteryManager::class.java)
            ?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        if (level == null || level !in 0..100) {
            binding.captureResult.setText(R.string.battery_failed)
            return
        }
        captureJob = lifecycleScope.launch {
            binding.captureButton.isEnabled = false
            binding.captureResult.setText(R.string.capture_wait)
            try {
                val data = captureData(level)
                if (data == null) {
                    binding.captureResult.setText(R.string.capture_failed)
                } else {
                    val format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM)
                    binding.captureResult.text = getString(
                        R.string.capture_result, data.value, format.format(Date(data.timestampMillis)),
                        data.latitude, data.longitude
                    )
                }
            } finally {
                binding.captureButton.isEnabled = true
            }
        }
    }

    override fun onStop() {
        if (captureJob?.isActive == true) {
            captureJob?.cancel()
            binding.captureResult.setText(R.string.capture_hint)
        }
        super.onStop()
    }
}
