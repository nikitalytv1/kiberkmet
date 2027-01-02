package si.um.feri.kiberkmet

import android.content.Context
import android.os.Bundle
import android.view.View
import androidx.core.content.edit
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import si.um.feri.kiberkmet.databinding.FragmentSimulationBinding
import java.text.NumberFormat
import kotlin.random.Random

class SimulationFragment : Fragment(R.layout.fragment_simulation) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val ui = FragmentSimulationBinding.bind(view)
        val prefs = requireContext().getSharedPreferences("simulation", Context.MODE_PRIVATE)
        val numberFormat = NumberFormat.getNumberInstance(resources.configuration.locales[0]).apply {
            maximumFractionDigits = 2
        }
        ui.kind.setText(prefs.getString("kind", ""))
        ui.latitude.setText(prefs.getString("latitude", ""))
        ui.longitude.setText(prefs.getString("longitude", ""))
        childFragmentManager.setFragmentResultListener(LocationPickerDialog.RESULT, viewLifecycleOwner) { _, point ->
            ui.latitude.setText(String.format(java.util.Locale.US, "%.6f", point.getDouble("lat")))
            ui.longitude.setText(String.format(java.util.Locale.US, "%.6f", point.getDouble("lon")))
            ui.latitude.error = null
            ui.longitude.error = null
        }
        ui.pickLocation.setOnClickListener {
            val lat = parseNumber(ui.latitude.text.toString())
            val lon = parseNumber(ui.longitude.text.toString())
            LocationPickerDialog().apply {
                if (lat != null && lat in -90.0..90.0 && lon != null && lon in -180.0..180.0) {
                    arguments = bundleOf("lat" to lat, "lon" to lon)
                }
            }.show(childFragmentManager, LocationPickerDialog.RESULT)
        }
        ui.minimum.setText(prefs.getString("minimum", ""))
        ui.maximum.setText(prefs.getString("maximum", ""))
        ui.amount.setText(prefs.getString("amount", "10"))
        ui.unit.setSelection(prefs.getInt("unit", IntervalUnit.MINUTES.ordinal))

        var job: Job? = null
        fun setRunning(running: Boolean) {
            listOf(ui.kind, ui.minimum, ui.maximum, ui.amount, ui.unit, ui.latitude, ui.longitude,
                ui.pickLocation).forEach { it.isEnabled = !running }
            ui.toggle.setText(if (running) R.string.sim_stop else R.string.start)
        }

        ui.toggle.setOnClickListener {
            if (job?.isActive == true) {
                job?.cancel()
                setRunning(false)
                return@setOnClickListener
            }
            val kind = ui.kind.text.toString().trim()
            val low = parseNumber(ui.minimum.text.toString())
            val high = parseNumber(ui.maximum.text.toString())
            val unit = IntervalUnit.entries[ui.unit.selectedItemPosition]
            val amount = ui.amount.text.toString()
            val interval = intervalMillis(amount, unit)
            val lat = parseNumber(ui.latitude.text.toString())
            val lon = parseNumber(ui.longitude.text.toString())
            when {
                kind.isEmpty() -> ui.kind.error = getString(R.string.sim_missing)
                low == null -> ui.minimum.error = getString(R.string.sim_number)
                high == null -> ui.maximum.error = getString(R.string.sim_number)
                high < low -> ui.maximum.error = getString(R.string.sim_order)
                interval == null -> ui.amount.error = getString(R.string.interval_invalid)
                lat == null || lat !in -90.0..90.0 -> ui.latitude.error = getString(R.string.sim_lat)
                lon == null || lon !in -180.0..180.0 -> ui.longitude.error = getString(R.string.sim_lon)
                else -> {
                    prefs.edit {
                        putString("latitude", ui.latitude.text.toString())
                        putString("longitude", ui.longitude.text.toString())
                        putString("kind", kind)
                        putString("minimum", ui.minimum.text.toString())
                        putString("maximum", ui.maximum.text.toString())
                        putString("amount", amount)
                        putInt("unit", unit.ordinal)
                    }
                    setRunning(true)
                    job = viewLifecycleOwner.lifecycleScope.launch {
                        viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                            while (isActive) {
                                val value = if (low == high) low else Random.nextDouble(low, high)
                                val reading = getString(R.string.sim_reading, kind, numberFormat.format(value))
                                ui.reading.text = getString(R.string.sim_reading_at, reading,
                                    getString(R.string.event_location, lat, lon))
                                delay(interval)
                            }
                        }
                    }
                }
            }
        }
    }

    private fun parseNumber(text: String): Double? =
        text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
}
