package si.um.feri.kiberkmet

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.Manifest.permission.POST_NOTIFICATIONS
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.os.Build
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import si.um.feri.kiberkmet.databinding.ActivityMainBinding
import si.um.feri.kiberkmet.databinding.ItemSensorBinding
import java.text.DateFormat
import java.util.Date

/** Rastlina enkrat zraste in nato miruje. Pod njo je za vsak vir podatkov stikalo, interval in rezultat. */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var settings: CaptureSettings
    private lateinit var rows: Map<DataSource, ItemSensorBinding>
    private var captureJob: Job? = null

    // Kaj je uporabnik želel, ko smo ga vprašali za lokacijo: vir in ali naj se zajem ponavlja
    private var pendingSource: DataSource? = null
    private var pendingRepeat = false

    private val requestPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        val source = pendingSource
        pendingSource = null
        when {
            source == null -> Unit
            !hasLocation() -> rows.getValue(source).result.setText(R.string.capture_permission)
            pendingRepeat -> rows.getValue(source).enabled.isChecked = true
            else -> captureNow(source)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        settings = CaptureSettings(this)
        rows = mapOf(
            DataSource.BATTERY to binding.battery,
            DataSource.LIGHT to binding.light,
            DataSource.VIBRATION to binding.vibration
        )
        rows.forEach { (source, row) -> setUpRow(source, row) }

        pendingSource = savedInstanceState?.getString(PENDING_SOURCE)?.let(DataSource::valueOf)
        pendingRepeat = savedInstanceState?.getBoolean(PENDING_REPEAT) ?: false

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                CaptureStore.latest.collect { results ->
                    results.forEach { (source, result) -> showResult(source, result) }
                }
            }
        }

        // Ob vrtenju zaslona LottieAnimationView sam obnovi napredek
        if (savedInstanceState == null) {
            binding.plantAnimation.playAnimation()
        }
    }

    override fun onStart() {
        super.onStart()
        if (hasLocation()) {
            CaptureService.sync(this) // nadaljuje zajem, če je Android vmes ukinil aplikacijo
        } else {
            rows.values.forEach { it.enabled.isChecked = false } // dovoljenje je bilo odvzeto
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(PENDING_SOURCE, pendingSource?.name)
        outState.putBoolean(PENDING_REPEAT, pendingRepeat)
    }

    private fun setUpRow(source: DataSource, row: ItemSensorBinding) {
        val setting = settings[source]
        row.title.setText(source.title)
        row.enabled.contentDescription = getString(source.title) // za bralnik zaslona
        row.amount.setText(setting.amount)
        row.unit.setSelection(setting.unit.ordinal)
        row.enabled.isChecked = setting.enabled
        setIntervalEditable(row, !setting.enabled)

        row.enabled.setOnCheckedChangeListener { _, checked -> onToggle(source, row, checked) }
        row.captureNow.setOnClickListener {
            if (hasLocation()) captureNow(source) else askForLocation(source, repeat = false)
        }
    }

    private fun onToggle(source: DataSource, row: ItemSensorBinding, checked: Boolean) {
        if (checked == settings[source].enabled) return // stikalo smo le vrnili na shranjeno stanje
        val setting = readRow(row, enabled = checked)
        if (checked && setting.intervalMillis == null) {
            row.amount.error = getString(R.string.interval_invalid)
            row.enabled.isChecked = false
            return
        }
        if (checked && !hasLocation()) {
            row.enabled.isChecked = false
            askForLocation(source, repeat = true)
            return
        }
        row.amount.error = null
        settings[source] = setting
        setIntervalEditable(row, !checked)
        CaptureService.sync(this)
    }

    private fun readRow(row: ItemSensorBinding, enabled: Boolean) = CaptureSetting(
        enabled, row.amount.text.toString().trim(), IntervalUnit.entries[row.unit.selectedItemPosition]
    )

    private fun setIntervalEditable(row: ItemSensorBinding, editable: Boolean) {
        row.amount.isEnabled = editable
        row.unit.isEnabled = editable
    }

    private fun hasLocation() = checkSelfPermission(ACCESS_COARSE_LOCATION) == PERMISSION_GRANTED

    private fun askForLocation(source: DataSource, repeat: Boolean) {
        pendingSource = source
        pendingRepeat = repeat
        var permissions = arrayOf(ACCESS_COARSE_LOCATION, ACCESS_FINE_LOCATION)
        // Zajem deluje tudi brez tega dovoljenja, le obvestilo o njem ni vidno
        if (repeat && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) permissions += POST_NOTIFICATIONS
        requestPermissions.launch(permissions)
    }

    private fun captureNow(source: DataSource) {
        captureJob = lifecycleScope.launch {
            rows.values.forEach { it.captureNow.isEnabled = false }
            rows.getValue(source).result.setText(R.string.capture_measure)
            try {
                CaptureStore.publish(source, capture(source))
            } finally {
                rows.values.forEach { it.captureNow.isEnabled = true }
                showResult(source, CaptureStore.latest.value[source])
            }
        }
    }

    private fun showResult(source: DataSource, result: CaptureResult?) {
        rows.getValue(source).result.text = when (result) {
            null -> getString(R.string.capture_none)
            is CaptureResult.Failure -> getString(result.reason)
            is CaptureResult.Success -> {
                val data = result.data
                val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.MEDIUM)
                getString(
                    R.string.capture_result, getString(source.format, data.value),
                    time.format(Date(data.timestampMillis)), data.latitude, data.longitude
                )
            }
        }
    }

    override fun onStop() {
        captureJob?.cancel() // samo ročni zajem; ponavljajoči teče naprej v CaptureService
        // Vpisan, a še ne vklopljen interval naj preživi vrtenje zaslona in izhod
        rows.forEach { (source, row) ->
            val setting = readRow(row, enabled = false)
            if (!settings[source].enabled && setting.intervalMillis != null) settings[source] = setting
        }
        super.onStop()
    }

    private companion object {
        const val PENDING_SOURCE = "pendingSource"
        const val PENDING_REPEAT = "pendingRepeat"
    }
}
